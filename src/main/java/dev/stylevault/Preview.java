package dev.stylevault;

import java.io.IOException;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Paints thumbnails in software so they can be shown before a style is applied. */
public final class Preview {
    public static Img render(Style s, int n) throws IOException {
        Img o = new Img(n, n);
        Slot slot = s.slot;
        String first = slot.textures.isEmpty() ? null : slot.textures.get(0);
        switch (slot.kind) {
            case SKY -> { return s.sky.make(Math.min(256, n)).view(n); }
            case BLOCK -> {
                Img side = main(s), top = side;
                if (slot == Slot.ANCHOR) top = s.image("block/respawn_anchor_top");
                if (slot == Slot.DEEPSLATE) top = s.image("block/deepslate_top");
                cube(o, top.frame(), side.frame(), side.frame(), n * .5, n * .5, n * .82);
            }
            case GRASS -> {
                Img map = s.image("colormap/grass");
                int tint = map.get(map.w / 4, map.h / 3);
                Img top = tint(s.image("block/grass_block_top").frame(), tint);
                Img side = s.image("block/grass_block_side").frame().copy();
                side.draw(tint(s.image("block/grass_block_side_overlay").frame(), tint), 0, 0, side.w, side.h);
                cube(o, top, side, side, n * .5, n * .5, n * .82);
            }
            case CRYSTAL -> crystal(s.image(first), o, STILL);
            case TEXTURE -> {
                String t = s.parts.get(0);
                for (String end : new String[]{"_front", "_side", "_top", ""}) for (String p : s.parts) if (p.endsWith(end) && (!end.isEmpty() || p.equals(s.key.substring(4)))) t = p;
                Img i = (s.files.isEmpty() || s.has(t) ? s.image(t) : main(s)).frame();
                boolean solid = t.startsWith("block/") && i.w == i.h;
                for (int k = 0; solid && k < i.px.length; k++) solid = i.px[k] >>> 24 == 255;
                if (solid) {
                    String top = s.key.substring(4) + "_top";
                    cube(o, s.parts.contains(top) ? s.image(top).frame() : i, i, i, n * .5, n * .5, n * .82);
                } else {
                    double m = Math.max(i.w, i.h), w = n * .8 * i.w / m, h = n * .8 * i.h / m;
                    o.draw(i, (n - w) / 2, (n - h) / 2, w, h);
                }
            }
            case POTION -> {
                // the liquid is a grey picture the game tints, with the bottle on top
                String t = "item/potion";
                for (String p : new String[]{"item/lingering_potion", "item/splash_potion", "item/potion"}) if (s.has(p)) t = p;
                double k = n * .8, at = n * .1;
                o.draw(tint(s.image("item/potion_overlay").frame(), 0xFFF0468C), at, at, k, k);
                o.draw(s.image(t).frame(), at, at, k, k);
            }
            case ITEM, FIRE -> {
                Img t = main(s).frame();
                double k = slot.kind == Slot.Kind.FIRE ? .9 : .8, m = Math.max(t.w, t.h);
                double w = n * k * t.w / m, h = n * k * t.h / m;
                o.draw(t, (n - w) / 2, (n - h) / 2, w, h);
            }
            case ARMOR -> armor(s, o, n);
            case SHIELD -> {
                Img t = s.image(first);
                double h = n * .84, w = h * 12 / 22;
                o.draw(t.cropRef(64, 64, 1, 1, 12, 22), (n - w) / 2, n * .08, w, h);
            }
            case HOTBAR -> {
                Img bar = s.image(first), sel = s.image("gui/sprites/hud/hotbar_selection"), xb = s.image("gui/sprites/hud/experience_bar_progress");
                double k = n * .3 / 22; // zoomed on the first slots
                o.draw(bar, n * .08, n * .42, 182 * k, 22 * k);
                o.draw(sel, n * .08 - k, n * .42 - k, 24 * k, 23 * k);
                o.draw(xb, n * .08, n * .42 - 9 * k, 182 * k, 5 * k);
            }
            case HEARTS -> {
                String h = "gui/sprites/hud/";
                String[] row = {"heart/full", "heart/half", "heart/absorbing_full", "food_full", "food_half", "food_empty", "armor_full", "armor_half", "armor_empty"};
                double c = n * .26, x0 = (n - c * 3) / 2;
                for (int i = 0; i < 9; i++) {
                    double x = x0 + i % 3 * c, y = x0 + i / 3 * c;
                    if (i < 3) o.draw(s.image(h + "heart/container"), x, y, c * .9, c * .9);
                    if (i == 4) o.draw(s.image(h + "food_empty"), x, y, c * .9, c * .9);
                    o.draw(s.image(h + row[i]), x, y, c * .9, c * .9);
                }
            }
            case CROSSHAIR -> o.draw(s.image(first), n * .15, n * .15, n * .7, n * .7);
            case INVENTORY -> {
                Img t = main(s).cropRef(256, 256, 0, 0, 176, 166);
                o.draw(t, n * .05, n * .08, n * .9, n * .9 * 166 / 176);
            }
        }
        return o;
    }

