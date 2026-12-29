package dev.ancientrelics;

import dev.ancientrelics.TideSentinel.Pose;
import java.util.EnumSet;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import static dev.ancientrelics.AncientRelics.*;

public final class SentinelGameTest implements FabricGameTest {
    @SuppressWarnings("removal") // Yarn 1.21.1's test player with a connection for the boss bar.
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void duelRequiresTimedStaffReturnsAndRewardsOnlyOnce(TestContext context) {
        var player = context.createMockCreativeServerPlayerInWorld();
        try {
            player.setPosition(context.getAbsolute(new Vec3d(1, 1, 1)));
            player.setYaw(-45);
            var staff = new ItemStack(TIDEHEART);
            player.setStackInHand(Hand.MAIN_HAND, staff);
            context.assertTrue(!TideSentinel.summon(player), "A staff alone cannot skip the quest");
            player.setAttached(QUEST, 5);
            var seen = EnumSet.noneOf(Pose.class);
            win(context, player, seen, 5);
            context.assertTrue(Quests.stage(player) == 6 && player.getInventory().count(STORMSPEAR) == 1,
                "First victory must finish the quest and award the spear");

            staff.set(RESONANCE, 3);
            staff.set(PATH, 1);
            win(context, player, seen, 7);
            context.assertTrue(player.getInventory().count(STORMSPEAR) == 1, "The rematch must not grant a second spear");
            context.assertTrue(seen.containsAll(EnumSet.allOf(Pose.class)), "Missing combat states; saw " + seen);

            var abandoned = summon(context, player);
            player.setPosition(player.getPos().add(32, 0, 0));
            tick(abandoned, player);
            context.assertTrue(abandoned.isRemoved(), "Leaving the arena clears the challenge");
            context.assertTrue(player.getAttached(DUEL) == null, "Leaving the duel re-enables the summon control");
        } finally {
            context.getWorld().getServer().getPlayerManager().remove(player);
        }
        context.complete();
    }

    private static TideSentinel summon(TestContext context, ServerPlayerEntity player) {
        context.assertTrue(TideSentinel.summon(player), "Clear diagonal across the test arena");
        return context.getWorld().getEntitiesByClass(TideSentinel.class, player.getBoundingBox().expand(10),
            boss -> boss.isAlive()).getFirst();
    }

    private static void tick(TideSentinel boss, ServerPlayerEntity player) {
        player.getItemCooldownManager().update();
        boss.age++; // Normally advanced by ServerWorld before Entity.tick().
        boss.tick();
    }

