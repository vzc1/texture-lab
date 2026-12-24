package dev.stylevault;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.*;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Offline film crew: virtual clock, scripted camera and mouse, frames piped to ffmpeg. */
public class Showcase implements ClientModInitializer {
    static final int FPS = Integer.getInteger("sc.fps", 60);
    static final Path OUT = Path.of(System.getProperty("sc.out", "/tmp/sc"));
    static final Set<String> ONLY = new HashSet<>(Arrays.asList(System.getProperty("sc.shots", "").split(",")));
    static long clock = System.nanoTime();
    static boolean ready, creating;
    static final Minecraft mc() { return Minecraft.getInstance(); }

    static class Shot {
        String name; double len; Map<String, String> look = Map.of(); Runnable setup = () -> { }; DoubleConsumer frame = t -> { }; DoubleConsumer cam;
        double t0; int settle = 25;
        TreeMap<Double, Runnable> events = new TreeMap<>();
        Shot(String n, double l) { name = n; len = l; }
        Shot at(double t, Runnable r) { while (events.containsKey(t)) t += 1e-4; events.put(t, r); return this; }
    }
    static final List<Shot> shots = new ArrayList<>();
    static int idx = -1, phase, frames, wait, total;
    static Shot cur;
    static Process ff; static WritableByteChannel pipe; static PrintWriter log;
    static int inflight, joined;
    static double mx = 960, my = 700; static String ev = "";
    static long t0;

    @Override public void onInitializeClient() {
        if (System.getProperty("sc.out") == null) return;
        Util.timeSource = () -> clock;
    }

    public static void pre() {
        if (System.getProperty("sc.out") == null) return;
        clock += phase == 2 ? 1_000_000_000L / FPS : 50_000_000L;
        try { step(); } catch (Exception e) { e.printStackTrace(); System.exit(3); }
    }

