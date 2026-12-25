package dev.stylevault;

import java.util.Random;

/** Small value noise used to paint the capes. */
final class Noise {
    private final int seed;
    Noise(long s) { seed = new Random(s).nextInt(); }
    double hash(int x, int y, int z) {
        int h = seed ^ x * 374761393 ^ y * 668265263 ^ z * 1274126177;
        h = (h ^ h >>> 13) * 1103515245; h ^= h >>> 16; h *= 0x5bd1e995; h ^= h >>> 15;
        return (h & 0x7fffffff) / (double) 0x7fffffff;
    }
    double at(double x, double y, double z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double u = s(x - xi), v = s(y - yi), w = s(z - zi), r = 0;
        for (int i = 0; i < 8; i++) r += hash(xi + (i & 1), yi + (i >> 1 & 1), zi + (i >> 2)) * ((i & 1) == 1 ? u : 1 - u) * ((i >> 1 & 1) == 1 ? v : 1 - v) * (i >> 2 == 1 ? w : 1 - w);
        return r;
    }
    double fbm(double x, double y, double z) {
        double a = .5, t = 0, n = 0;
        for (int i = 0; i < 5; i++) { t += a * at(x, y, z); n += a; a *= .5; x = x * 2.03 + 11; y = y * 2.03 + 5; z = z * 2.03 + 3; }
        return t / n;
    }
    private static double s(double t) { return t * t * (3 - 2 * t); }
}
