package dev.ancientrelics;

import net.minecraft.entity.MovementType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

final class SentinelMovement {
    static final double DASH_STEP = 0.7;
    static final double DASH_RADIUS = 1.5;

    static void strafe(TideSentinel boss, ServerPlayerEntity owner, int direction) {
        Vec3d delta = owner.getPos().subtract(boss.getPos()).multiply(1, 0, 1);
        double distance = delta.length();
        Vec3d inward = distance < 0.001 ? Vec3d.fromPolar(0, owner.getYaw()).negate() : delta.normalize();
        Vec3d flank = new Vec3d(-inward.z, 0, inward.x).multiply(direction * 0.15);
        double height = owner.getEyeY() - boss.getEyeY();
        boolean visible = boss.canSee(owner);
        double approach = MathHelper.clamp((distance - 7) * 0.10, visible ? -0.24 : 0.10, 0.32);
        Vec3d orbit = flank.add(inward.multiply(approach));

        // Slide along obstacles, climb over low cover, then cut inward instead of reversing every tick.
        Vec3d rise = height > -2.5 ? new Vec3d(0, 0.14, 0) : Vec3d.ZERO;
        for (Vec3d step : new Vec3d[] {orbit.add(0, MathHelper.clamp(height * 0.15, -0.10, 0.12), 0),
                orbit, flank, rise, inward.multiply(0.16)}) {
            if (step.lengthSquared() < 1e-8 || !clear(boss, boss.getBoundingBox().stretch(step))) continue;
            if (visible && boss.getWorld().raycast(new RaycastContext(boss.getEyePos().add(step),
                owner.getEyePos(), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, boss))
                .getType() != HitResult.Type.MISS) continue;
            boss.move(MovementType.SELF, step);
            return;
        }
    }

    // Snapshot the destination once. Dodging after the telegraph never bends the charge.
    static Vec3d dashTarget(TideSentinel boss, ServerPlayerEntity owner) {
        Vec3d start = boss.getPos();
        Vec3d delta = owner.getPos().subtract(start).multiply(1, 0, 1);
        if (delta.lengthSquared() < 1e-6) return start;
        double length = Math.min(11, delta.length() + 1.5);
        Vec3d direction = delta.normalize();
        Vec3d offset = Vec3d.ZERO;
        for (double d = 0; d < length; d += DASH_STEP) {
            Vec3d step = direction.multiply(Math.min(DASH_STEP, length - d));
            if (!clear(boss, boss.getBoundingBox().offset(offset).stretch(step))) break;
            offset = offset.add(step);
        }
        return start.add(offset);
    }

    static boolean dash(TideSentinel boss, Vec3d target) {
        Vec3d delta = target.subtract(boss.getPos()).multiply(1, 0, 1);
        double remaining = delta.length();
        if (remaining < 0.001) return true;
        Vec3d step = remaining <= DASH_STEP ? delta : delta.multiply(DASH_STEP / remaining);
        if (!clear(boss, boss.getBoundingBox().stretch(step))) return true;
        boss.move(MovementType.SELF, step);
        return boss.horizontalCollision || target.subtract(boss.getPos()).horizontalLengthSquared() < 1e-6;
    }

    private static boolean clear(TideSentinel boss, Box swept) {
        var world = boss.getWorld();
        var border = world.getWorldBorder();
        return world.isInBuildLimit(BlockPos.ofFloored(swept.getMinPos()))
            && world.isInBuildLimit(BlockPos.ofFloored(swept.getMaxPos()))
            && border.contains(swept.getMinPos()) && border.contains(swept.getMaxPos())
            && world.isSpaceEmpty(boss, swept) && !world.containsFluid(swept);
    }
}
