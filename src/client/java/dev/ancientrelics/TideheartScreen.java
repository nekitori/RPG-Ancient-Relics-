package dev.ancientrelics;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import static dev.ancientrelics.AncientRelics.*;
import static dev.ancientrelics.RelicHud.*;

final class TideheartScreen extends Screen {
    private static final Identifier STAFF = AncientRelics.id("textures/item/tideheart.png");
    private static final Identifier BLADE = AncientRelics.id("textures/item/emberblade.png");
    private static final Identifier SPEAR = AncientRelics.id("textures/item/stormspear.png");
    private static final Item[] RECIPE = {
        Items.AIR, Items.PRISMARINE_SHARD, Items.AIR,
        Items.GOLD_INGOT, Items.AMETHYST_SHARD, Items.GOLD_INGOT,
        Items.AIR, Items.GOLD_INGOT, Items.AIR
    };
    private static final int LIGHT = 0xFFE2F2F1;
    private static final int MUTED = 0xFFBAD3DA;
    private int left, top;
    private ButtonWidget cast, summon, claim, power, tempo, blade, spear;

    TideheartScreen() {
        super(label("title"));
    }

    private static Text label(String key, Object... args) {
        return Text.translatable("gui.ancient_relics." + key, args);
    }

    @Override
    protected void init() {
        left = (width - 286) / 2;
        top = Math.max(20, (height - 212) / 2);
        power = action("power", 14, 122, 126, new ChoosePath(1));
        power.setTooltip(Tooltip.of(label("power_hint")));
        tempo = action("tempo", 146, 122, 126, new ChoosePath(2));
        tempo.setTooltip(Tooltip.of(label("tempo_hint")));
        cast = action("cooldown", 14, 165, 258, new PulseRequest());
        summon = action("summon", 146, 165, 126, new SummonRequest());
        claim = action("claim", 14, 165, 258, new ClaimStaff());
        blade = action("forge_blade", 14, 165, 126, new Reforge(false));
        spear = action("forge_spear", 146, 165, 126, new Reforge(true));
        blade.setTooltip(Tooltip.of(label("forge_hint")));
        spear.setTooltip(Tooltip.of(label("forge_hint")));
        tick();
    }

    private ButtonWidget action(String key, int x, int y, int width, CustomPayload payload) {
        return addDrawableChild(new ButtonWidget(left + x, top + y, width, 20, label(key), button -> {
            ClientPlayNetworking.send(payload);
            close();
        }, message -> message.get()) {
            @Override
            protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
                boolean hot = active && isSelected();
                int edge = !active ? 0xFF40405A : hot ? GOLD : 0xFF9086B8;
                int x = getX(), y = getY();
                ctx.fillGradient(x, y, x + getWidth(), y + 20, hot ? 0xFF594580 : 0xFF37314E, 0xFF18182A);
                ctx.drawBorder(x, y, getWidth(), 20, edge);
                if (hot) ctx.drawBorder(x + 2, y + 2, getWidth() - 4, 16, 0x99977B55);
                drawMessage(ctx, textRenderer, !active ? 0xFFAEA9BD : hot ? GOLD : LIGHT);
            }
        });
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public Text getNarratedTitle() {
        if (client == null || client.player == null) return title;
        return title.copy().append(". ").append(Quests.objective(Quests.stage(client.player)));
    }

