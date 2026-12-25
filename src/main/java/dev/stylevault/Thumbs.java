package dev.stylevault;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Background-rendered, cached preview textures. */
public final class Thumbs {
    private static final Map<String, Identifier> READY = new HashMap<>();
    private static final Map<String, Boolean> PENDING = new HashMap<>();
    private static int counter, epoch;

    /** Null while the picture is still being painted. */
    public static Identifier get(Style s, int size) { return load(s.id + "@" + size, () -> s.slot == Slot.SKY ? round(Preview.render(s, size)) : Preview.render(s, size)); }

    /** Sky pictures fill their tile, so their corners have to follow the glass. */
    private static Img round(Img i) {
        double rx = i.w * .1, ry = i.h * .11;
        for (int y = 0; y < i.h; y++) for (int x = 0; x < i.w; x++) {
            double a = Math.max(0, 1 - Math.min(x + .5, i.w - x - .5) / rx), b = Math.max(0, 1 - Math.min(y + .5, i.h - y - .5) / ry), d = (1 - Math.hypot(a, b)) * rx + .5;
            if (d < 1) i.set(x, y, i.get(x, y) & 0xFFFFFF | (int) ((i.get(x, y) >>> 24) * Math.max(0, d)) << 24);
        }
        return i;
    }

    private record Spin(DynamicTexture texture, Identifier id, Img[] source, String[] style, long[] drawn) { }
    private static final Map<String, Spin> SPINS = new HashMap<>();

    /** Turning end crystal, repainted about 30 times a second. Shows the still picture until the pack's texture is read. */
    public static Identifier spin(Style s, int size, String where) {
        Spin p = SPINS.computeIfAbsent(where, k -> {
            Identifier id = Identifier.fromNamespaceAndPath("stylevault", "spin/" + k);
            DynamicTexture t = new DynamicTexture(() -> "spin " + k, new Img(size, size).toNative());
            Minecraft.getInstance().getTextureManager().register(id, t);
            return new Spin(t, id, new Img[1], new String[1], new long[1]);
        });
        if (!s.id.equals(p.style[0])) {
            p.style[0] = s.id;
            p.source[0] = null;
            p.drawn[0] = 0;
            CompletableFuture.supplyAsync(() -> {
                try { return s.image(s.slot.textures.get(0)); } catch (Exception e) { return null; }
            }, StyleVault.WORKER).thenAcceptAsync(i -> { if (s.id.equals(p.style[0])) p.source[0] = i; }, Minecraft.getInstance());
        }
        if (p.source[0] == null) return get(s, size);
        long now = Util.getMillis();
        if (p.drawn[0] == 0 || now - p.drawn[0] >= 33) {
            p.drawn[0] = now;
            Img o = new Img(size, size);
            Preview.crystal(p.source[0], o, now % 6000 / 50.0);
            var n = p.texture.getPixels();
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) n.setPixel(x, y, o.px[y * size + x]);
            p.texture.upload();
        }
        return p.id;
    }

    public interface Maker { Img make() throws Exception; }

    public static Identifier load(String key, Maker m) { return load(key, m, StyleVault.WORKER); }

    static Identifier load(String key, Maker m, java.util.concurrent.Executor on) {
        Identifier id = READY.get(key);
        if (id != null || PENDING.putIfAbsent(key, true) != null) return id;
        int e = epoch;
        CompletableFuture.supplyAsync(() -> {
            try { return m.make(); }
            catch (Exception ex) { StyleVault.LOG.warn("Preview {} failed: {}", key, ex.toString()); return new Img(1, 1); }
        }, on).thenAcceptAsync(i -> {
            if (e != epoch) return;
            Identifier n = Identifier.fromNamespaceAndPath("stylevault", "thumb/" + counter++);
            Minecraft.getInstance().getTextureManager().register(n, key.equals("logo") ? new Glass.Smooth(key, i) : new DynamicTexture(() -> key, i.toNative()));
            READY.put(key, n);
        }, Minecraft.getInstance());
        return null;
    }

    public static void clear() {
        epoch++;
        READY.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        READY.clear();
        SPINS.values().forEach(p -> Minecraft.getInstance().getTextureManager().release(p.id));
        SPINS.clear();
        PENDING.clear();
    }
}
