package com.kystom.client;

import com.kystom.Kystom;
import com.kystom.ToggleCloakPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class KystomClient implements ClientModInitializer {
    private static KeyBinding cloakKey;
    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of("kystom", "main"));

    @Override public void onInitializeClient() {
        cloakKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kystom.toggle_cloak", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (cloakKey.wasPressed()) {
                if (client.player != null && (client.player.getMainHandStack().isOf(Kystom.RAINBOW_SPEAR) || client.player.getOffHandStack().isOf(Kystom.RAINBOW_SPEAR)) && ClientPlayNetworking.canSend(ToggleCloakPayload.ID)) {
                    ClientPlayNetworking.send(new ToggleCloakPayload());
                }
            }
        });
    }
}