    private static void win(TestContext context, ServerPlayerEntity player, EnumSet<Pose> seen, int returnDamage) {
        var boss = summon(context, player);
        var start = boss.getPos();
        context.assertTrue(boss.getHealth() == 36 && boss.combatPose() == Pose.HOVER, "Start with a hovering, healthy Sentinel");
        context.assertTrue(!TideSentinel.reflect(player, 4), "No reflection before an orb exists");
        strike(context, player, boss, false);
        boolean moved = false, reflected = false, phaseTwo = false;
        Vec3d warning = null, destination = null;

        for (int i = 0; i < 3000 && !boss.isRemoved(); i++) {
            Pose before = boss.combatPose();
            seen.add(before);
            float health = boss.getHealth();
            tick(boss, player);
            if (boss.isRemoved()) break;
            Pose pose = boss.combatPose();
            if (pose != before) context.assertTrue(boss.poseTicks() == 0, "A new pose must restart the animation clock");
            if (before == Pose.HOVER && !reflected) moved |= boss.getPos().subtract(start).horizontalLengthSquared() > 0;
            if (pose == Pose.WINDUP || pose == Pose.MARK) {
                Vec3d origin = boss.getPos().add(boss.warningStart());
                Vec3d end = boss.getPos().add(boss.warningEnd());
                if (pose != before) {
                    warning = origin;
                    destination = end;
                    if (pose == Pose.MARK) {
                        context.assertTrue(origin.squaredDistanceTo(player.getPos()) < 1e-8, "Geyser starts at the player");
                        if (!boss.enraged()) context.assertTrue(origin.equals(end), "No double geyser in phase I");
                    } else {
                        context.assertTrue(origin.subtract(boss.getPos()).horizontalLengthSquared() < 1e-8
                            && end.subtract(origin).horizontalLengthSquared() >= 0.25, "Dash path starts under the boss");
                    }
                }
                context.assertTrue(origin.equals(warning) && end.equals(destination), "Ground warnings must not drift");
            }
            if (pose == Pose.DASH && before != Pose.DASH) context.assertTrue(before == Pose.WINDUP, "Dash needs a warning");
            if (before == Pose.DASH && pose != Pose.DASH) {
                context.assertTrue(pose == Pose.STUN, "Dash must expose the boss");
                context.assertTrue(boss.getPos().subtract(destination).horizontalLengthSquared() < 1e-8,
                    "Unobstructed charge must stop where the client was warned");
            }

            if (TideSentinel.canReflect(player)) {
                context.assertTrue(pose == Pose.ORB, "Only an incoming orb opens the counter window");
                if (!reflected) checkFirstReturn(context, player);
                else Tideheart.pulse(player);
                context.assertTrue(!TideSentinel.canReflect(player), "The prompt clears immediately after a return");
            }
            if (boss.getHealth() < health) {
                context.assertTrue(health - boss.getHealth() == returnDamage && pose == Pose.STUN,
                    "Reflected damage must match the path and expose the boss");
                reflected = true;
            }
            if (pose == Pose.STUN && before != Pose.STUN) strike(context, player, boss, true);
            if (!boss.isRemoved() && boss.getHealth() <= 18) {
                context.assertTrue(boss.enraged(), "Phase II starts at half health");
                phaseTwo = true;
            }
        }
        context.assertTrue(moved && reflected && phaseTwo,
            "Expected movement, a returned orb, a melee opening and phase II");
        context.assertTrue(boss.isRemoved() && boss.getHealth() <= 0, "Win by combat, not timeout");
        for (int i = 0; i < 60; i++) player.getItemCooldownManager().update();
    }

    private static void checkFirstReturn(TestContext context, ServerPlayerEntity player) {
        context.assertTrue(!TideSentinel.summon(player), "No duplicate duel after summon cooldown");
        context.assertTrue(!player.getItemCooldownManager().isCoolingDown(TIDEHEART),
            "A duplicate summon must not prevent reflecting an orb");
        var staff = player.getMainHandStack();
        int range = Tideheart.radius(staff);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(EMBERBLADE));
        context.assertTrue(!TideSentinel.reflect(player, range), "Only the staff reflects");
        player.setStackInHand(Hand.MAIN_HAND, staff);
        player.getItemCooldownManager().set(TIDEHEART, 1);
        context.assertTrue(!TideSentinel.reflect(player, range), "Cooldown blocks reflection");
        player.getItemCooldownManager().update();
        context.assertTrue(TideSentinel.reflect(player, range), "A ready orb must be reflectable");
        context.assertTrue(!TideSentinel.reflect(player, range), "The same orb cannot be reflected twice");
        player.getItemCooldownManager().set(TIDEHEART, 60);
    }

    private static void strike(TestContext context, ServerPlayerEntity player, TideSentinel boss, boolean exposed) {
        var origin = player.getPos();
        if (boss.squaredDistanceTo(player) > 16) {
            context.assertTrue(!boss.damage(player.getDamageSources().playerAttack(player), 4), "No remote melee hit");
            player.setPosition(boss.getPos().add(origin.subtract(boss.getPos()).normalize().multiply(2)));
        }
        var source = player.getDamageSources().playerAttack(player);
        float health = boss.getHealth();
        context.assertTrue(boss.damage(source, 4) == exposed, "Melee works only during stun");
        if (exposed && !boss.isRemoved()) {
            context.assertTrue(boss.getHealth() < health, "A nearby relic hit must hurt the stunned boss");
            context.assertTrue(!boss.damage(source, 4), "Reject a second melee hit on the same tick");
        }
        player.setPosition(origin);
    }
}
