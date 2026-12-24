package dev.stylevault;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.Identifier;

public class VaultTest implements FabricClientGameTest {
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); System.out.println("CHECK ok: " + what); }
    private static byte[] solid(int w, int h, int c) { return new Img(w, h).fill(c).encode(); }
    private static void put(ZipOutputStream z, String n, byte[] b) throws IOException { z.putNextEntry(new ZipEntry(n)); z.write(b); z.closeEntry(); }
    private static byte[] s(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static final java.util.function.Function<String, Img> VANILLA = t -> { try { return Vanilla.image(t); } catch (IOException e) { throw new RuntimeException(e); } };
    private static void makePacks() throws IOException {
        Path d = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks"); Files.createDirectories(d);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(d.resolve("!§5Modern Test.zip")))) {
            String r = "wrapped folder/";
            put(z, r + "pack.mcmeta", s("{\"pack\":{\"pack_format\":46,\"description\":\"x\"},\"overlays\":{\"entries\":[{\"formats\":[60,99],\"min_format\":60,\"max_format\":99,\"directory\":\"new\"},{\"formats\":[1,20],\"directory\":\"old\"}]}}"));
            String a = r + "assets/minecraft/";
            put(z, a + "textures/item/totem_of_undying.png", solid(16, 16, 0xFFFF0000));
            put(z, r + "new/assets/minecraft/textures/item/totem_of_undying.png", solid(16, 16, 0xFF00FF00));
            put(z, r + "old/assets/minecraft/textures/item/totem_of_undying.png", solid(16, 16, 0xFF0000FF));
            put(z, a + "models/item/mace.json", s("{\"textures\":{\"0\":\"custom:weapons/hammer\"},\"elements\":[{\"from\":[7,0,7],\"to\":[9,10,9],\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"},\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"}}},{\"from\":[3,10,5],\"to\":[13,16,11],\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"},\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"},\"up\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"}}}]}"));
            put(z, r + "assets/custom/textures/weapons/hammer.png", solid(16, 16, 0xFF20E0FF));
            Img sky = new Img(384, 256);
            int[] c = {0xFF603010, 0xFF1030A0, 0xFFE04040, 0xFF40E040, 0xFFE0E040, 0xFFE040E0};
            for (int i = 0; i < 6; i++) sky.rect(i % 3 * 128, i / 3 * 128, 128, 128, c[i]);
            put(z, a + "optifine/sky/world0/sky1.png", sky.encode());
        }
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(d.resolve("Old_1.8_PvP.zip")))) {
            put(z, "pack.mcmeta", s("{\"pack\":{\"pack_format\":1,\"description\":\"x\"}}"));
            String a = "assets/minecraft/textures/";
            put(z, a + "items/diamond_sword.png", solid(32, 32, 0xFF112233));
            put(z, a + "items/apple_golden.png", solid(16, 16, 0xFFABCDEF));
            put(z, a + "models/armor/diamond_layer_1.png", solid(64, 32, 0xFF8844CC));
            Img w = new Img(512, 512); w.rect(0, 0, 364, 44, 0xFF00AAFF);
            put(z, a + "gui/widgets.png", w.encode());
        }
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(d.resolve("Tinted Full.zip")))) {
            put(z, "pack.mcmeta", s("{\"pack\":{\"min_format\":75,\"max_format\":75,\"description\":\"x\"}}"));
            for (Slot sl : Slot.values()) for (String t : sl.textures) {
                Img i;
                try { i = VANILLA.apply(t); } catch (RuntimeException e) { continue; }
                for (int k = 0; k < i.px.length; k++) i.px[k] = Img.mul(i.px[k], 0xFFFF70C0);
                put(z, "assets/minecraft/textures/" + t + ".png", i.encode());
                if (i.h > i.w && i.h % i.w == 0) put(z, "assets/minecraft/textures/" + t + ".png.mcmeta", s("{\"animation\":{}}"));
            }
        }
        Files.write(d.resolve("broken.zip"), s("not a zip"));
    }

    private static int pixel(String tex) throws IOException {
        try (var in = net.minecraft.client.Minecraft.getInstance().getResourceManager().open(Identifier.parse(tex))) { return Img.decode(in.readAllBytes()).get(3, 3); }
    }
    private static Style find(Slot s, String n) { return Library.await().bySlot().get(s).stream().filter(x -> x.name.equals(n)).findFirst().orElseThrow(() -> new AssertionError("no style " + n + " in " + s)); }

    private void page(ClientGameTestContext c, String name, java.util.function.Consumer<VaultScreen> f) {
        c.runOnClient(m -> f.accept((VaultScreen) m.screen));
        c.waitTicks(8);
        for (int i = 0; i < 60; i++) { try { Thread.sleep(25); } catch (InterruptedException e) { } c.waitTick(); }
        c.takeScreenshot(name);
    }

    @Override public void runTest(ClientGameTestContext c) {
        try { run(c); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private void run(ClientGameTestContext c) throws Exception {
        check(java.util.concurrent.CompletableFuture.supplyAsync(() -> Library.await().count()).join() == 0, "no built-in styles without packs");
        java.util.concurrent.CompletableFuture.runAsync(() -> { try { makePacks(); } catch (IOException e) { throw new RuntimeException(e); } }).join();
        Library.scan().join();
        for (Slot sl : Slot.values()) check(!Library.now().bySlot().get(sl).isEmpty(), "packs give a style for " + sl);
        // every style of every slot must decode and preview
        long t0 = System.currentTimeMillis();
        int n = java.util.concurrent.CompletableFuture.supplyAsync(() -> Library.await().byId().values().parallelStream().mapToInt(s -> {
            try {
                if (s.slot != Slot.SKY) for (var f : s.files.entrySet()) { byte[] b = f.getValue().get(); if (f.getKey().endsWith(".png")) Img.decode(b); }
                Preview.render(s, 48);
                return 1;
            } catch (Exception e) { throw new RuntimeException(s.id, e); }
        }).sum()).join();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            Img tex = VANILLA.apply("entity/end_crystal/end_crystal"), one = new Img(256, 256), two = new Img(256, 256);
            for (int i = 0; i < 60; i++) Preview.crystal(tex, two, i);
            Preview.crystal(tex, one, 0); long t1 = System.nanoTime();
            for (int i = 0; i < 60; i++) Preview.crystal(tex, two, 10 + i / 60.0);
            check(!java.util.Arrays.equals(one.px, two.px), "crystal turns, big frame takes " + (System.nanoTime() - t1) / 60 / 1000 + " us");
            for (int i = 0; i < 256; i++) for (int a = 0; a < 120; a += 40) { Preview.crystal(tex, two, a); if (i == 0) for (int k = 0; k < 256; k++) if (two.px[k] != 0 || two.px[255 * 256 + k] != 0 || two.px[k * 256] != 0 || two.px[k * 256 + 255] != 0) throw new AssertionError("crystal is cut off at " + a); if (i > 0) break; }
        }).join();
        System.out.println("CHECK ok: rendered " + n + " styles in " + (System.currentTimeMillis() - t0) + " ms");
        try (TestSingleplayerContext w = c.worldBuilder().create()) {
            w.getClientWorld().waitForChunksRender();
            var srv = w.getServer();
            for (String cmd : new String[]{"time set 1000", "gamerule spawn_mobs false", "kill @e[type=!player]", "tp @p 0.5 -60 0.5 180 8", "gamemode creative @p",
                "fill -4 -60 -6 4 -60 -6 obsidian", "setblock -4 -59 -6 respawn_anchor[charges=4]", "setblock -2 -59 -6 crying_obsidian", "setblock 4 -59 -6 glowstone", "setblock 2 -59 -6 cobweb", "setblock 3 -59 -6 deepslate", "setblock 1 -59 -6 snow_block", "setblock -3 -59 -6 netherrack", "setblock -3 -58 -6 fire", "summon end_crystal 0.5 -59 -5.5",
                "item replace entity @p armor.head with netherite_helmet", "item replace entity @p armor.chest with netherite_chestplate", "item replace entity @p armor.legs with diamond_leggings", "item replace entity @p armor.feet with netherite_boots",
                "item replace entity @p weapon.mainhand with netherite_sword", "item replace entity @p weapon.offhand with totem_of_undying", "give @p mace", "give @p end_crystal 64", "give @p golden_apple 64", "give @p ender_pearl 16", "give @p shield", "give @p diamond_sword"})
                srv.runCommand(cmd);
            c.waitTicks(40);
            c.takeScreenshot("01-before");
            c.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT);
            c.waitForScreen(VaultScreen.class);
            page(c, "02-crystal", s -> { });
            // real mouse click on the second cell (Lavender), then a new zip must show up without pressing anything
            c.getInput().setCursorPos(260, 100);
            c.waitTick();
            c.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
            c.waitTick();
            c.runOnClient(m -> check("pack:Tinted Full.zip:CRYSTAL".equals(Config.get().selected.get("CRYSTAL")), "clicking a cell selects it, got " + Config.get().selected));
            { Path rp = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks"); Files.copy(rp.resolve("Old_1.8_PvP.zip"), rp.resolve("Late Download.zip")); };
            for (int i = 0; i < 90; i++) { Thread.sleep(20); c.waitTick(); }
            c.runOnClient(m -> check(Library.now().packs().size() == 4, "new zip detected on its own"));
            for (Collection k : new Collection[]{Collection.TOOLS, Collection.HUD, Collection.SKY}) page(c, "03-" + k.name().toLowerCase(), s -> s.show(k));
            c.runOnClient(m -> {
                StyleVault.choose(Slot.CRYSTAL, find(Slot.CRYSTAL, "Tinted Full"));
                StyleVault.choose(Slot.OBSIDIAN, find(Slot.OBSIDIAN, "Tinted Full"));
                StyleVault.choose(Slot.ANCHOR, find(Slot.ANCHOR, "Tinted Full"));
                StyleVault.choose(Slot.ARMOR_NETHERITE, find(Slot.ARMOR_NETHERITE, "Tinted Full"));
                StyleVault.choose(Slot.ARMOR_DIAMOND, find(Slot.ARMOR_DIAMOND, "Old 1.8 PvP"));
                StyleVault.choose(Slot.SWORDS, find(Slot.SWORDS, "Tinted Full"));
                StyleVault.choose(Slot.TOTEM, find(Slot.TOTEM, "Modern Test"));
                StyleVault.choose(Slot.MACE, find(Slot.MACE, "Modern Test"));
                StyleVault.choose(Slot.HOTBAR, find(Slot.HOTBAR, "Tinted Full"));
                StyleVault.choose(Slot.HEARTS, find(Slot.HEARTS, "Tinted Full"));
                StyleVault.choose(Slot.COBWEB, find(Slot.COBWEB, "Tinted Full"));
                StyleVault.choose(Slot.FIRE, find(Slot.FIRE, "Tinted Full"));
                StyleVault.choose(Slot.GRASS, find(Slot.GRASS, "Tinted Full"));
                StyleVault.choose(Slot.CROSSHAIR, find(Slot.CROSSHAIR, "Tinted Full"));
                StyleVault.choose(Slot.INVENTORY, find(Slot.INVENTORY, "Tinted Full"));
                StyleVault.choose(Slot.SKY, find(Slot.SKY, "Modern Test"));
                Config.get().cape = "Galaxy"; Config.get().head = "Halo"; Config.get().aura = "Sparkles"; Config.get().clearBackground = true;
            });
            page(c, "04-cosmetics-capes", s -> s.showCosmetics(0));
            page(c, "04-cosmetics-head", s -> { Config.get().head = "Crown"; s.showCosmetics(1); });
            c.setScreen(() -> null);
            c.waitTicks(5);
            c.waitFor(m -> m.getOverlay() == null, 1200);
            c.waitTicks(60);
            w.getClientWorld().waitForChunksRender();
            c.takeScreenshot("05-after");
            c.runOnClient(m -> {
                check(pixel("minecraft:textures/item/totem_of_undying.png") == 0xFF00FF00, "overlay for this version wins");
                check(pixel("minecraft:textures/entity/equipment/humanoid/diamond.png") == 0xFF8844CC, "1.8 armor converted");
                check(pixel("custom:textures/weapons/hammer.png") == 0xFF20E0FF, "custom model texture collected");
                check(Library.await().packs().size() == 4, "broken zip skipped");
                check(find(Slot.HOTBAR, "Old 1.8 PvP").image("gui/sprites/hud/hotbar").w == 364, "HD widgets.png sliced");
                check(find(Slot.GAPS, "Old 1.8 PvP").image("item/golden_apple").get(1, 1) == 0xFFABCDEF, "old gapple renamed");
                check(Sky.active(), "sky active");
                check(!StyleVault.dirty(), "selection applied");
                m.player.getInventory().setSelectedSlot(1);
                m.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            c.waitTicks(30);
            c.takeScreenshot("06-back");
            c.runOnClient(m -> { m.options.setCameraType(CameraType.THIRD_PERSON_FRONT); StyleVault.choose(Slot.SKY, find(Slot.SKY, "Modern Test")); });
            c.waitTicks(60);
            c.takeScreenshot("07-front");
            c.runOnClient(m -> { m.options.setCameraType(CameraType.FIRST_PERSON); m.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(m.player)); m.player.getAbilities().instabuild = false; });
            c.waitTicks(10);
            c.takeScreenshot("08-inventory");
            c.setScreen(() -> null);
        }
    }
}
