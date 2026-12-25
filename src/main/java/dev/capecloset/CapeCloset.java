package dev.capecloset;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CapeCloset implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Cape Closet");
    public static KeyMapping key;

    @Override public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.capecloset.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("capecloset", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> { while (key.consumeClick()) if (mc.screen == null) mc.setScreen(new ClosetScreen()); });
    }
}
