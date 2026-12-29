package dev.ancientrelics;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

final class RelicEffects {
    private static final DustParticleEffect SEA = new DustParticleEffect(new Vector3f(0.05F, 0.95F, 0.85F), 1.15F);
    private static final DustParticleEffect FIRE = new DustParticleEffect(new Vector3f(1, 0.38F, 0.03F), 1.25F);
    private static final DustParticleEffect BOLT = new DustParticleEffect(new Vector3f(0.78F, 0.36F, 1), 1.1F);
    private static final List<RelicEffects> ACTIVE = new ArrayList<>();
    private final ClientWorld world;
    private final RelicWave wave;
    private int age;

    private RelicEffects(ClientWorld world, RelicWave wave) {
        this.world = world;
        this.wave = wave;
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RelicWave.ID, (wave, context) -> {
            ClientWorld world = context.client().world;
            if (world == null || wave.radius() < 1 || wave.radius() > 9 || wave.kind() < 0 || wave.kind() > 2) return;
            if (ACTIVE.size() == 12) ACTIVE.removeFirst();
            ACTIVE.add(new RelicEffects(world, wave));
        });
        ClientTickEvents.END_WORLD_TICK.register(world -> ACTIVE.removeIf(fx -> fx.world != world || fx.finished()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ACTIVE.clear());
    }

    private boolean finished() {
        if (wave.kind() == RelicWave.STORM && !wave.chain().isEmpty()) {
            int link = age++ / 2;
            Vec3d from = link == 0 ? wave.origin().add(0, 1.1, 0) : wave.chain().get(link - 1);
            lightning(from, wave.chain().get(link));
            return age == wave.chain().size() * 2;
        }

        boolean fire = wave.kind() == RelicWave.EMBER;
        var dust = fire ? FIRE : wave.kind() == RelicWave.STORM ? BOLT : SEA;
        double t = ++age / 9.0;
        double radius = wave.radius() * t;
        int count = 8 + (int) (radius * 3);
        for (int i = 0; i < count; i++) {
            double angle = (i + t * 2) * Math.TAU / count;
            double height = fire ? 0.18 + t * 0.5 : 0.35 + Math.sin(3 * angle + 6 * t) * 0.17;
            Vec3d point = wave.origin().add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            world.addParticle(dust, point.x, point.y, point.z, 0, 0.03, 0);
            if (i % 3 == 0) {
                world.addParticle(fire ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK,
                    point.x, point.y, point.z, 0, fire ? 0.065 : 0.12, 0);
            }
        }
        return age >= 9;
    }

    private void lightning(Vec3d from, Vec3d to) {
        Vec3d last = from;
        for (int joint = 1; joint <= 7; joint++) {
            Vec3d next = joint == 7 ? to : from.lerp(to, joint / 7.0)
                .addRandom(world.random, 0.55F);
            for (int i = 0; i < 6; i++) {
                Vec3d p = last.lerp(next, i / 6.0);
                world.addParticle(BOLT, p.x, p.y, p.z, 0, 0, 0);
            }
            last = next;
        }
        world.addParticle(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 0, 0.24, 0);
    }
}
