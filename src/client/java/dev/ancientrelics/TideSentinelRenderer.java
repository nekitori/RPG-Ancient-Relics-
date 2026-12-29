package dev.ancientrelics;

import dev.ancientrelics.TideSentinel.Pose;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

final class TideSentinelRenderer extends EntityRenderer<TideSentinel> {
    private static final Identifier TEXTURE = AncientRelics.id("textures/entity/tide_sentinel.png");
    private static final int BRASS = 0xFFFFC45C;
    private static final int INK = 0xFF102139;
    private static final int BRONZE = 0xFFA4592A;
    private static final int PEARL = 0xFFFFFDEA;
    private final ModelPart stone;

    static void register() {
        EntityRendererRegistry.register(TideSentinel.TYPE, TideSentinelRenderer::new);
    }

    private TideSentinelRenderer(EntityRendererFactory.Context context) {
        super(context);
        ModelData model = new ModelData();
        model.getRoot().addChild("stone", ModelPartBuilder.create().uv(0, 0)
            .cuboid(-4, -4, -4, 8, 8, 8), ModelTransform.NONE);
        stone = model.getRoot().createPart(32, 16).getChild("stone");
        shadowRadius = 0.95f;
    }

    @Override public Identifier getTexture(TideSentinel entity) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(TideSentinel boss, Frustum frustum, double x, double y, double z) {
        // A ground attack may cover the camera even when the boss is behind it.
        return super.shouldRender(boss, frustum, x, y, z)
            || (boss.combatPose() == Pose.WINDUP || boss.combatPose() == Pose.MARK)
                && boss.squaredDistanceTo(x, y, z) < 32 * 32;
    }

