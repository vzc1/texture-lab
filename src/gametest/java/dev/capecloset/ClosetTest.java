package dev.capecloset;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import org.lwjgl.glfw.GLFW;

@SuppressWarnings("UnstableApiUsage")
public class ClosetTest implements FabricClientGameTest {
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError("CHECK FAILED: " + what); System.out.println("CHECK ok: " + what); }
    private static void rest(ClientGameTestContext c, int n) { for (int i = 0; i < n; i++) { try { Thread.sleep(25); } catch (InterruptedException e) { } c.waitTick(); } }
    private static void click(ClientGameTestContext c, String id, int button) {
        int[] p = c.computeOnClient(m -> { int[] s = ((ClosetScreen) m.screen).spots.get(id); if (s == null) throw new AssertionError(id + " is not on screen"); double k = m.getWindow().getGuiScale(); return new int[]{(int) (s[0] * k), (int) (s[1] * k)}; });
        c.getInput().setCursorPos(p[0], p[1]); rest(c, 3); c.getInput().pressMouse(button); rest(c, 12);
    }
    private static String worn(ClientGameTestContext c) { return c.computeOnClient(m -> { var s = m.player.getSkin(); return s.cape() == null ? "" : s.cape().texturePath().toString(); }); }
    private static void shot(ClientGameTestContext c, String name) { c.takeScreenshot(name); }
    private static String cape() { return Config.get().cape; }

    @Override public void runTest(ClientGameTestContext c) {
        try { run(c); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private void run(ClientGameTestContext c) throws Exception {
        // every cape there is
        List<String> bad = new ArrayList<>();
        var all = Capes.capes();
        long official = all.keySet().stream().filter(n -> n.startsWith("mc:")).count();
        all.forEach((n, m) -> { try { Img i = m.make(); if (i.w != i.h * 2 || i.get(5 * i.w / 64, 8 * i.w / 64) >>> 24 != 255) bad.add(n + " " + i.w + "x" + i.h); } catch (Exception e) { bad.add(n + " " + e); } });
        check(official == 49 && all.size() == 80, "49 official capes, 80 in total: " + official + ", " + all.size());
        check(bad.isEmpty(), "every cape loads: " + bad);
        check(Capes.groups(all.keySet()).values().stream().mapToInt(List::size).sum() == all.size(), "every cape is in one tab");
        Config.get().favorites.clear(); Config.get().cape = "";

        try (var w = c.worldBuilder().create()) {
            w.getClientWorld().waitForChunksRender();
            c.getInput().resizeWindow(1280, 720); rest(c, 4);
            c.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT); rest(c, 60);
            check(c.computeOnClient(m -> m.screen instanceof ClosetScreen), "right shift opens the closet");
            shot(c, "1-open");
            click(c, "t:MINECON", GLFW.GLFW_MOUSE_BUTTON_LEFT);
            click(c, "c:mc:MINECON 2011", GLFW.GLFW_MOUSE_BUTTON_LEFT); rest(c, 40);
            check(cape().equals("mc:MINECON 2011") && worn(c).contains("cape/"), "a click puts the cape on: " + cape() + " " + worn(c));
            String first = worn(c);
            c.getInput().scroll(-1); rest(c, 40);
            check(cape().equals("mc:MINECON 2012") && !worn(c).equals(first), "scrolling goes to the next one: " + cape());
            shot(c, "2-minecon");
            c.getInput().pressKey(GLFW.GLFW_KEY_LEFT); rest(c, 10);
            check(cape().equals("mc:MINECON 2011"), "arrow keys work");
            click(c, "c:mc:MINECON 2013", GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            check(Config.get().favorites.contains("mc:MINECON 2013") && cape().equals("mc:MINECON 2011"), "right click saves without wearing");
            click(c, "b:Save", GLFW.GLFW_MOUSE_BUTTON_LEFT);
            check(Config.get().favorites.size() == 2, "save button works");
            click(c, "t:Favorites", GLFW.GLFW_MOUSE_BUTTON_LEFT); rest(c, 20);
            shot(c, "3-favorites");
            click(c, "c:mc:MINECON 2013", GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            check(Config.get().favorites.size() == 1, "right click again removes it");
            click(c, "t:All", GLFW.GLFW_MOUSE_BUTTON_LEFT);
            String was = cape(); click(c, "b:Random", GLFW.GLFW_MOUSE_BUTTON_LEFT);
            check(!cape().equals(was) && !cape().isEmpty(), "random changes the cape");
            for (String n : new String[]{"mc:Cherry Blossom", "dg:Phantom", "Galaxy", "mc:Migrator"}) { c.runOnClient(m -> { m.setScreen(null); Config.get().cape = n; m.setScreen(new ClosetScreen()); }); rest(c, 70); shot(c, "4-" + Capes.label(n).replace(' ', '-').toLowerCase()); }
            c.getInput().setCursorPos(640, 250); c.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); c.getInput().moveCursor(120, 0); rest(c, 4); shot(c, "5-turned"); c.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);

            // a cape of your own
            Files.write(Config.capes().resolve("My Cape.png"), Files.readAllBytes(java.nio.file.Path.of(ClosetTest.class.getResource("/assets/capecloset/capes/hammer.png").toURI())));
            c.runOnClient(m -> { m.setScreen(null); m.setScreen(new ClosetScreen()); }); rest(c, 20);
            click(c, "t:Yours", GLFW.GLFW_MOUSE_BUTTON_LEFT); rest(c, 10);
            click(c, "c:My Cape", GLFW.GLFW_MOUSE_BUTTON_LEFT); rest(c, 20);
            check(cape().equals("My Cape") && worn(c).contains("cape/"), "your own png works");
            Files.delete(Config.capes().resolve("My Cape.png"));

            c.runOnClient(m -> { Config.get().cape = "mc:Cherry Blossom"; Config.get().save(); });
            c.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT); rest(c, 30);
            check(c.computeOnClient(m -> m.screen == null), "right shift closes it");
            c.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK)); rest(c, 30); shot(c, "6-in-game");
            check(Files.readString(Config.dir().resolve("config.json")).contains("mc:Cherry Blossom"), "choice is saved");
            c.runOnClient(m -> m.setScreen(new ClosetScreen())); rest(c, 10);
            click(c, "b:Take off", GLFW.GLFW_MOUSE_BUTTON_LEFT);
            check(cape().isEmpty() && !worn(c).contains("capecloset"), "take off gives your own cape back");
            for (int s = 1; s <= 4; s++) { int k = s; c.runOnClient(m -> { m.options.guiScale().set(k); m.resizeDisplay(); }); rest(c, 6); }
            c.runOnClient(m -> m.setScreen(null));
        }
    }
}
