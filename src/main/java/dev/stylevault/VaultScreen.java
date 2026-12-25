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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** The picker. Drawn immediate-mode on its own integer pixel scale so it looks the same at every GUI scale. */
public final class VaultScreen extends Screen {
    /** name, accent, panel, page */
    private static final Object[][] THEMES = {
        {"Amethyst", 0xFF8B5CFF, 0xFF141320, 0xFF0C0B14}, {"Ocean", 0xFF3D9BFF, 0xFF101824, 0xFF090E16},
        {"Mint", 0xFF35D79B, 0xFF101B18, 0xFF09110F}, {"Ember", 0xFFFF7A3D, 0xFF1D1410, 0xFF120C09},
        {"Rose", 0xFFFF5F9E, 0xFF1D121A, 0xFF120A10}, {"Gold", 0xFFF2BE2E, 0xFF1A1710, 0xFF110F09},
        {"Crimson", 0xFFF04452, 0xFF1C1012, 0xFF11090A}, {"Mono", 0xFFE6E6EE, 0xFF151517, 0xFF0C0C0D}};
    private static final int TEXT = 0xFFE9E8F2, DIM = 0xFFB7B4CC, FAINT = 0xFF8D8AA8, GREEN = 0xFF3DDC97;
    private static final int THUMB = 96, BIG = 256;
    private static final String[] KINDS = {"All", "Blocks", "Items", "Mobs", "Menus", "Other", "Changed"};

    private record Hit(int x, int y, int w, int h, String sound, Runnable left, Runnable right) {
        boolean in(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    // remembered between openings
    private static Collection tab = Collection.CRYSTAL;
    private static boolean extras, cosmetics, themes, favoritesOnly;
    private static int cosmeticTab, kind;

    private final List<Hit> hits = new ArrayList<>();
    private Library.Snapshot lib;
    private Style inspected, zoomed;
    /** Texture that is opened on the "More textures" page. */
    private String open;
    private double listScroll;
    private int[] dragging;
    /** Cape under the mouse, or the one you wear. */
    private String capeNow;
    private boolean presetsOpen, adding, browsing, looking, typing, naming;
    private List<Downloads.Found> found;
    private int addFirst, addTab;
    // Modrinth page
    private final List<Modrinth.Pack> online = new ArrayList<>();
    private List<Modrinth.Pack> picks = List.of();
    private boolean picksFailed;
    private boolean asking, anyVersion, loading, failed;
    private String query = "";
    private int total = -1, asked;
    private long typedAt;
    private java.util.Set<String> inFolder = java.util.Set.of();
    private static final String[][] SITES = {
        {"PacksMC", "PvP packs, overlays and edits", "https://packsmc.com/explore"},
        {"PVPRP", "PvP packs, bedwars and FPS packs", "https://pvprp.com/pvp-texture-packs"}};
    private String search = "", presetName = "", toast = "", hoverNow, hoverBefore;
    private long toastUntil;
    private double scroll, target;
    private int contentHeight, gridTop, gridBottom, gridLeft, gridRight;
    private float unit = 1;
    private int W, H, mx, my, accent, panel, page;
    private final Map<String, Float> moving = new java.util.HashMap<>();
    /** Where every clickable thing was drawn last, for the self test. */
    private final Map<String, int[]> spots = new LinkedHashMap<>();
    private final long opened = Util.getMillis();
    private long frame = opened;
    private double ease;
    private GuiGraphics g;

    public VaultScreen() { super(Component.literal("Texture Lab")); }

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
        accent = (int) th[1]; panel = (int) th[2]; page = (int) th[3];
        hits.clear();
        spots.clear();
        hoverNow = null;
        scroll += (target - scroll) * Math.min(1, dt * .6);
        long now = Util.getMillis();
        ease = 1 - Math.exp(-Math.min(200, now - frame) / 55.0);
        frame = now;
        Glass.prepare(unit * minecraft.getWindow().getGuiScale());
        g.pose().pushMatrix();
        g.pose().scale(unit, unit);
        g.fill(0, 0, W, H, alpha(page, 120));
        double drift = now / 9000.0;
        Glass.light(g, (int) (W * .16 + Math.sin(drift) * 24), (int) (H * .2 + Math.cos(drift) * 16), H + 60, alpha(accent, 92));
        Glass.light(g, (int) (W * .84 - Math.sin(drift * .8) * 30), (int) (H * .85), H, alpha(accent, 76));
        g.nextStratum();
        // the panes slide in from their own side when the menu opens
        float in = (float) Math.pow(1 - Math.min(1, (now - opened) / 320.0), 3);
        slide(0, -40 * in, this::header);
        slide(-140 * in, 0, this::sidebar);
        slide(160 * in, 0, this::inspector);
        slide(0, 40 * in, this::footer);
        gridLeft = 142; gridRight = W - 171; gridTop = 71; gridBottom = cosmetics ? H - 38 : H - 35;
        Glass.panel(g, 134, 40, W - 158 - 134, H - 34 - 40, alpha(panel, 150));
        if (cosmetics) cosmeticsPage(); else if (extras) extrasPage(); else if (tab == Collection.OTHER) others(); else grid();
        if (presetsOpen) presets();
        if (adding) addWindow();
        if (zoomed != null) zoom();
        if (now < toastUntil) {
            int w = width(toast) + 24;
            g.nextStratum();
            Glass.panel(g, (W - w) / 2, H - 60, w, 20, alpha(panel, 240));
            text(toast, (W - w) / 2 + 12, H - 54, TEXT);
        }
        g.pose().popMatrix();
        if (hoverNow != null && !hoverNow.equals(hoverBefore)) play("hover", .12f);
        hoverBefore = hoverNow;
    }

    // ---- small helpers ----
    private void slide(float x, float y, Runnable r) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        r.run();
        g.pose().popMatrix();
    }

    /** Moves smoothly towards a value; starts there the first time. */
    private float move(String id, float to) {
        float v = moving.getOrDefault(id, to);
        v += (to - v) * (float) ease;
        if (Math.abs(to - v) < .004f) v = to;
        moving.put(id, v);
        return v;
    }
    private float move(String id, boolean on) { return move(id, on ? 1 : 0); }

