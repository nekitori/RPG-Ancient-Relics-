package dev.ancientrelics;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

// One cosmetic packet per cast. Clients expand it into particles without sending damage back.
record RelicWave(Vec3d origin, int kind, int radius, List<Vec3d> chain) implements CustomPayload {
    static final int TIDE = 0, EMBER = 1, STORM = 2;
    static final Id<RelicWave> ID = new Id<>(AncientRelics.id("wave"));
    private static final PacketCodec<PacketByteBuf, Vec3d> POS =
        PacketCodec.ofStatic(PacketByteBuf::writeVec3d, PacketByteBuf::readVec3d);
    static final PacketCodec<RegistryByteBuf, RelicWave> CODEC = PacketCodec.tuple(
        POS, RelicWave::origin, PacketCodecs.VAR_INT, RelicWave::kind, PacketCodecs.VAR_INT, RelicWave::radius,
        PacketCodecs.collection(ArrayList::new, POS, 5), RelicWave::chain, RelicWave::new);

    public Id<RelicWave> getId() { return ID; }

    void broadcast(ServerWorld world) {
        for (var viewer : PlayerLookup.around(world, origin, 36)) {
            if (ServerPlayNetworking.canSend(viewer, ID)) ServerPlayNetworking.send(viewer, this);
        }
    }
}
