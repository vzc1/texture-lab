package dev.stylevault;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Minimal ARGB image. */
public final class Img {
    public final int w, h;
    public final int[] px;

    public Img(int w, int h) { this(w, h, new int[w * h]); }
    public Img(int w, int h, int[] px) { this.w = w; this.h = h; this.px = px; }

    public static Img decode(byte[] data) throws IOException {
        // PNG header check first so a broken file never makes us allocate a giant image
        if (data.length < 24 || (data[0] & 0xFF) != 0x89 || data[1] != 'P') throw new IOException("not a png");
        int w = be(data, 16), h = be(data, 20);
        if (w <= 0 || h <= 0 || (long) w * h > 64_000_000L) throw new IOException("bad image size " + w + "x" + h);
        try (NativeImage n = NativeImage.read(new ByteArrayInputStream(data))) {
            return new Img(n.getWidth(), n.getHeight(), n.getPixels());
        }
    }

    private static int be(byte[] d, int o) {
        return (d[o] & 0xFF) << 24 | (d[o + 1] & 0xFF) << 16 | (d[o + 2] & 0xFF) << 8 | (d[o + 3] & 0xFF);
    }

    public byte[] encode() {
        try {
            BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            b.setRGB(0, 0, w, h, px, 0, w);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ImageIO.write(b, "png", o);
            return o.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public NativeImage toNative() {
        NativeImage n = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) n.setPixel(x, y, px[y * w + x]);
        return n;
    }

    public int get(int x, int y) { return x < 0 || y < 0 || x >= w || y >= h ? 0 : px[y * w + x]; }
    public void set(int x, int y, int c) { if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = c; }
    public Img copy() { return new Img(w, h, px.clone()); }
    public Img fill(int c) { Arrays.fill(px, c); return this; }

    public void rect(int x0, int y0, int rw, int rh, int c) {
        for (int y = y0; y < y0 + rh; y++) for (int x = x0; x < x0 + rw; x++) set(x, y, c);
    }

    public Img crop(int x, int y, int cw, int ch) {
        Img o = new Img(Math.max(1, cw), Math.max(1, ch));
        for (int j = 0; j < o.h; j++) for (int i = 0; i < o.w; i++) o.px[j * o.w + i] = get(x + i, y + j);
        return o;
    }

    /** Crop using coordinates of a reference sheet size, so HD textures work too. */
    public Img cropRef(double refW, double refH, double x, double y, double cw, double ch) {
        double sx = w / refW, sy = h / refH;
        return crop((int) Math.round(x * sx), (int) Math.round(y * sy), (int) Math.round(cw * sx), (int) Math.round(ch * sy));
    }

    /** First frame of a vertical animation strip. */
    public Img frame() { return h > w && h % w == 0 ? crop(0, 0, w, w) : this; }

    /** Draw another image scaled into a rectangle (nearest, or box-filtered when shrinking), alpha blended. */
    public void draw(Img s, double dx, double dy, double dw, double dh) {
        int x0 = (int) Math.floor(dx), y0 = (int) Math.floor(dy), x1 = (int) Math.ceil(dx + dw), y1 = (int) Math.ceil(dy + dh);
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++) {
            double v0 = (y - dy) / dh * s.h, v1 = (y + 1 - dy) / dh * s.h;
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) {
                double u0 = (x - dx) / dw * s.w, u1 = (x + 1 - dx) / dw * s.w;
                int c = u1 - u0 > 1.01 || v1 - v0 > 1.01 ? s.box(u0, v0, u1, v1)
                    : s.get((int) Math.floor((u0 + u1) / 2), (int) Math.floor((v0 + v1) / 2));
                px[y * w + x] = over(c, px[y * w + x]);
            }
        }
    }

    private int box(double u0, double v0, double u1, double v1) {
        int a0 = Math.max(0, (int) u0), b0 = Math.max(0, (int) v0);
        int a1 = Math.min(w, Math.max(a0 + 1, (int) Math.ceil(u1))), b1 = Math.min(h, Math.max(b0 + 1, (int) Math.ceil(v1)));
        int stepX = Math.max(1, (a1 - a0) / 6), stepY = Math.max(1, (b1 - b0) / 6);
        long a = 0, r = 0, g = 0, b = 0; int n = 0;
        for (int y = b0; y < b1; y += stepY) for (int x = a0; x < a1; x += stepX) {
            int c = px[y * w + x], ca = c >>> 24;
            a += ca; r += (long) (c >> 16 & 255) * ca; g += (long) (c >> 8 & 255) * ca; b += (long) (c & 255) * ca; n++;
        }
        if (n == 0 || a == 0) return 0;
        return (int) (a / n) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
    }

    public static int over(int s, int d) {
        int sa = s >>> 24;
        if (sa == 255) return s;
        if (sa == 0) return d;
        int da = d >>> 24;
        int oa = sa + da * (255 - sa) / 255;
        if (oa == 0) return 0;
        int out = oa << 24;
        for (int sh = 16; sh >= 0; sh -= 8) {
            int sc = s >> sh & 255, dc = d >> sh & 255;
            out |= Math.min(255, (sc * sa + dc * da * (255 - sa) / 255) / oa) << sh;
        }
        return out;
    }

    public static int mul(int c, int tint) {
        return (c & 0xFF000000) | (c >> 16 & 255) * (tint >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
    }

    public static int shade(int c, double f) {
        return (c & 0xFF000000) | clamp((c >> 16 & 255) * f) << 16 | clamp((c >> 8 & 255) * f) << 8 | clamp((c & 255) * f);
    }

    public static int lerp(int a, int b, double t) {
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        int o = 0;
        for (int sh = 24; sh >= 0; sh -= 8) {
            int x = a >>> sh & 255, y = b >>> sh & 255;
            o |= clamp(x + (y - x) * t) << sh;
        }
        return o;
    }

    public static int clamp(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) Math.round(v); }

    public static double lum(int c) {
        return ((c >> 16 & 255) * 0.30 + (c >> 8 & 255) * 0.59 + (c & 255) * 0.11) / 255.0;
    }
}
