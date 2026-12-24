package dev.stylevault;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.awt.Color;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/** Capes, head pieces and auras. Local only: nothing is sent to the server or other players. */
public final class Cosmetics {
    public static final int[] COLORS = {0xB98CFF, 0xF25CD0, 0xF0384A, 0xF5B21E, 0x2EE26B, 0x35D6E8, 0x3D8BFF, 0xFFFFFF};
    public static final String[] HEADS = {"", "Halo", "Top Hat", "Crown", "Cat Ears", "Devil Horns", "Orbit"};
    public static final String[] AURAS = {"", "Sparkles", "Flames", "Hearts", "Snow", "Ender", "Soul", "Enchant", "Cherry", "Totem"};
    private static final Map<String, Thumbs.Maker> CAPES = new LinkedHashMap<>();
    private static String loadedCape = "";
    private static Identifier capeId;
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("stylevault", "white");
    private static boolean whiteReady;

    public static int color() {
        Config c = Config.get();
        return 0xFF000000 | (c.rainbow ? Color.HSBtoRGB(net.minecraft.util.Util.getMillis() % 4000 / 4000f, .7f, 1) : COLORS[Math.floorMod(c.color, COLORS.length)]);
    }

    /** Cape textures by name: painted ones first, then the player's own files. */
    public static Map<String, Thumbs.Maker> capes() {
        if (CAPES.isEmpty()) {
            Noise n = new Noise(77);
            cape("Galaxy", (u, v) -> { double f = n.fbm(u * 3, v * 5, 1); int c = Img.lerp(0xFF0B0322, 0xFF7A35D8, (f - .3) * 2); return n.hash((int) (u * 20), (int) (v * 32), 3) > .95 ? -1 : c; });
            cape("Sunset", (u, v) -> Math.hypot((u - .5) * .62, v - .55) < .17 ? 0xFFFFE27A : v > .72 ? 0xFF26103F : Img.lerp(0xFF4B1E82, 0xFFFF8A5C, v * 1.35));
            cape("Crimson", (u, v) -> Img.lerp(0xFFB0122B, 0xFF26030A, v + .15 * n.at(u * 5, v * 9, 2)));
            cape("Aurora", (u, v) -> Img.lerp(0xFF06121F, Img.lerp(0xFF37F2A2, 0xFF8A46FF, v), Math.max(0, 1 - Math.abs(n.fbm(u * 2.5, v * 1.5, 5) - .5) * 7)));
            cape("Vortex", (u, v) -> { double x = (u - .5) * .62, y = v - .5, r = Math.hypot(x, y); return Math.sin(Math.atan2(y, x) * 3 + r * 26) > .1 ? 0xFFE0213A : 0xFF17040A; });
            cape("Heart", (u, v) -> { double x = (u - .5) * 2.1, y = (.47 - v) * 3.3, k = x * x + y * y - .35; return k * k * k - x * x * y * y * y < 0 ? 0xFFFF4D74 : 0xFF2A0B1C; });
            cape("Bolt", (u, v) -> { double c = v < .5 ? .72 - v * .8 : 1.02 - v * .9; return v > .12 && v < .9 && Math.abs(u - c) < .15 - (v > .5 ? (v - .5) * .25 : 0) ? 0xFFFFE03A : Img.lerp(0xFF1C2140, 0xFF0A0C18, v); });
            cape("Moon", (u, v) -> { double x = (u - .5) * .62, y = v - .34; return Math.hypot(x, y) < .17 && Math.hypot(x - .08, y - .04) > .15 ? 0xFFF3F1D8 : n.hash((int) (u * 10), (int) (v * 16), 9) > .93 ? 0xFFC9D4FF : 0xFF10163A; });
            cape("Peaks", (u, v) -> { double h = .45 + Math.abs(u - .45) * .75 + .08 * n.at(u * 8, 1, 1); return v > h ? v < h + .1 ? 0xFFF4F7FF : Img.lerp(0xFF5A6076, 0xFF1B1E2A, (v - h) * 2) : 0xFF0C0D13; });
            cape("Checker", (u, v) -> ((int) (u * 5) + (int) (v * 8)) % 2 == 0 ? 0xFFE9E9F2 : 0xFF17171D);
            cape("Ocean", (u, v) -> v < .4 + .05 * Math.sin(u * 12) ? 0xFFBDE8FF : Img.lerp(0xFF2E8BE6, 0xFF06153D, (v - .4) * 1.7 + .12 * Math.sin(u * 9 + v * 30)));
            cape("Blank", (u, v) -> v < .08 || v > .92 || u < .1 || u > .9 ? 0xFFFFFFFF : 0xFF9C9CA6);
        }
        Map<String, Thumbs.Maker> all = new LinkedHashMap<>();
        official().values().forEach(m -> m.forEach((n, hash) -> all.put(n, () -> download(hash))));
        for (String n : DUNGEONS) all.put("dg:" + n, () -> { try (var in = Cosmetics.class.getResourceAsStream("/assets/stylevault/capes/" + n.toLowerCase(java.util.Locale.ROOT).replace(' ', '_') + ".png")) { return Img.decode(in.readAllBytes()); } });
        all.putAll(CAPES);
        if (Files.isDirectory(Config.capes())) try (Stream<Path> s = Files.list(Config.capes())) {
            s.filter(p -> p.toString().toLowerCase().endsWith(".png")).sorted().forEach(p -> all.put(p.getFileName().toString().replaceAll("(?i)\\.png$", ""), () -> Img.decode(Files.readAllBytes(p))));
        } catch (Exception ignored) { }
        return all;
    }

