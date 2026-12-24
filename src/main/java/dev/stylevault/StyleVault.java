package dev.stylevault;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StyleVault implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Texture Lab");
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "StyleVault painter");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    public static final Executor WORKER = POOL;
    public static KeyMapping key;
    /** What the last resource reload was built from. */
    private static String applied = "";

    @Override public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.stylevault.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("stylevault", "main"))));
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof AvatarRenderer<?> a) helper.register(new Cosmetics.HeadLayer(a));
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(new VaultScreen());
            Cosmetics.tick(mc);
        });
    }

    private static String signature() {
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>(Config.get().selected);
        m.remove("SKY");
        return m.toString();
    }

    public static boolean dirty() { return !Objects.equals(applied, signature()); }

    /** Called by the resource manager mixin for every (re)load. */
    public static MixPack buildPack() {
        applied = signature();
        Library.start();
        MixPack p = MixPack.compile();
        Minecraft.getInstance().execute(() -> Sky.select(Library.selected(Slot.SKY)));
        return p;
    }

    public static void apply() {
        Config.get().save();
        if (dirty()) Minecraft.getInstance().reloadResourcePacks();
    }

    public static void choose(Slot s, Style st) { choose(s.name(), st); }

    public static void choose(String key, Style st) {
        Config c = Config.get();
        if (st == null) c.selected.remove(key); else c.selected.put(key, st.id);
        if (key.equals("SKY")) Sky.select(st);
        c.save();
    }
}
