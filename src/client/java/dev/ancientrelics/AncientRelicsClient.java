package dev.ancientrelics;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.glfw.GLFW;

public final class AncientRelicsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TideSentinelRenderer.register();
        RelicEffects.register();
        HudRenderCallback.EVENT.register(RelicHud::render);
        KeyBinding abilities = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.ancient_relics.abilities", GLFW.GLFW_KEY_R, "category.ancient_relics"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (abilities.wasPressed()) {
                if (client.player == null || client.currentScreen != null || client.player.isSpectator()) continue;
                if (client.player.isAlive()) client.setScreen(new TideheartScreen());
            }
        });
    }
}
