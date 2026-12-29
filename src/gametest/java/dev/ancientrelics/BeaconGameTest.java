package dev.ancientrelics;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

public final class BeaconGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void beaconChestYieldsTheStaff(TestContext context) {
        var world = context.getWorld();
        var registries = world.getRegistryManager();
        var beacon = AncientRelics.id("tide_beacon");
        context.assertTrue(registries.get(RegistryKeys.STRUCTURE).containsId(beacon), "Missing beacon structure");
        var set = registries.get(RegistryKeys.STRUCTURE_SET).get(beacon);
        context.assertTrue(set != null && set.structures().stream().anyMatch(entry -> entry.structure().matchesId(beacon)),
            "The beacon structure set must include the beacon");
        var pool = registries.get(RegistryKeys.TEMPLATE_POOL).get(beacon);
        context.assertTrue(pool != null && pool.getElementCount() > 0, "Missing or empty beacon template pool");

        var template = world.getStructureTemplateManager().getTemplate(beacon).orElseThrow();
        var lootId = AncientRelics.id("chests/tide_beacon");
        var chest = template.getInfosForBlock(BlockPos.ORIGIN, new StructurePlacementData(), Blocks.CHEST).stream()
            .filter(info -> info.nbt() != null && lootId.toString().equals(info.nbt().getString("LootTable")))
            .findFirst();
        context.assertTrue(chest.isPresent(), "The beacon template needs a chest linked to " + lootId);

        var table = world.getServer().getReloadableRegistries().getLootTable(RegistryKey.of(RegistryKeys.LOOT_TABLE, lootId));
        var params = new LootContextParameterSet.Builder(world)
            .add(LootContextParameters.ORIGIN, context.getAbsolutePos(chest.orElseThrow().pos()).toCenterPos())
            .build(LootContextTypes.CHEST);
        var loot = table.generateLoot(params, 1L);
        context.assertTrue(loot.stream().anyMatch(stack -> stack.isOf(AncientRelics.TIDEHEART)),
            "Beacon chest must yield a Tideheart Staff");
        context.assertTrue(loot.stream().anyMatch(stack -> stack.contains(DataComponentTypes.WRITTEN_BOOK_CONTENT)
            && stack.get(DataComponentTypes.WRITTEN_BOOK_CONTENT).pages().size() == 2),
            "The keeper's journal has two readable pages");
        context.complete();
    }
}