    @Override
    public void render(TideSentinel boss, float yaw, float delta, MatrixStack pose,
                       VertexConsumerProvider buffers, int light) {
        SentinelRunes.render(boss, delta, pose, buffers);
        pose.push();
        pose.translate(0, boss.getEyeY() - boss.getY(), 0);
        // Facing +Z at yaw zero. LivingEntity.getYaw(delta) would interpolate only the head.
        pose.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, boss.prevYaw, boss.getYaw())));
        new Rig(boss, delta, pose, buffers.getBuffer(RenderLayer.getEntityCutout(TEXTURE)), light).draw();
        pose.pop();
        super.render(boss, yaw, delta, pose, buffers, light);
    }

    private static float ease(float t) {
        float f = MathHelper.clamp(t, 0, 1);
        return f * f * (3 - 2 * f);
    }

    private final class Rig {
        final MatrixStack m;
        final VertexConsumer out;
        final int light, plate, edge, glow;
        final float t, charge, release, brace, punch, lift, slam, stun, hit;

        Rig(TideSentinel boss, float delta, MatrixStack matrices, VertexConsumer vertices, int worldLight) {
            m = matrices;
            out = vertices;
            light = LightmapTextureManager.pack(Math.max(10, LightmapTextureManager.getBlockLightCoordinates(worldLight)),
                LightmapTextureManager.getSkyLightCoordinates(worldLight));
            boolean fury = boss.enraged();
            plate = fury ? 0xFF63349A : 0xFF075377;
            edge = fury ? 0xFFB387F9 : 0xFF149EA9;
            glow = fury ? 0xFFFF7665 : 0xFF49FFEE;
            t = boss.age + delta;
            Pose pose = boss.combatPose();
            float frame = boss.poseTicks() + delta;
            charge = pose == Pose.CHARGE ? ease(frame / boss.duration())
                : pose == Pose.ORB ? 1 - ease(frame / 10) : 0;
            release = pose == Pose.ORB ? MathHelper.sin(MathHelper.PI * Math.min(frame / 10, 1)) : 0;
            brace = pose == Pose.WINDUP ? ease(frame / boss.duration()) : 0;
            punch = pose == Pose.DASH ? 1 : 0;
            float mark = pose == Pose.MARK ? frame / boss.duration() : 0;
            slam = ease((mark - 0.78f) / 0.22f);
            lift = ease(mark / 0.68f) * (1 - slam);
            stun = pose == Pose.STUN ? ease((boss.duration() - frame) / 9) : 0;
            hit = Math.max(stun * (1 - ease(frame / 11)), ease((boss.hurtTime - delta) / 10));
        }

        void box(float x, float y, float z, float w, float h, float d, int color) {
            m.push();
            m.translate(x, y, z);
            m.scale(w * 2, h * 2, d * 2);
            int brightness = color == glow || color == PEARL ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
            stone.render(m, out, brightness, OverlayTexture.DEFAULT_UV, color);
            m.pop();
        }

        void draw() {
            float wave = MathHelper.sin(t * 0.12f);
            m.translate(0.06f * hit * MathHelper.sin(t * 2.8f), 0.045f * wave - 0.08f * stun, -0.09f * hit);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(9 * brace + 14 * punch - 14 * hit + 5 * stun));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-12 * brace + 9 * punch + wave * 3));
            crown();
            chest();
            mask();
            arm(-1);
            arm(1);
        }

        void crown() {
            m.push();
            m.translate(0, 0.61f - 0.2f * stun, -0.45f);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(4 * MathHelper.sin(t * 0.06f) - 13 * stun));
            for (int i = -4; i <= 4; i++) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(i * 22.5f));
                float h = 1.07f + 0.04f * charge;
                box(0, h, 0, 0.39f, 0.095f, 0.14f, BRASS);
                if (i % 2 == 0) {
                    box(0, h, 0, 0.16f, 0.23f, 0.18f, BRONZE);
                    box(0, h, 0, 0.085f, 0.145f, 0.2f, glow);
                }
                m.pop();
            }
            m.pop();
        }

        void chest() {
            box(0, 0.04f, 0, 1.16f, 1.02f, 0.84f, INK);
            box(0, 0.35f, 0, 1.51f, 0.43f, 0.95f, plate);
            box(0, 0.52f, 0, 1.43f, 0.12f, 0.97f, BRASS);
            box(0, -0.43f, 0, 1.01f, 0.34f, 0.69f, plate);
            box(0, -0.63f, 0, 0.84f, 0.12f, 0.73f, BRASS);
            box(0, -0.81f, 0, 0.56f, 0.27f, 0.48f, INK);
            box(0, -0.98f, 0, 0.32f, 0.12f, 0.32f, edge);
            box(0, -1.14f, 0, 0.16f, 0.21f, 0.16f, glow);
            for (int side = -1; side <= 1; side += 2) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 24));
                box(side * (0.53f + 0.1f * stun), -0.16f, 0, 0.35f, 0.71f, 0.9f, plate);
                box(side * (0.6f + 0.1f * stun), -0.14f, 0, 0.08f, 0.6f, 0.93f, edge);
                box(side * 0.21f, -0.89f, 0, 0.21f, 0.52f, 0.39f, plate);
                box(side * 0.21f, -1.08f, 0, 0.22f, 0.085f, 0.42f, BRASS);
                m.pop();
            }

            // Rotate the chest around the target, not around the helmet.
            m.push();
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
            float beat = 0.39f + 0.09f * charge + 0.1f * stun + 0.03f * MathHelper.sin(t * 0.22f);
            box(0, 0, 0, 0.85f, 0.85f, 1.01f, INK);
            box(0, 0, 0, 0.74f, 0.74f, 1.11f, hit > 0.5f ? PEARL : BRASS);
            box(0, 0, 0, 0.59f, 0.59f, 1.17f, plate);
            box(0, 0, 0, beat, beat, 1.27f, stun > 0 ? BRASS : glow);
            box(0, 0, 0, beat * 0.52f, beat * 0.52f, 1.32f, PEARL);
            m.pop();
        }

        void mask() {
            m.push();
            m.translate(0, 0.94f - 0.11f * stun, 0.06f);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(6 * brace - 18 * lift + 27 * stun - 33 * hit));
            box(0, 0, 0, 0.99f, 0.78f, 0.78f, INK);
            box(0, 0.24f, 0, 1.04f, 0.31f, 0.88f, plate);
            box(0, 0.37f, 0, 0.74f, 0.16f, 0.76f, edge);
            box(0, 0.29f, 0.43f, 0.14f, 0.5f, 0.18f, BRASS);
            box(0, 0.27f, 0.54f, 0.075f, 0.16f, 0.06f, glow);
            box(0, -0.21f, 0.39f, 0.54f, 0.31f, 0.18f, plate);
            box(0, -0.17f, 0.5f, 0.09f, 0.35f, 0.12f, BRASS);
            for (int side = -1; side <= 1; side += 2) {
                box(side * 0.4f, -0.21f, 0.32f, 0.17f, 0.38f, 0.36f, edge);
                box(side * 0.15f, -0.23f, 0.49f, 0.06f, 0.19f, 0.06f, INK);
                m.push();
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (18 - 20 * stun)));
                box(side * 0.235f, -0.09f, 0.49f, 0.32f, 0.13f - 0.095f * stun, 0.095f, glow);
                box(side * 0.29f, 0.045f, 0.46f, 0.53f, 0.12f, 0.15f, BRASS);
                m.pop();
                m.push();
                m.translate(side * 0.52f, 0.03f, 0);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-side * 26));
                box(0, 0.12f, 0, 0.2f, 0.61f, 0.36f, BRONZE);
                box(0, 0.41f, 0, 0.15f, 0.38f, 0.25f, BRASS);
                box(0, 0.64f, 0, 0.09f, 0.15f, 0.11f, glow);
                m.pop();
            }
            m.pop();
        }

        void arm(int side) {
            float sway = MathHelper.sin(t * 0.115f + side) * (1 - stun);
            float jab = side > 0 ? punch : 0;
            float pull = side > 0 ? brace : punch;
            m.push();
            m.translate(side * (1.17f + 0.06f * release), 0.34f + 0.05f * sway - 0.1f * stun + 0.09f * lift, 0);
            box(0, 0, 0, 0.75f, 0.49f, 0.81f, INK);
            box(0, 0.14f, 0, 0.84f, 0.32f, 0.9f, plate);
            box(0, 0.28f, 0, 0.86f, 0.12f, 0.93f, BRASS);
            box(0, 0.4f, 0, 0.64f, 0.15f, 0.72f, edge);
            m.push();
            m.translate(side * 0.2f, 0.24f, -0.12f);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-side * (27 + 8 * charge - 8 * lift)));
            box(0, 0.25f, 0, 0.21f, 0.62f, 0.49f, plate);
            box(0, 0.47f, 0, 0.23f, 0.09f, 0.51f, BRASS);
            box(0, 0.63f, 0, 0.12f, 0.22f, 0.25f, glow);
            m.pop();
            box(0, 0.31f, 0.46f, 0.29f, 0.18f, 0.095f, BRONZE);
            box(0, 0.31f, 0.51f, 0.14f, 0.09f, 0.045f, PEARL);
            box(0, 0.015f, 0.46f, 0.43f, 0.075f, 0.06f, glow);

            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (-28 * charge + 23 * release - 9 * jab)));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-12 + 5 * sway - 32 * charge - 34 * release
                + 49 * pull - 75 * jab - 118 * lift - 38 * slam + 12 * stun));
            box(0, -0.33f, 0, 0.35f, 0.29f, 0.36f, BRONZE);
            box(0, -0.49f, 0, 0.28f, 0.15f, 0.28f, glow);
            m.translate(0, -0.56f, 0);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-27 - 16 * charge - 33 * brace + 22 * jab
                - 7 * lift + 19 * stun));
            box(0, -0.13f, 0, 0.62f, 0.18f, 0.64f, BRASS);
            box(0, -0.35f, 0, 0.68f, 0.35f, 0.69f, plate);
            box(0, -0.46f, 0, 0.7f, 0.08f, 0.71f, edge);
            box(0, -0.55f, 0, 0.52f, 0.17f, 0.52f, INK);
            box(0, -0.64f, 0, 0.31f, 0.07f, 0.31f, glow);
            box(0, -0.32f, 0.35f, 0.15f, 0.27f, 0.09f, BRASS);
            for (int finger = -1; finger <= 1; finger++) {
                m.push();
                m.translate(finger * 0.22f, -0.5f, 0.22f);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(20 - 37 * charge - 12 * lift + 34 * jab));
                box(0, -0.145f, 0, 0.18f, 0.28f, 0.2f, BRASS);
                box(0, -0.3f, -0.045f, 0.12f, 0.14f, 0.13f, PEARL);
                m.pop();
            }
            box(-side * 0.3f, -0.59f, -0.17f, 0.19f, 0.29f, 0.18f, BRONZE);
            m.pop();
        }
    }
}