    @Override
    public void tick() {
        var player = client.player;
        if (player == null || !player.isAlive() || player.isSpectator()) {
            close();
            return;
        }

        ItemStack stack = Tideheart.heldBy(player);
        boolean choose = !stack.isEmpty() && Tideheart.rank(stack) >= 2 && stack.getOrDefault(PATH, 0) == 0;
        power.visible = tempo.visible = choose;
        power.active = tempo.active = choose && ClientPlayNetworking.canSend(ChoosePath.ID);
        claim.visible = stack.isEmpty() && Quests.canClaim(player) && ClientPlayNetworking.canSend(ClaimStaff.ID);
        claim.active = claim.visible && player.getInventory().getEmptySlot() >= 0;
        claim.setMessage(label(claim.active ? "claim" : "full"));
        boolean forge = stack.isEmpty() && ClientPlayNetworking.canSend(Reforge.ID);
        blade.visible = forge && Quests.missing(player, false);
        spear.visible = forge && Quests.missing(player, true);
        boolean paid = (blade.visible || spear.visible) && Quests.paymentSlot(player) >= 0;
        blade.active = blade.visible && paid;
        spear.active = spear.visible && paid;
        summon.visible = stack.isOf(TIDEHEART) && Quests.stage(player) >= 5 && player.getAttached(DUEL) == null
            && ClientPlayNetworking.canSend(SummonRequest.ID);
        cast.visible = !stack.isEmpty();
        cast.active = cast.visible && ClientPlayNetworking.canSend(PulseRequest.ID)
            && !player.getItemCooldownManager().isCoolingDown(stack.getItem());
        summon.active = summon.visible && cast.active;
        cast.setWidth(summon.visible ? 126 : 258);
        cast.setMessage(cast.active ? Tideheart.ability(stack) : label("cooldown"));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (client.player == null) return;
        if (client.player.getAttached(DUEL) == null) super.renderBackground(ctx, mouseX, mouseY, delta);
        else ctx.fill(0, 20, width, height, 0x66000000);
        ItemStack stack = Tideheart.heldBy(client.player);
        int stage = Quests.stage(client.player);
        int x = left + 14;
        int y = top;
        ctx.fillGradient(left, y, left + 286, y + 212, 0xFF26233D, 0xFF0D1020);
        ctx.drawBorder(left, y, 286, 212, 0xFFD8AE63);
        ctx.drawBorder(left + 3, y + 3, 280, 206, 0xFF545072);
        for (int cornerX : new int[]{left + 3, left + 282}) {
            for (int cornerY : new int[]{y + 3, y + 208}) {
                ctx.fill(cornerX - 2, cornerY, cornerX + 3, cornerY + 1, GOLD);
                ctx.fill(cornerX, cornerY - 2, cornerX + 1, cornerY + 3, GOLD);
            }
        }

        Identifier icon = stack.isOf(EMBERBLADE) ? BLADE : stack.isOf(STORMSPEAR) ? SPEAR : STAFF;
        ctx.drawTexture(icon, x, y + 12, 0, 0, 32, 32, 32, 32);
        ctx.drawTextWithShadow(textRenderer, stack.isEmpty() ? title : stack.getItem().getName(), x + 42, y + 12, GOLD);
        ctx.drawTextWithShadow(textRenderer, stack.isEmpty() ? label("empty") : Tideheart.stats(stack),
            x + 42, y + 25, LIGHT);
        if (!stack.isEmpty()) drawLevel(ctx, stack, x + 42, y + 39, 216);

        ctx.fill(x - 3, y + 51, x + 261, y + 95, 0xFF101325);
        ctx.drawTextWithShadow(textRenderer, stage == 6 ? label("complete") : label("quest", stage), x + 4, y + 56, AQUA);
        for (int i = 0; i < 6; i++) {
            int mark = x + 165 + i * 15;
            ctx.fill(mark, y + 58, mark + 12, y + 62, i < stage ? GOLD : TRACK);
        }
        var lines = textRenderer.wrapLines(Quests.objective(stage), 250);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            ctx.drawTextWithShadow(textRenderer, lines.get(i), x + 4, y + 70 + i * 10, LIGHT);
        }

        if (stack.isEmpty()) {
            drawRecipe(ctx, x + 5, y + 103);
        } else {
            if (power.visible) {
                center(ctx, label("choose"), 106, GOLD);
            } else {
                center(ctx, label(stack.isOf(TIDEHEART) ? "staff" : stack.isOf(EMBERBLADE) ? "blade" : "spear"), 108, LIGHT);
                center(ctx, label(switch (stack.getOrDefault(PATH, 0)) {
                    case 1 -> "power_set";
                    case 2 -> "tempo_set";
                    default -> "unlock";
                }), 127, GOLD);
            }
            if (stage == 5 && !stack.isOf(TIDEHEART)) center(ctx, label("need_staff"), 149, AQUA);
            if (stack.isOf(TIDEHEART) && TideSentinel.canReflect(client.player)) {
                center(ctx, Text.translatable("sentinel.now"), 149, GOLD);
            }
        }
        center(ctx, label("live"), 193, MUTED);
    }

    private void drawRecipe(DrawContext ctx, int x, int y) {
        for (int i = 0; i < RECIPE.length; i++) {
            int cellX = x + i % 3 * 18;
            int cellY = y + i / 3 * 18;
            ctx.fill(cellX, cellY, cellX + 17, cellY + 17, 0xFF244554);
            if (RECIPE[i] != Items.AIR) ctx.drawItem(RECIPE[i].getDefaultStack(), cellX, cellY);
        }
        ctx.drawTextWithShadow(textRenderer, label("recipe"), x + 65, y + 1, GOLD);
        ctx.drawTextWithShadow(textRenderer, label("prismarine"), x + 65, y + 17, LIGHT);
        ctx.drawTextWithShadow(textRenderer, label("amethyst"), x + 65, y + 30, LIGHT);
        ctx.drawTextWithShadow(textRenderer, label("gold"), x + 65, y + 43, LIGHT);
    }

    private void center(DrawContext ctx, Text text, int y, int color) {
        ctx.drawCenteredTextWithShadow(textRenderer, text, left + 143, top + y, color);
    }
}
