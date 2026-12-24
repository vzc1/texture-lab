package dev.stylevault;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** The picker. Drawn immediate-mode on its own integer pixel scale so it looks the same at every GUI scale. */
public final class VaultScreen extends Screen {
    /** name, accent, panel, page, line */
    private static final Object[][] THEMES = {
        {"Amethyst", 0xFF8B5CFF, 0xF0141320, 0xF00C0B14, 0xFF26243A}, {"Ocean", 0xFF3D9BFF, 0xF0101824, 0xF0090E16, 0xFF1F2E42},
        {"Mint", 0xFF35D79B, 0xF0101B18, 0xF009110F, 0xFF1E3630}, {"Ember", 0xFFFF7A3D, 0xF01D1410, 0xF0120C09, 0xFF3A2820},
        {"Rose", 0xFFFF5F9E, 0xF01D121A, 0xF0120A10, 0xFF3A2232}, {"Gold", 0xFFF2BE2E, 0xF01A1710, 0xF0110F09, 0xFF363020},
        {"Crimson", 0xFFF04452, 0xF01C1012, 0xF011090A, 0xFF3A1F23}, {"Mono", 0xFFE6E6EE, 0xF0151517, 0xF00C0C0D, 0xFF2C2C31}};
    private static final int TEXT = 0xFFE9E8F2, DIM = 0xFF8C8AA0, FAINT = 0xFF56546A, GREEN = 0xFF3DDC97;
    private static final int THUMB = 96, BIG = 256;

