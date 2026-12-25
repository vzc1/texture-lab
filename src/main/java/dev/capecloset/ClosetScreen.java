package dev.capecloset;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** You in the middle, capes on a rail below. Drawn on its own pixel scale, so it looks the same at every GUI scale. */
public final class ClosetScreen extends Screen {
    private static final int TEXT = 0xFFF4F2FA, DIM = 0xFFB9B5C9, STAR = 0xFFFFD25E;
    private static final int CARD_W = 40, CARD_H = 64, GAP = 47;

    private record Hit(int x, int y, int w, int h, String sound, Runnable left, Runnable right) { }
    private record Picture(Identifier id, int color) { }

    private static String tab = "All";

    private final Map<String, Capes.Maker> capes = Capes.capes();
    private final Map<String, List<String>> tabs = new LinkedHashMap<>();
    private final Map<String, Picture> pictures = new HashMap<>();
    private final Map<String, Boolean> asked = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    /** Where every clickable thing was drawn last, for the self test. */
    final Map<String, int[]> spots = new HashMap<>();
    private final long opened = Util.getMillis();
    private long frame = opened;
    private boolean closed, turning;
    private double rail = -1, spin, turn, settle;
    private float r = 60, gr = 50, b = 110;
    private float unit = 1;
    private int W, H, mx, my;
    private GuiGraphics g;

    public ClosetScreen() {
        super(Component.literal("Cape Closet"));
        tabs.put("All", new ArrayList<>());
        tabs.put("Favorites", new ArrayList<>());
        tabs.putAll(Capes.groups(capes.keySet()));
        tabs.forEach((k, l) -> { if (!k.equals("All") && !k.equals("Favorites")) tabs.get("All").addAll(l); });
        favorites();
        if (!tabs.containsKey(tab)) tab = "All";
    }

    private void favorites() {
        List<String> f = tabs.get("Favorites");
        f.clear();
        for (String n : tabs.get("All")) if (Config.get().favorites.contains(n)) f.add(n);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float f) {
        if (minecraft.level == null) renderPanorama(g, f);
        renderBlurredBackground(g);
    }

    @Override public void render(GuiGraphics gg, int rx, int ry, float dt) {
        g = gg;
        var win = minecraft.getWindow();
        double k = Math.min(win.getWidth() / 560.0, win.getHeight() / 315.0);
        k = k >= 1 ? Math.floor(k) : k;
        unit = (float) (k / win.getGuiScale());
        W = (int) (width / unit);
        H = (int) (height / unit);
        mx = (int) (rx / unit);
        my = (int) (ry / unit);
        hits.clear();
        spots.clear();
        long now = Util.getMillis();
        double dts = Math.min(200, now - frame) / 1000.0, ease = 1 - Math.exp(-dts * 11), in = 1 - Math.pow(1 - Math.min(1, (now - opened) / 380.0), 3);
        frame = now;
        Glass.prepare(unit * win.getGuiScale());
        List<String> list = tabs.get(tab);
        String cape = Config.get().cape;
        int at = list.indexOf(cape);

        // the light behind you takes the colour of the cape
        Picture pic = cape.isEmpty() ? null : picture(cape);
        int want = pic == null ? 0xFF6A5AA8 : pic.color;
        r += ((want >> 16 & 255) - r) * (float) ease * .5f; gr += ((want >> 8 & 255) - gr) * (float) ease * .5f; b += ((want & 255) - b) * (float) ease * .5f;
        int glow = Math.round(r) << 16 | Math.round(gr) << 8 | Math.round(b);

        g.pose().pushMatrix();
        g.pose().scale(unit, unit);
        g.fill(0, 0, W, H, 0xA0100E18);
        int cy = (H - 98) / 2 + 14;
        Glass.light(g, W / 2, cy, H + 120, glow | 0xB4000000);
        Glass.light(g, W / 2, cy + 10, H / 2 + 40, glow | 0x90000000);
        g.nextStratum();
        player(cy, dts);

        int up = (int) (30 * (1 - in));
        g.pose().pushMatrix();
        g.pose().translate(0, -up);
        tabs();
        g.pose().popMatrix();
        g.pose().pushMatrix();
        g.pose().translate(0, up * 2);
        String name = Capes.label(cape);
        if (cape.isEmpty()) name = "Your own cape";
        g.pose().pushMatrix();
        g.pose().translate(W / 2f, H - 121);
        g.pose().scale(1.6f, 1.6f);
        g.drawString(font, Glass.strong(name), -font.width(Glass.strong(name)) / 2, 0, TEXT, false);
        g.pose().popMatrix();
        rail(list, at, ease, glow | 0xFF000000);
        buttons(cape);
        g.pose().popMatrix();
        g.pose().popMatrix();
    }

