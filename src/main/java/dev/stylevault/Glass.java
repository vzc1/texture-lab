package dev.stylevault;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Rounded glass shapes and the smooth menu font. All shapes sit in one texture painted at the exact screen scale, so edges stay sharp. */
final class Glass {
    private static final int FILL = 0, RIM = 1, GLOW = 2, SHADOW = 3, MAX = 12, SOFT = 7, COL = 2 * MAX + 4;
    private static final Identifier ID = Identifier.fromNamespaceAndPath("stylevault", "glass"), LIGHT = Identifier.fromNamespaceAndPath("stylevault", "glass_light");
    private static int scale, texW, texH;
    private static Style regular = Style.EMPTY, bold = Style.EMPTY;

    private static final class Smooth extends DynamicTexture {
        Smooth(String name, Img i) { super(() -> name, i.toNative()); sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR); }
    }

    /** Call before drawing; k is how many screen pixels one menu unit covers. */
    static void prepare(double pixels) {
        int k = Math.max(1, Math.min(8, (int) Math.round(pixels)));
        if (k == scale) return;
        scale = k;
        // At one pixel per unit a smooth font turns to mush, so small windows keep Minecraft's own.
        regular = k < 2 ? Style.EMPTY : Style.EMPTY.withFont(font("regular" + Math.min(6, k)));
        bold = k < 2 ? Style.EMPTY : Style.EMPTY.withFont(font("bold" + Math.min(6, k)));
        texW = (3 * COL + 2 * (MAX + SOFT) + 4) * k;
        texH = (top(MAX) + 2 * MAX + 4) * k;
        Img o = new Img(texW, texH);
        for (int r = 2; r <= MAX; r++) for (int kind = FILL; kind <= GLOW; kind++) paint(o, kind, r, kind * COL, top(r), 0);
        paint(o, SHADOW, 10, 3 * COL, 0, SOFT);
        var tm = Minecraft.getInstance().getTextureManager();
        tm.register(ID, new Smooth("glass", o));
        Img l = new Img(128, 128);
        java.util.Random dither = new java.util.Random(4);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            double d = Math.min(1, Math.hypot(x - 63.5, y - 63.5) / 63), a = (1 - d * d) * (1 - d * d);
            l.set(x, y, (int) Math.min(255, a * 250 + dither.nextDouble() * 4 * (d < 1 ? 1 : 0)) << 24 | 0xFFFFFF);
        }
        tm.register(LIGHT, new Smooth("glass light", l));
    }

    private static FontDescription font(String n) { return new FontDescription.Resource(Identifier.fromNamespaceAndPath("stylevault", n)); }

    /** Row of a corner radius in the texture, in menu units. */
    private static int top(int r) { return (r - 2) * (r + 1) + 2 * (r - 2); }

    /** One rounded square: two corners and two units of straight edge between them. */
    private static void paint(Img o, int kind, int r, int ux, int uy, int margin) {
        int k = scale, n = (2 * (r + margin) + 2) * k;
        double half = (r + 1) * k, rad = r * k, w = Math.max(1, k * .45);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double px = x + .5 - n / 2.0, py = y + .5 - n / 2.0;
            double qx = Math.abs(px) - (half - rad), qy = Math.abs(py) - (half - rad);
            double d = Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - rad;
            double nx = Math.max(qx, 0) * Math.signum(px), ny = Math.max(qy, 0) * Math.signum(py), len = Math.hypot(nx, ny);
            // light falls in from the top left and leaves at the bottom right, like on a real pane
            double dot = len == 0 ? 0 : (nx * .5 + ny * .866) / len, light = .22 + .78 * dot * dot * (dot < 0 ? 1 : .6);
            double inside = clamp(.5 - d), a = switch (kind) {
                case FILL -> inside;
                case RIM -> inside * clamp(d + w + .5) * light;
                case GLOW -> inside * Math.pow(clamp(1 + d / Math.min(rad, 6.0 * k)), 2.2) * light;
                default -> d <= 0 ? 0 : Math.pow(clamp(1 - d / (SOFT * k)), 2) * clamp(d + .5);
            };
            o.set(ux * k + x, uy * k + y, (int) Math.round(a * 255) << 24 | 0xFFFFFF);
        }
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static void shape(GuiGraphics g, int kind, int x, int y, int w, int h, int r, int color) {
        if (color >>> 24 == 0 || w <= 0 || h <= 0) return;
        int c = r, u = kind * COL, v = kind == SHADOW ? 0 : top(r);
        if (kind == SHADOW) { c = r + SOFT; x -= SOFT; y -= SOFT; w += 2 * SOFT; h += 2 * SOFT; }
        int[] dx = {x, x + c, x + w - c}, dw = {c, w - 2 * c, c}, dy = {y, y + c, y + h - c}, dh = {c, h - 2 * c, c}, s = {0, c, c + 2}, sw = {c, 2, c};
        int k = scale;
        for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) {
            if (dw[i] <= 0 || dh[j] <= 0 || i == 1 && j == 1 && kind != FILL) continue;
            g.blit(RenderPipelines.GUI_TEXTURED, ID, dx[i], dy[j], (u + s[i]) * k, (v + s[j]) * k, dw[i], dh[j], sw[i] * k, sw[j] * k, texW, texH, color);
        }
    }

    private static int radius(int w, int h, int r) { return Math.max(2, Math.min(Math.min(r, MAX), Math.min(w, h) / 2)); }

    static void fill(GuiGraphics g, int x, int y, int w, int h, int r, int color) { shape(g, FILL, x, y, w, h, radius(w, h, r), color); }
    static void rim(GuiGraphics g, int x, int y, int w, int h, int r, int color) { shape(g, RIM, x, y, w, h, radius(w, h, r), color); }

    /** Pane of glass: tint, light caught inside the edge, bright rim. */
    static void pane(GuiGraphics g, int x, int y, int w, int h, int r, int tint, int glow, int rim) {
        r = radius(w, h, r);
        shape(g, FILL, x, y, w, h, r, tint);
        shape(g, GLOW, x, y, w, h, r, glow << 24 | 0xFFFFFF);
        shape(g, RIM, x, y, w, h, r, rim << 24 | 0xFFFFFF);
    }

    /** Large floating pane with a shadow under it. */
    static void panel(GuiGraphics g, int x, int y, int w, int h, int tint) {
        shape(g, SHADOW, x, y, w, h, 10, 0x70000000);
        pane(g, x, y, w, h, 10, tint, 46, 190);
    }

    static void light(GuiGraphics g, int cx, int cy, int size, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, LIGHT, cx - size / 2, cy - size / 2, 0, 0, size, size, 128, 128, 128, 128, color);
    }

    static Component text(String s) { return Component.literal(s).withStyle(regular); }
    static Component strong(String s) { return Component.literal(s).withStyle(bold); }
    static String head(net.minecraft.client.gui.Font f, String s, int w) { return f.getSplitter().plainHeadByWidth(s, w, regular); }
}