    private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
        boolean in(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    // remembered between openings
    private static Collection tab = Collection.CRYSTAL;
    private static boolean extras, cosmetics, themes, favoritesOnly;
    private static int cosmeticTab;

    private final List<Hit> hits = new ArrayList<>();
    private Library.Snapshot lib;
    private Style inspected, zoomed, hovered;
    private boolean presetsOpen, typing, naming;
    private String search = "", presetName = "", toast = "";
    private long toastUntil;
    private double scroll, target;
    private int contentHeight, gridTop, gridBottom, gridLeft, gridRight;
    private float unit = 1;
    private int W, H, mx, my, accent, panel, page, line;
    private GuiGraphics g;

    public VaultScreen() { super(Component.literal("StyleVault")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float f) {
        if (minecraft.level == null) renderPanorama(g, f);
        renderBlurredBackground(g);
    }

    private void scale() {
        var w = minecraft.getWindow();
        double k = Math.min(w.getWidth() / 640.0, w.getHeight() / 360.0);
        k = k >= 1 ? Math.floor(k) : k;
        unit = (float) (k / w.getGuiScale());
        W = (int) (width / unit);
        H = (int) (height / unit);
    }

    @Override public void render(GuiGraphics gg, int rx, int ry, float dt) {
        g = gg;
        scale();
        mx = (int) (rx / unit);
        my = (int) (ry / unit);
        lib = Library.now();
        Object[] th = THEMES[Math.floorMod(Config.get().theme, THEMES.length)];
        accent = (int) th[1]; panel = (int) th[2]; page = (int) th[3]; line = (int) th[4];
        hits.clear();
        hovered = null;
        scroll += (target - scroll) * Math.min(1, dt * .6);
        g.pose().pushMatrix();
        g.pose().scale(unit, unit);
        g.fill(0, 0, W, H, page);
        header();
        sidebar();
        inspector();
        gridLeft = 134; gridRight = W - 164; gridTop = 66; gridBottom = H - 32;
        if (cosmetics) cosmeticsPage(); else if (extras) extrasPage(); else grid();
        footer();
        if (presetsOpen) presets();
        if (zoomed != null) zoom();
        if (Util.getMillis() < toastUntil) {
            int w = font.width(toast) + 16;
            g.nextStratum();
            g.fill((W - w) / 2, H - 52, (W + w) / 2, H - 36, 0xFF000000 | panel);
            g.renderOutline((W - w) / 2, H - 52, w, 16, accent);
            g.drawCenteredString(font, toast, W / 2, H - 48, TEXT);
        }
        g.pose().popMatrix();
    }

    // ---- small helpers ----
    private void hit(int x, int y, int w, int h, Runnable l) { hits.add(new Hit(x, y, w, h, l, null)); }
    private boolean over(int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h && !(presetsOpen && !modal) && !(zoomed != null && !modal); }
    private boolean modal;
    private void text(String s, int x, int y, int c) { g.drawString(font, s, x, y, c, false); }
    private String fit(String s, int w) { return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - font.width("...")).stripTrailing() + "..."; }
    private void small(String s, float x, float y, int c, float k) {
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(k, k); g.drawString(font, s, 0, 0, c, false); g.pose().popMatrix();
    }
    private int alpha(int c, int a) { return c & 0xFFFFFF | a << 24; }

    private int button(String s, int x, int y, boolean on, Runnable r) {
        int w = font.width(s) + 12;
        boolean o = over(x, y, w, 15);
        g.fill(x, y, x + w, y + 15, on ? accent : o ? alpha(accent, 90) : panel);
        if (!on) g.renderOutline(x, y, w, 15, line);
        text(s, x + 6, y + 4, on ? 0xFF0B0B10 : TEXT);
        hit(x, y, w, 15, r);
        return w;
    }

    private int tabLabel(String s, int x, int y, boolean on, Runnable r) {
        int w = font.width(s);
        text(s, x, y, on ? accent : over(x, y - 2, w, 13) ? TEXT : DIM);
        if (on) g.fill(x, y + 10, x + w, y + 11, accent);
        hit(x - 2, y - 2, w + 4, 14, r);
        return w;
    }

    private void image(Identifier id, float x, float y, float w, float h) {
        if (id == null) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / 64f, h / 64f);
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, 64, 64, 64, 64);
        g.pose().popMatrix();
    }

    private void item(ItemStack s, float x, float y, float size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.renderFakeItem(s, 0, 0);
        g.pose().popMatrix();
    }

    private void toast(String s) { toast = s; toastUntil = Util.getMillis() + 2600; }
    private Style active(Slot s) { return Library.selected(s); }
    private void go(Collection c) { tab = c; extras = cosmetics = false; scroll = target = 0; inspected = null; }

    // ---- chrome ----
    private void header() {
        g.fill(0, 0, W, 34, panel);
        g.fill(0, 34, W, 35, line);
        for (int i = 0; i < 3; i++) g.fill(14 + i * 2, 11 + i * 5, 26 - i * 2, 14 + i * 5, i == 1 ? alpha(accent, 170) : accent);
        text("STYLEVAULT", 33, 8, TEXT);
        text(lib == null ? "Loading..." : lib.count() + " styles, " + lib.packs().size() + (lib.packs().size() == 1 ? " pack" : " packs"), 33, 19, DIM);
        int n = Collection.values().length, step = 17, x = W - 14 - n * step;
        text("LOADOUT", x - 50, 13, FAINT);
        for (Collection c : Collection.values()) {
            Style st = c.slots.stream().map(this::active).filter(s -> s != null).findFirst().orElse(null);
            Identifier t = st == null ? null : Thumbs.get(st, THUMB);
            if (t != null) image(t, x, 9, 14, 14); else item(new ItemStack(c.icon), x, 9, 14);
            if (!extras && !cosmetics && c == tab) g.fill(x, 26, x + 14, 27, accent);
            else if (st != null) g.fill(x + 5, 26, x + 9, 27, GREEN);
            hit(x - 1, 6, step, 24, () -> go(c));
            x += step;
        }
    }

    private void sidebar() {
        g.fill(0, 35, 126, H - 24, alpha(panel, 130));
        tabLabel("COLLECTIONS", 14, 43, !extras, () -> { extras = false; });
        tabLabel("EXTRAS", 88, 43, extras, () -> { extras = true; cosmetics = false; });
        int rows = Collection.values().length + 1;
        int rh = Math.max(11, Math.min(17, (H - 24 - 62 - 6) / rows)), y = 60;
        for (Collection c : Collection.values()) {
            boolean on = !extras && !cosmetics && c == tab;
            row(new ItemStack(c.icon), c.label, lib == null ? "" : "" + c.slots.stream().mapToInt(s -> lib.bySlot().get(s).size()).sum(), y, rh, on, () -> go(c));
            y += rh;
        }
        g.fill(14, y + 1, 116, y + 2, line);
        row(new ItemStack(net.minecraft.world.item.Items.ARMOR_STAND), "Cosmetics", "", y + 3, rh, cosmetics, () -> { cosmetics = true; extras = false; scroll = target = 0; });
    }

    private void row(ItemStack i, String s, String n, int y, int h, boolean on, Runnable r) {
        if (on) { g.fill(8, y, 120, y + h, alpha(accent, 46)); g.fill(8, y, 10, y + h, accent); }
        else if (over(8, y, 112, h)) g.fill(8, y, 120, y + h, 0x18FFFFFF);
        item(i, 14, y + (h - 11) / 2f, 11);
        text(s, 31, y + (h - 8) / 2, on ? TEXT : 0xFFB9B7CB);
        text(n, 116 - font.width(n), y + (h - 8) / 2, on ? accent : FAINT);
        hit(8, y, 112, h, r);
    }

    private void footer() {
        int y = H - 24;
        g.fill(0, y, W, H, panel);
        g.fill(0, y, W, y + 1, line);
        int x = 10;
        x += button("PACKSMC", x, y + 5, false, () -> { Util.getPlatform().openUri("https://packsmc.com/explore"); toast("Download packs there, then drag the .zip onto this screen"); }) + 5;
        x += button("ADD PACKS", x, y + 5, false, () -> { Util.getPlatform().openPath(Library.resourcePacks()); toast("Put pack .zip files in this folder, or drop them on this screen"); }) + 5;
        x += button("PRESETS", x, y + 5, false, () -> { presetsOpen = true; naming = false; }) + 5;
        x += button("RANDOM", x, y + 5, false, this::random) + 5;
        x += button("RESET", x, y + 5, false, () -> { Config.get().selected.clear(); Sky.select(null); Config.get().save(); toast("Everything back to vanilla"); }) + 5;
        String k = "OPEN: " + StyleVault.key.getTranslatedKeyMessage().getString();
        int kx = W - 10 - font.width(k);
        text(k, kx, y + 9, DIM);
        if (StyleVault.dirty()) {
            int w = font.width("APPLY NOW") + 12;
            button("APPLY NOW", kx - w - 8, y + 5, true, StyleVault::apply);
        } else if (kx - x > 130) text("RIGHT-CLICK TO ZOOM", x + 8, y + 9, FAINT);
    }

    // ---- style grid ----
    private boolean shown(Style s) {
        return (!favoritesOnly || Config.get().favorites.contains(s.id)) && (search.isEmpty() || s.name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)));
    }

    private void grid() {
        text(tab.label, gridLeft, 41, TEXT);
        StringBuilder a = new StringBuilder();
        for (Slot s : tab.slots) { Style st = active(s); a.append(a.isEmpty() ? "" : " / ").append(st == null ? "Vanilla" : st.name); }
        text(fit(a.toString(), 120), gridLeft, 52, GREEN);
        int x = gridRight - font.width("Favorites") ;
        tabLabel("Favorites", x, 44, favoritesOnly, () -> { favoritesOnly = true; scroll = target = 0; });
        x -= font.width("All") + 10;
        tabLabel("All", x, 44, !favoritesOnly, () -> favoritesOnly = false);
        int sw = Math.min(110, x - 10 - (gridLeft + 122));
        x -= sw + 10;
        g.fill(x, 41, x + sw, 55, panel);
        g.renderOutline(x, 41, sw, 14, typing ? accent : line);
        String shownText = search.isEmpty() && !typing ? "Search..." : search + (typing && Util.getMillis() / 400 % 2 == 0 ? "_" : "");
        while (font.width(shownText) > sw - 8) shownText = shownText.substring(1);
        text(shownText, x + 4, 44, search.isEmpty() && !typing ? FAINT : TEXT);
        hit(x, 41, sw, 14, () -> typing = true);

        int top = gridTop;
        if (tab == Collection.SKY) { timeBar(top - 2); top += 18; }
        if (lib == null) { text("Reading your packs...", gridLeft, top + 10, DIM); return; }
        g.enableScissor(gridLeft - 2, top - 2, gridRight + 8, gridBottom);
        int w = gridRight - gridLeft, cols = Math.max(3, w / 62), gap = 6;
        int cw = (w - gap * (cols - 1)) / cols, th = (int) (cw * .82), ch = th + 15;
        int y = top - (int) scroll;
        for (Slot s : tab.slots) {
            List<Style> l = new ArrayList<>();
            if (!favoritesOnly && search.isEmpty()) l.add(null);
            for (Style st : lib.bySlot().get(s)) if (shown(st)) l.add(st);
            if (tab.slots.size() > 1) { text(s.label.toUpperCase(Locale.ROOT), gridLeft, y, accent); y += 13; }
            if (l.isEmpty()) { text(favoritesOnly ? "No favorites here yet" : "Nothing matches", gridLeft, y, FAINT); y += 14; }
            for (int i = 0; i < l.size(); i++) {
                int cx = gridLeft + i % cols * (cw + gap), cy = y + i / cols * (ch + gap);
                if (cy + ch > top - 2 && cy < gridBottom) cell(s, l.get(i), cx, cy, cw, th, top);
            }
            y += (l.size() + cols - 1) / cols * (ch + gap) + 6;
            if (lib.bySlot().get(s).isEmpty() && !l.isEmpty()) {
                text(fit(lib.packs().isEmpty() ? "No packs in your resourcepacks folder yet" : "None of your packs change this", w), gridLeft, y - 6, FAINT);
                y += 10;
            }
        }
        contentHeight = y + (int) scroll - top;
        g.disableScissor();
        int view = gridBottom - top;
        clampScroll(view);
        if (contentHeight > view) {
            int bh = Math.max(14, view * view / contentHeight), by = top + (int) ((view - bh) * scroll / (contentHeight - view));
            g.fill(gridRight + 4, top, gridRight + 6, gridBottom, line);
            g.fill(gridRight + 4, by, gridRight + 6, by + bh, accent);
        }
    }

    private void clampScroll(int view) { target = Math.max(0, Math.min(target, Math.max(0, contentHeight - view))); scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - view))); }

    /** Crystals turn in the given spot; everything else, and a null spot, is a still picture. */
    private static Identifier picture(Style s, int size, String spot) {
        return spot != null && s.slot == Slot.CRYSTAL ? Thumbs.spin(s, size, spot) : Thumbs.get(s, size);
    }

    private void cell(Slot s, Style st, int x, int y, int w, int th, int top) {
        Style act = active(s);
        boolean on = act == st, o = over(x, y, w, th + 13) && my >= top && my < gridBottom;
        g.fillGradient(x, y, x + w, y + th, panel | 0xFF000000, Img.lerp(panel | 0xFF000000, accent, o ? .4 : .2));
        if (st == null) {
            if (s == Slot.SKY) item(new ItemStack(tab.icon), x + w / 2f - 9, y + th / 2f - 9, 18);
            else image(picture(Style.vanilla(s), THUMB, o ? "cell" : null), x + (w - th) / 2f + 1, y + 1, th - 2, th - 2);
        } else {
            Identifier t = picture(st, THUMB, o ? "cell" : null);
            if (s == Slot.SKY) image(t, x, y, w, th);
            else image(t, x + (w - th) / 2f + 1, y + 1, th - 2, th - 2);
            if (Config.get().favorites.contains(st.id)) text("★", x + 3, y + th - 10, 0xFFFFC83D);
        }
        if (on) { g.renderOutline(x - 1, y - 1, w + 2, th + 2, accent); g.fill(x + 3, y + 3, x + 6, y + 6, GREEN); }
        else if (o) g.renderOutline(x, y, w, th, alpha(accent, 150));
        String n = st == null ? "Vanilla" : st.name;
        n = fit(n, w);
        text(n, x + (w - font.width(n)) / 2, y + th + 4, on ? accent : 0xFFB9B7CB);
        if (o) hovered = st;
        int hy = Math.max(y, top), hb = Math.min(y + th + 13, gridBottom);
        if (hb > hy) hits.add(new Hit(x, hy, w, hb - hy, () -> { StyleVault.choose(s, st); inspected = st; }, () -> { if (st != null) zoomed = st; }));
    }

    private void timeBar(int y) {
        text("TIME", gridLeft, y + 1, DIM);
        int x = gridLeft + 28, w = Math.min(150, gridRight - x - 110);
        int[] c = {0xFFFFB35C, 0xFF62B6FF, 0xFF62B6FF, 0xFFFF7A45, 0xFF14103A, 0xFF14103A, 0xFFFFB35C};
        for (int i = 0; i < w; i++) { double p = (double) i / w * 6; g.fill(x + i, y + 1, x + i + 1, y + 9, Img.lerp(c[(int) p], c[Math.min(6, (int) p + 1)], p - (int) p)); }
        int t = Config.get().time;
        if (t >= 0) g.fill(x + t * w / 24000, y - 1, x + t * w / 24000 + 2, y + 11, TEXT);
        hits.add(new Hit(x, y - 2, w, 14, () -> { Config.get().time = Math.max(0, Math.min(23999, (mx - x) * 24000 / w)); Config.get().save(); }, null));
        button("SERVER TIME", x + w + 8, y - 3, t < 0, () -> { Config.get().time = -1; Config.get().save(); });
    }

    // ---- right side ----
    private void inspector() {
        int x = W - 148, w = 136;
        g.fill(x - 8, 35, W, H - 24, alpha(panel, 130));
        tabLabel("INSPECTOR", x, 43, !themes, () -> themes = false);
        tabLabel("THEMES", x + 70, 43, themes, () -> themes = true);
        if (themes) {
            for (int i = 0; i < THEMES.length; i++) {
                int y = 62 + i * 19, idx = i;
                boolean on = i == Math.floorMod(Config.get().theme, THEMES.length);
                g.fill(x, y, x + w, y + 16, over(x, y, w, 16) ? 0x24FFFFFF : panel);
                if (on) g.renderOutline(x, y, w, 16, accent);
                g.fill(x + 4, y + 4, x + 12, y + 12, (int) THEMES[i][1]);
                text((String) THEMES[i][0], x + 18, y + 4, on ? TEXT : DIM);
                hit(x, y, w, 16, () -> { Config.get().theme = idx; Config.get().save(); });
            }
            return;
        }
        if (cosmetics || extras) { g.drawWordWrap(font, Component.literal(cosmetics ? "Only you can see cosmetics. Nothing is sent to the server or other players." : "Extras change how the game looks without touching any textures."), x, 62, w, DIM, false); return; }
        Style s = inspected;
        if (s == null || !tab.slots.contains(s.slot)) s = tab.slots.stream().map(this::active).filter(q -> q != null).findFirst().orElse(null);
        g.fillGradient(x, 60, x + w, 60 + w, 0xFF000000 | panel, Img.lerp(0xFF000000 | panel, accent, .25));
        if (s == null && tab == Collection.SKY) item(new ItemStack(tab.icon), x + w / 2f - 24, 60 + w / 2f - 24, 48);
        else if (s == null) image(picture(Style.vanilla(tab.slots.get(0)), BIG, "inspector"), x, 60, w, w);
        else image(picture(s, BIG, "inspector"), x, 60, w, w);
        g.renderOutline(x, 60, w, w, accent);
        int y = 60 + w + 7;
        boolean on = s == null || active(s.slot) == s;
        if (on) { g.fill(x, y - 2, x + 40, y + 9, 0xFF14503A); text("ACTIVE", x + 4, y, GREEN); }
        text(fit(s == null ? "Vanilla" : s.name, w - (on ? 46 : 0)), x + (on ? 46 : 0), y, TEXT);
        text(fit(s == null ? "Default look" : "From " + s.source, w), x, y + 13, DIM);
        int by = H - 45;
        if (s != null) {
            Style f = s;
            boolean fav = Config.get().favorites.contains(s.id);
            int bw = button("ZOOM", x, by, false, () -> zoomed = f);
            button(fav ? "★ FAVORITED" : "FAVORITE", x + bw + 5, by, false, () -> { if (!Config.get().favorites.remove(f.id)) Config.get().favorites.add(f.id); Config.get().save(); });
        }
        if (StyleVault.dirty()) g.drawWordWrap(font, Component.literal("Changes load when you close this screen."), x, by - 24, w, accent, false);
    }

    // ---- extras ----
    private void extrasPage() {
        text("Extras", gridLeft, 41, TEXT);
        Config c = Config.get();
        int y = 62;
        y = toggle("Clear inventory background", "No dark overlay behind chests and your inventory", c.clearBackground, y, () -> c.clearBackground = !c.clearBackground);
        y = toggle("Rotate custom sky", "Spin the sky with the sun instead of keeping it still", c.rotateSky, y, () -> c.rotateSky = !c.rotateSky);
        y = toggle("Dim custom sky at night", "Darken the sky picture while the sun is down", c.dimSky, y, () -> c.dimSky = !c.dimSky);
        text("TIME OF DAY (only for you)", gridLeft, y + 4, DIM);
        timeBar(y + 20);
    }

    private int toggle(String n, String d, boolean on, int y, Runnable r) {
        int w = gridRight - gridLeft;
        g.fill(gridLeft, y, gridRight, y + 28, over(gridLeft, y, w, 28) ? 0x24FFFFFF : panel);
        text(n, gridLeft + 8, y + 5, TEXT);
        text(fit(d, w - 50), gridLeft + 8, y + 16, DIM);
        knob(gridRight - 30, y + 9, on);
        hit(gridLeft, y, w, 28, () -> { r.run(); Config.get().save(); });
        return y + 32;
    }

    private void knob(int x, int y, boolean on) {
        g.fill(x, y, x + 20, y + 10, on ? accent : line);
        g.fill(on ? x + 11 : x + 1, y + 1, on ? x + 19 : x + 9, y + 9, TEXT);
    }

    // ---- cosmetics ----
    private void cosmeticsPage() {
        Config c = Config.get();
        text("Cosmetics", gridLeft, 41, TEXT);
        int pw = 112, px = gridLeft, py = 56, ph = gridBottom - py;
        g.fillGradient(px, py, px + pw, py + ph, 0xFF000000 | panel, Img.lerp(0xFF000000 | panel, accent, .35));
        player(px, py, px + pw, py + ph);
        int x = px + pw + 10, y = 58;
        String[] tabs = {"CAPES", "HEAD", "AURA"};
        int tx = x;
        for (int i = 0; i < 3; i++) { int k = i; tx += tabLabel(tabs[i], tx, y, cosmeticTab == i, () -> { cosmeticTab = k; scroll = target = 0; }) + 14; }
        int top = y + 18, bottom = gridBottom - 34;
        List<String> names = new ArrayList<>();
        Map<String, Thumbs.Maker> capes = cosmeticTab == 0 ? Cosmetics.capes() : Map.of();
        if (cosmeticTab == 0) { names.add(""); names.addAll(capes.keySet()); } else names.addAll(List.of(cosmeticTab == 1 ? Cosmetics.HEADS : Cosmetics.AURAS));
        String cur = cosmeticTab == 0 ? c.cape : cosmeticTab == 1 ? c.head : c.aura;
        int w = gridRight - x, cols = Math.max(2, w / 48), cw = (w - 5 * (cols - 1)) / cols, th = cosmeticTab == 0 ? 50 : 24, ch = th + 17;
        g.enableScissor(x - 2, top - 2, gridRight + 2, bottom);
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            int cx = x + i % cols * (cw + 5), cy = top + i / cols * ch - (int) scroll;
            if (cy > bottom || cy + ch < top) continue;
            boolean on = n.equals(cur);
            g.fill(cx, cy, cx + cw, cy + th, over(cx, cy, cw, th) ? alpha(accent, 60) : 0xFF000000 | panel);
            if (cosmeticTab == 0 && !n.isEmpty()) {
                Thumbs.Maker m = capes.get(n);
                image(Thumbs.load("cape:" + n, () -> m.make().cropRef(64, 32, 1, 1, 10, 16)), cx + cw / 2f - 14, cy + 3, 28, 44);
            } else {
                String big = n.isEmpty() ? "-" : fit(n, cw - 4);
                text(big, cx + (cw - font.width(big)) / 2, cy + th / 2 - 4, on ? accent : TEXT);
            }
            if (on) g.renderOutline(cx, cy, cw, th, accent);
            if (cosmeticTab == 0) { String l = fit(n.isEmpty() ? "None" : n, cw); text(l, cx + (cw - font.width(l)) / 2, cy + th + 3, on ? accent : DIM); }
            int hy = Math.max(cy, top), hb = Math.min(cy + th, bottom);
            if (hb > hy) hit(cx, hy, cw, hb - hy, () -> { if (cosmeticTab == 0) c.cape = n; else if (cosmeticTab == 1) c.head = n; else c.aura = n; c.save(); });
        }
        g.disableScissor();
        contentHeight = (names.size() + cols - 1) / cols * ch;
        clampScroll(bottom - top);
        int sy = gridBottom - 28;
        text("COLOR", x, sy + 1, DIM);
        for (int i = 0; i < Cosmetics.COLORS.length; i++) {
            int sx = x + 34 + i * 13, k = i;
            g.fill(sx, sy, sx + 10, sy + 10, 0xFF000000 | Cosmetics.COLORS[i]);
            if (!c.rainbow && c.color == i) g.renderOutline(sx - 1, sy - 1, 12, 12, TEXT);
            hit(sx - 1, sy - 1, 13, 12, () -> { c.color = k; c.rainbow = false; c.save(); });
        }
        text("Rainbow", x, sy + 16, DIM);
        knob(x + 46, sy + 15, c.rainbow);
        hit(x, sy + 13, 68, 14, () -> { c.rainbow = !c.rainbow; c.save(); });
        if (cosmeticTab == 0) button("MY CAPES FOLDER", x + 76, sy + 13, false, () -> Util.getPlatform().openPath(Config.capes()));
    }

    private void player(int x0, int y0, int x1, int y1) {
        if (minecraft.player == null) { g.drawWordWrap(font, Component.literal("Join a world to see yourself here."), x0 + 8, (y0 + y1) / 2 - 8, x1 - x0 - 16, DIM, false); return; }
        EntityRenderState st = minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player).createRenderState(minecraft.player, 1);
        st.lightCoords = 0xF000F0;
        st.shadowPieces.clear();
        st.outlineColor = 0;
        st.nameTag = null;
        float spin = over(x0, y0, x1 - x0, y1 - y0) ? (mx - (x0 + x1) / 2f) * 4 : (Util.getMillis() % 9000) / 25f;
        if (st instanceof LivingEntityRenderState l) { l.bodyRot = 180 + spin; l.yRot = 0; l.xRot = 0; l.boundingBoxHeight /= l.scale; l.scale = 1; }
        // Entity pictures ignore the pose stack, so hand over real GUI coordinates.
        g.submitEntityRenderState(st, 92 * unit, new Vector3f(0, st.boundingBoxHeight / 2 + .12f, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-.08f), null,
            (int) (x0 * unit), (int) (y0 * unit), (int) (x1 * unit), (int) (y1 * unit));
    }

    // ---- overlays ----
    private void presets() {
        modal = true;
        hits.clear();
        g.nextStratum();
        g.fill(0, 0, W, H, 0xB0000000);
        Config c = Config.get();
        int w = 240, h = Math.min(H - 60, 74 + Math.max(1, c.presets.size()) * 19), x = (W - w) / 2, y = (H - h) / 2;
        hit(0, 0, W, H, () -> presetsOpen = naming = false);
        g.fill(x, y, x + w, y + h, 0xFF000000 | panel);
        g.renderOutline(x, y, w, h, accent);
        hit(x, y, w, h, () -> { });
        text("PRESETS", x + 10, y + 9, TEXT);
        g.fill(x + 10, y + 24, x + w - 92, y + 39, page);
        g.renderOutline(x + 10, y + 24, w - 102, 15, naming ? accent : line);
        text(presetName.isEmpty() && !naming ? "Name..." : fit(presetName, w - 116) + (naming ? "_" : ""), x + 14, y + 28, presetName.isEmpty() && !naming ? FAINT : TEXT);
        hit(x + 10, y + 24, w - 102, 15, () -> naming = true);
        button("SAVE CURRENT", x + w - 88, y + 24, false, this::savePreset);
        int yy = y + 48;
        if (c.presets.isEmpty()) text("No presets saved yet", x + 10, yy + 3, FAINT);
        for (String n : new ArrayList<>(c.presets.keySet())) {
            if (yy + 16 > y + h - 6) break;
            text(fit(n, 110), x + 10, yy + 4, TEXT);
            button("DELETE", x + w - 56, yy, false, () -> { c.presets.remove(n); c.save(); });
            button("LOAD", x + w - 98, yy, true, () -> { c.selected = new LinkedHashMap<>(c.presets.get(n)); c.save(); Sky.select(active(Slot.SKY)); presetsOpen = naming = false; toast("Loaded " + n); });
            yy += 19;
        }
        modal = false;
    }

    private void savePreset() {
        Config c = Config.get();
        String n = presetName.isBlank() ? "Preset " + (c.presets.size() + 1) : presetName.trim();
        c.presets.put(n, new LinkedHashMap<>(c.selected));
        c.save();
        presetName = ""; naming = false;
    }

    private void zoom() {
        hits.clear();
        g.nextStratum();
        g.fill(0, 0, W, H, 0xD0000000);
        int s = Math.min(W, H) - 80, x = (W - s) / 2, y = 28;
        g.fillGradient(x, y, x + s, y + s, 0xFF000000 | panel, Img.lerp(0xFF000000 | panel, accent, .25));
        image(picture(zoomed, BIG, "zoom"), x, y, s, s);
        g.renderOutline(x, y, s, s, accent);
        g.drawCenteredString(font, zoomed.name, W / 2, y + s + 8, TEXT);
        g.drawCenteredString(font, "Click anywhere to go back", W / 2, y + s + 21, DIM);
        hits.add(new Hit(0, 0, W, H, () -> zoomed = null, () -> zoomed = null));
    }

    // ---- actions ----
    private void rescan() {
        toast("Reading packs...");
        Library.scan().thenAcceptAsync(s -> { Thumbs.clear(); toast(s.count() + " styles from " + s.packs().size() + " packs"); }, minecraft);
    }

    private void random() {
        if (lib == null) return;
        Random r = new Random();
        for (Slot s : Slot.values()) {
            List<Style> l = lib.bySlot().get(s);
            if (!l.isEmpty()) Config.get().selected.put(s.name(), l.get(r.nextInt(l.size())).id);
        }
        Config.get().save();
        Sky.select(active(Slot.SKY));
        inspected = null;
        toast(lib.count() == 0 ? "Add some packs first" : "Rolled a random mix");
    }

    private String folder;
    private String folderLoaded;
    private int ticks;
    private boolean polling;

    /** Picks up new packs by itself: rescans once the folders changed and then stayed the same for a second. */
    @Override public void tick() {
        if (ticks++ % 20 != 0 || polling || lib == null) return;
        polling = true;
        CompletableFuture.supplyAsync(Library::fingerprint).whenCompleteAsync((f, e) -> {
            polling = false;
            if (f == null) return;
            if (folderLoaded == null) folderLoaded = f;
            else if (!f.equals(folderLoaded) && f.equals(folder)) { folderLoaded = f; rescan(); }
            folder = f;
        }, minecraft);
    }

    @Override public void onFilesDrop(List<Path> files) {
        toast("Adding packs...");
        CompletableFuture.supplyAsync(() -> {
            int n = 0;
            for (Path p : files) try {
                if (Files.isRegularFile(p) && p.toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    Path to = Library.resourcePacks().resolve(p.getFileName().toString());
                    if (!Files.exists(to)) Files.copy(p, to); // never overwrite a pack you already have
                    n++;
                }
            } catch (Exception e) { StyleVault.LOG.warn("Could not add {}: {}", p, e.toString()); }
            return n;
        }).thenAcceptAsync(n -> { if (n > 0) rescan(); else toast("Only .zip resource packs can be added"); }, minecraft);
    }

    @Override public void removed() { StyleVault.apply(); Thumbs.clear(); }

    // ---- input ----
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double x = e.x() / unit, y = e.y() / unit;
        mx = (int) x; my = (int) y;
        typing = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.in(x, y)) continue;
            Runnable r = e.button() == 1 ? h.right : e.button() == 0 ? h.left : null;
            if (r != null) { r.run(); minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, .15f)); }
            return true;
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (zoomed == null && !presetsOpen) target -= dy * 34;
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        boolean field = typing || naming;
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (zoomed != null) { zoomed = null; return true; }
            if (presetsOpen) { presetsOpen = naming = false; return true; }
            if (typing) { typing = false; search = ""; return true; }
        }
        if (field && e.key() == GLFW.GLFW_KEY_BACKSPACE) {
            if (typing && !search.isEmpty()) search = search.substring(0, search.length() - 1);
            if (naming && !presetName.isEmpty()) presetName = presetName.substring(0, presetName.length() - 1);
            return true;
        }
        if (field && e.key() == GLFW.GLFW_KEY_ENTER) { if (naming) savePreset(); typing = false; return true; }
        if (!field && StyleVault.key.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean charTyped(CharacterEvent e) {
        if (!typing && !naming || !e.isAllowedChatCharacter()) return false;
        String s = new String(Character.toChars(e.codepoint()));
        if (typing && search.length() < 40) { search += s; scroll = target = 0; }
        if (naming && presetName.length() < 24) presetName += s;
        return true;
    }

    // used by the self test
    void show(Collection c) { go(c); }
    void showCosmetics(int t) { cosmetics = true; extras = false; cosmeticTab = t; }
}
