package dev.ancientrelics;

import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

final class SentinelFx {
    private static final DustParticleEffect RED = new DustParticleEffect(new Vector3f(1, 0.07f, 0.01f), 1.55f);
    private static final DustParticleEffect VIOLET = new DustParticleEffect(new Vector3f(0.63f, 0.09f, 1), 1.5f);
    private static final DustParticleEffect LILAC = new DustParticleEffect(new Vector3f(1, 0.54f, 1), 1.1f);
    private static final DustColorTransitionParticleEffect GOLD = new DustColorTransitionParticleEffect(
        new Vector3f(1, 0.95f, 0.49f), new Vector3f(1, 0.4f, 0.06f), 1.7f);

    // Local accents only; the telegraph must still work on Minimal particles.
    static void gather(TideSentinel boss) {
        var world = boss.getWorld();
        var random = boss.getRandom();
        Vec3d a = boss.warningAnchor().add(boss.warningStart());
        Vec3d b = boss.warningAnchor().add(boss.warningEnd());
        if (boss.combatPose() == TideSentinel.Pose.WINDUP) {
            Vec3d ember = a.lerp(b, (double) boss.poseTicks() / boss.duration()).addRandom(random, 0.7f);
            world.addParticle(ParticleTypes.SMALL_FLAME, ember.x, a.y + 0.12, ember.z, 0, 0.035, 0);
        } else {
            for (int i = 0; i < 3; i++) {
                Vec3d center = random.nextBoolean() ? a : b;
                double angle = random.nextDouble() * Math.TAU;
                double r = (0.45 + random.nextDouble() * 0.5) * boss.markRadius();
                world.addParticle(i == 0 ? LILAC : ParticleTypes.BUBBLE_POP, center.x + Math.cos(angle) * r,
                    center.y + 0.12 + random.nextDouble() * 0.24, center.z + Math.sin(angle) * r, 0, 0.075, 0);
            }
        }
    }

    static void dash(ServerWorld world, Vec3d center) {
        world.spawnParticles(RED, center.x, center.y - 0.55, center.z, 5, 0.36, 0.16, 0.36, 0.02);
        world.spawnParticles(ParticleTypes.SMALL_FLAME, center.x, center.y - 0.4, center.z, 3, 0.3, 0.1, 0.3, 0.04);
    }

    static void erupt(ServerWorld world, Vec3d point, double radius) {
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            double x = point.x + Math.cos(angle) * radius;
            double z = point.z + Math.sin(angle) * radius;
            world.spawnParticles(ParticleTypes.SPLASH, x, point.y + 0.2, z, 4, 0.12, 0.1, 0.12, 0.2);
            if (i % 2 == 0) {
                // Count zero sends one particle with a directed velocity.
                world.spawnParticles(ParticleTypes.END_ROD, x, point.y + 0.1, z, 0, 0, 1, 0, 0.22);
            }
        }
        for (int i = 0; i < 5; i++) {
            world.spawnParticles(i % 2 == 0 ? VIOLET : LILAC, point.x, point.y + 0.3 + i * 0.55, point.z,
                5, 0.22, 0.17, 0.22, 0.09);
        }
    }

    static void shatter(ServerWorld world, Vec3d center, boolean victory) {
        world.spawnParticles(GOLD, center.x, center.y, center.z, victory ? 38 : 17, 0.48, 0.63, 0.48, 0.38);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z,
            victory ? 34 : 12, 0.32, 0.35, 0.32, 0.42);
        world.playSound(null, BlockPos.ofFloored(center), victory ? RelicSounds.SHATTER : SoundEvents.BLOCK_GLASS_BREAK,
            SoundCategory.HOSTILE, victory ? 1.2F : 0.6F, victory ? 1 : 1.1F);
        if (!victory) return;

        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            world.spawnParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 0,
                Math.cos(angle), i % 2 == 0 ? 1.25 : 0.15, Math.sin(angle), 0.19);
        }
    }
}
