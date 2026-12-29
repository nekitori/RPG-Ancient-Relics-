package dev.ancientrelics;

import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameRules;

public final class AncientRelics implements ModInitializer {
    static final ComponentType<Integer> RESONANCE = Registry.register(
        Registries.DATA_COMPONENT_TYPE, id("resonance"),
        ComponentType.<Integer>builder().codec(Codec.intRange(0, Tideheart.MAX_RESONANCE)).build()
    );
    static final ComponentType<Integer> PATH = Registry.register(Registries.DATA_COMPONENT_TYPE, id("path"),
        ComponentType.<Integer>builder().codec(Codec.intRange(0, 2)).build());
    static final AttachmentType<Integer> QUEST = AttachmentRegistry.create(id("last_beacon"), builder ->
        builder.persistent(Codec.intRange(0, 6)).copyOnDeath()
            .syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    // Absent outside a duel; only the owner needs to see the reflection window.
    static final AttachmentType<Boolean> DUEL = AttachmentRegistry.create(id("duel"), builder ->
        builder.syncWith(PacketCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));

    static final GameRules.Key<GameRules.IntRule> DAMAGE = GameRuleRegistry.register(
        "relicDamagePercent", GameRules.Category.MOBS, GameRuleFactory.createIntRule(100, 25, 300));
    static final GameRules.Key<GameRules.IntRule> COOLDOWN = GameRuleRegistry.register(
        "relicCooldownTicks", GameRules.Category.PLAYER, GameRuleFactory.createIntRule(60, 20, 60));

    static final Item TIDEHEART = Registry.register(Registries.ITEM, id("tideheart"), new Tideheart(0, -2.6F));
    static final Item EMBERBLADE = Registry.register(Registries.ITEM, id("emberblade"), new Tideheart(4, -2.4F));
    static final Item STORMSPEAR = Registry.register(Registries.ITEM, id("stormspear"), new Tideheart(6, -2.9F));
    static final List<Item> WEAPONS = List.of(TIDEHEART, EMBERBLADE, STORMSPEAR);

    static Identifier id(String path) {
        return Identifier.of("ancient_relics", path);
    }

    // Clients request actions, not targets, rewards, power, or the identity of the caster.
    record PulseRequest() implements CustomPayload {
        static final Id<PulseRequest> ID = new Id<>(id("pulse"));
        public Id<PulseRequest> getId() { return ID; }
    }

    record ClaimStaff() implements CustomPayload {
        static final Id<ClaimStaff> ID = new Id<>(id("claim_staff"));
        public Id<ClaimStaff> getId() { return ID; }
    }

    record ChoosePath(int path) implements CustomPayload {
        static final Id<ChoosePath> ID = new Id<>(id("choose_path"));
        public Id<ChoosePath> getId() { return ID; }
    }

    record SummonRequest() implements CustomPayload {
        static final Id<SummonRequest> ID = new Id<>(id("summon"));
        public Id<SummonRequest> getId() { return ID; }
    }

    record Reforge(boolean spear) implements CustomPayload {
        static final Id<Reforge> ID = new Id<>(id("reforge"));
        public Id<Reforge> getId() { return ID; }
    }

    @Override
    public void onInitialize() {
        RelicSounds.register();
        TideSentinel.register();
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> WEAPONS.forEach(entries::add));

        PayloadTypeRegistry.playS2C().register(RelicWave.ID, RelicWave.CODEC);
        var requests = PayloadTypeRegistry.playC2S();
        requests.register(PulseRequest.ID, PacketCodec.unit(new PulseRequest()));
        requests.register(ClaimStaff.ID, PacketCodec.unit(new ClaimStaff()));
        requests.register(SummonRequest.ID, PacketCodec.unit(new SummonRequest()));
        requests.register(Reforge.ID, PacketCodec.tuple(PacketCodecs.BOOL, Reforge::spear, Reforge::new));
        requests.register(ChoosePath.ID, PacketCodec.tuple(PacketCodecs.VAR_INT, ChoosePath::path, ChoosePath::new));
        ServerPlayNetworking.registerGlobalReceiver(PulseRequest.ID,
            (request, context) -> Tideheart.pulse(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(ClaimStaff.ID,
            (request, context) -> Quests.claim(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(ChoosePath.ID,
            (request, context) -> Tideheart.choosePath(context.player(), request.path()));
        ServerPlayNetworking.registerGlobalReceiver(SummonRequest.ID,
            (request, context) -> TideSentinel.summon(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(Reforge.ID,
            (request, context) -> Quests.reforge(context.player(), request.spear()));
    }
}