    private static void play(String name, float volume) {
        if (!Config.get().sounds) return;
        float pitch = .97f + (float) Math.random() * .06f;
        net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("stylevault", name)), pitch, volume));
    }

    private void hit(int x, int y, int w, int h, String sound, Runnable l) { hits.add(new Hit(x, y, w, h, sound, l, null)); }
    /** Like over, for things that can be clicked. */
    private boolean hover(String id, int x, int y, int w, int h) { spots.put(id, new int[]{x + w / 2, y + h / 2}); boolean o = over(x, y, w, h); if (o) hoverNow = id; return o; }
    private boolean over(int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h && !((presetsOpen || adding) && !modal) && !(zoomed != null && !modal); }
    private boolean modal;
    private void text(String s, int x, int y, int c) { g.drawString(font, Glass.text(s), x, y, c, false); }
    private void strong(String s, int x, int y, int c) { g.drawString(font, Glass.strong(s), x, y, c, false); }
    private void centered(String s, int cx, int y, int c) { text(s, cx - width(s) / 2, y, c); }
    private void wrap(String s, int x, int y, int w, int c) { g.drawWordWrap(font, Glass.text(s), x, y, w, c, false); }
    private int width(String s) { return font.width(Glass.text(s)); }
    private String fit(String s, int w) { return width(s) <= w ? s : Glass.head(font, s, w - width("...")).stripTrailing() + "..."; }
    /** Text colour that reads well on the accent. */
    private int ink() { return Img.lum(accent) > .62 ? 0xFF15131C : 0xFFFFFFFF; }
    private int alpha(int c, int a) { return c & 0xFFFFFF | a << 24; }

    /** Keeps buttons with the same name in a list apart. */
    private String row = "";

    private int button(String s, int x, int y, boolean on, Runnable r) {
        int w = width(s) + 16;
        String id = "b:" + s + row;
        float o = move(id, hover(id, x, y, w, 16));
        Glass.pane(g, x, y, w, 16, 8, on ? alpha(Img.lerp(accent, 0xFFFFFFFF, o * .18), 225) : alpha(Img.lerp(0xFFFFFFFF, accent, o * .6), (int) (24 + 90 * o)), 40, on ? 200 : 130);
        text(s, x + 8, y + 4, on ? ink() : TEXT);
        hit(x, y, w, 16, "click", r);
        return w;
    }

    /** Row of choices in one capsule with a pill that slides to the chosen one. */
    private void choice(String id, int x, int y, int w, int on, String[] names, java.util.function.IntConsumer pick) {
        Glass.pane(g, x, y, w, 16, 8, 0x38000000, 0, 70);
        int[] at = new int[names.length + 1];
        int free = w - 4;
        for (String n : names) free -= width(n);
        for (int i = 0, used = 0; i < names.length; i++) { used += width(names[i]); at[i + 1] = used + free * (i + 1) / names.length; }
        if (on >= 0) {
            int a = Math.round(move(id + "a", at[on])), b = Math.round(move(id + "b", at[on + 1]));
            Glass.pane(g, x + 2 + a, y + 2, b - a, 12, 6, alpha(accent, 200), 46, 190);
        }
        for (int i = 0; i < names.length; i++) {
            int k = i, cx = x + 2 + at[i], cw = at[i + 1] - at[i];
            boolean o = hover("l:" + names[i], cx, y, cw, 16);
            centered(names[i], cx + cw / 2, y + 4, i == on ? ink() : o ? TEXT : DIM);
            hit(cx, y, cw, 16, "tab", () -> pick.accept(k));
        }
    }

    private int choiceWidth(int pad, String... names) { int w = 4; for (String n : names) w += width(n) + pad; return w; }

    private void field(String s, boolean active, String hint, int x, int y, int w, Runnable r) {
        Glass.pane(g, x, y, w, 16, 8, 0x46000000, 0, 90);
        if (active) Glass.rim(g, x, y, w, 16, 8, accent);
        boolean empty = s.isEmpty() && !active;
        String t = empty ? hint : s + (active && Util.getMillis() / 400 % 2 == 0 ? "|" : "");
        while (width(t) > w - 14) t = t.substring(1);
        text(t, x + 7, y + 4, empty ? FAINT : TEXT);
        hover("f:" + hint, x, y, w, 16);
        hit(x, y, w, 16, "click", r);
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
    private void top() { scroll = target = 0; }
    private void go(Collection c) {
        if ((c == Collection.OTHER) != (tab == Collection.OTHER) || open != null) search = "";
        tab = c; extras = cosmetics = false; inspected = null; open = null; top();
    }
    private void back() { open = null; inspected = null; search = ""; scroll = target = listScroll; }
    private Library.Group opened() { return open == null || lib == null ? null : lib.others().stream().filter(o -> o.key().equals(open)).findFirst().orElse(null); }

    // ---- chrome ----
    private void header() {
        Glass.panel(g, 6, 6, W - 12, 28, alpha(panel, 150));
        image(Thumbs.load("logo", () -> { try (var in = VaultScreen.class.getResourceAsStream("/assets/stylevault/logo.png")) { return Img.decode(in.readAllBytes()); } }), 11, 8, 24, 24);
        strong("Texture Lab", 40, 11, TEXT);
        text(lib == null ? "Loading..." : lib.count() + " styles, " + lib.packs().size() + (lib.packs().size() == 1 ? " pack" : " packs"), 40, 21, DIM);
        int n = Collection.values().length - 1, step = 18, x = W - 14 - n * step;
        if (!extras && !cosmetics && tab != Collection.OTHER) Glass.pane(g, Math.round(move("load", x + tab.ordinal() * step)), 10, step, 20, 6, alpha(accent, 130), 40, 170);
        for (Collection c : Collection.values()) {
            if (c == Collection.OTHER) continue;
            Style st = c.slots.stream().map(this::active).filter(s -> s != null).findFirst().orElse(null);
            Identifier t = st == null ? null : Thumbs.get(st, THUMB);
            float o = move("p:" + c, hover("p:" + c, x, 8, step, 24)), z = 13 + 3 * o, ix = x + (step - z) / 2, iy = 19 - z / 2 - 1;
            if (t != null) image(t, ix, iy, z, z); else item(new ItemStack(c.icon), ix, iy, z);
            if (st != null) Glass.fill(g, x + step / 2 - 2, 26, 4, 2, 2, GREEN);
            hit(x, 8, step, 24, "tab", () -> go(c));
            x += step;
        }
    }

    private void sidebar() {
        Glass.panel(g, 6, 40, 122, H - 34 - 40, alpha(panel, 150));
        choice("side", 11, 45, 112, extras ? 1 : 0, new String[]{"Packs", "Settings"}, i -> { if (i == 1) cosmetics = false; if (extras != (i == 1)) top(); extras = i == 1; });
        int rows = Collection.values().length + 1, rh = Math.max(10, Math.min(17, (H - 34 - 40 - 24 - 9) / rows)), top = 64;
        int chosen = extras ? -1 : cosmetics ? rows - 1 : tab == Collection.OTHER ? rows - 2 : tab.ordinal();
        if (chosen >= 0) Glass.pane(g, 10, Math.round(move("row", top + chosen * rh + (chosen >= rows - 2 ? 5 : 0))), 114, rh, 6, alpha(accent, 120), 40, 150);
        int y = top;
        for (Collection c : Collection.values()) {
            if (c == Collection.OTHER) continue;
            row(new ItemStack(c.icon), c.label, lib == null ? "" : "" + c.slots.stream().mapToInt(s -> lib.bySlot().get(s).size()).sum(), y, rh, chosen == c.ordinal(), () -> go(c));
            y += rh;
        }
        g.fill(18, y + 2, 116, y + 3, 0x24FFFFFF);
        y += 5;
        row(new ItemStack(Collection.OTHER.icon), Collection.OTHER.label, "", y, rh, chosen == rows - 2, () -> go(Collection.OTHER));
        row(new ItemStack(net.minecraft.world.item.Items.ARMOR_STAND), "Cosmetics", "", y + rh, rh, chosen == rows - 1, () -> { cosmetics = true; extras = false; top(); });
    }

    private void row(ItemStack i, String s, String n, int y, int h, boolean on, Runnable r) {
        float o = move("r:" + s, hover("r:" + s, 10, y, 114, h) && !on);
        Glass.fill(g, 10, y, 114, h, 6, alpha(0xFFFFFFFF, (int) (28 * o)));
        item(i, 15, y + (h - 10) / 2f, 10);
        text(s, 30, y + (h - 8) / 2, on ? 0xFFFFFFFF : 0xFFD6D4E4);
        text(n, 119 - width(n), y + (h - 8) / 2, on ? 0xFFFFFFFF : FAINT);
        hit(10, y, 114, h, "tab", r);
    }

    private void footer() {
        int y = H - 28, x = 9;
        Glass.panel(g, 6, y, W - 12, 22, alpha(panel, 150));
        x += button("Add packs", x, y + 3, true, () -> openAdding(0)) + 4;
        x += button("Presets", x, y + 3, false, () -> { presetsOpen = true; naming = false; }) + 4;
        x += button("Random", x, y + 3, false, this::random) + 4;
        x += button("Reset", x, y + 3, false, () -> { Config.get().selected.clear(); Sky.select(null); Config.get().save(); inspected = null; toast("Everything back to vanilla"); }) + 4;
        int end = W - 16;
        if (StyleVault.dirty()) button("Apply now", W - 9 - width("Apply now") - 16, y + 3, true, StyleVault::apply);
        else if (end - x > width("Right-click to zoom") + 8) text("Right-click to zoom", end - width("Right-click to zoom"), y + 7, FAINT);
    }

    // ---- style grid ----
    private boolean matches(String s) { return search.isEmpty() || s.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)); }
    private boolean shown(Style s) { return (!favoritesOnly || Config.get().favorites.contains(s.id)) && matches(s.name); }

    private void heading(String title, String sub, boolean favorites) {
        int x = gridRight + 7;
        if (favorites) {
            int w = choiceWidth(12, "All", "Favorites");
            x -= w;
            choice("fav", x, 46, w, favoritesOnly ? 1 : 0, new String[]{"All", "Favorites"}, i -> { favoritesOnly = i == 1; top(); });
            x -= 5;
        }
        int sw = Math.min(110, x - (gridLeft + 105));
        x -= sw;
        strong(fit(title, x - 8 - gridLeft), gridLeft, 46, TEXT);
        text(fit(sub, x - 8 - gridLeft), gridLeft, 56, GREEN);
        field(search, typing, "Search", x, 46, sw, () -> typing = true);
    }

    private int bright() { return Img.lerp(accent, 0xFFFFFFFF, .35); }

    /** Column count, cell width, picture height, row height. */
    private int[] cells() {
        int w = gridRight - gridLeft, cols = Math.max(3, w / 62), cw = (w - 6 * (cols - 1)) / cols, th = (int) (cw * .82);
        return new int[]{cols, cw, th, th + 21};
    }

    private void grid() {
        StringBuilder a = new StringBuilder();
        for (Slot s : tab.slots) { Style st = active(s); a.append(a.isEmpty() ? "" : " / ").append(st == null ? "Vanilla" : st.name); }
        heading(tab.label, a.toString(), true);
        int top = gridTop;
        if (tab == Collection.SKY) { timeBar(top + 2); top += 21; }
        if (lib == null) { text("Reading your packs...", gridLeft, top + 10, DIM); return; }
        g.enableScissor(gridLeft - 2, top - 2, gridRight + 8, gridBottom);
        int y = top - (int) scroll;
        for (Slot s : tab.slots) {
            if (tab.slots.size() > 1) { strong(s.label, gridLeft, y, bright()); y += 13; }
            y = styles(lib.bySlot().get(s), Style.vanilla(s), y, top);
        }
        g.disableScissor();
        scrollbar(y, top);
    }

    private int styles(List<Style> all, Style vanilla, int y, int top) {
        int[] c = cells();
        List<Style> l = new ArrayList<>();
        if (!favoritesOnly && search.isEmpty()) l.add(null);
        for (Style st : all) if (shown(st)) l.add(st);
        if (l.isEmpty()) { text(favoritesOnly ? "No favorites here yet" : "Nothing matches", gridLeft, y, FAINT); y += 14; }
        for (int i = 0; i < l.size(); i++) {
            int cx = gridLeft + i % c[0] * (c[1] + 6), cy = y + i / c[0] * c[3];
            if (cy + c[3] > top - 2 && cy < gridBottom) cell(vanilla, l.get(i), cx, cy, c[1], c[2], top);
        }
        y += (l.size() + c[0] - 1) / c[0] * c[3] + 6;
        if (all.isEmpty() && !l.isEmpty()) {
            text(fit(lib.packs().isEmpty() ? "No packs in your resourcepacks folder yet" : "None of your packs change this", gridRight - gridLeft), gridLeft, y - 6, FAINT);
            y += 10;
        }
        return y;
    }

    /** Textures without a page of their own: first pick the texture, then the pack. */
    private void others() {
        Library.Group now = opened();
        int top = gridTop;
        if (now != null) {
            Style st = Library.selected(now.key());
            heading(now.label(), st == null ? "Vanilla" : st.name, true);
            button("< All textures", gridLeft, top, false, this::back);
            top += 21;
            g.enableScissor(gridLeft - 2, top - 2, gridRight + 8, gridBottom);
            int y = styles(now.styles(), now.vanilla(), top - (int) scroll, top);
            g.disableScissor();
            scrollbar(y, top);
            return;
        }
        long changed = lib == null ? 0 : lib.others().stream().filter(o -> Library.selected(o.key()) != null).count();
        heading(tab.label, changed == 0 ? "Vanilla" : changed + " changed", false);
        if (lib == null) { text("Reading your packs...", gridLeft, top + 10, DIM); return; }
        choice("kind", gridLeft, top, gridRight + 7 - gridLeft, kind, KINDS, i -> { kind = i; top(); });
        top += 21;
        List<Library.Group> l = new ArrayList<>();
        for (Library.Group o : lib.others()) if (matches(o.label()) && (kind == 0 || (kind == 6 ? Library.selected(o.key()) != null : o.kind().equals(KINDS[kind])))) l.add(o);
        if (l.isEmpty()) text(lib.others().isEmpty() ? "Your packs don't change anything else" : kind == 6 && search.isEmpty() ? "You haven't changed any of these yet" : "Nothing matches", gridLeft, top, FAINT);
        int[] c = cells();
        g.enableScissor(gridLeft - 2, top - 2, gridRight + 8, gridBottom);
        for (int i = 0; i < l.size(); i++) {
            Library.Group o = l.get(i);
            int cx = gridLeft + i % c[0] * (c[1] + 6), cy = top - (int) scroll + i / c[0] * c[3];
            if (cy + c[3] < top || cy > gridBottom) continue;
            Style st = Library.selected(o.key());
            boolean h = frame(o.key(), o.label(), st != null, cx, cy, c[1], c[2], top, "tab", () -> { listScroll = target; open = o.key(); inspected = null; search = ""; top(); }, null);
            image(Thumbs.get(st == null ? o.vanilla() : st, THUMB), cx + (c[1] - c[2]) / 2f + 1, cy + 1, c[2] - 2, c[2] - 2);
            border(st != null, h, cx, cy, c[1], c[2]);
        }
        g.disableScissor();
        scrollbar(top - (int) scroll + (l.size() + c[0] - 1) / c[0] * c[3], top);
    }

    private void scrollbar(int end, int top) { scrollbar(end, top, gridBottom); }

    private void scrollbar(int end, int top, int bottom) {
        int view = bottom - top;
        contentHeight = end + (int) scroll - top;
        clampScroll(view);
        if (contentHeight <= view) return;
        int bh = Math.max(14, view * view / contentHeight), by = top + (int) ((view - bh) * scroll / (contentHeight - view));
        Glass.fill(g, gridRight + 4, top, 4, view, 2, 0x20FFFFFF);
        Glass.fill(g, gridRight + 4, by, 4, bh, 2, alpha(bright(), 230));
        hit(gridRight + 2, top, 8, view, null, () -> { dragging = new int[]{top, bh, view}; drag(my); });
    }

    private void drag(double y) {
        target = scroll = (y - dragging[0] - dragging[1] / 2.0) / Math.max(1, dragging[2] - dragging[1]) * (contentHeight - dragging[2]);
        clampScroll(dragging[2]);
    }

    private void clampScroll(int view) { target = Math.max(0, Math.min(target, Math.max(0, contentHeight - view))); scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - view))); }

    /** Crystals turn in the given spot; everything else, and a null spot, is a still picture. */
    private static Identifier picture(Style s, int size, String spot) {
        return spot != null && s.slot == Slot.CRYSTAL ? Thumbs.spin(s, size, spot) : Thumbs.get(s, size);
    }

    private void cell(Style vanilla, Style st, int x, int y, int w, int th, int top) {
        boolean sky = vanilla.slot == Slot.SKY, on = Library.selected(vanilla.key) == st;
        Style s = st == null ? vanilla : st;
        boolean o = frame(s.id, s.name, on, x, y, w, th, top, "pick", () -> { StyleVault.choose(vanilla.key, st); inspected = st; }, () -> { if (st != null) zoomed = st; });
        if (st == null && sky) item(new ItemStack(tab.icon), x + w / 2f - 9, y + th / 2f - 9, 18);
        else {
            Identifier t = picture(s, THUMB, o ? "cell" : null);
            if (sky) image(t, x + 3, y + 3, w - 6, th - 6); else image(t, x + (w - th) / 2f + 1, y + 1, th - 2, th - 2);
        }
        if (st != null && Config.get().favorites.contains(st.id)) text("★", x + 4, y + th - 11, 0xFFFFC83D);
        border(on, o, x, y, w, th);
    }

    /** Background, name and click area of a cell; says whether the mouse is on it. */
    private boolean frame(String id, String name, boolean on, int x, int y, int w, int th, int top, String sound, Runnable left, Runnable right) {
        spots.put("c:" + id, new int[]{x + w / 2, y + th / 2});
        boolean o = my >= top && my < gridBottom && hover("c:" + id, x, y, w, th + 13);
        tile(x, y, w, th, on, move("c:" + id, o));
        centered(fit(name, w), x + w / 2, y + th + 4, on ? 0xFFFFFFFF : DIM);
        int hy = Math.max(y, top), hb = Math.min(y + th + 13, gridBottom);
        if (hb > hy) hits.add(new Hit(x, hy, w, hb - hy, sound, left, right));
        return o;
    }

    private void tile(int x, int y, int w, int h, boolean on, float o) {
        Glass.pane(g, x, y, w, h, 7, on ? alpha(accent, 120) : alpha(Img.lerp(0xFFFFFFFF, accent, .35 + .4 * o), (int) (26 + 52 * o)), on ? 60 : 34, (int) (on ? 235 : 105 + 90 * o));
    }

    private void border(boolean on, boolean o, int x, int y, int w, int th) {
        if (on) { Glass.rim(g, x, y, w, th, 7, bright()); Glass.fill(g, x + 5, y + 5, 4, 4, 2, GREEN); }
    }

    private void timeBar(int y) {
        text("Time", gridLeft, y + 1, DIM);
        int x = gridLeft + 28, w = Math.min(150, gridRight - x - 110);
        int[] c = {0xFFFFB35C, 0xFF62B6FF, 0xFF62B6FF, 0xFFFF7A45, 0xFF14103A, 0xFF14103A, 0xFFFFB35C};
        for (int i = 0; i < w; i++) { double p = (double) i / w * 6; int q = Math.max(0, 2 - Math.min(i, w - 1 - i)); g.fill(x + i, y + 1 + q, x + i + 1, y + 9 - q, Img.lerp(c[(int) p], c[Math.min(6, (int) p + 1)], p - (int) p)); }
        int t = Config.get().time;
        if (t >= 0) Glass.fill(g, x + t * w / 24000 - 2, y - 2, 4, 14, 2, 0xFFFFFFFF);
        hits.add(new Hit(x, y - 2, w, 14, "click", () -> { Config.get().time = Math.max(0, Math.min(23999, (mx - x) * 24000 / w)); Config.get().save(); }, null));
        button("Server time", x + w + 8, y - 3, t < 0, () -> { Config.get().time = -1; Config.get().save(); });
    }

    // ---- right side ----
    private void inspector() {
        int x = W - 146, w = 134;
        Glass.panel(g, W - 152, 40, 146, H - 34 - 40, alpha(panel, 150));
        choice("look", x, 45, w, themes ? 1 : 0, new String[]{"Preview", "Themes"}, i -> themes = i == 1);
        if (themes) {
            for (int i = 0; i < THEMES.length; i++) {
                int y = 66 + i * 21, idx = i;
                boolean on = i == Math.floorMod(Config.get().theme, THEMES.length);
                tile(x, y, w, 18, on, move("t:" + i, hover("t:" + i, x, y, w, 18)));
                Glass.pane(g, x + 5, y + 4, 10, 10, 5, (int) THEMES[i][1], 60, 200);
                text((String) THEMES[i][0], x + 21, y + 5, on ? 0xFFFFFFFF : DIM);
                hit(x, y, w, 18, "pick", () -> { Config.get().theme = idx; Config.get().save(); });
            }
            return;
        }
        if (cosmetics && capeNow != null && !capeNow.isEmpty()) {
            g.drawWordWrap(font, Glass.strong(Cosmetics.label(capeNow)), x + 2, 68, w - 4, TEXT, false);
            boolean mc = capeNow.startsWith("mc:");
            wrap((mc ? Cosmetics.offline ? "Can't reach Mojang's skin server right now. Official capes need internet the first time." : "Official Minecraft cape." : capeNow.startsWith("dg:") ? "Based on a cape from Minecraft Dungeons and redrawn for Texture Lab. Not the original art." : "Not an official cape.") + "\n\nOnly you can see it. It doesn't give your account the cape.", x + 2, 90, w - 4, DIM);
            return;
        }
        if (cosmetics || extras) { wrap(cosmetics ? "Only you can see cosmetics. Nothing is sent to the server or other players." : "These work with any pack. They don't touch your textures.", x + 2, 68, w - 4, DIM); return; }
        Style s = inspected;
        Library.Group other = tab == Collection.OTHER ? opened() : null;
        if (tab == Collection.OTHER && other == null) { wrap("Everything your packs change that has no page of its own.\n\nClick a texture, then click the pack you want it from.", x + 2, 68, w - 4, DIM); return; }
        Style vanilla = other != null ? other.vanilla() : Style.vanilla(tab.slots.get(0));
        if (other != null) { if (s == null) s = Library.selected(open); }
        else if (s == null || !tab.slots.contains(s.slot)) s = tab.slots.stream().map(this::active).filter(q -> q != null).findFirst().orElse(null);
        int py = 66;
        Glass.pane(g, x, py, w, w, 9, alpha(Img.lerp(0xFFFFFFFF, accent, .7), 60), 60, 190);
        Glass.light(g, x + w / 2, py + w / 2, w, alpha(accent, 110));
        if (s == null && tab == Collection.SKY) item(new ItemStack(tab.icon), x + w / 2f - 24, py + w / 2f - 24, 48);
        else image(picture(s == null ? vanilla : s, BIG, "inspector"), x + 4, py + 4, w - 8, w - 8);
        int y = py + w + 8;
        boolean on = s == null || Library.selected(s.key) == s;
        if (on) { int cw = width("Active") + 10; Glass.pane(g, x + w - cw, y - 3, cw, 14, 7, 0x703DDC97, 30, 120); text("Active", x + w - cw + 5, y, 0xFFD5FFE9); }
        g.drawString(font, Glass.strong(fit(s == null ? "Vanilla" : s.name, w - (on ? 46 : 4))), x + 2, y, TEXT, false);
        text(fit(s == null ? "Default look" : "From " + s.source, w - 4), x + 2, y + 13, DIM);
        int by = H - 55;
        if (s != null) {
            Style f = s;
            boolean fav = Config.get().favorites.contains(s.id);
            int bw = button("Zoom", x, by, false, () -> zoomed = f);
            button(fav ? "★ Favorited" : "Favorite", x + bw + 4, by, false, () -> { if (!Config.get().favorites.remove(f.id)) Config.get().favorites.add(f.id); Config.get().save(); });
        }
        if (StyleVault.dirty()) wrap("Changes load when you close this menu.", x + 2, by - 23, w - 4, bright());
    }

    // ---- extras ----
    private void extrasPage() {
        strong("Settings", gridLeft, 48, TEXT);
        Config c = Config.get();
        int y = 66;
        y = toggle("Clear inventory background", "No dark overlay behind chests and your inventory", c.clearBackground, y, () -> c.clearBackground = !c.clearBackground);
        y = toggle("Rotate custom sky", "Spin the sky with the sun instead of keeping it still", c.rotateSky, y, () -> c.rotateSky = !c.rotateSky);
        y = toggle("Dim custom sky at night", "Darken the sky picture while the sun is down", c.dimSky, y, () -> c.dimSky = !c.dimSky);
        y = toggle("Menu sounds", "Clicks when you use this menu", c.sounds, y, () -> c.sounds = !c.sounds);
        text("Time of day (only for you)", gridLeft, y + 4, DIM);
        timeBar(y + 20);
    }

    private int toggle(String n, String d, boolean on, int y, Runnable r) {
        int w = gridRight + 7 - gridLeft;
        tile(gridLeft, y, w, 30, false, move("s:" + n, hover("s:" + n, gridLeft, y, w, 30)));
        text(n, gridLeft + 9, y + 5, TEXT);
        text(fit(d, w - 56), gridLeft + 9, y + 16, DIM);
        knob(n, gridLeft + w - 33, y + 8, on);
        hit(gridLeft, y, w, 30, on ? "off" : "on", () -> { r.run(); Config.get().save(); });
        return y + 34;
    }

    private void knob(String id, int x, int y, boolean on) {
        float o = move("k" + id, on);
        Glass.pane(g, x, y, 25, 14, 7, Img.lerp(0x40FFFFFF, alpha(accent, 235), o), 40, 130);
        Glass.pane(g, x + 2 + Math.round(9 * o), y + 2, 12, 10, 5, 0xFFF6F5FC, 0, 255);
    }

    // ---- cosmetics ----
    private void cosmeticsPage() {
        Config c = Config.get();
        strong("Cosmetics", gridLeft, 48, TEXT);
        int pw = 108, px = gridLeft, py = 66, ph = gridBottom - py;
        Glass.pane(g, px, py, pw, ph, 9, alpha(Img.lerp(0xFFFFFFFF, accent, .7), 60), 60, 170);
        Glass.light(g, px + pw / 2, py + ph / 2, pw, alpha(accent, 130));
        player(px, py, px + pw, py + ph);
        int x = px + pw + 10, y = 45;
        choice("cos", x, y, gridRight + 7 - x, cosmeticTab, new String[]{"Capes", "Head", "Aura"}, i -> { cosmeticTab = i; top(); });
        int top = y + 22, bottom = gridBottom - 40;
        Map<String, Thumbs.Maker> capes = cosmeticTab == 0 ? Cosmetics.capes() : Map.of();
        Map<String, List<String>> groups = new LinkedHashMap<>();
        if (cosmeticTab == 0) { groups.put("", List.of("")); groups.putAll(Cosmetics.groups(capes.keySet())); }
        else groups.put("", List.of(cosmeticTab == 1 ? Cosmetics.HEADS : Cosmetics.AURAS));
        String cur = cosmeticTab == 0 ? c.cape : cosmeticTab == 1 ? c.head : c.aura;
        capeNow = cosmeticTab == 0 ? c.cape : null;
        int w = gridRight - x, cols = Math.max(2, w / 48), cw = (w - 5 * (cols - 1)) / cols, th = cosmeticTab == 0 ? 50 : 24, ch = th + 17, gy = top - (int) scroll;
        g.enableScissor(x - 2, top - 2, gridRight + 8, bottom);
        for (var group : groups.entrySet()) {
            List<String> names = group.getValue();
            if (!group.getKey().isEmpty()) { strong(group.getKey(), x, gy, bright()); gy += 13; }
            for (int i = 0; i < names.size(); i++) {
                String n = names.get(i);
                int cx = x + i % cols * (cw + 5), cy = gy + i / cols * ch;
                if (cy > bottom || cy + ch < top) continue;
                boolean on = n.equals(cur), o = my >= top && my < bottom && hover("k:" + n, cx, cy, cw, th);
                if (o && cosmeticTab == 0) capeNow = n;
                tile(cx, cy, cw, th, on, move("k:" + n, o));
                if (cosmeticTab == 0 && !n.isEmpty()) {
                    Thumbs.Maker m = capes.get(n);
                    Identifier t = Thumbs.load("cape:" + n, () -> m.make().cropRef(64, 32, 1, 1, 10, 16), Cosmetics.NET);
                    if (t != null) image(t, cx + cw / 2f - 14, cy + 3, 28, 44); else centered("...", cx + cw / 2, cy + th / 2 - 4, FAINT);
                } else {
                    String big = n.isEmpty() ? "-" : fit(n, cw - 4);
                    centered(big, cx + cw / 2, cy + th / 2 - 4, TEXT);
                }
                if (on) Glass.rim(g, cx, cy, cw, th, 7, bright());
                if (cosmeticTab == 0) centered(fit(Cosmetics.label(n).replace("MINECON ", ""), cw), cx + cw / 2, cy + th + 3, on ? 0xFFFFFFFF : DIM);
                int hy = Math.max(cy, top), hb = Math.min(cy + th, bottom);
                if (hb > hy) hit(cx, hy, cw, hb - hy, "pick", () -> { if (cosmeticTab == 0) c.cape = n; else if (cosmeticTab == 1) c.head = n; else c.aura = n; c.save(); });
            }
            gy += (names.size() + cols - 1) / cols * ch + 4;
        }
        g.disableScissor();
        scrollbar(gy, top, bottom);
        int sy = gridBottom - 35;
        text("Color", x, sy + 2, DIM);
        for (int i = 0; i < Cosmetics.COLORS.length; i++) {
            int sx = x + 32 + i * 15, k = i;
            if (!c.rainbow && c.color == i) Glass.fill(g, sx - 2, sy - 1, 14, 14, 7, 0xFFFFFFFF);
            Glass.pane(g, sx, sy + 1, 10, 10, 5, 0xFF000000 | Cosmetics.COLORS[i], 50, 160);
            hover("q:" + i, sx - 2, sy - 1, 15, 14);
            hit(sx - 2, sy - 1, 15, 14, "pick", () -> { c.color = k; c.rainbow = false; c.save(); });
        }
        text("Rainbow", x, sy + 22, DIM);
        knob("rainbow", x + 42, sy + 19, c.rainbow);
        hover("q:rainbow", x, sy + 18, 68, 16);
        hit(x, sy + 18, 68, 16, c.rainbow ? "off" : "on", () -> { c.rainbow = !c.rainbow; c.save(); });
        if (cosmeticTab == 0) button("My capes folder", x + 76, sy + 18, false, () -> Util.getPlatform().openPath(Config.capes()));
    }

    private void player(int x0, int y0, int x1, int y1) {
        if (minecraft.player == null) { wrap("Join a world to see yourself here.", x0 + 8, (y0 + y1) / 2 - 8, x1 - x0 - 16, DIM); return; }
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
        hoverNow = null;
        g.nextStratum();
        g.fill(0, 0, W, H, 0x90000000);
        Config c = Config.get();
        int w = 250, h = Math.min(H - 60, 82 + Math.max(1, c.presets.size()) * 21), x = (W - w) / 2, y = (H - h) / 2;
        hit(0, 0, W, H, "tab", () -> presetsOpen = naming = false);
        Glass.panel(g, x, y, w, h, alpha(Img.lerp(panel, accent, .1), 246));
        hit(x, y, w, h, null, () -> { });
        strong("Presets", x + 12, y + 11, TEXT);
        int bw = width("Save current") + 16;
        field(presetName, naming, "Name", x + 10, y + 27, w - 25 - bw, () -> naming = true);
        button("Save current", x + w - 10 - bw, y + 27, false, this::savePreset);
        int yy = y + 52;
        if (c.presets.isEmpty()) text("No presets saved yet", x + 12, yy + 4, FAINT);
        for (String n : new ArrayList<>(c.presets.keySet())) {
            if (yy + 18 > y + h - 6) break;
            text(fit(n, 118), x + 12, yy + 4, TEXT);
            int dw = width("Delete") + 16, lw = width("Load") + 16;
            row = n;
            button("Delete", x + w - 10 - dw, yy, false, () -> { c.presets.remove(n); c.save(); });
            button("Load", x + w - 14 - dw - lw, yy, true, () -> { c.selected = new LinkedHashMap<>(c.presets.get(n)); c.save(); Sky.select(active(Slot.SKY)); inspected = null; presetsOpen = naming = false; toast("Loaded " + n); });
            row = "";
            yy += 21;
        }
        modal = false;
    }

    private void openAdding(int page) {
        adding = true; presetsOpen = naming = asking = false; found = null;
        showAdd(page);
        look();
        if (online.isEmpty()) searchOnline(true);
        if (picks.isEmpty()) loadPicks();
    }
    private void showAdd(int page) { addTab = page; addFirst = 0; asking = false; }

    private void loadPicks() {
        picksFailed = false;
        CompletableFuture.supplyAsync(() -> {
            try { return Modrinth.picks(); } catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        }).whenCompleteAsync((l, e) -> {
            if (e != null) { picksFailed = true; StyleVault.LOG.warn("Picks failed: {}", e.toString()); } else picks = l;
        }, minecraft);
    }

    /** Looks for packs in Downloads without holding up the game. */
    private void look() {
        if (looking) return;
        looking = true;
        CompletableFuture.supplyAsync(() -> { inFolder = Downloads.names(); return Downloads.scan(); }).whenCompleteAsync((l, e) -> { looking = false; found = l != null ? l : List.of(); }, minecraft);
    }

    /** Asks Modrinth for a new list, or for the next part of the one that is shown. */
    private void searchOnline(boolean fresh) {
        if (fresh) { online.clear(); total = -1; addFirst = 0; }
        loading = true; failed = false;
        int n = ++asked, from = online.size();
        String q = query.trim();
        boolean any = anyVersion;
        CompletableFuture.supplyAsync(() -> {
            try { return Modrinth.search(q, any, from); }
            catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        }).whenCompleteAsync((p, e) -> {
            if (n != asked) return; // something else was searched since
            loading = false;
            if (e != null) { failed = true; StyleVault.LOG.warn("Modrinth search failed: {}", e.toString()); return; }
            for (Modrinth.Pack k : p.packs()) if (online.stream().noneMatch(o -> o.id().equals(k.id()))) online.add(k);
            total = p.packs().isEmpty() ? online.size() : p.total();
        }, minecraft);
    }

    private void addWindow() {
        modal = true;
        hits.clear();
        hoverNow = null;
        g.nextStratum();
        g.fill(0, 0, W, H, 0x90000000);
        int w = 380, h = H - 56, x = (W - w) / 2, y = 26;
        hit(0, 0, W, H, "tab", () -> { adding = asking = false; });
        Glass.panel(g, x, y, w, h, alpha(Img.lerp(panel, accent, .1), 246));
        hit(x, y, w, h, null, () -> asking = false);
        strong("Add packs", x + 12, y + 12, TEXT);
        String[] names = {"Picks", "Modrinth", "My downloads", "Other sites"};
        int cw = choiceWidth(14, names);
        choice("add", x + w - 10 - cw, y + 8, cw, addTab, names, this::showAdd);
        int top = y + 32, bottom = y + h - 10;
        if (addTab == 0) picksPage(x, top, w, bottom); else if (addTab == 1) modrinthPage(x, top, w, bottom); else if (addTab == 2) downloadsPage(x, top, w, bottom); else sitesPage(x, top, w);
        modal = false;
    }

    private void listBar(int x, int y, int h, int rows, int size) {
        if (size <= rows) return;
        int bh = Math.max(12, h * rows / size);
        Glass.fill(g, x, y + (h - bh) * addFirst / (size - rows), 2, bh, 1, alpha(accent, 200));
    }

    private static String amount(long n) { return n >= 1_000_000 ? String.format(Locale.ROOT, "%.1fM", n / 1e6) : n >= 1000 ? n / 1000 + "K" : "" + n; }

    private void modrinthPage(int x, int y, int w, int bottom) {
        String[] v = {Modrinth.game(), "Any version"};
        int cw = choiceWidth(14, v);
        field(query, asking, "Search Modrinth", x + 10, y, w - 25 - cw, () -> asking = true);
        choice("ver", x + w - 10 - cw, y, cw, anyVersion ? 1 : 0, v, i -> { if (anyVersion != (i == 1)) { anyVersion = i == 1; searchOnline(true); } });
        if (typedAt > 0 && Util.getMillis() - typedAt > 400) { typedAt = 0; searchOnline(true); }
        y += 23;
        int step = 30, rows = Math.max(1, (bottom - y) / step);
        addFirst = Math.max(0, Math.min(addFirst, online.size() - rows));
        if (online.isEmpty()) {
            wrap(failed ? "Can't reach Modrinth right now. Check your internet and try again." : loading || total < 0 ? "Looking for packs..." : "Nothing found. Try another word or Any version.", x + 12, y + 8, w - 24, FAINT);
            if (failed) button("Try again", x + 12, y + 24, true, () -> searchOnline(true));
            return;
        }
        if (!loading && !failed && online.size() < total && addFirst + rows > online.size() - 6) searchOnline(false);
        packRows(online, x, y, w, bottom, rows, step, false);
    }

    private void picksPage(int x, int y, int w, int bottom) {
        text(fit("Good PvP packs to mix, from their makers on Modrinth", w - 24), x + 12, y + 1, DIM);
        y += 16;
        int step = 30, rows = Math.max(1, (bottom - y) / step);
        if (picks.isEmpty()) {
            wrap(picksFailed ? "Can't reach Modrinth right now. Check your internet and try again." : "Looking for packs...", x + 12, y + 8, w - 24, FAINT);
            if (picksFailed) button("Try again", x + 12, y + 24, true, this::loadPicks);
            return;
        }
        addFirst = Math.max(0, Math.min(addFirst, picks.size() - rows));
        packRows(picks, x, y, w, bottom, rows, step, true);
    }

    private void packRows(List<Modrinth.Pack> list, int x, int y, int w, int bottom, int rows, int step, boolean pick) {
        for (int i = addFirst; i < Math.min(list.size(), addFirst + rows); i++, y += step) {
            Modrinth.Pack p = list.get(i);
            boolean o = hover("m:" + p.id(), x + 8, y, w - 20, 28);
            if (o) Glass.fill(g, x + 8, y, w - 20, 28, 7, 0x14FFFFFF);
            hit(x + 8, y, w - 20, 28, "click", () -> Util.getPlatform().openUri("https://modrinth.com/resourcepack/" + p.id()));
            Glass.fill(g, x + 12, y + 3, 22, 22, 4, alpha(Img.lerp(p.color(), 0xFF000000, .35), 255));
            centered(p.title().substring(0, 1).toUpperCase(Locale.ROOT), x + 23, y + 10, TEXT);
            if (p.icon() != null) image(Thumbs.load("modrinth:" + p.icon(), () -> Modrinth.icon(p)), x + 12, y + 3, 22, 22);
            text(fit(p.title(), w - 130), x + 41, y + 4, TEXT);
            text(fit(pick ? Modrinth.note(p.id()) + ", by " + p.author() : "by " + p.author() + ", " + amount(p.downloads()) + " downloads", w - 110), x + 41, y + 15, FAINT);
            Integer at = Modrinth.RUNNING.get(p.id());
            String file = Config.get().modrinth.get(p.id());
            int right = x + w - 18;
            if (at != null) text(at + "%", right - width(at + "%"), y + 10, accent);
            else if (file != null && inFolder.contains(file)) text("Added", right - width("Added"), y + 10, 0xFF5FD39A);
            else { row = p.id(); button("Add", right - width("Add") - 16, y + 6, true, () -> install(p, pick || anyVersion)); row = ""; }
        }
        listBar(x + w - 6, y - Math.min(rows, list.size()) * step, rows * step - 4, rows, list.size());
    }

    private void install(Modrinth.Pack p, boolean any) {
        CompletableFuture.supplyAsync(() -> {
            try { return Modrinth.install(p, any); }
            catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        }).whenCompleteAsync((r, e) -> {
            if (e != null) { StyleVault.LOG.warn("Could not get {}: {}", p.title(), e.toString()); toast("Couldn't download " + fit(p.title(), 160)); }
            else if (r.added() > 0) { folderLoaded = null; rescan("Added " + fit(p.title(), 200)); }
            else toast(r.bad() > 0 ? "That file isn't a texture pack" : "You already have that pack");
            look();
        }, minecraft);
    }

    private void downloadsPage(int x, int y, int w, int bottom) {
        List<Downloads.Found> list = found == null ? List.of() : found;
        text("Found in your Downloads folder", x + 12, y + 4, DIM);
        List<Path> fresh = list.stream().filter(f -> !f.added()).map(Downloads.Found::path).toList();
        if (fresh.size() > 1) { String all = "Add all " + fresh.size(); button(all, x + w - 26 - width(all), y, true, () -> add(fresh)); }
        int yy = y + 22, rows = Math.max(1, (bottom - 38 - yy) / 21);
        if (list.isEmpty()) wrap(found == null ? "Looking..." : "No packs there yet. Download one and it shows up here by itself.", x + 12, yy + 6, w - 24, FAINT);
        addFirst = Math.max(0, Math.min(addFirst, list.size() - rows));
        listBar(x + w - 6, yy, rows * 21 - 5, rows, list.size());
        for (int i = addFirst; i < Math.min(list.size(), addFirst + rows); i++, yy += 21) {
            Downloads.Found f = list.get(i);
            String size = f.size() >= 1 << 20 ? (f.size() >> 20) + " MB" : Math.max(1, f.size() >> 10) + " KB";
            text(fit(f.name(), w - 130), x + 12, yy + 4, f.added() ? DIM : TEXT);
            text(size, x + w - 62 - width(size), yy + 4, FAINT);
            row = f.path().getFileName().toString();
            if (f.added()) text("Added", x + w - 18 - width("Added"), yy + 4, 0xFF5FD39A);
            else button("Add", x + w - 34 - width("Add"), yy, true, () -> add(List.of(f.path())));
            row = "";
        }
        int bx = x + 10;
        bx += button("Pick files", bx, bottom - 32, false, this::browse) + 4;
        button("Open pack folder", bx, bottom - 32, false, () -> Util.getPlatform().openPath(Library.resourcePacks()));
        text("You can also drop packs onto this screen.", x + 12, bottom - 9, FAINT);
    }

    private void sitesPage(int x, int y, int w) {
        wrap("These open in your browser. Download a pack there, come back, and it's waiting under My downloads.", x + 12, y + 3, w - 24, DIM);
        y += 30;
        for (String[] s : SITES) {
            Glass.pane(g, x + 10, y, w - 20, 32, 8, 0x14FFFFFF, 30, 90);
            text(s[0], x + 20, y + 7, TEXT);
            text(s[1], x + 20, y + 18, FAINT);
            row = s[0];
            button("Open", x + w - 36 - width("Open"), y + 8, true, () -> { Util.getPlatform().openUri(s[2]); showAdd(2); });
            row = "";
            y += 37;
        }
    }

    private void browse() {
        if (browsing) return;
        browsing = true;
        CompletableFuture.supplyAsync(Downloads::browse).whenCompleteAsync((l, e) -> {
            browsing = false;
            if (e != null) { StyleVault.LOG.warn("File window failed: {}", e.toString()); toast("Couldn't open the file window. Drop the pack here instead"); }
            else if (!l.isEmpty()) add(l);
        }, minecraft);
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
        g.fill(0, 0, W, H, 0x90000000);
        int s = Math.min(W, H) - 70, x = (W - s) / 2, y = 14;
        Glass.panel(g, x - 8, y - 6, s + 16, s + 48, alpha(Img.lerp(panel, accent, .1), 246));
        Glass.light(g, W / 2, y + s / 2, s, alpha(accent, 100));
        image(picture(zoomed, BIG, "zoom"), x + 4, y + 2, s - 8, s - 8);
        g.drawString(font, Glass.strong(zoomed.name), W / 2 - font.width(Glass.strong(zoomed.name)) / 2, y + s + 6, TEXT, false);
        centered("Click to go back", W / 2, y + s + 21, DIM);
        hits.add(new Hit(0, 0, W, H, "tab", () -> zoomed = null, () -> zoomed = null));
    }

    // ---- actions ----
    private void rescan(String done) {
        if (done == null) toast("Reading packs...");
        Library.scan().thenAcceptAsync(s -> { Thumbs.clear(); inspected = null; toast(done != null ? done : s.count() + " styles from " + s.packs().size() + " packs"); }, minecraft);
    }

    private void random() {
        if (lib == null) return;
        Random r = new Random();
        for (Slot s : Slot.values()) {
            List<Style> l = lib.bySlot().get(s);
            if (s != Slot.OTHER && !l.isEmpty()) Config.get().selected.put(s.name(), l.get(r.nextInt(l.size())).id);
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
        if (ticks++ % 20 != 0) return;
        if (adding) look();
        if (polling || lib == null) return;
        polling = true;
        CompletableFuture.supplyAsync(Library::fingerprint).whenCompleteAsync((f, e) -> {
            polling = false;
            if (f == null) return;
            if (folderLoaded == null) folderLoaded = f;
            else if (!f.equals(folderLoaded) && f.equals(folder)) { folderLoaded = f; rescan(null); }
            folder = f;
        }, minecraft);
    }

    @Override public void onFilesDrop(List<Path> files) { add(files); }

    private void add(List<Path> files) {
        toast(files.size() == 1 ? "Adding pack..." : "Adding packs...");
        CompletableFuture.supplyAsync(() -> Downloads.add(files)).thenAcceptAsync(r -> {
            if (r.added() > 0) {
                folderLoaded = null; // this rescan covers the change
                rescan((r.added() == 1 ? "Added 1 pack" : "Added " + r.added() + " packs") + (r.bad() > 0 ? ", skipped " + r.bad() + " that aren't packs" : ""));
            }
            else if (r.bad() > 0) toast(files.size() == 1 ? "That isn't a texture pack. Packs are .zip files" : "Those aren't texture packs. Packs are .zip files");
            else toast(files.size() == 1 ? "You already have that pack" : "You already have those packs");
            look();
        }, minecraft);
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
            if (r != null) {
                if (h.sound != null) play(e.button() == 1 ? "tab" : h.sound, .5f);
                r.run();
            }
            return true;
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        drag(e.y() / unit);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) { dragging = null; return super.mouseReleased(e); }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (adding) addFirst -= (int) Math.signum(dy) * (addTab < 2 ? 2 : 1);
        else if (zoomed == null && !presetsOpen) target -= dy * 34;
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        boolean field = typing || naming || asking;
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (zoomed != null) { zoomed = null; return true; }
            if (adding) { adding = asking = false; return true; }
            if (presetsOpen) { presetsOpen = naming = false; return true; }
            if (typing) { typing = false; search = ""; return true; }
            if (open != null && !extras && !cosmetics) { back(); return true; }
        }
        if (field && e.key() == GLFW.GLFW_KEY_BACKSPACE) {
            if (typing && !search.isEmpty()) search = search.substring(0, search.length() - 1);
            if (asking && !query.isEmpty()) { query = query.substring(0, query.length() - 1); typedAt = Util.getMillis(); }
            if (naming && !presetName.isEmpty()) presetName = presetName.substring(0, presetName.length() - 1);
            return true;
        }
        if (field && e.key() == GLFW.GLFW_KEY_ENTER) { if (naming) savePreset(); if (asking) typedAt = 1; typing = asking = false; return true; }
        if (!field && StyleVault.key.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean charTyped(CharacterEvent e) {
        if (!typing && !naming && !asking || !e.isAllowedChatCharacter()) return false;
        String s = new String(Character.toChars(e.codepoint()));
        if (typing && search.length() < 40) { search += s; scroll = target = 0; }
        if (asking && query.length() < 40) { query += s; typedAt = Util.getMillis(); }
        if (naming && presetName.length() < 24) presetName += s;
        return true;
    }

    // used by the self test
    /** Middle of the n-th drawn thing whose name starts like this, in window coordinates. */
    int[] spot(String id, int n) {
        int[] p = spots.entrySet().stream().filter(e -> e.getKey().startsWith(id)).skip(n).findFirst().orElseThrow(() -> new AssertionError(id + " is not on screen: " + spots.keySet())).getValue();
        return new int[]{(int) (p[0] * unit), (int) (p[1] * unit)};
    }
    boolean has(String id) { return spots.containsKey(id); }
    /** First button like this that belongs to a list row. */
    String first(String id) { return spots.keySet().stream().filter(k -> k.startsWith(id) && k.length() == id.length() + 8).findFirst().orElse(""); }
    void openPresets() { presetsOpen = true; }
    void zoomInto(Style s) { zoomed = s; }
    void showThemes(boolean on) { themes = on; }
    void show(Collection c) { go(c); }
    void showCosmetics(int t) { cosmetics = true; extras = false; cosmeticTab = t; }
    void showSettings() { extras = true; cosmetics = false; }
    void showOther(String key) { go(Collection.OTHER); open = key; }
}
