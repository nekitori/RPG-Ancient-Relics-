package dev.ancientrelics;

import dev.ancientrelics.TideSentinel.Pose;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;

import static dev.ancientrelics.SentinelMovement.DASH_STEP;
import static net.minecraft.util.math.MathHelper.sin;

record SentinelRunes(MatrixStack.Entry pose, VertexConsumer out, Vec3d origin, Vec3d a, Vec3d b,
                     Vec3d direction, double length, double radius, float time) {
    static void render(TideSentinel boss, float delta, MatrixStack matrices, VertexConsumerProvider buffers) {
        Pose state = boss.combatPose();
        if (state != Pose.WINDUP && state != Pose.MARK) return;
        // Anchor the pixel grid to the world, not to the smoothing of the last strafe.
        Vec3d anchor = boss.warningAnchor();
        Vec3d origin = new Vec3d(MathHelper.lerp(delta, boss.lastRenderX, boss.getX()),
            MathHelper.lerp(delta, boss.lastRenderY, boss.getY()), MathHelper.lerp(delta, boss.lastRenderZ, boss.getZ()));
        Vec3d a = anchor.add(boss.warningStart());
        Vec3d b = anchor.add(boss.warningEnd());
        boolean rush = state == Pose.WINDUP;
        Vec3d path = rush ? b.subtract(a) : Vec3d.ZERO;
        var runes = new SentinelRunes(matrices.peek(), buffers.getBuffer(RenderLayer.getDebugQuads()),
            origin, a, b, path.normalize(), path.length(), rush ? SentinelMovement.DASH_RADIUS : boss.markRadius(),
            Math.min(1, (boss.poseTicks() + delta) / boss.duration()));
        runes.ground(boss.getWorld(), rush ? anchor.y : a.y);
    }

    private void ground(World world, double height) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int z = MathHelper.floor(Math.min(a.z, b.z) - radius); z <= Math.max(a.z, b.z) + radius; z++) {
            for (int x = MathHelper.floor(Math.min(a.x, b.x) - radius); x <= Math.max(a.x, b.x) + radius; x++) {
                if (distance(x + 0.5, z + 0.5) > radius + 0.71) continue;
                for (int y = MathHelper.floor(height + 1.999); y >= height - 3; y--) {
                    pos.set(x, y, z);
                    var state = world.getBlockState(pos);
                    if (state.isAir()) continue;
                    var shape = state.isOf(Blocks.SNOW) ? state.getOutlineShape(world, pos) : state.getCollisionShape(world, pos);
                    if (shape.isEmpty() && !state.getFluidState().isEmpty()) shape = state.getFluidState().getShape(world, pos);
                    if (shape.isEmpty()) continue;
                    tile(x, y, z, shape, height);
                    break;
                }
            }
        }
    }

    // A charge hits once per server step, including the possibly shorter last step.
    double distance(double x, double z) {
        double dx = x - a.x, dz = z - a.z;
        if (length > 0) {
            double at = dx * direction.x + dz * direction.z;
            double step = Math.min(length, Math.max(1, Math.round(at / DASH_STEP)) * DASH_STEP);
            dx -= direction.x * step;
            dz -= direction.z * step;
        }
        double ex = x - b.x, ez = z - b.z;
        return Math.sqrt(Math.min(dx * dx + dz * dz, ex * ex + ez * ez));
    }

    // Merge adjacent pixels on the same face. A stair can have two different heights.
    private void tile(int x, int y, int z, VoxelShape shape, double height) {
        for (int v = 0; v < 16; v++) {
            int color = 0, start = 0;
            double surface = 0;
            for (int u = 0; u <= 16; u++) {
                int next = u == 16 ? 0 : pixel(x * 16 + u, z * 16 + v);
                double top = y + 1;
                if (next != 0 && shape != VoxelShapes.fullCube())
                    top = y + shape.getEndingCoord(Direction.Axis.Y, (v + 0.5) / 16, (u + 0.5) / 16);
                if (Math.abs(top - height) > 2.001) next = 0;
                if (color == next && (next == 0 || top == surface)) continue;
                if (color != 0) strip(x + start / 16.0, x + u / 16.0, surface, z + v / 16.0, color);
                start = u;
                color = next;
                surface = top;
            }
        }
    }

    private int pixel(int x, int z) {
        double px = (x + 0.5) / 16, pz = (z + 0.5) / 16;
        float depth = (float) ((radius - distance(px, pz)) * 16);
        if (depth < 0) return 0;
        int grain = MathHelper.idealHash(x * 7349 + z) & 15;
        float u = (float) ((px - a.x) * 16), v = (float) ((pz - a.z) * 16);
        float warp = sin(u * 0.39f - v * 0.21f) + sin(u * 0.18f + v * 0.43f);
        float rim = depth + warp * 1.65f + grain * 0.13f;
        if (depth < 2 && (rim < 0 || grain < 4)) return 0;
        if (length > 0) {
            float along = (float) (u * direction.x + v * direction.z);
            float across = (float) (u * direction.z - v * direction.x);
            float heat = time * 1.4f - along / (float) (16 * length);
            float bend = warp * 0.37f + sin(along * 0.12f) * 0.54f;
            float vein = Math.abs(sin(across * 0.20f + bend) + 0.64f * sin(along * 0.29f - across * 0.12f));
            if (rim < 1.9f || vein < 0.15f)
                return heat > 0 && grain > 4 ? 0xFFFFD86B : grain > 3 ? 0xFFFF7922 : 0xFFF14815;
            if (rim < 3.4f || vein < 0.28f) return heat > 0 ? 0xF5EA4317 : 0xEDAD2917;
            if (rim < 4.7f || vein < 0.41f) return 0xCE481C22;
            return grain == 0 ? 0x97BE3516 : 0;
        }
        float swell = sin(depth * 0.46f + time * 10 + warp * 0.77f) + sin(u * 0.28f + v * 0.19f) * 0.31f;
        if (rim < 2.5f || swell > 1.03f)
            return grain > 10 || time > 0.85f ? 0xFFE3FDFF : 0xFF82EBF4;
        if (rim < 3.6f || swell > 0.86f) return 0xFFAC8AFF;
        if (rim < 4.7f || swell > 0.58f) return grain > 6 ? 0xFF8441D8 : 0xFE5B37B0;
        if (swell > 0.15f) return 0xCF35207D;
        return grain < 3 ? 0x9B633495 : 0x7B211F63;
    }

    private void strip(double left, double right, double top, double back, int color) {
        float x = (float) (left - origin.x), x2 = (float) (right - origin.x);
        float y = (float) (top - origin.y + 0.009), z = (float) (back - origin.z);
        out.vertex(pose, x, y, z).color(color);
        out.vertex(pose, x, y, z + 0.0625f).color(color);
        out.vertex(pose, x2, y, z + 0.0625f).color(color);
        out.vertex(pose, x2, y, z).color(color);
    }
}
