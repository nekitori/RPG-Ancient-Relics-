package dev.ancientrelics;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Vector3f;

final class TideSentinel extends MobEntity implements Monster {
    static final EntityType<TideSentinel> TYPE = EntityType.Builder
        .<TideSentinel>create(TideSentinel::new, SpawnGroup.MISC)
        .dimensions(2.2F, 2.6F).eyeHeight(1.3F).disableSaving().disableSummon().makeFireImmune()
        .build(AncientRelics.id("tide_sentinel").toString());

    enum Pose {
        HOVER(25, 18), CHARGE(32, 24), ORB(150, 150), WINDUP(32, 26), DASH(20, 20), MARK(36, 28), STUN(54, 46);
        final int normal, fury;

        Pose(int normal, int fury) {
            this.normal = normal;
            this.fury = fury;
        }
    }
    private static final Pose[] POSES = Pose.values();
    private static final TrackedData<Integer> POSE = DataTracker.registerData(TideSentinel.class,
        TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Vector3f> START = DataTracker.registerData(TideSentinel.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Vector3f> END = DataTracker.registerData(TideSentinel.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final DustParticleEffect SEA = new DustParticleEffect(new Vector3f(0.06f, 1, 0.9f), 1.8f);
    private static final DustParticleEffect GOLD = new DustParticleEffect(new Vector3f(1, 0.7f, 0.18f), 2);
    private ServerPlayerEntity owner;
    private ServerBossBar bar;
    private Vec3d orb;
    private int poseStart;
    private Pose nextAttack = Pose.CHARGE;
    private int direction = 1;
    private int lastStrike = -10;
    private boolean dashedThrough;
    private Vec3d target;
    private Vec3d secondMark;
    private int flight;
    private int reflectedDamage;

    private TideSentinel(EntityType<TideSentinel> type, World world) {
        super(type, world);
        setNoGravity(true);
        setAiDisabled(true);
        setPersistent();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(POSE, Pose.HOVER.ordinal());
        builder.add(START, new Vector3f());
        builder.add(END, new Vector3f());
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> key) {
        super.onTrackedDataSet(key);
        if (POSE.equals(key)) poseStart = age;
    }

    Pose combatPose() {
        return POSES[dataTracker.get(POSE)];
    }

    int poseTicks() {
        return age - poseStart;
    }

    int duration() {
        Pose p = combatPose();
        return enraged() ? p.fury : p.normal;
    }

    double markRadius() {
        return enraged() ? 2.6 : 2.2;
    }

    // Two offsets at wind-up keep the telegraph visible even with particles disabled.
    private void warnAt(Vec3d start, Vec3d end) {
        dataTracker.set(START, start.subtract(getPos()).toVector3f());
        dataTracker.set(END, end.subtract(getPos()).toVector3f());
    }

    Vec3d warningStart() { return new Vec3d(dataTracker.get(START)); }
    Vec3d warningEnd() { return new Vec3d(dataTracker.get(END)); }
    Vec3d warningAnchor() { return new Vec3d(getLerpTargetX(), getLerpTargetY(), getLerpTargetZ()); }

    static void register() {
        Registry.register(Registries.ENTITY_TYPE, AncientRelics.id("tide_sentinel"), TYPE);
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 36)
            .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof TideSentinel boss && boss.bar != null) {
                boss.bar.clearPlayers();
                boss.owner.removeAttached(AncientRelics.DUEL);
            }
        });
    }

    // One live encounter per player, indexed by the world instead of a static player cache.
    private static UUID duelId(PlayerEntity player) {
        return UUID.nameUUIDFromBytes(("ancient_relics:sentinel/" + player.getUuid()).getBytes(StandardCharsets.UTF_8));
    }

    static boolean summon(ServerPlayerEntity player) {
        var cooldowns = player.getItemCooldownManager();
        if (!player.isAlive() || player.isSpectator() || Quests.stage(player) < 5
            || !Tideheart.heldBy(player).isOf(AncientRelics.TIDEHEART)
            || cooldowns.isCoolingDown(AncientRelics.TIDEHEART)) return false;
        ServerWorld world = player.getServerWorld();
        UUID id = duelId(player);
        if (world.getEntity(id) instanceof TideSentinel active) {
            if (active.validDuel()) {
                player.sendMessage(Text.translatable("sentinel.active"), true);
                return false;
            }
            active.discard();
        }

        cooldowns.set(AncientRelics.TIDEHEART, 10);
        for (int angle : new int[]{0, 20, -20, 40, -40}) {
            Vec3d pos = player.getPos().add(0, 0.32, 0).add(Vec3d.fromPolar(0, player.getYaw() + angle).multiply(8));
            var box = TYPE.getDimensions().getBoxAt(pos);
            if (!world.isInBuildLimit(BlockPos.ofFloored(box.getMinPos()))
                || !world.isInBuildLimit(BlockPos.ofFloored(box.getMaxPos()))
                || !world.getWorldBorder().contains(box.getMinPos()) || !world.getWorldBorder().contains(box.getMaxPos())
                || !world.isSpaceEmpty(box) || world.containsFluid(box)
                || !world.getOtherEntities(null, box).isEmpty()
                || blocked(player, player.getEyePos(), box.getCenter())) continue;

            TideSentinel boss = new TideSentinel(TYPE, world);
            boss.setUuid(id);
            boss.setPosition(pos);
            boss.owner = player;
            boss.bar = new ServerBossBar(boss.getName(), BossBar.Color.BLUE, BossBar.Style.NOTCHED_12);
            if (!world.spawnEntity(boss)) break;
            player.setAttached(AncientRelics.DUEL, false);
            boss.face(player.getPos());
            boss.cue("sentinel.hover");
            boss.bar.addPlayer(player);
            boss.announce(RelicSounds.WAKE, 0.8F);
            return true;
        }
        player.sendMessage(Text.translatable("sentinel.no_space"), true);
        return false;
    }

    private static boolean blocked(PlayerEntity player, Vec3d from, Vec3d to) {
        return player.getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, player)).getType() != HitResult.Type.MISS;
    }

    private boolean validDuel() {
        return owner != null && isAlive() && owner.isAlive() && !owner.isDisconnected() && !owner.isSpectator()
            && owner.getWorld() == getWorld() && squaredDistanceTo(owner) <= 24 * 24 && age < 20 * 150;
    }

    static boolean canReflect(PlayerEntity player) {
        return player.getAttachedOrElse(AncientRelics.DUEL, false);
    }

    static boolean reflect(PlayerEntity player, int radius) {
        if (!(player.getWorld() instanceof ServerWorld world)
            || !(world.getEntity(duelId(player)) instanceof TideSentinel boss)
            || boss.owner != player || !boss.validDuel() || boss.combatPose() != Pose.ORB || boss.orb == null || boss.reflectedDamage != 0
            || player.getEyePos().squaredDistanceTo(boss.orb) > radius * radius
            || blocked(player, player.getEyePos(), boss.orb)) return false;
        var relic = Tideheart.heldBy(player);
        if (!relic.isOf(AncientRelics.TIDEHEART) || player.getItemCooldownManager().isCoolingDown(AncientRelics.TIDEHEART)) return false;
        boss.reflectedDamage = relic.getOrDefault(AncientRelics.PATH, 0) == 1 ? 7 : 5;
        boss.flight = 0;
        player.setAttached(AncientRelics.DUEL, false);
        boss.cue("sentinel.return");
        boss.owner.playSoundToPlayer(RelicSounds.PARRY, SoundCategory.PLAYERS, 0.9F, 1);
        return true;
    }

    boolean enraged() {
        return getHealth() <= getMaxHealth() / 2;
    }

    private void cue(String key) {
        bar.setName(getName().copy().append(enraged() ? " II · " : " I · ").append(Text.translatable(key)));
    }

    // The duel can stretch past the audible range of a world sound.
    private void announce(SoundEvent sound, float volume) {
        // A strike can arrive in the same tick as a guard break. Let its phase change or kill win.
        if (combatPose() == Pose.STUN && poseTicks() == 0
            && (sound == RelicSounds.FURY || sound == RelicSounds.SHATTER)) {
            owner.networkHandler.sendPacket(new StopSoundS2CPacket(RelicSounds.STUN.getId(), SoundCategory.HOSTILE));
        }
        owner.playSoundToPlayer(sound, SoundCategory.HOSTILE, volume, 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            if (combatPose() == Pose.WINDUP || combatPose() == Pose.MARK) SentinelFx.gather(this);
            return;
        }
        if (!validDuel()) {
            if (owner != null && owner.isAlive() && !owner.isDisconnected()) {
                owner.sendMessage(Text.translatable("sentinel.end"), true);
            }
            discard();
            return;
        }
        var relic = Tideheart.heldBy(owner);
        boolean hasStaff = relic.isOf(AncientRelics.TIDEHEART);
        if (combatPose() == Pose.CHARGE && poseTicks() == 1 && !hasStaff) {
            owner.sendMessage(Text.translatable("tideheart.equip"), true);
        }

        if (combatPose() != Pose.WINDUP && combatPose() != Pose.DASH) face(owner.getPos());
        int t = poseTicks();
        switch (combatPose()) {
            case HOVER -> {
                SentinelMovement.strafe(this, owner, direction);
                if (t >= duration() && canSee(owner)) startAttack();
            }
            case CHARGE -> {
                int remaining = duration() - t;
                if (remaining <= 20) burst(world, getEyePos(), SEA, 3);
                if (remaining <= 0) {
                    orb = getEyePos();
                    flight = 0;
                    enter(Pose.ORB, "sentinel.incoming");
                    announce(RelicSounds.ORB, 0.74F);
                }
            }
            case ORB -> flyOrb(world, relic, hasStaff);
            case WINDUP -> {
                if (t >= duration()) {
                    enter(Pose.DASH, "sentinel.dash");
                    announce(RelicSounds.RUSH, 0.82F);
                }
            }
            case DASH -> {
                boolean stopped = SentinelMovement.dash(this, target);
                SentinelFx.dash(world, getEyePos());
                if (!dashedThrough && inZone(getPos(), SentinelMovement.DASH_RADIUS)) {
                    dashedThrough = true;
                    strikeOwner(enraged() ? 6 : 4);
                }
                if (stopped || t >= duration()) {
                    stagger(world);
                    announce(RelicSounds.STUN, 0.8F);
                }
            }
            case MARK -> {
                if (t >= duration()) {
                    double radius = markRadius();
                    world.playSound(null, target.x, target.y, target.z, RelicSounds.GEYSER, SoundCategory.HOSTILE, 0.9F, 1);
                    SentinelFx.erupt(world, target, radius);
                    if (secondMark != null) SentinelFx.erupt(world, secondMark, radius);
                    if (inZone(target, radius) || secondMark != null && inZone(secondMark, radius)) {
                        strikeOwner(enraged() ? 5 : 4);
                    }
                    hover();
                }
            }
            case STUN -> {
                if (t % 4 == 0) burst(world, getEyePos().add(0, 1.1, 0), GOLD, 3);
                if (t >= duration()) hover();
            }
        }
    }

    private void face(Vec3d point) {
        float yaw = (float) Math.toDegrees(Math.atan2(getX() - point.x, point.z - getZ()));
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
    }

    private void enter(Pose pose, String message) {
        dataTracker.set(POSE, pose.ordinal());
        cue(message);
    }

    // Lock the attack to the telegraphed lane or floor positions, never retarget during the wind-up.
    private void startAttack() {
        direction = -direction;
        if (nextAttack == Pose.WINDUP) {
            target = SentinelMovement.dashTarget(this, owner);
            if (squaredDistanceTo(owner) > 110 || Math.abs(getY() - owner.getY()) > 2
                || target.squaredDistanceTo(getPos()) < 0.25) nextAttack = Pose.MARK;
        }
        switch (nextAttack) {
            case CHARGE -> {
                nextAttack = Pose.WINDUP;
                enter(Pose.CHARGE, "sentinel.charge");
                announce(RelicSounds.CHARGE, 0.74F);
            }
            case WINDUP -> {
                nextAttack = Pose.MARK;
                dashedThrough = false;
                warnAt(new Vec3d(getX(), owner.getY(), getZ()), target.withAxis(Direction.Axis.Y, owner.getY()));
                face(target);
                enter(Pose.WINDUP, "sentinel.windup");
                announce(RelicSounds.RUSH_WARNING, 0.8F);
            }
            case MARK -> {
                nextAttack = Pose.CHARGE;
                target = owner.getPos();
                secondMark = null;
                if (enraged()) {
                    Vec3d ahead = target.add(owner.getVelocity().multiply(14, 0, 14));
                    if (ahead.squaredDistanceTo(target) < 4) ahead = target.add(Vec3d.fromPolar(0, getYaw() + 90 * direction).multiply(3.5));
                    if (ahead.squaredDistanceTo(target) <= 25 && !blocked(owner, owner.getEyePos(), ahead.add(0, 1, 0))) {
                        secondMark = ahead;
                    }
                }
                warnAt(target, secondMark == null ? target : secondMark);
                enter(Pose.MARK, "sentinel.mark");
                announce(RelicSounds.GEYSER_WARNING, 0.8F);
            }
            default -> throw new IllegalStateException("Invalid sentinel attack " + nextAttack);
        }
    }

    private boolean inZone(Vec3d center, double radius) {
        Vec3d offset = owner.getPos().subtract(center);
        return offset.horizontalLengthSquared() <= radius * radius && Math.abs(offset.y) <= 2
            && !blocked(owner, center.add(0, 1, 0), owner.getEyePos());
    }

    private void strikeOwner(float amount) {
        if (!owner.isCreative() && owner.damage(getDamageSources().indirectMagic(this, this), amount)) {
            owner.takeKnockback(0.5, getX() - owner.getX(), getZ() - owner.getZ());
        }
    }

    private void hover() {
        orb = null;
        reflectedDamage = 0;
        if (canReflect(owner)) owner.setAttached(AncientRelics.DUEL, false);
        enter(Pose.HOVER, "sentinel.hover");
    }

    private void stagger(ServerWorld world) {
        orb = null;
        reflectedDamage = 0;
        enter(Pose.STUN, "sentinel.stun");
        SentinelFx.shatter(world, getEyePos(), false);
    }

    private void flyOrb(ServerWorld world, ItemStack relic, boolean hasStaff) {
        boolean returning = reflectedDamage > 0;
        Vec3d target = returning ? getEyePos() : owner.getEyePos();
        double distance = orb.distanceTo(target);
        double speed = returning ? 0.5 : enraged() ? 0.19 : 0.14;
        Vec3d next = distance <= speed ? target : orb.lerp(target, speed / distance);
        if (++flight > duration() || blocked(owner, orb, next)) {
            hover();
            return;
        }
        orb = next;
        burst(world, orb, returning ? GOLD : SEA, 9);
        if (returning) {
            if (orb.squaredDistanceTo(target) <= 0.25) {
                hurtCore(world, reflectedDamage);
                if (isAlive()) stagger(world);
            }
            return;
        }
        int range = Tideheart.radius(relic);
        boolean ready = hasStaff && !owner.getItemCooldownManager().isCoolingDown(AncientRelics.TIDEHEART)
            && orb.squaredDistanceTo(target) <= range * range && !blocked(owner, orb, target);
        // Keep a reaction window even if the player is standing underneath the Sentinel.
        boolean arrived = flight >= 16 && orb.squaredDistanceTo(target) <= 0.36;
        if (ready != canReflect(owner)) {
            owner.setAttached(AncientRelics.DUEL, ready);
            cue(ready ? "sentinel.now" : "sentinel.incoming");
            if (ready && !arrived) owner.playSoundToPlayer(RelicSounds.READY, SoundCategory.PLAYERS, 0.8F, 1);
        }
        if (arrived) {
            if (!owner.isCreative() && owner.damage(getDamageSources().indirectMagic(this, this), enraged() ? 4 : 3)) {
                world.playSound(null, orb.x, orb.y, orb.z, RelicSounds.ORB_HIT, SoundCategory.HOSTILE, 0.75F, 1);
            }
            hover();
        }
    }

    private static void burst(ServerWorld world, Vec3d pos, DustParticleEffect dust, int count) {
        world.spawnParticles(dust, pos.x, pos.y, pos.z, count, 0.1, 0.1, 0.1, 0);
    }

    boolean exposedTo(PlayerEntity player) {
        return owner == player && validDuel() && combatPose() == Pose.STUN && squaredDistanceTo(player) <= 16
            && age - lastStrike >= 10 && player.canSee(this);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!(getWorld() instanceof ServerWorld world) || owner == null || !source.isOf(DamageTypes.PLAYER_ATTACK)
            || source.getSource() != owner || amount <= 0 || !Float.isFinite(amount)
            || !(owner.getMainHandStack().getItem() instanceof Tideheart) || !exposedTo(owner)) return false;
        lastStrike = age;
        world.sendEntityDamage(this, source);
        hurtCore(world, Math.min(6, amount));
        return true;
    }

    private void hurtCore(ServerWorld world, float damage) {
        boolean phaseTwo = enraged();
        setHealth(getHealth() - damage);
        bar.setPercent(getHealth() / getMaxHealth());
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getEyeY(), getZ(), 18, 0.5, 0.5, 0.5, 0.2);
        if (getHealth() <= 0) {
            announce(RelicSounds.SHATTER, 0.92F);
            SentinelFx.shatter(world, getEyePos(), true);
            discard();
            Quests.onVictory(owner);
            return;
        }
        if (!phaseTwo && enraged()) {
            bar.setColor(BossBar.Color.PURPLE);
            owner.sendMessage(Text.translatable("sentinel.fury"), true);
            announce(RelicSounds.FURY, 0.85F);
        } else if (combatPose() == Pose.ORB) {
            // A reflected orb shatters the guard; only subsequent strikes hit the exposed core.
            announce(RelicSounds.STUN, 0.8F);
        } else if (poseTicks() > 0) {
            world.playSound(null, getX(), getEyeY(), getZ(), RelicSounds.CORE_HIT, SoundCategory.HOSTILE, 0.75F, 1);
        }
        if (combatPose() == Pose.STUN) cue("sentinel.stun");
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canUsePortals(boolean allowVehicles) { return false; }
}
