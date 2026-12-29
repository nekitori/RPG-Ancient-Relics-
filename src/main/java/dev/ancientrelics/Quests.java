package dev.ancientrelics;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import static dev.ancientrelics.AncientRelics.*;

final class Quests {
    // No attachment means the free staff is still available. Stage zero means it was claimed.
    static int stage(PlayerEntity player) {
        return player.getAttachedOrElse(QUEST, 0);
    }

    static boolean canClaim(PlayerEntity player) {
        return player.isAlive() && !player.isSpectator() && player.getAttached(QUEST) == null
            && Tideheart.heldBy(player).isEmpty() && player.getInventory().count(TIDEHEART) == 0;
    }

    static void claim(PlayerEntity player) {
        if (player.getWorld() instanceof ServerWorld && canClaim(player) && player.getInventory().getEmptySlot() >= 0) {
            advance(player, 0, TIDEHEART);
        }
    }

    static boolean missing(PlayerEntity player, boolean spear) {
        return stage(player) >= (spear ? 6 : 3)
            && player.getInventory().count(spear ? STORMSPEAR : EMBERBLADE) == 0;
    }

    static int paymentSlot(PlayerEntity player) {
        var inventory = player.getInventory();
        return inventory.getEmptySlot() < 0 ? -1 : inventory.getSlotWithStack(Items.DIAMOND.getDefaultStack());
    }

    static void reforge(PlayerEntity player, boolean spear) {
        if (!(player.getWorld() instanceof ServerWorld) || !player.isAlive() || player.isSpectator()
            || !Tideheart.heldBy(player).isEmpty() || !missing(player, spear)) return;
        int slot = paymentSlot(player);
        if (slot < 0) return;
        var inventory = player.getInventory();
        inventory.removeStack(slot, 1);
        inventory.offerOrDrop(new ItemStack(spear ? STORMSPEAR : EMBERBLADE));
    }

    static Text objective(int stage) {
        if (stage < 3) return Text.translatable("quest.tide", stage);
        if (stage < 5) return Text.translatable("quest.ember", stage - 3);
        return Text.translatable(stage == 5 ? "quest.sentinel" : "quest.complete");
    }

    static void onHit(PlayerEntity player, Item weapon) {
        int stage = stage(player);
        if (stage < 3 && weapon == TIDEHEART) {
            advance(player, stage + 1, stage == 2 ? EMBERBLADE : null);
        } else if (stage >= 3 && stage < 5 && weapon == EMBERBLADE) {
            advance(player, stage + 1, null);
        }
    }

    static void onVictory(ServerPlayerEntity player) {
        if (stage(player) == 5) advance(player, 6, STORMSPEAR);
    }

    private static void advance(PlayerEntity player, int next, Item reward) {
        player.setAttached(QUEST, next);
        if (reward != null) {
            boolean full = player.getInventory().getEmptySlot() < 0;
            player.getInventory().offerOrDrop(new ItemStack(reward));
            player.sendMessage(Text.translatable(full ? "quest.dropped" : "quest.reward", reward.getName())
                .formatted(Formatting.GOLD), false);
        }
        player.sendMessage(objective(next).copy().formatted(Formatting.AQUA), false);
    }
}
