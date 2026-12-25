package dev.stylevault;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Custom skyboxes. A sky is a 3x2 sheet of cube faces plus the orientation of each cell. */
public final class Sky {
    private static final float Q = (float) (Math.PI / 2);
    private static final Matrix4f[] SHEET = new Matrix4f[6], FACES = new Matrix4f[6];
    static {
        // Orientation of the OptiFine 3x2 sheet
        Matrix4f m = new Matrix4f().rotateY(-Q).rotateX(Q).rotateZ(-Q);
        SHEET[4] = new Matrix4f(m);
        SHEET[1] = new Matrix4f(m).rotateX(Q);
        SHEET[0] = new Matrix4f(m).rotateX(-Q);
        SHEET[5] = new Matrix4f(m.rotateZ(Q));
        SHEET[2] = new Matrix4f(m.rotateZ(Q));
        SHEET[3] = new Matrix4f(m.rotateZ(Q));
        // Orientation of separate bottom, north, south, top, east, west images
        FACES[0] = new Matrix4f();
        FACES[1] = new Matrix4f().rotateX(Q);
        FACES[2] = new Matrix4f().rotateX(-Q).rotateY((float) Math.PI);
        FACES[3] = new Matrix4f().rotateX((float) Math.PI);
        FACES[4] = new Matrix4f().rotateZ(Q).rotateY(-Q);
        FACES[5] = new Matrix4f().rotateZ(-Q).rotateY(Q);
    }

    public interface Painter { int color(double x, double y, double z); }

    /** Some packs only draw clouds and leave the rest see-through: put daytime blue behind them. */
    static Img solid(Img i) {
        for (int p = 0; p < i.px.length; p++) {
            int c = i.px[p], a = c >>> 24;
            if (a == 255) continue;
            int r = ((c >> 16 & 255) * a + 0x78 * (255 - a)) / 255, g = ((c >> 8 & 255) * a + 0xA7 * (255 - a)) / 255, b = ((c & 255) * a + 0xFF * (255 - a)) / 255;
            i.px[p] = 0xFF000000 | r << 16 | g << 8 | b;
        }
        return i;
    }

    public record Data(Img sheet, Matrix4f[] orient) {
        public static Data sheet(Img i) { return new Data(i, SHEET); }

        public static Data faces(Img[] f) {
            int s = 16;
            for (Img i : f) s = Math.max(s, Math.min(1024, i.w));
            Img o = new Img(s * 3, s * 2);
            for (int i = 0; i < 6; i++) o.draw(f[i], i % 3 * s, i / 3 * s, s, s);
            return new Data(o, FACES);
        }

        public static Data paint(int s, Painter p) {
            Img o = new Img(s * 3, s * 2);
            Vector3f v = new Vector3f();
            for (int f = 0; f < 6; f++) for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
                v.set((x + .5f) / s * 2 - 1, -1, (y + .5f) / s * 2 - 1).normalize();
                SHEET[f].transformDirection(v);
                o.px[(f / 3 * s + y) * o.w + f % 3 * s + x] = p.color(v.x, v.y, v.z);
            }
            return new Data(o, SHEET);
        }