    static void cmd(String... c) {
        var s = mc().getSingleplayerServer();
        for (String x : c) s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), x));
    }

    static boolean idle() { return mc().getOverlay() == null; }

    static void step() throws Exception {
        Minecraft m = mc();
        if (!ready) {
            if (m.getOverlay() != null) return;
            if (m.level == null) {
                if (!creating && ++wait == 5) {
                    creating = true;
                    DemoPacks.write(m.getResourcePackDirectory());
                    Library.scan().join();
                    m.options.renderDistance().set(8); m.options.pauseOnLostFocus = false; m.options.guiScale().set(4); m.options.bobView().set(false); m.options.menuBackgroundBlurriness().set(2);
                    m.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    m.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
                    m.resizeDisplay();
                    var rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
                    m.createWorldOpenFlows().createFreshLevel("show" + ProcessHandle.current().pid(), new LevelSettings("show", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(5, false, false), WorldPresets::createFlatWorldDimensions, m.screen);
                                    }
                return;
            }
            if (m.player == null || m.screen instanceof LevelLoadingScreen) return;
            if (joined++ == 0) { wait = 0; Shots.define(); if (!ONLY.contains("")) shots.removeIf(s -> ONLY.stream().noneMatch(o -> s.name.startsWith(o))); Shots.world(); }
            wait++;
            if (wait < 90) return;
            ready = true; wait = 0; t0 = System.nanoTime();
            next();
            return;
        }
        if (phase == 0) { // look requested, waiting for reload
            if (!idle() || StyleVault.dirty()) return;
            if (wait++ == 0) Thread.sleep(300);
            if (wait == 2) cur.setup.run();
            if (wait == 4) Thread.sleep(cur.look.containsKey("SKY") ? 900 : 100);
            if (wait >= cur.settle) { wait = 0; phase = 1; }
        } else if (phase == 1) {
            // warm up two virtual seconds of particles and chunks at film speed is not needed; start recording
            open(); phase = 2; frames = 0; total = (int) Math.round(cur.len * FPS);
        } else if (phase == 2) {
            if (frames >= total) { phase = 3; wait = 0; }
        }
        if (phase == 3) {
            RenderSystem.executePendingTasks();
            if (inflight > 0 && wait++ < 200) return;
            pipe.close(); log.close(); ff.waitFor();
            System.out.printf("SHOT %s %d frames, %.1fs total%n", cur.name, total, (System.nanoTime() - t0) / 1e9);
            next();
        }
        if (phase == 2) {
            double t = frames / (double) FPS;
            ev = "";
            while (!cur.events.isEmpty() && cur.events.firstKey() <= t + 1e-9) cur.events.pollFirstEntry().getValue().run();
            cur.frame.accept(t);
        }
    }

    static void next() {
        Minecraft m = mc();
        if (++idx >= shots.size()) { System.out.println("ALL SHOTS DONE"); System.out.flush(); Runtime.getRuntime().halt(0); }
        cur = shots.get(idx);
        m.setScreen(null);
        cmd("kill @e[type=item_display]");
        Config c = Config.get();
        c.cape = c.head = c.aura = ""; c.rainbow = false; c.color = 0; c.time = 6000; c.theme = 0; c.clearBackground = false;
        m.options.setCameraType(CameraType.FIRST_PERSON);
        m.options.hideGui = false;
        look(cur.look);
        if (StyleVault.dirty()) m.reloadResourcePacks();
        phase = 0; wait = 0;
    }

    static void look(Map<String, String> l) {
        Map<String, String> sel = new LinkedHashMap<>();
        l.forEach((slots, pack) -> { for (String s : slots.equals("ALL") ? Arrays.stream(Slot.values()).map(Enum::name).toArray(String[]::new) : slots.split(" ")) sel.put(s, id(s, pack)); });
        Config.get().selected = sel;
        Sky.select(Library.selected(Slot.SKY));
    }
    static String id(String slot, String pack) { return "pack:" + DemoPacks.file(pack) + ".zip:" + slot + (slot.equals("SKY") ? ":0" : ""); }

    static void open() throws IOException {
        Files.createDirectories(OUT);
        var w = mc().getMainRenderTarget();
        ff = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w.width + "x" + w.height, "-r", "" + FPS, "-i", "-", "-vf", "vflip,format=yuv444p", "-c:v", "libx264", "-preset", "ultrafast", "-crf", "8", OUT.resolve(cur.name + ".mkv").toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        pipe = Channels.newChannel(ff.getOutputStream());
        log = new PrintWriter(Files.newBufferedWriter(OUT.resolve(cur.name + ".csv")));
    }

    public static void beforeRender() {
        if (System.getProperty("sc.out") == null || !ready || cur == null || phase == 3) return;
        if (cur.cam != null && mc().player != null) cur.cam.accept(cur.t0 + (phase == 2 ? frames / (double) FPS : 0));
    }

    public static void afterRender() {
        if (System.getProperty("sc.out") == null || phase != 2 || frames >= total) return;
        var rt = mc().getMainRenderTarget(); var tex = rt.getColorTexture();
        var dev = RenderSystem.getDevice();
        GpuBuffer b = dev.createBuffer(() -> "film", 9, (long) rt.width * rt.height * 4);
        var enc = dev.createCommandEncoder();
        inflight++;
        enc.copyTextureToBuffer(tex, b, 0L, () -> {
            try (GpuBuffer.MappedView v = enc.mapBuffer(b, true, false)) { var d = v.data(); while (d.hasRemaining()) pipe.write(d); }
            catch (IOException e) { throw new UncheckedIOException(e); }
            b.close(); inflight--;
        }, 0);
        log.println(frames + "," + (mc().screen == null ? 0 : 1) + "," + (int) mx + "," + (int) my + "," + ev);
        frames++;
    }

    // ---- actors ----
    static void pose(double x, double y, double z, double yaw, double pitch) {
        LocalPlayer p = mc().player;
        p.setPos(x, y, z); p.xo = p.xOld = x; p.yo = p.yOld = y; p.zo = p.zOld = z;
        p.setDeltaMovement(0, 0, 0);
        p.getAbilities().flying = true;
        p.setYRot((float) yaw); p.yRotO = (float) yaw; p.setXRot((float) pitch); p.xRotO = (float) pitch;
    }
    /** Third person: camera circles by yaw while the body keeps facing body. */
    static void body(double body, double head) {
        LocalPlayer p = mc().player;
        p.yBodyRot = p.yBodyRotO = (float) body; p.yHeadRot = p.yHeadRotO = (float) head;
    }
    static java.lang.reflect.Field fx, fy;
    static void mouse(double x, double y) {
        mx = x; my = y;
        try {
            if (fx == null) { fx = MouseHandler.class.getDeclaredField("xpos"); fy = MouseHandler.class.getDeclaredField("ypos"); fx.setAccessible(true); fy.setAccessible(true); }
            fx.setDouble(mc().mouseHandler, x); fy.setDouble(mc().mouseHandler, y);
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
    static void click(int button) {
        double s = mc().getWindow().getGuiScale();
        if (mc().screen != null) mc().screen.mouseClicked(new MouseButtonEvent(mx / s, my / s, new MouseButtonInfo(button, 0)), false);
        ev = "click";
    }
    static void type(String c) { if (mc().screen != null) mc().screen.charTyped(new CharacterEvent(c.codePointAt(0), 0)); ev = "key"; }
    static void scroll(double d) { mc().screen.mouseScrolled(0, 0, 0, d); }
    static double ease(double t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    /** Mouse path through points {time, x, y, click?1:0} in 640x360 menu units. */
    static void path(Shot s, double[]... p) {
        DoubleConsumer old = s.frame;
        s.frame = t -> {
            old.accept(t);
            int i = 0; while (i < p.length - 1 && t >= p[i + 1][0]) i++;
            double[] a = p[i], b = p[Math.min(i + 1, p.length - 1)];
            double dur = Math.min(.42, b[0] - a[0]);
            double k = b == a ? 1 : ease((t - (b[0] - dur)) / Math.max(1e-6, dur - .03));
            double bow = Math.sin(k * Math.PI) * 10;
            mouse((a[1] + (b[1] - a[1]) * k) * 3 + bow, (a[2] + (b[2] - a[2]) * k) * 3 - bow);
        };
        for (double[] q : p) if (q.length > 3 && q[3] > 0) s.at(q[0] + .05, () -> click((int) q[3] - 1));
    }
}
