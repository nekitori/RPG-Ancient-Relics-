package dev.ancientrelics;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import static dev.ancientrelics.AncientRelics.RESONANCE;
import static dev.ancientrelics.AncientRelics.TIDEHEART;

public final class TideheartGameTest implements FabricGameTest {
    private static PlayerEntity player(TestContext context, GameMode mode) {
        PlayerEntity player = context.createMockPlayer(mode);
        player.setPosition(context.getAbsolute(new Vec3d(2.5, 1, 3.5)));
        return player;
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyVisibleMonstersWithinRadiusArePushed(TestContext context) {
        var user = player(context, GameMode.SURVIVAL);
        var relic = new ItemStack(TIDEHEART);
        user.setStackInHand(Hand.MAIN_HAND, relic);
        var edge = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(6.5, 1, 3.5));
        var near = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(1.5, 1, 3.5));
        var slime = context.spawnEntity(EntityType.SLIME, new Vec3d(4.5, 1, 4.5));
        var outside = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(5.5, 1, 0.5));
        var passive = context.spawnEntity(EntityType.COW, new Vec3d(2.5, 1, 2.5));
        var hidden = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(2.5, 1, 6.5));
        context.setBlockState(2, 2, 5, Blocks.STONE);
        context.assertTrue(!user.canSee(hidden), "Wall must block line of sight");

        relic.use(context.getWorld(), user, Hand.MAIN_HAND);

        context.assertTrue(edge.getVelocity().x > 0 && near.getVelocity().x < 0, "Push away, including at the boundary");
        context.assertTrue(slime.getVelocity().x > 0, "Include monsters that are not HostileEntity subclasses");
        context.assertTrue(outside.getVelocity().lengthSquared() == 0, "Exclude corners outside the sphere");
        context.assertTrue(passive.getVelocity().lengthSquared() == 0, "Do not push passive mobs");
        context.assertTrue(hidden.getVelocity().lengthSquared() == 0, "Do not push through walls");
        context.assertTrue(relic.get(RESONANCE) == 1, "One point per cast, not per target");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rejectsInvalidCasters(TestContext context) {
        var target = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(4.5, 1, 3.5));
        var user = player(context, GameMode.SURVIVAL);
        user.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.STICK));
        Tideheart.pulse(user);
        context.assertTrue(!user.getItemCooldownManager().isCoolingDown(TIDEHEART), "No relic, no cooldown");

        var spectator = player(context, GameMode.SPECTATOR);
        spectator.setStackInHand(Hand.MAIN_HAND, new ItemStack(TIDEHEART));
        Tideheart.pulse(spectator);
        user.setStackInHand(Hand.MAIN_HAND, new ItemStack(TIDEHEART));
        user.setHealth(0);
        Tideheart.pulse(user);

        context.assertTrue(target.getVelocity().lengthSquared() == 0, "Invalid requests must not push anything");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emptyPulseDoesNotAwardResonance(TestContext context) {
        var user = player(context, GameMode.SURVIVAL);
        var relic = new ItemStack(TIDEHEART);
        user.setStackInHand(Hand.OFF_HAND, relic);
        relic.use(context.getWorld(), user, Hand.OFF_HAND);
        context.assertTrue(relic.get(RESONANCE) == 0, "No target, no point");
        context.assertTrue(user.getItemCooldownManager().isCoolingDown(TIDEHEART), "Miss must throttle repeated casts");
        for (int tick = 0; tick < 10; tick++) user.getItemCooldownManager().update();
        context.assertTrue(!user.getItemCooldownManager().isCoolingDown(TIDEHEART), "Miss must recover in ten ticks");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void cooldownSurvivesRelicSwap(TestContext context) {
        var user = player(context, GameMode.SURVIVAL);
        context.spawnEntity(EntityType.ZOMBIE, new Vec3d(4.5, 1, 3.5));
        var first = new ItemStack(TIDEHEART);
        var second = new ItemStack(TIDEHEART);
        user.setStackInHand(Hand.OFF_HAND, first);
        Tideheart.pulse(user);
        context.assertTrue(first.get(RESONANCE) == 1, "Off-hand relic must work");

        user.setStackInHand(Hand.MAIN_HAND, second);
        for (int tick = 0; tick < 59; tick++) user.getItemCooldownManager().update();
        Tideheart.pulse(user);
        context.assertTrue(second.get(RESONANCE) == 0, "Swapping hands must not bypass cooldown");
        user.getItemCooldownManager().update();
        Tideheart.pulse(user);
        context.assertTrue(first.get(RESONANCE) == 1 && second.get(RESONANCE) == 1, "Main hand takes priority at tick 60");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ranksUpCapsAndPersists(TestContext context) {
        var user = player(context, GameMode.SURVIVAL);
        var relic = new ItemStack(TIDEHEART);
        user.setStackInHand(Hand.MAIN_HAND, relic);
        context.spawnEntity(EntityType.ZOMBIE, new Vec3d(4.5, 1, 3.5));

        for (int casts = 1; casts <= 9; casts++) {
            user.getItemCooldownManager().remove(TIDEHEART);
            Tideheart.pulse(user);
            int rank = casts < 3 ? 1 : casts < 8 ? 2 : 3;
            context.assertTrue(relic.get(RESONANCE) == Math.min(casts, 8), "Resonance after cast " + casts);
            context.assertTrue(Tideheart.rank(relic) == rank && Tideheart.radius(relic) == rank + 3,
                "Unexpected rank or range after cast " + casts);
        }

        var registries = context.getWorld().getRegistryManager();
        var restored = ItemStack.fromNbt(registries, relic.encode(registries)).orElseThrow();
        context.assertTrue(restored.isOf(TIDEHEART) && restored.get(RESONANCE) == 8 && restored.hasGlint(),
            "A saved and restored relic must keep its full resonance and glow");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void craftsOneFreshTideheart(TestContext context) {
        var grid = CraftingRecipeInput.create(3, 3, List.of(
            ItemStack.EMPTY, new ItemStack(Items.PRISMARINE_SHARD), ItemStack.EMPTY,
            new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.GOLD_INGOT),
            ItemStack.EMPTY, new ItemStack(Items.GOLD_INGOT), ItemStack.EMPTY
        ));
        var world = context.getWorld();
        var match = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, grid, world);
        context.assertTrue(match.isPresent(), "Tideheart crafting recipe missing");
        var result = match.orElseThrow().value().craft(grid, world.getRegistryManager());
        context.assertTrue(result.isOf(TIDEHEART) && result.getCount() == 1 && result.get(RESONANCE) == 0,
            "Recipe must produce one uncharged Tideheart");
        context.complete();
    }
}