    /** Cape names by heading, in the order the menu shows them. */
    public static Map<String, List<String>> groups(java.util.Collection<String> all) {
        Map<String, List<String>> g = new LinkedHashMap<>();
        List<String> rest = new ArrayList<>(all);
        official().forEach((k, m) -> { List<String> l = new ArrayList<>(m.keySet()); g.put(k, l); rest.removeAll(l);
            if (k.equals("Dungeons")) { List<String> d = DUNGEONS.stream().map(n -> "dg:" + n).toList(); g.put("Dungeons, redrawn", d); rest.removeAll(d); }
        });
        List<String> own = new ArrayList<>(rest);
        own.removeAll(CAPES.keySet());
        rest.removeAll(own);
        if (!own.isEmpty()) g.put("Yours", own);
        g.put("Texture Lab", rest);
        return g;
    }

    /** Capes that only exist inside the first Minecraft Dungeons. These are my own drawings of the same ideas, not the game's files. */
    private static final List<String> DUNGEONS = List.of("Sinister", "Phantom", "Birthday", "Downpour", "Prism", "Cloudy Climb", "Iceologer", "Glow", "Luminous Night", "Amethyst",
        "Gift Wrap", "Cow Crusader", "Turtle Shell", "Fauna Faire", "Ominous", "Hammer", "Iron Golem", "Mystery", "Red Royal");

    /** Official capes are stored as "mc:Migrator", so they never clash with a file of yours. */
    public static String label(String cape) { return cape.isEmpty() ? "None" : cape.startsWith("mc:") || cape.startsWith("dg:") ? cape.substring(3) : cape; }

