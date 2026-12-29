package dev.ancientrelics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import static dev.ancientrelics.AncientRelics.*;

final class Tideheart extends Item {
    static final int SECOND_RANK = 3;
    static final int MAX_RESONANCE = 8;

    Tideheart(int damage, float speed) {
        super(new Settings().maxCount(1).component(RESONANCE, 0).component(PATH, 0)
            .attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.IRON, damage, speed)));
    }

    static ItemStack heldBy(PlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof Tideheart) return player.getMainHandStack();
        if (player.getOffHandStack().getItem() instanceof Tideheart) return player.getOffHandStack();
        return ItemStack.EMPTY;
    }

    static int rank(ItemStack stack) {
        int points = stack.getOrDefault(RESONANCE, 0);
        return points >= MAX_RESONANCE ? 3 : points >= SECOND_RANK ? 2 : 1;
    }

    static int radius(ItemStack stack) {
        int base = stack.isOf(EMBERBLADE) ? 2 : stack.isOf(STORMSPEAR) ? 6 : 3;
        return base + rank(stack);
    }

    static Text stats(ItemStack stack) {
        return Text.translatable("tideheart.stats", rank(stack), radius(stack));
    }

    static Text ability(ItemStack stack) {
        return Text.translatable(stack.getTranslationKey() + ".ability");
    }

    static void choosePath(PlayerEntity player, int path) {
        if (!(player.getWorld() instanceof ServerWorld) || !player.isAlive() || player.isSpectator()) return;
        ItemStack relic = heldBy(player);
        if (path < 1 || path > 2 || relic.isEmpty() || rank(relic) < 2 || relic.getOrDefault(PATH, 0) != 0) return;
        relic.set(PATH, path);
        player.sendMessage(Text.translatable("relic.chosen", Text.translatable("relic.path." + path)), true);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        if (!world.isClient) pulse(player);
        return TypedActionResult.success(player.getStackInHand(hand), world.isClient);
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // The Sentinel plays the exposed core, phase change or finishing blow instead.
        if (target.getWorld() instanceof ServerWorld world && !(target instanceof TideSentinel)) {
            var sound = this == EMBERBLADE ? RelicSounds.BLADE_HIT
                : this == STORMSPEAR ? RelicSounds.SPEAR_HIT : RelicSounds.STAFF_HIT;
            weaponSound(world, target, sound, 0.65F);
        }
        return super.postHit(stack, target, attacker);
    }

    private static void weaponSound(ServerWorld world, LivingEntity source, SoundEvent sound, float volume) {
        world.playSound(null, source.getX(), source.getBodyY(0.5), source.getZ(), sound,
            SoundCategory.PLAYERS, volume, 0.96F + world.random.nextFloat() * 0.08F);
    }

    static void pulse(PlayerEntity player) {
        if (!(player.getWorld() instanceof ServerWorld world) || !player.isAlive() || player.isSpectator()) return;
        ItemStack relic = heldBy(player);
        if (relic.isEmpty() || player.getItemCooldownManager().isCoolingDown(relic.getItem())) return;

        int range = radius(relic);
        int path = relic.getOrDefault(PATH, 0);
        var targets = world.getEntitiesByClass(MobEntity.class, player.getBoundingBox().expand(range),
            mob -> mob instanceof Monster && mob.isAlive()
                && (!(mob instanceof TideSentinel boss) || !relic.isOf(TIDEHEART) && boss.exposedTo(player))
                && !mob.isTeammate(player) && player.squaredDistanceTo(mob) <= range * range && player.canSee(mob));
        boolean bossCue = relic.isOf(TIDEHEART) && TideSentinel.reflect(player, range);
        boolean hit = bossCue;
        int kind = relic.isOf(TIDEHEART) ? RelicWave.TIDE : relic.isOf(EMBERBLADE) ? RelicWave.EMBER : RelicWave.STORM;
        List<Vec3d> chain = new ArrayList<>();
        if (kind == RelicWave.STORM) targets = chainTargets(player, targets, rank(relic) + 2);
        float damage = (4 + rank(relic) + (path == 1 ? 3 : 0)) * world.getGameRules().getInt(DAMAGE) / 100F;
        for (MobEntity mob : targets) {
            if (kind == RelicWave.TIDE) {
                hit = true;
                mob.takeKnockback(path == 1 ? 2.4 : 1.6, player.getX() - mob.getX(), player.getZ() - mob.getZ());
                world.spawnParticles(ParticleTypes.GUST, mob.getX(), mob.getBodyY(0.5), mob.getZ(), 1, 0, 0, 0, 0);
            } else {
                if (kind == RelicWave.STORM) chain.add(mob.getPos().add(0, mob.getHeight() * 0.5, 0));
                if (mob.damage(player.getDamageSources().playerAttack(player), damage)) {
                    hit = true;
                    if (mob instanceof TideSentinel) bossCue = true;
                    if (kind == RelicWave.EMBER && !mob.isFireImmune()) mob.setOnFireFor(2 + rank(relic));
                }
            }
        }
        int delay = world.getGameRules().getInt(COOLDOWN);
        int ticks = !hit ? 10 : path == 2 ? delay * 2 / 3 : delay;
        for (Item weapon : WEAPONS) player.getItemCooldownManager().set(weapon, ticks);
        new RelicWave(player.getPos(), kind, hit ? range : 1, chain).broadcast(world);
        if (!bossCue) {
            var sound = switch (kind) {
                case RelicWave.EMBER -> RelicSounds.EMBER;
                case RelicWave.STORM -> RelicSounds.STORM;
                default -> RelicSounds.TIDE;
            };
            if (hit) weaponSound(world, player, sound, 0.85F);
            else player.playSoundToPlayer(sound, SoundCategory.PLAYERS, 0.23F, 0.85F);
        }
        if (!hit) {
            player.sendMessage(targets.isEmpty() ? Text.translatable("tideheart.empty", range)
                : Text.translatable("tideheart.resisted"), true);
            return;
        }

        int oldRank = rank(relic);
        int points = Math.min(MAX_RESONANCE, relic.getOrDefault(RESONANCE, 0) + 1);
        relic.set(RESONANCE, points);
        Quests.onHit(player, relic.getItem());
        if (rank(relic) > oldRank) {
            if (!bossCue) player.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.65F, 1.4F);
            player.sendMessage(Text.translatable("tideheart.upgrade", rank(relic), radius(relic)), true);
        }
    }

    private static List<MobEntity> chainTargets(PlayerEntity player, List<MobEntity> candidates, int limit) {
        List<MobEntity> chain = new ArrayList<>();
        while (chain.size() < limit) {
            LivingEntity from = chain.isEmpty() ? player : chain.getLast();
            MobEntity next = candidates.stream()
                .filter(mob -> !chain.contains(mob) && (from == player || (from.squaredDistanceTo(mob) <= 16 && from.canSee(mob))))
                .min(Comparator.comparingDouble(from::squaredDistanceTo)).orElse(null);
            if (next == null) break;
            chain.add(next);
        }
        return chain;
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return rank(stack) == 3 || super.hasGlint(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> lines, TooltipType type) {
        lines.add(ability(stack).copy().formatted(Formatting.AQUA));
        lines.add(Text.translatable(stack.getTranslationKey() + ".use").formatted(Formatting.GRAY));
        lines.add(stats(stack));
        lines.add(Text.translatable("tideheart.progress", stack.getOrDefault(RESONANCE, 0), MAX_RESONANCE));
        int path = stack.getOrDefault(PATH, 0);
        if (path != 0) lines.add(Text.translatable("relic.path." + path).formatted(Formatting.GOLD));
    }
}
