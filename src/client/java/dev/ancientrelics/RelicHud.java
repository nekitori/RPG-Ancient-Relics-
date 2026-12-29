package dev.ancientrelics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import static dev.ancientrelics.AncientRelics.*;

final class RelicHud {
    static final int GOLD = 0xFFFFCF78;
    static final int AQUA = 0xFF54EFDC;
    static final int TRACK = 0xFF365568;
    private static final int INK = 0xFF0C0D20;
    private static final int VIOLET = 0xFFCC80FF;

    static void render(DrawContext ctx, RenderTickCounter ticks) {
        var client = MinecraftClient.getInstance();
        var player = client.player;
        if (player == null || !player.isAlive() || player.isSpectator() || client.currentScreen != null
            || client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()) return;
        ItemStack stack = Tideheart.heldBy(player);
        if (stack.isEmpty()) return;

        // Leave the entire boss title and bar clear at high GUI scales.
        int top = ctx.getScaledWindowWidth() < 470 ? 22 : 10;
        float remaining = player.getItemCooldownManager().getCooldownProgress(stack.getItem(), ticks.getTickDelta(false));
        int element = stack.isOf(EMBERBLADE) ? 0xFFFF9543 : stack.isOf(STORMSPEAR) ? 0xFFC197FF : 0xFF45F4FF;
        boolean reflect = stack.isOf(TIDEHEART) && TideSentinel.canReflect(player);
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(10, top, 0);
        drawPlates(ctx, stack, element, 1 - remaining, reflect);
        ctx.drawTextWithShadow(client.textRenderer, Text.translatable("hud.ancient_relics.rank",
            Tideheart.rank(stack)), 40, 11, 0xFFF9F2FF);
        Text status = remaining > 0 ? Text.literal((int) ((1 - remaining) * 100) + "%")
            : Text.translatable("hud.ancient_relics.ready");
        ctx.drawTextWithShadow(client.textRenderer, status, 40, 40, reflect ? GOLD : 0xFFFFFFFF);
        matrices.translate(14, 39, 0);
        matrices.scale(1.25F, 1.25F, 1);
        ctx.drawItem(stack, 0, 0);
        matrices.pop();
    }

    @SuppressWarnings("deprecation") // Batch the pixel art into one GUI draw on 1.21.1.
    private static void drawPlates(DrawContext ctx, ItemStack stack, int element, float charge, boolean reflect) {
        ctx.draw(() -> {
            ctx.fill(9, 33, 117, 66, 0xB6102139);
            ctx.drawBorder(9, 33, 108, 33, 0xFF263B59);
            ctx.drawBorder(10, 34, 106, 31, element & 0x72FFFFFF);
            ctx.fill(12, 35, 114, 37, 0x66070D24);
            ctx.fill(12, 61, 13, 63, element);
            ctx.fill(13, 62, 15, 63, element);
            ctx.fill(113, 61, 114, 63, element);
            ctx.fill(111, 62, 113, 63, element);

            ctx.fill(5, 7, 120, 32, INK);
            ctx.fill(7, 5, 118, 34, INK);
            ctx.drawBorder(6, 6, 113, 27, 0xFF655E82);
            ctx.fill(7, 7, 118, 32, 0xFF242338);
            ctx.fill(8, 7, 117, 8, 0xFF9690AC);
            ctx.fill(8, 31, 117, 32, 0xFF121121);
            ctx.drawBorder(110, 9, 5, 5, 0xFF4F4A69);
            ctx.fill(112, 11, 113, 12, 0xFF857995);
            ctx.fill(107, 9, 109, 10, 0xFF6D6587);
            ctx.fill(114, 15, 115, 17, 0xFF6D6587);

            ctx.fill(39, 22, 111, 29, INK);
            ctx.fill(40, 23, 110, 28, 0xFF443D59);
            drawLevel(ctx, stack, 41, 24, 69, VIOLET, 0xFF292638);

            ctx.fill(38, 52, 111, 57, INK);
            ctx.fill(40, 50, 109, 59, INK);
            ctx.fill(39, 53, 110, 56, element & 0x66FFFFFF);
            int end = 41 + Math.round(67 * charge);
            ctx.fill(41, 51, end, 58, element & 0x77FFFFFF);
            ctx.fill(41, 52, end, 57, element);
            ctx.fill(41, 53, end, 54, 0xCCFFFFFF);
            ctx.fill(41, 56, end, 57, 0x660B0D2A);
            drawGem(ctx, reflect);
        });
    }

    private static void drawGem(DrawContext ctx, boolean reflect) {
        int light = reflect ? 0xFFFFF3A4 : 0xFFFFA4FF;
        int middle = reflect ? 0xFFFFB425 : 0xFFD340FF;
        int dark = reflect ? 0xFFA24212 : 0xFF7111BC;
        int rim = reflect ? 0xFFFFDA68 : 0xFF75688F;
        for (int dy = -18; dy <= 18; dy++) {
            int half = 18 - Math.abs(dy);
            int y = 19 + dy;
            int left = 19 - half;
            int right = 20 + half;
            ctx.fill(left, y, right, y + 1, INK);
            if (half >= 1) ctx.fill(left + 1, y, right - 1, y + 1, dy < 0 ? rim : 0xFF423457);
            if (half >= 3) ctx.fill(left + 3, y, right - 3, y + 1, 0xFF1E1636);
            if (half >= 6) ctx.fill(left + 6, y, right - 6, y + 1, dark & 0x80FFFFFF);
        }
        // Split the crystal into facets along a bright central ridge.
        for (int dy = -12; dy <= 12; dy++) {
            int y = 19 + dy;
            int half = (12 - Math.abs(dy)) * 3 / 4;
            int edge = Math.max(0, half - 2);
            ctx.fill(19 - half, y, 20 + half, y + 1, dark);
            ctx.fill(19 - edge, y, 20, y + 1, dy < 0 ? light : middle);
            ctx.fill(19, y, 20 + edge, y + 1, dy < 0 ? middle : dark);
            if (Math.abs(dy) < 10) ctx.fill(18, y, 20, y + 1, dy < 0 ? 0xFFFFFFFF : light);
        }
        ctx.fill(13, 16, 16, 17, 0xFFFFFFFF);
        ctx.fill(14, 15, 15, 19, 0xFFFFFFFF);
        ctx.fill(24, 19, 26, 21, light);
        ctx.fill(22, 21, 24, 23, middle);
    }

    static void drawLevel(DrawContext ctx, ItemStack stack, int x, int y, int width) {
        drawLevel(ctx, stack, x, y, width, AQUA, TRACK);
    }

    private static void drawLevel(DrawContext ctx, ItemStack stack, int x, int y, int width, int color, int track) {
        int points = stack.getOrDefault(RESONANCE, 0);
        int start = points < Tideheart.SECOND_RANK ? 0 : Tideheart.SECOND_RANK;
        int end = start == 0 ? Tideheart.SECOND_RANK : Tideheart.MAX_RESONANCE;
        int segments = end - start;
        for (int i = 0; i < segments; i++) {
            int left = x + i * width / segments;
            int right = x + (i + 1) * width / segments - 1;
            boolean filled = points > start + i;
            ctx.fill(left, y, right, y + 4, filled ? color : track);
            ctx.fill(left, y, right, y + 1, filled ? 0x8AFFFFFF : 0x22202036);
            ctx.fill(left, y + 3, right, y + 4, 0x55331548);
        }
    }
}