        /** Look into the sky the way a player would, for previews. */
        public Img view(int size) {
            Img o = new Img(size, size);
            Vector3f d = new Vector3f(), q = new Vector3f();
            int s = sheet.w / 3;
            Matrix4f[] inv = new Matrix4f[6];
            for (int i = 0; i < 6; i++) inv[i] = new Matrix4f(orient[i]).invert();
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                d.set((x + .5f) / size * 2 - 1, (float) (1.12 - (y + .5) / size * 1.6), -1).normalize();
                for (int f = 0; f < 6; f++) {
                    inv[f].transformDirection(d, q);
                    if (q.y >= 0 || -q.y < Math.abs(q.x) - 1e-4 || -q.y < Math.abs(q.z) - 1e-4) continue;
                    int u = Math.min(s - 1, Math.max(0, (int) ((q.x / -q.y + 1) / 2 * s))), v = Math.min(s - 1, Math.max(0, (int) ((q.z / -q.y + 1) / 2 * s)));
                    o.px[y * size + x] = 0xFF000000 | sheet.get(f % 3 * s + u, f / 3 * s + v);
                    break;
                }
            }
            return o;
        }
    }

    /** Average colour just above the horizon. */
    private static float[] horizon(Data d) {
        float[] c = new float[3];
        int n = 64, s = d.sheet.w / 3;
        Vector3f q = new Vector3f();
        for (int i = 0; i < n; i++) for (int f = 0; f < 6; f++) {
            double a = Math.PI * 2 * i / n;
            new Matrix4f(d.orient[f]).invert().transformDirection(new Vector3f((float) Math.sin(a), .03f, (float) Math.cos(a)).normalize(), q);
            if (q.y >= 0 || -q.y < Math.abs(q.x) || -q.y < Math.abs(q.z)) continue;
            int p = d.sheet.get(f % 3 * s + Math.min(s - 1, (int) ((q.x / -q.y + 1) / 2 * s)), f / 3 * s + Math.min(s - 1, (int) ((q.z / -q.y + 1) / 2 * s)));
            c[0] += (p >> 16 & 255) / 255f / n; c[1] += (p >> 8 & 255) / 255f / n; c[2] += (p & 255) / 255f / n;
        }
        return c;
    }

    public static Vector4f fog(float alpha) { return new Vector4f(fog[0] * bright, fog[1] * bright, fog[2] * bright, alpha); }

    // ---- live rendering ----
    private static float[] fog = new float[3];
    private static float bright = 1;
    private static DynamicTexture texture;
    private static GpuBuffer buffer;
    private static Matrix4f[] orient;
    private static int cell;
    private static int ticket;

    public static boolean active() { return texture != null; }

    /** Loads the chosen sky in the background and swaps it in; null returns to vanilla. */
    public static void select(Style s) {
        int mine = ++ticket;
        if (s == null || s.sky == null) { clear(); return; }
        CompletableFuture.supplyAsync(() -> {
            try {
                Data d = s.sky.make(512);
                NativeImage n = d.sheet.toNative();
                // Layers meant to be added on top of the vanilla sky may be transparent; skies here are opaque.
                for (int y = 0; y < n.getHeight(); y++) for (int x = 0; x < n.getWidth(); x++) n.setPixel(x, y, n.getPixel(x, y) | 0xFF000000);
                return new Object[]{d, n};
            } catch (Exception e) { StyleVault.LOG.warn("Sky {} failed: {}", s.name, e.toString()); return null; }
        }, StyleVault.WORKER).thenAcceptAsync(r -> {
            if (r == null) return;
            if (mine != ticket) { ((NativeImage) r[1]).close(); return; }
            clear();
            Data d = (Data) r[0];
            texture = new DynamicTexture(() -> "StyleVault sky", (NativeImage) r[1]);
            orient = d.orient;
            fog = horizon(d);
            cell = d.sheet.w / 3;
        }, Minecraft.getInstance());
    }

    private static void clear() {
        if (texture != null) texture.close();
        if (buffer != null) buffer.close();
        texture = null; buffer = null;
    }

    private static GpuBuffer build() {
        VertexFormat f = DefaultVertexFormat.POSITION_TEX_COLOR;
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(24 * f.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, f);
            float pad = .5f / cell;
            for (int i = 0; i < 6; i++) {
                float u0 = (i % 3 + pad) / 3, u1 = (i % 3 + 1 - pad) / 3, v0 = (i / 3 + pad) / 2, v1 = (i / 3 + 1 - pad) / 2;
                b.addVertex(orient[i], -100, -100, -100).setUv(u0, v0).setColor(-1);
                b.addVertex(orient[i], -100, -100, 100).setUv(u0, v1).setColor(-1);
                b.addVertex(orient[i], 100, -100, 100).setUv(u1, v1).setColor(-1);
                b.addVertex(orient[i], 100, -100, -100).setUv(u1, v0).setColor(-1);
            }
            try (MeshData mesh = b.buildOrThrow()) {
                return RenderSystem.getDevice().createBuffer(() -> "StyleVault sky", 32, mesh.vertexBuffer());
            }
        }
    }

    public static void render(float sunAngle) {
        if (buffer == null) buffer = build();
        Minecraft mc = Minecraft.getInstance();
        Matrix4fStack st = RenderSystem.getModelViewStack();
        st.pushMatrix();
        if (Config.get().rotateSky) st.rotateX(sunAngle);
        float b = 1;
        if (Config.get().dimSky) b = .3f + .7f * Math.max(0, Math.min(1, (float) Math.cos(sunAngle) * 2 + .6f));
        bright = b;
        GpuBufferSlice u = RenderSystem.getDynamicUniforms().writeTransform(st, new Vector4f(b, b, b, 1), new Vector3f(), new Matrix4f());
        st.popMatrix();
        GpuTextureView color = mc.getMainRenderTarget().getColorTextureView(), depth = mc.getMainRenderTarget().getDepthTextureView();
        RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer ib = idx.getBuffer(36);
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "StyleVault sky", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
            p.setPipeline(RenderPipelines.END_SKY);
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", u);
            p.bindTexture("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            p.setVertexBuffer(0, buffer);
            p.setIndexBuffer(ib, idx.type());
            p.drawIndexed(0, 0, 36, 1);
        }
    }
}
