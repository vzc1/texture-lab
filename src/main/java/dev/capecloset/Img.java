package dev.capecloset;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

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

    public NativeImage toNative() {
        NativeImage n = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) n.setPixel(x, y, px[y * w + x]);
        return n;
    }

    public int get(int x, int y) { return x < 0 || y < 0 || x >= w || y >= h ? 0 : px[y * w + x]; }
    public void set(int x, int y, int c) { if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = c; }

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

    /** The colour people would name this picture by: strong colours count more than greys. */
    public int main() {
        double r = 0, g = 0, b = 0, n = 0;
        for (int c : px) {
            if (c >>> 24 < 128) continue;
            int x = c >> 16 & 255, y = c >> 8 & 255, z = c & 255, hi = Math.max(x, Math.max(y, z)), lo = Math.min(x, Math.min(y, z));
            double w = 4 + (hi - lo) * (double) hi / 255;
            r += x * w; g += y * w; b += z * w; n += w;
        }
        if (n == 0) return 0xFF808080;
        double k = 210 / Math.max(1, Math.max(r, Math.max(g, b)) / n);
        k = Math.min(k, 2.6);
        return 0xFF000000 | clamp(r / n * k) << 16 | clamp(g / n * k) << 8 | clamp(b / n * k);
    }
}