    // ---- parts ----
    private void tabs() {
        int total = 0;
        for (String t : tabs.keySet()) total += width(t) + 16;
        int x = (W - total) / 2, y = 10;
        Glass.pane(g, x - 3, y - 2, total + 6, 20, 10, 0x58000000, 20, 90);
        for (String t : tabs.keySet()) {
            int w = width(t) + 16;
            boolean on = t.equals(tab), o = over(x, y, w, 16);
            if (on || o) Glass.pane(g, x, y, w, 16, 8, on ? 0x50FFFFFF : 0x20FFFFFF, on ? 50 : 0, on ? 170 : 40);
            text(t, x + 8, y + 4, on || o ? TEXT : DIM);
            hit("t:" + t, x, y, w, 16, "tab", () -> { tab = t; rail = -1; }, null);
            x += w;
        }
    }

    private void rail(List<String> list, int at, double ease, int glow) {
        int y = H - 64;
        if (list.isEmpty()) { centered(tab.equals("Favorites") ? "Right-click a cape to save it here" : "Nothing here yet", W / 2, y - 4, DIM); return; }
        double goal = Math.max(0, at);
        rail = rail < 0 ? goal : rail + (goal - rail) * ease;
        int half = W / 2 / 30 + 2, mid = (int) Math.round(rail);
        // from the outside in, so the middle one lies on top
        for (int d = half; d >= 0; d--) for (int s = d == 0 ? 1 : -1; s <= 1; s += 2) {
            int i = mid + s * d;
            if (i < 0 || i >= list.size()) continue;
            String n = list.get(i);
            double off = i - rail, far = Math.min(1, Math.abs(off));
            double z = 1.12 - .3 * far;
            double x = W / 2.0 + off * GAP * .86 + Math.signum(off) * 14 * far;
            int w = (int) Math.round(CARD_W * z), h = (int) Math.round(CARD_H * z), cx = (int) Math.round(x - w / 2.0), cy = y - h / 2;
            if (cx + w < -4 || cx > W + 4) continue;
            boolean o = over(cx, cy, w, h), on = i == at;
            if (o && !on) cy -= 3;
            Glass.fill(g, cx - 2, cy - 2, w + 4, h + 4, 7, on ? 0xF0FFFFFF : o ? 0x90FFFFFF : 0x50000000);
            Picture p = picture(n);
            if (p != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, p.id, cx, cy, 0, 0, w, h, 10, 16, 10, 16, on || o ? 0xFFFFFFFF : 0xFFC4C2CC);
            } else { Glass.fill(g, cx, cy, w, h, 5, 0xFF221F30); centered("...", cx + w / 2, cy + h / 2 - 4, DIM); }
            if (Config.get().favorites.contains(n)) star(cx + w - 7, cy + 4);
            hit("c:" + n, cx, cy, w, h, "pick", () -> wear(n), () -> favorite(n));
        }
    }

    private void star(int x, int y) {
        Glass.fill(g, x - 3, y - 3, 9, 9, 4, 0xB0000000);
        g.fill(x + 1, y - 1, x + 2, y + 4, STAR);
        g.fill(x - 1, y + 1, x + 4, y + 2, STAR);
        g.fill(x, y, x + 3, y + 3, STAR);
    }

    private void buttons(String cape) {
        int y = H - 21, x = 10;
        x += button("Take off", x, y, () -> wear("")) + 5;
        x += button("Random", x, y, this::random) + 5;
        if (!cape.isEmpty()) button(Config.get().favorites.contains(cape) ? "Saved" : "Save", x, y, () -> favorite(cape));
        int w = width("Add your own") + 18;
        button("Add your own", W - 10 - w, y, () -> Util.getPlatform().openPath(Config.capes()));
        if (Capes.offline) text("Can't reach Mojang right now", W - 18 - w - width("Can't reach Mojang right now"), y + 4, STAR);
    }

    private int button(String s, int x, int y, Runnable run) {
        int w = width(s) + 18;
        boolean o = over(x, y, w, 16);
        Glass.pane(g, x, y, w, 16, 8, o ? 0x58FFFFFF : 0x50000000, 30, o ? 190 : 110);
        text(s, x + 9, y + 4, TEXT);
        hit("b:" + s, x, y, w, 16, "click", run, null);
        return w;
    }

    /** You, seen from behind. Drag to turn, let go and you swing back. */
    private void player(int cy, double dt) {
        int half = Math.min(W / 2 - 4, 120), x0 = W / 2 - half, x1 = W / 2 + half, y0 = 30, y1 = H - 124;
        if (minecraft.player == null) { centered("Join a world to try capes on", W / 2, cy, DIM); return; }
        if (!turning) spin *= Math.exp(-dt * 2.2);
        settle *= Math.exp(-dt * 3.2);
        turn += dt * 13;
        double t = Util.getMillis() / 1000.0;
        EntityRenderState st = minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player).createRenderState(minecraft.player, 1);
        st.lightCoords = 0xF000F0;
        st.shadowPieces.clear();
        st.outlineColor = 0;
        st.nameTag = null;
        float yaw = (float) (22 * Math.sin(t * .7) + spin);
        if (st instanceof LivingEntityRenderState l) { l.bodyRot = yaw; l.yRot = (float) (8 * Math.sin(t * .5)); l.xRot = 0; l.boundingBoxHeight /= l.scale; l.scale = 1; }
        // a light breeze, and a bigger flap right after changing
        if (st instanceof AvatarRenderState a) { a.capeFlap = (float) (3 * Math.sin(t * 1.9)); a.capeLean = (float) (16 + 7 * Math.sin(t * 1.3) + 75 * settle); a.capeLean2 = (float) (5 * Math.sin(t * .9) + 14 * settle * Math.sin(turn)); }
        int size = (int) ((y1 - y0) / 2.25);
        // Entity pictures ignore the pose stack, so hand over real GUI coordinates.
        g.submitEntityRenderState(st, size * unit, new Vector3f(0, st.boundingBoxHeight / 2 + .06f, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-.06f), null,
            (int) (x0 * unit), (int) (y0 * unit), (int) (x1 * unit), (int) (y1 * unit));
    }

    // ---- actions ----
    private void wear(String n) {
        Config c = Config.get();
        if (n.equals(c.cape)) return;
        c.cape = n;
        c.save();
        settle = 1;
    }

    private void favorite(String n) {
        Config c = Config.get();
        if (!c.favorites.remove(n)) c.favorites.add(n);
        c.save();
        favorites();
    }

    private void step(int d) {
        List<String> l = tabs.get(tab);
        if (l.isEmpty()) return;
        int at = l.indexOf(Config.get().cape), to = at < 0 ? 0 : Math.max(0, Math.min(l.size() - 1, at + d));
        if (to != at) { play("tab", .35f); wear(l.get(to)); }
    }

    private void random() {
        List<String> l = tabs.get(tab).isEmpty() ? tabs.get("All") : tabs.get(tab);
        String n = l.get((int) (Math.random() * l.size()));
        if (n.equals(Config.get().cape) && l.size() > 1) n = l.get((l.indexOf(n) + 1) % l.size());
        wear(n);
    }

    /** The back of a cape and its main colour. Null while it loads. */
    private Picture picture(String n) {
        Picture p = pictures.get(n);
        if (p != null || asked.putIfAbsent(n, true) != null) return p;
        Capes.Maker m = capes.get(n);
        if (m == null) return null;
        CompletableFuture.supplyAsync(() -> {
            try { return m.make().cropRef(64, 32, 1, 1, 10, 16); }
            catch (Exception e) { CapeCloset.LOG.warn("Cape {} failed: {}", n, e.toString()); return null; }
        }, Capes.NET).thenAcceptAsync(i -> {
            if (i == null || closed) return;
            Identifier id = Identifier.fromNamespaceAndPath("capecloset", "card/" + Integer.toHexString(n.hashCode()));
            minecraft.getTextureManager().register(id, new DynamicTexture(() -> n, i.toNative()));
            pictures.put(n, new Picture(id, i.main()));
        }, minecraft);
        return null;
    }

    @Override public void removed() {
        closed = true;
        pictures.values().forEach(p -> minecraft.getTextureManager().release(p.id));
        pictures.clear();
    }

    // ---- small helpers ----
    private boolean over(int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    private void hit(String id, int x, int y, int w, int h, String sound, Runnable l, Runnable r) { hits.add(new Hit(x, y, w, h, sound, l, r)); spots.put(id, new int[]{(int) ((x + w / 2) * unit), (int) ((y + h / 2) * unit)}); }
    private void text(String s, int x, int y, int c) { g.drawString(font, Glass.text(s), x, y, c, false); }
    private void centered(String s, int cx, int y, int c) { text(s, cx - width(s) / 2, y, c); }
    private int width(String s) { return font.width(Glass.text(s)); }

    private void play(String name, float volume) {
        if (!Config.get().sounds) return;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("capecloset", name)), .97f + (float) Math.random() * .06f, volume));
    }

    // ---- input ----
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double x = e.x() / unit, y = e.y() / unit;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x < h.x || y < h.y || x >= h.x + h.w || y >= h.y + h.h) continue;
            Runnable run = e.button() == 1 ? h.right : e.button() == 0 ? h.left : null;
            if (run != null) { play(h.sound, .5f); run.run(); }
            return true;
        }
        if (e.button() == 0 && y > 30 && y < H - 124) { turning = true; return true; }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!turning) return super.mouseDragged(e, dx, dy);
        spin -= dx / unit * 1.6;
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        turning = false;
        spin = Math.IEEEremainder(spin, 360);
        return super.mouseReleased(e);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { step(dy > 0 ? -1 : 1); return true; }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_LEFT || e.key() == GLFW.GLFW_KEY_RIGHT) { step(e.key() == GLFW.GLFW_KEY_LEFT ? -1 : 1); return true; }
        if (CapeCloset.key.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
}