    private static final Map<String, Map<String, String>> OFFICIAL = new LinkedHashMap<>();
    /** Set while Mojang's skin server can't be reached. */
    public static volatile boolean offline;
    static final ExecutorService NET = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "StyleVault capes"); t.setDaemon(true); return t; });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    private static synchronized Map<String, Map<String, String>> official() {
        if (OFFICIAL.isEmpty()) try (var in = Cosmetics.class.getResourceAsStream("/assets/stylevault/capes.txt")) {
            Map<String, String> g = null;
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                if (l.startsWith("[")) OFFICIAL.put(l.substring(1, l.length() - 1), g = new LinkedHashMap<>());
                else if (g != null && l.contains("|")) g.put("mc:" + l.substring(0, l.indexOf('|')), l.substring(l.indexOf('|') + 1));
            }
        } catch (Exception e) { StyleVault.LOG.warn("Cape list: {}", e.toString()); }
        return OFFICIAL;
    }

    /** The mod ships no Mojang art: a cape comes from Mojang's own skin server once and is kept on disk after that. */
    private static Img download(String hash) throws Exception {
        Path f = Config.dir().resolve("cache").resolve("capes").resolve(hash + ".png");
        if (Files.isRegularFile(f)) try { return Img.decode(Files.readAllBytes(f)); } catch (Exception broken) { Files.deleteIfExists(f); }
        try {
            var r = HTTP.send(HttpRequest.newBuilder(URI.create("https://textures.minecraft.net/texture/" + hash)).timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) throw new java.io.IOException("HTTP " + r.statusCode());
            Img i = Img.decode(r.body());
            Files.createDirectories(f.getParent());
            Path tmp = Files.createTempFile(f.getParent(), "cape", ".tmp");
            Files.write(tmp, r.body());
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            offline = false;
            return i;
        } catch (Exception e) { offline = true; throw e; }
    }

    private interface Uv { int at(double u, double v); }

    /** Paints both the cape and the elytra part of the 64x32 sheet, at 4x detail. */
    private static void cape(String name, Uv p) {
        CAPES.put(name, () -> {
            int k = 4;
            Img o = new Img(64 * k, 32 * k);
            for (int[] r : new int[][]{{0, 0, 22, 17}, {22, 0, 24, 22}}) for (int y = r[1] * k; y < (r[1] + r[3]) * k; y++) for (int x = r[0] * k; x < (r[0] + r[2]) * k; x++) o.set(x, y, p.at(.5, .02));
            for (int f = 0; f < 2; f++) for (int y = 0; y < 16 * k; y++) for (int x = 0; x < 10 * k; x++) o.set((1 + f * 11) * k + x, k + y, p.at((x + .5) / (10 * k), (y + .5) / (16 * k)));
            for (int f = 0; f < 2; f++) for (int y = 0; y < 20 * k; y++) for (int x = 0; x < 10 * k; x++) o.set((24 + f * 12) * k + x, 2 * k + y, p.at((x + .5) / (10 * k), (y + .5) / (20 * k)));
            return o;
        });
    }

    private static Identifier cape() {
        String want = Config.get().cape;
        long now = net.minecraft.util.Util.getMillis();
        if (want.equals(loadedCape) && (retryAt == 0 || now < retryAt)) return capeId;
        loadedCape = want;
        retryAt = 0;
        Thumbs.Maker m = capes().get(want);
        if (m == null) { wear(null, null); return null; }
        CompletableFuture.supplyAsync(() -> { try { return m.make(); } catch (Exception e) { StyleVault.LOG.warn("Cape {} failed: {}", want, e.toString()); return null; } }, NET)
            .thenAcceptAsync(i -> {
                if (!want.equals(loadedCape)) return;
                wear(want, i);
                if (i == null) retryAt = net.minecraft.util.Util.getMillis() + 30000;
            }, Minecraft.getInstance());
        return capeId;
    }

    private static long retryAt;

    private static void wear(String name, Img i) {
        Identifier old = capeId;
        capeId = i == null ? null : Identifier.fromNamespaceAndPath("stylevault", "cape/" + Integer.toHexString(name.hashCode()));
        if (old != null && !old.equals(capeId)) Minecraft.getInstance().getTextureManager().release(old);
        if (i != null) Minecraft.getInstance().getTextureManager().register(capeId, new DynamicTexture(() -> "StyleVault cape", i.toNative()));
    }

    public static PlayerSkin skin(PlayerSkin s) {
        if (Config.get().cape.isEmpty()) return s;
        Identifier id = cape();
        if (id == null) return s;
        ClientAsset.Texture t = new ClientAsset.ResourceTexture(id, id);
        return new PlayerSkin(s.body(), t, t, s.model(), s.secure());
    }

    public static void tick(Minecraft mc) {
        String a = Config.get().aura;
        if (a.isEmpty() || mc.level == null || mc.player == null || mc.isPaused() || mc.player.isSpectator()) return;
        if (mc.options.getCameraType().isFirstPerson() && mc.screen == null) return; // do not block your own view
        var r = mc.player.getRandom();
        ParticleOptions p = switch (a) {
            case "Flames" -> ParticleTypes.SMALL_FLAME;
            case "Hearts" -> ParticleTypes.HEART;
            case "Snow" -> ParticleTypes.SNOWFLAKE;
            case "Ender" -> ParticleTypes.REVERSE_PORTAL;
            case "Soul" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "Enchant" -> ParticleTypes.ENCHANT;
            case "Cherry" -> ParticleTypes.CHERRY_LEAVES;
            case "Totem" -> ParticleTypes.TOTEM_OF_UNDYING;
            default -> new DustParticleOptions(color() & 0xFFFFFF, .8f);
        };
        if (a.equals("Hearts") && r.nextInt(6) != 0) return;
        for (int i = 0; i < (a.equals("Sparkles") ? 2 : 1); i++) {
            double t = r.nextDouble() * Math.PI * 2, d = .5 + r.nextDouble() * .35;
            mc.level.addParticle(p, mc.player.getX() + Math.cos(t) * d, mc.player.getY() + r.nextDouble() * 1.9, mc.player.getZ() + Math.sin(t) * d, 0, .015, 0);
        }
    }

    public static final class HeadLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
        public HeadLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

        @Override public void submit(PoseStack ps, SubmitNodeCollector out, int light, AvatarRenderState st, float yaw, float pitch) {
            String h = Config.get().head;
            Minecraft mc = Minecraft.getInstance();
            if (h.isEmpty() || mc.player == null || st.id != mc.player.getId() || st.isInvisible) return;
            if (!whiteReady) { mc.getTextureManager().register(WHITE, new DynamicTexture(() -> "StyleVault white", new Img(2, 2).fill(-1).toNative())); whiteReady = true; }
            int col = color();
            float time = st.ageInTicks;
            ps.pushPose();
            getParentModel().head.translateAndRotate(ps);
            // model space: 1 unit = 1 block, y points down, head spans y -0.5..0
            out.submitCustomGeometry(ps, RenderTypes.entityCutoutNoCull(WHITE), (pose, vc) -> build(h, pose, vc, light, col, time));
            ps.popPose();
        }

        private static void build(String h, PoseStack.Pose p, VertexConsumer v, int light, int col, float t) {
            int full = 0xF000F0;
            switch (h) {
                case "Halo" -> { float y = -.78f + .02f * (float) Math.sin(t * .1f); ring(p, v, y, .27f, .06f, 20, full, col); }
                case "Top Hat" -> {
                    box(p, v, -.4f, -.56f, -.4f, .4f, -.51f, .4f, light, 0xFF17171C);
                    box(p, v, -.26f, -1.02f, -.26f, .26f, -.56f, .26f, light, 0xFF1D1D24);
                    box(p, v, -.27f, -.67f, -.27f, .27f, -.57f, .27f, light, col);
                }
                case "Crown" -> {
                    box(p, v, -.29f, -.62f, -.29f, .29f, -.5f, .29f, light, 0xFFF2BE2E);
                    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) {
                        box(p, v, x * .25f - .04f, -.75f, z * .25f - .04f, x * .25f + .04f, -.62f, z * .25f + .04f, light, 0xFFFFD75A);
                        box(p, v, x * .25f - .03f, -.8f, z * .25f - .03f, x * .25f + .03f, -.75f, z * .25f + .03f, full, col);
                    }
                }
                case "Cat Ears" -> { for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++) {
                    float w = .1f - i * .03f, y = -.53f - i * .06f;
                    box(p, v, s * .17f - w, y - .07f, -.05f, s * .17f + w, y, .03f, light, 0xFF24242C);
                    if (i < 2) box(p, v, s * .17f - w * .55f, y - .06f, -.06f, s * .17f + w * .55f, y, -.05f, light, col);
                } }
                case "Devil Horns" -> { for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 4; i++) {
                    float w = .06f - i * .012f, x = s * (.18f + (i == 1 ? .05f : i == 2 ? .06f : i == 3 ? .03f : 0)), y = -.5f - i * .07f;
                    box(p, v, x - w, y - .08f, -.12f - w, x + w, y, -.12f + w, light, Img.shade(col, 1 - i * .12));
                } }
                case "Orbit" -> { for (int i = 0; i < 6; i++) {
                    double a = t * .08 + i * Math.PI / 3;
                    float x = (float) Math.cos(a) * .5f, z = (float) Math.sin(a) * .5f, y = -.3f + .08f * (float) Math.sin(t * .1 + i), w = .045f;
                    box(p, v, x - w, y - w, z - w, x + w, y + w, z + w, full, col);
                } }
                default -> { }
            }
        }

        private static void ring(PoseStack.Pose p, VertexConsumer v, float y, float r, float w, int n, int light, int col) {
            float h = .05f, o = r + w;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
                for (float yy : new float[]{y, y + h}) quad(p, v, light, col, 0, yy == y ? -1 : 1, 0, ca * r, yy, sa * r, cb * r, yy, sb * r, cb * o, yy, sb * o, ca * o, yy, sa * o);
                for (float q : new float[]{r, o}) quad(p, v, light, Img.shade(col, .85), ca, 0, sa, ca * q, y, sa * q, cb * q, y, sb * q, cb * q, y + h, sb * q, ca * q, y + h, sa * q);
            }
        }

        private static void box(PoseStack.Pose p, VertexConsumer v, float x0, float y0, float z0, float x1, float y1, float z1, int l, int c) {
            quad(p, v, l, c, 0, -1, 0, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0);
            quad(p, v, l, c, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
            quad(p, v, l, c, 0, 0, -1, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
            quad(p, v, l, c, 0, 0, 1, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1);
            quad(p, v, l, c, -1, 0, 0, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1);
            quad(p, v, l, c, 1, 0, 0, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        }

        private static void quad(PoseStack.Pose p, VertexConsumer v, int l, int c, float nx, float ny, float nz, float... q) {
            for (int i = 0; i < 12; i += 3) v.addVertex(p, q[i], q[i + 1], q[i + 2]).setColor(c).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(p, nx, ny, nz);
        }
    }
}
