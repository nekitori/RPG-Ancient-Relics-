package dev.ancientrelics;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import static dev.ancientrelics.AncientRelics.*;

public final class RelicGameTest implements FabricGameTest {
    private static PlayerEntity wield(TestContext context, Item weapon) {
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setPosition(context.getAbsolute(new Vec3d(3.5, 1, 2.5)));
        player.setYaw(0);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(weapon));
        return player;
    }

    private static void recover(PlayerEntity player) {
        for (int tick = 0; tick < 120; tick++) player.getItemCooldownManager().update();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void maxedV01TideheartCanStartTheNewQuest(TestContext context) {
        // Use the original save keys, not today's registry or component defaults.
        var components = new NbtCompound();
        components.putInt("ancient_relics:resonance", 8);
        var saved = new NbtCompound();
        saved.putString("id", "ancient_relics:tideheart");
        saved.putInt("count", 1);
        saved.put("components", components);
        var staff = ItemStack.fromNbt(context.getWorld().getRegistryManager(), saved).orElseThrow();
        var user = wield(context, TIDEHEART);
        user.setStackInHand(Hand.MAIN_HAND, staff);
        context.assertTrue(staff.isOf(TIDEHEART) && Tideheart.rank(staff) == 3 && !Quests.canClaim(user),
            "A legacy Tideheart keeps its level and counts as an owned staff");

        Tideheart.choosePath(user, 1);
        context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        Tideheart.pulse(user);
        context.assertTrue(staff.get(PATH) == 1 && staff.get(RESONANCE) == 8 && Quests.stage(user) == 1,
            "A maxed relic can choose a path and progress the quest without gaining more resonance");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void starterCannotBeClaimedTwiceEvenAfterLosingIt(TestContext context) {
        var user = context.createMockPlayer(GameMode.SURVIVAL);
        var inventory = user.getInventory();
        inventory.setStack(10, new ItemStack(TIDEHEART));
        context.assertTrue(!Quests.canClaim(user), "A staff in the backpack counts as owned");
        Quests.claim(user);
        context.assertTrue(inventory.count(TIDEHEART) == 1, "Do not grant a duplicate staff");

        inventory.clear();
        context.assertTrue(Quests.canClaim(user), "An unclaimed starter is available at stage zero");
        Quests.claim(user);
        Quests.claim(user);
        context.assertTrue(inventory.count(TIDEHEART) == 1 && Quests.stage(user) == 0,
            "Grant the starter once without progressing the quest");
        inventory.clear();
        context.assertTrue(!Quests.canClaim(user), "Removing an issued staff must not reset eligibility");
        Quests.claim(user);
        context.assertTrue(inventory.count(TIDEHEART) == 0, "Requests after losing the staff must be rejected");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void questsRequireTheRightWeaponAndRewardOnlyOnce(TestContext context) {
        var user = wield(context, TIDEHEART);
        Tideheart.pulse(user);
        context.assertTrue(Quests.stage(user) == 0, "A miss must not advance the quest");

        var first = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        var second = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(2.5, 1, 4.5));
        for (int cast = 1; cast <= 3; cast++) {
            recover(user);
            Tideheart.pulse(user);
            context.assertTrue(Quests.stage(user) == cast, "Count a cast once, not once per monster");
        }
        recover(user);
        Tideheart.pulse(user);
        context.assertTrue(Quests.stage(user) == 3, "The next quest requires the sword");
        context.assertTrue(user.getInventory().count(EMBERBLADE) == 1, "Award exactly one sword");
        context.assertTrue(Quests.stage(wield(context, TIDEHEART)) == 0, "Progress belongs to the caster");

        var inventory = user.getInventory();
        int slot = inventory.getSlotWithStack(new ItemStack(EMBERBLADE));
        context.assertTrue(slot >= 0, "The sword reward must be usable from the inventory");
        user.setStackInHand(Hand.MAIN_HAND, inventory.removeStack(slot));
        context.assertTrue(!Quests.canClaim(user), "A player past the starter stage cannot claim a staff");
        Quests.claim(user);
        context.assertTrue(inventory.count(TIDEHEART) == 0, "A later stage must reject starter requests");
        recover(user);
        Tideheart.pulse(user);
        context.assertTrue(Quests.stage(user) == 4, "One sword cast counts once");
        // New targets avoid the damage immunity frames of the previous hit.
        first.discard();
        second.discard();
        context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        recover(user);
        Tideheart.pulse(user);
        context.assertTrue(Quests.stage(user) == 5 && user.getInventory().count(STORMSPEAR) == 0,
            "The second sword hit unlocks the boss, not its reward");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void reforgeChargesOnceOnlyForAnUnlockedMissingWeapon(TestContext context) {
        for (Item weapon : new Item[]{EMBERBLADE, STORMSPEAR}) {
            boolean spear = weapon == STORMSPEAR;
            int unlock = spear ? 6 : 3;
            var user = context.createMockPlayer(GameMode.SURVIVAL);
            var inventory = user.getInventory();
            user.setAttached(QUEST, unlock - 1);
            inventory.setStack(10, new ItemStack(Items.DIAMOND, 2));
            Quests.reforge(user, spear);
            context.assertTrue(inventory.count(weapon) == 0 && inventory.count(Items.DIAMOND) == 2, "Locked weapon");

            user.setAttached(QUEST, unlock);
            inventory.removeStack(10);
            Quests.reforge(user, spear);
            context.assertTrue(inventory.count(weapon) == 0, "No diamond, no weapon");
            inventory.setStack(10, new ItemStack(Items.DIAMOND, 2));
            user.setStackInHand(Hand.OFF_HAND, new ItemStack(TIDEHEART));
            Quests.reforge(user, spear);
            context.assertTrue(inventory.count(weapon) == 0 && inventory.count(Items.DIAMOND) == 2, "Relic equipped");
            user.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);

            for (int i = 0; i < inventory.main.size(); i++) {
                if (i != 10) inventory.setStack(i, new ItemStack(Items.STONE));
            }
            Quests.reforge(user, spear);
            context.assertTrue(inventory.count(weapon) == 0 && inventory.count(Items.DIAMOND) == 2, "No free slot");
            inventory.removeStack(11);
            inventory.removeStack(12);
            Quests.reforge(user, spear);
            Quests.reforge(user, spear);
            context.assertTrue(inventory.count(weapon) == 1 && inventory.count(Items.DIAMOND) == 1,
                "A duplicate request must not charge twice or issue another weapon");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rejectedBladeDamageDoesNotAwardProgress(TestContext context) {
        var user = wield(context, EMBERBLADE);
        user.setAttached(QUEST, 3);
        var target = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        target.setInvulnerable(true);
        Tideheart.pulse(user);
        context.assertTrue(target.getHealth() == target.getMaxHealth() && !target.isOnFire(), "Target rejected damage");
        context.assertTrue(user.getMainHandStack().get(RESONANCE) == 0 && Quests.stage(user) == 3,
            "An invulnerable target cannot give resonance or quest progress");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pathIsRankGatedPermanentAndSavedPerRelic(TestContext context) {
        var user = wield(context, EMBERBLADE);
        var sword = user.getMainHandStack();
        Tideheart.choosePath(user, 1);
        context.assertTrue(sword.getOrDefault(PATH, 0) == 0, "Rank one cannot choose a path");
        sword.set(RESONANCE, 3);
        Tideheart.choosePath(user, -1);
        Tideheart.choosePath(user, 3);
        context.assertTrue(sword.getOrDefault(PATH, 0) == 0, "Reject unknown path IDs");

        Tideheart.choosePath(user, 1);
        Tideheart.choosePath(user, 2);
        var registries = context.getWorld().getRegistryManager();
        var restored = ItemStack.fromNbt(registries, sword.encode(registries)).orElseThrow();
        context.assertTrue(restored.getOrDefault(PATH, 0) == 1, "The first valid path survives re-selection and saving");
        context.assertTrue(new ItemStack(EMBERBLADE).getOrDefault(PATH, 0) == 0, "Fresh weapons have no path");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void powerIncreasesKnockbackAndRhythmReducesCooldown(TestContext context) {
        var power = wield(context, TIDEHEART);
        var rhythm = wield(context, TIDEHEART);
        power.getMainHandStack().set(RESONANCE, 3);
        rhythm.getMainHandStack().set(RESONANCE, 3);
        Tideheart.choosePath(power, 1);
        Tideheart.choosePath(rhythm, 2);
        var target = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        Tideheart.pulse(power);
        double boosted = target.getVelocity().z;
        target.setVelocity(Vec3d.ZERO);
        Tideheart.pulse(rhythm);
        context.assertTrue(boosted > target.getVelocity().z && target.getVelocity().z > 0, "Power pushes harder");
        for (int tick = 0; tick < 39; tick++) {
            power.getItemCooldownManager().update();
            rhythm.getItemCooldownManager().update();
        }
        context.assertTrue(rhythm.getItemCooldownManager().isCoolingDown(TIDEHEART), "Rhythm keeps a cooldown");
        power.getItemCooldownManager().update();
        rhythm.getItemCooldownManager().update();
        context.assertTrue(power.getItemCooldownManager().isCoolingDown(TIDEHEART)
            && !rhythm.getItemCooldownManager().isCoolingDown(TIDEHEART), "Rhythm recovers sooner than power");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void switchingWeaponsCannotBypassCooldown(TestContext context) {
        var user = wield(context, TIDEHEART);
        var target = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        Tideheart.pulse(user);
        user.setStackInHand(Hand.MAIN_HAND, new ItemStack(EMBERBLADE));
        Tideheart.pulse(user);
        user.setStackInHand(Hand.MAIN_HAND, new ItemStack(STORMSPEAR));
        Tideheart.pulse(user);
        context.assertTrue(target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
            "Neither weapon may trigger during the staff cooldown");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emberbladeBurnsNearbyEnemiesWithoutSkippingQuests(TestContext context) {
        var user = wield(context, EMBERBLADE);
        var near = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        var far = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 6.5));
        Tideheart.pulse(user);
        context.assertTrue(near.getHealth() < near.getMaxHealth() && near.isOnFire(), "Burn and damage near monsters");
        context.assertTrue(far.getHealth() == far.getMaxHealth() && !far.isOnFire(), "Do not burn distant monsters");
        context.assertTrue(Quests.stage(user) == 0, "A borrowed sword must not complete the staff quest");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void stormspearArcsBetweenMonstersOnly(TestContext context) {
        var user = wield(context, STORMSPEAR);
        var primary = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(3.5, 1, 4.5));
        var next = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(5.5, 1, 4.5));
        var passive = context.spawnEntity(EntityType.COW, new Vec3d(4.5, 1, 4.5));
        var isolated = context.spawnEntity(EntityType.ZOMBIE, new Vec3d(0.5, 1, 0.5));
        Tideheart.pulse(user);
        context.assertTrue(primary.getHealth() < primary.getMaxHealth(), "Spear must hit the nearest monster");
        context.assertTrue(next.getHealth() < next.getMaxHealth(), "Lightning must arc to a nearby monster");
        context.assertTrue(passive.getHealth() == passive.getMaxHealth(), "Lightning must skip passive mobs");
        context.assertTrue(isolated.getHealth() == isolated.getMaxHealth(), "Lightning must not jump over four blocks");
        context.assertTrue(Quests.stage(user) == 0, "A borrowed spear must not advance the staff quest");
        context.complete();
    }
}