    /** Age used for still pictures: the frames are open and the core is easy to see here. */
    private static final double STILL = 30;

    /** The game's end crystal without its base: same cubes, sizes, tilts and texture layout as EndCrystalModel. */
    static void crystal(Img tex, Img o, double ageInTicks) {
        int n = o.w, ss = n > 160 ? 1 : 2, m = n * ss;
        int[] col = new int[m * m];
        float[] depth = new float[m * m];
        java.util.Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        float s45 = (float) Math.sin(Math.PI / 4), spin = (float) Math.toRadians(ageInTicks * 3);
        Quaternionf tilt = new Quaternionf().setAngleAxis((float) (Math.PI / 3), s45, 0, s45);
        Matrix4f pose = new Matrix4f().rotateX((float) Math.toRadians(20)).scale((float) (m * .485 / (4 * Math.sqrt(3))));
        for (int part = 0; part < 3; part++) {
            if (part == 0) pose.rotateY(spin).rotate(tilt);
            else pose.rotate(tilt).rotateY(spin);
            if (part > 0) pose.scale(part == 1 ? .875f : .765625f);
            cube(tex, part == 2 ? 32 : 0, pose, col, depth, m);
        }
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int a = 0, r = 0, g = 0, b = 0;
            for (int j = 0; j < ss; j++) for (int i = 0; i < ss; i++) {
                int c = col[(y * ss + j) * m + x * ss + i];
                if (c != 0) { a++; r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255; }
            }
            o.px[y * n + x] = a == 0 ? 0 : 255 * a / (ss * ss) << 24 | r / a << 16 | g / a << 8 | b / a;
        }
    }

    // {start corner, corner along u, corner along v, texture x, texture y} per face, corners as x|y<<1|z<<2, in ModelPart.Cube's layout
    private static final int[][] FACES = {{4, 5, 0, 8, 0}, {2, 3, 6, 16, 8}, {4, 0, 6, 0, 8}, {0, 1, 2, 8, 8}, {1, 5, 3, 16, 8}, {5, 4, 7, 24, 8}};

    private static void cube(Img tex, int texX, Matrix4f pose, int[] col, float[] depth, int m) {
        Vector3f[] p = new Vector3f[8];
        for (int i = 0; i < 8; i++) p[i] = pose.transformPosition(new Vector3f((i & 1) * 8 - 4, (i >> 1 & 1) * 8 - 4, (i >> 2) * 8 - 4));
        double k = tex.w / 64.0, kv = tex.h / 32.0;
        for (int f = 0; f < 6; f++) {
            int[] q = FACES[f];
            Vector3f a = p[q[0]], u = new Vector3f(p[q[1]]).sub(a), v = new Vector3f(p[q[2]]).sub(a);
            double det = u.x * v.y - u.y * v.x;
            if (Math.abs(det) < 1e-3) continue;
            Vector3f normal = new Vector3f(a).add(p[q[1]]).add(p[q[2]]).add(new Vector3f(a).add(u).add(v)).sub(new Vector3f(pose.m30(), pose.m31(), pose.m32()).mul(4)).normalize();
            double light = Math.min(1, .55 + .45 * (Math.max(0, normal.dot(.16f, .8f, .57f)) + Math.max(0, normal.dot(-.16f, .8f, -.57f))));
            float x0 = a.x + Math.min(0, u.x) + Math.min(0, v.x), x1 = a.x + Math.max(0, u.x) + Math.max(0, v.x);
            float y0 = a.y + Math.min(0, u.y) + Math.min(0, v.y), y1 = a.y + Math.max(0, u.y) + Math.max(0, v.y);
            double half = m / 2.0, vDir = f == 1 ? -1 : 1;
            for (int y = Math.max(0, (int) (half - y1)); y <= Math.min(m - 1, (int) (half - y0)); y++) for (int x = Math.max(0, (int) (x0 + half)); x <= Math.min(m - 1, (int) (x1 + half)); x++) {
                double dx = x + .5 - half - a.x, dy = half - y - .5 - a.y;
                double s = (dx * v.y - dy * v.x) / det, t = (dy * u.x - dx * u.y) / det;
                if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
                float z = (float) (a.z + u.z * s + v.z * t);
                int at = y * m + x;
                if (z <= depth[at]) continue;
                int c = tex.get((int) ((texX + q[3] + s * 8) * k), (int) Math.min(tex.h - 1, (q[4] + vDir * t * 8) * kv - (vDir < 0 ? 1e-6 : 0)));
                if (c >>> 24 < 26) continue;
                depth[at] = z;
                col[at] = Img.shade(c | 0xFF000000, light);
            }
        }
    }

    /** First texture the style really changes, so a pack that only has a diamond sword still shows it. */
    private static Img main(Style s) throws IOException {
        for (String t : s.parts) if (s.has(t)) return s.image(t);
        for (String k : s.files.keySet()) if (k.endsWith(".png")) return Img.decode(s.files.get(k).get());
        return s.image(s.parts.get(0));
    }

    private static Img tint(Img i, int c) {
        Img o = i.copy();
        for (int k = 0; k < o.px.length; k++) o.px[k] = Img.mul(o.px[k], c);
        return o;
    }

    private static void armor(Style s, Img o, int n) throws IOException {
        String m = s.slot == Slot.ARMOR_NETHERITE ? "netherite" : "diamond";
        Img a = s.image("entity/equipment/humanoid/" + m), l = s.image("entity/equipment/humanoid_leggings/" + m);
        double k = n * .9 / 34, cx = n / 2.0, y = n * .05 + k;
        double t = y + 8 * k;
        o.draw(l.cropRef(64, 32, 20, 20, 8, 12), cx - 4 * k, t, 8 * k, 12 * k);
        Img leg = l.cropRef(64, 32, 4, 20, 4, 12), boot = a.cropRef(64, 32, 4, 20, 4, 12), arm = a.cropRef(64, 32, 44, 20, 4, 12);
        o.draw(leg, cx - 4 * k, t + 12 * k, 4 * k, 12 * k);
        o.draw(flip(leg), cx, t + 12 * k, 4 * k, 12 * k);
        o.draw(boot, cx - 4.4 * k, t + 12.4 * k, 4.4 * k, 12.4 * k);
        o.draw(flip(boot), cx, t + 12.4 * k, 4.4 * k, 12.4 * k);
        o.draw(a.cropRef(64, 32, 20, 20, 8, 12), cx - 4.5 * k, t - .3 * k, 9 * k, 12.8 * k);
        o.draw(arm, cx - 9 * k, t - .3 * k, 4.6 * k, 12.8 * k);
        o.draw(flip(arm), cx + 4.4 * k, t - .3 * k, 4.6 * k, 12.8 * k);
        o.draw(a.cropRef(64, 32, 8, 8, 8, 8), cx - 4.6 * k, y - 1 * k, 9.2 * k, 9.2 * k);
    }

    private static Img flip(Img i) {
        Img o = new Img(i.w, i.h);
        for (int y = 0; y < i.h; y++) for (int x = 0; x < i.w; x++) o.px[y * i.w + x] = i.px[y * i.w + i.w - 1 - x];
        return o;
    }

    /** Isometric cube centred on (cx,cy). */
    private static void cube(Img o, Img top, Img left, Img right, double cx, double cy, double size) {
        double hw = size / 2, q = size / 4, h = size / 2; // half width, quarter height, side height
        double ty = cy - h / 2 - q + (size - (2 * q + h)) / 2 * 0;
        for (int y = 0; y < o.h; y++) for (int x = 0; x < o.w; x++) {
            double px = x + .5 - cx, py = y + .5 - ty;
            int c = 0;
            double a = (px / hw + py / q) / 2, b = (py / q - px / hw) / 2;
            if (a >= 0 && a < 1 && b >= 0 && b < 1) c = sample(top, a, b);
            else if (px < 0 && px >= -hw) {
                double u = (px + hw) / hw, v = (py - q - u * q) / h;
                if (v >= 0 && v < 1) c = Img.shade(sample(left, u, v), .8);
            } else if (px >= 0 && px < hw) {
                double u = px / hw, v = (py - 2 * q + u * q) / h;
                if (v >= 0 && v < 1) c = Img.shade(sample(right, u, v), .62);
            }
            if (c != 0) o.px[y * o.w + x] = Img.over(c, o.px[y * o.w + x]);
        }
    }

    private static int sample(Img i, double u, double v) { return i.get(Math.min(i.w - 1, (int) (u * i.w)), Math.min(i.h - 1, (int) (v * i.h))); }
}
