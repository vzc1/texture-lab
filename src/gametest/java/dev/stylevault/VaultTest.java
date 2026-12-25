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
            put(z, a + "optifine/sky/world0/sky2.png", sky.encode()); // same picture again
            put(z, a + "optifine/sky/world0/sky_shootingstar.png", new Img(1536, 1024).encode());
        }
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(d.resolve("Old_1.8_PvP.zip")))) {
            put(z, "pack.mcmeta", s("{\"pack\":{\"pack_format\":1,\"description\":\"x\"}}"));
            String a = "assets/minecraft/textures/";
            put(z, a + "items/diamond_sword.png", solid(32, 32, 0xFF112233));
            put(z, a + "items/apple_golden.png", solid(16, 16, 0xFFABCDEF));
            put(z, a + "models/armor/diamond_layer_1.png", solid(64, 32, 0xFF8844CC));
            Img w = new Img(512, 512); w.rect(0, 0, 364, 44, 0xFF00AAFF);
            put(z, a + "gui/widgets.png", w.encode());
            put(z, a + "blocks/planks_oak.png", solid(16, 16, 0xFF123456));
            put(z, a + "blocks/not_in_the_game.png", solid(16, 16, 0xFF123456));
        }
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(d.resolve("Tinted Full.zip")))) {
            put(z, "pack.mcmeta", s("{\"pack\":{\"min_format\":75,\"max_format\":75,\"description\":\"x\"}}"));
            java.util.List<String> all = new java.util.ArrayList<>(java.util.List.of("block/oak_planks", "block/furnace_front", "block/furnace_top", "block/furnace_side", "block/diamond_ore", "item/cooked_beef", "item/fishing_rod", "entity/creeper/creeper", "particle/heart", "gui/title/minecraft"));
            for (Slot sl : Slot.values()) all.addAll(sl.textures);
            for (String t : all) {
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
        for (Slot sl : Slot.values()) if (sl != Slot.OTHER) check(!Library.now().bySlot().get(sl).isEmpty(), "packs give a style for " + sl);
        java.util.List<String> keys = Library.now().others().stream().map(Library.Group::key).toList();
        check(keys.containsAll(java.util.List.of("tex:block/oak_planks", "tex:block/furnace", "tex:block/diamond_ore", "tex:item/cooked_beef", "tex:entity/creeper/creeper", "tex:particle/heart")), "textures without a category are listed: " + keys);
        check(keys.stream().noneMatch(k -> k.contains("obsidian") || k.contains("not_in_the_game") || k.contains("sword")), "no doubles or unknown files in the list");
        check(Library.now().others().stream().filter(o -> o.key().equals("tex:block/oak_planks")).findFirst().get().styles().size() == 2, "old planks_oak name is understood");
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
            c.runOnClient(m -> { for (String snd : new String[]{"click", "pick", "tab", "hover", "on", "off"}) { var e = m.getSoundManager().getSoundEvent(Identifier.fromNamespaceAndPath("stylevault", snd)); check(e != null && e.getWeight() > 0, "sound " + snd); } });
            page(c, "02-crystal", s -> { });
            // real mouse click on the second cell (Lavender), then a new zip must show up without pressing anything
            click(c, "c:pack:Tinted Full.zip:CRYSTAL");
            c.runOnClient(m -> check("pack:Tinted Full.zip:CRYSTAL".equals(Config.get().selected.get("CRYSTAL")), "clicking a cell selects it, got " + Config.get().selected));
            walk(c);
            { Path rp = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks"); Files.copy(rp.resolve("Old_1.8_PvP.zip"), rp.resolve("Late Download.zip")); };
            for (int i = 0; i < 90; i++) { Thread.sleep(20); c.waitTick(); }
            c.runOnClient(m -> check(Library.now().packs().size() == 4, "new zip detected on its own"));
            addPacks(c);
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
            page(c, "03-settings", VaultScreen::showSettings);
            page(c, "03-other", s -> s.showOther(null));
            c.runOnClient(m -> { for (String k : new String[]{"tex:block/oak_planks", "tex:item/fishing_rod"}) StyleVault.choose(k, Library.await().others().stream().filter(o -> o.key().equals(k)).flatMap(o -> o.styles().stream()).filter(x -> x.name.equals(k.contains("oak") ? "Old 1.8 PvP" : "Tinted Full")).findFirst().orElseThrow()); });
            page(c, "03-other-open", s -> s.showOther("tex:block/oak_planks"));
            c.runOnClient(m -> {
                java.util.List<String> bad = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
                var list = Cosmetics.capes().entrySet().stream().filter(e -> e.getKey().startsWith("mc:")).toList();
                list.parallelStream().forEach(e -> { try { Img i = e.getValue().make(); if (i.w < 64 || i.w != i.h * 2 || java.util.Arrays.stream(i.cropRef(64, 32, 1, 1, 10, 16).px).allMatch(p -> p >>> 24 == 0)) bad.add(e.getKey() + " " + i.w + "x" + i.h); } catch (Exception x) { bad.add(e.getKey() + " " + x); } });
                int[] dg = {0};
                Cosmetics.capes().forEach((cn, mk) -> { if (cn.startsWith("dg:")) try { Img i = mk.make(); if (i.w == 64 && i.h == 32 && i.get(5, 8) >>> 24 == 255) dg[0]++; } catch (Exception x) { bad.add(cn + " " + x); } });
                check(Collection.PEARLS.slots.equals(java.util.List.of(Slot.PEARLS)) && Collection.GLOWSTONE.slots.equals(java.util.List.of(Slot.GLOWSTONE)), "pearls and glowstone have their own page");
                java.util.Set<Slot> paged = java.util.EnumSet.noneOf(Slot.class);
                for (Collection k : Collection.values()) for (Slot sl : k.slots) check(paged.add(sl), sl + " is on one page only");
                check(paged.size() == Slot.values().length, "every section is on a page");
                Style po = find(Slot.POTIONS, "Tinted Full"), sp = find(Slot.SPEARS, "Tinted Full");
                check(po != null && po.id.equals("pack:Tinted Full.zip:POTIONS") && sp != null, "potions and spears have styles, got " + po + " " + sp);
                check(Library.now().others().stream().noneMatch(q -> q.key().contains("potion") && q.key().startsWith("tex:item/")), "potions are not listed twice");
                Library.now().packs().forEach(Importer::close);
                Style late = Library.now().bySlot().get(Slot.CRYSTAL).get(0);
                try { check(late.image(late.slot.textures.get(0)).w > 0, "a closed pack can still be read"); } catch (Exception x) { throw new AssertionError("closed pack: " + x); }
                check(dg[0] == 19, "drawn Dungeons capes load: " + dg[0]);
                check(Cosmetics.groups(Cosmetics.capes().keySet()).values().stream().mapToInt(java.util.List::size).sum() == Cosmetics.capes().size(), "every cape is in exactly one group");
                check(list.size() == 49 && bad.isEmpty(), "official capes load: " + list.size() + ", bad: " + bad);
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
                check(Library.await().bySlot().get(Slot.SKY).stream().filter(q -> q.source.equals("Modern Test")).count() == 1, "blank and repeated sky layers skipped");
                check(Sky.solid(new Img(1, 1)).get(0, 0) == 0xFF78A7FF, "see-through sky gets a blue back");
                check(!StyleVault.dirty(), "selection applied");
                check(pixel("minecraft:textures/block/oak_planks.png") == 0xFF123456, "picked planks are used by the game");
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

    /** Clicks the middle of the n-th thing on screen whose name starts like this. */
    private static void click(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext c, String id, int n, int button) {
        c.waitTick();
        double[] p = c.computeOnClient(m -> { int[] q = ((VaultScreen) m.screen).spot(id, n); double k = m.getWindow().getGuiScale(); return new double[]{q[0] * k, q[1] * k}; });
        c.getInput().setCursorPos(p[0], p[1]);
        c.waitTick();
        c.getInput().pressMouse(button);
        c.waitTick();
    }
    private static void click(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext c, String id) { click(c, id, 0, 0); }

    private static void settle(ClientGameTestContext c, int n) throws Exception { for (int i = 0; i < n; i++) { Thread.sleep(20); c.waitTick(); } }

    /** Add packs window: finds packs in Downloads, adds them with a click, and can't be fooled by other zips. */
    private static void addPacks(ClientGameTestContext c) throws Exception {
        Path rp = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks"), dl = Files.createTempDirectory("downloads"), old = Downloads.dir;
        Path one = dl.resolve("From Browser.zip"), two = dl.resolve("Second Pack.zip");
        Files.copy(rp.resolve("Old_1.8_PvP.zip"), one);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(dl.resolve("homework.zip")))) { put(z, "essay.txt", s("hi")); }
        Files.write(dl.resolve("half.zip"), s("not a zip"));
        Downloads.dir = dl;
        click(c, "b:Add packs");
        try { online(c, rp); } catch (AssertionError e) { throw e; }
        click(c, "l:Other sites");
        c.takeScreenshot("w8-sites");
        click(c, "l:My downloads");
        settle(c, 40);
        check(scanned().size() == 1, "only real packs are found in Downloads");
        Files.copy(rp.resolve("Tinted Full.zip"), two);
        settle(c, 70);
        c.takeScreenshot("w3-add");
        click(c, "b:AddFrom Browser.zip");
        settle(c, 90);
        c.runOnClient(m -> check(Library.now().packs().size() == 5 && Files.exists(rp.resolve("From Browser.zip")), "one click adds a pack, got " + Library.now().packs().size()));
        check(scanned().stream().filter(f -> f.path().equals(one)).allMatch(Downloads.Found::added), "an added pack is marked");
        c.takeScreenshot("w4-added");
        click(c, "b:AddSecond Pack.zip");   // turned up while the window was open
        settle(c, 90);
        c.runOnClient(m -> check(Library.now().packs().size() == 6, "a pack that arrives later can be added too"));
        check(added(java.util.List.of(one)).had() == 1 && added(java.util.List.of(dl.resolve("homework.zip"))).bad() == 1, "doubles and other zips are refused");
        Files.copy(rp.resolve("Tinted Full.zip"), one, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        check(added(java.util.List.of(one)).added() == 1 && Files.exists(rp.resolve("From Browser (2).zip")), "same name but another pack is kept next to the first");
        Path fo = dl.resolve("Folder Pack"); Files.createDirectories(fo.resolve("assets/minecraft/textures/item")); Files.writeString(fo.resolve("pack.mcmeta"), "{}");
        check(added(java.util.List.of(fo)).added() == 1 && Files.exists(rp.resolve("Folder Pack/pack.mcmeta")), "a folder can be added");
        try (var l = Files.list(rp)) { check(l.noneMatch(f -> f.toString().endsWith(".part")), "no half copied files are left"); }
        click(c, "p:");
        for (String n : new String[]{"From Browser.zip", "From Browser (2).zip", "Second Pack.zip"}) Files.delete(rp.resolve(n));
        org.apache.commons.io.FileUtils.deleteDirectory(rp.resolve("Folder Pack").toFile());
        Downloads.dir = old;
        settle(c, 160);
        c.runOnClient(m -> check(Library.now().packs().size() == 4, "removed packs disappear"));
    }

    /** Real search and one real download from Modrinth. */
    private static void online(ClientGameTestContext c, Path rp) throws Exception {
        settle(c, 200);
        c.takeScreenshot("w5-picks");
        java.util.List<Modrinth.Pack> pk = java.util.concurrent.CompletableFuture.supplyAsync(() -> { try { return Modrinth.picks(); } catch (Exception e) { throw new RuntimeException(e); } }).join();
        check(pk.size() == Modrinth.PICKS.length, "every pick still exists: " + pk.size());
        String pick = "b:Add" + pk.get(3).id();   // only made for an older version
        click(c, pick);
        for (int i = 0; i < 40 && !c.computeOnClient(m -> Config.get().modrinth.containsKey(pick.substring(5))); i++) settle(c, 10);
        settle(c, 80);
        String pf = c.computeOnClient(m -> Config.get().modrinth.get(pick.substring(5)));
        check(pf != null && Files.exists(rp.resolve(pf)), "a pick downloads with one click: " + pf);
        Files.delete(rp.resolve(pf));
        settle(c, 160);
        click(c, "l:Modrinth");
        settle(c, 20);
        c.takeScreenshot("w5b-modrinth");
        click(c, "f:Search Modrinth");
        c.getInput().typeChars("pvp swords");
        settle(c, 250);
        c.takeScreenshot("w6-search");
        String key = c.computeOnClient(m -> ((VaultScreen) m.screen).first("b:Add"));
        check(key.length() == 13, "Modrinth search shows packs with an Add button, got " + key);
        click(c, key);
        for (int i = 0; i < 40 && !c.computeOnClient(m -> Config.get().modrinth.containsKey(key.substring(5))); i++) settle(c, 10);
        settle(c, 80);
        c.takeScreenshot("w7-got");
        String f = c.computeOnClient(m -> Config.get().modrinth.get(key.substring(5)));
        check(f != null && Files.exists(rp.resolve(f)), "a Modrinth pack downloads and lands in the pack folder: " + f);
        c.runOnClient(m -> check(Library.now().packs().size() == 5, "and its textures are loaded, packs: " + Library.now().packs().size()));
        c.runOnClient(m -> check(!((VaultScreen) m.screen).has(key), "its button turns into Added"));
        check(Modrinth.safe("../../a:b.zip").equals("a_b.zip"), "file names can't leave the folder");
        Files.delete(rp.resolve(f));
        settle(c, 160);
    }

    private static java.util.List<Downloads.Found> scanned() { return java.util.concurrent.CompletableFuture.supplyAsync(Downloads::scan).join(); }
    private static Downloads.Result added(java.util.List<Path> l) { return java.util.concurrent.CompletableFuture.supplyAsync(() -> Downloads.add(l)).join(); }

    /** Goes through the new pages with the mouse only. */
    private static void walk(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext c) {
        var before = c.computeOnClient(m -> new java.util.LinkedHashMap<>(Config.get().selected));
        c.runOnClient(m -> Config.get().selected.clear());
        click(c, "r:More textures");
        click(c, "c:tex:");
        click(c, "b:< All textures");
        c.runOnClient(m -> check(Config.get().selected.isEmpty(), "opening a texture and going back picks nothing"));
        click(c, "c:tex:");
        click(c, "c:", 1, 0);   // first pack after Vanilla
        var mix = c.computeOnClient(m -> new java.util.LinkedHashMap<>(Config.get().selected));
        c.runOnClient(m -> check(mix.size() == 1 && mix.keySet().iterator().next().startsWith("tex:"), "a texture without a category can be picked with the mouse, got " + mix));
        click(c, "c:", 1, 1);   // right click zooms
        c.takeScreenshot("w1-zoom");
        click(c, "b:Presets");  // anywhere closes the zoom
        c.waitTick();
        click(c, "b:Presets");
        click(c, "f:Name");
        c.getInput().typeChars("Mix");
        c.waitTick();
        click(c, "b:Save current");
        c.runOnClient(m -> check(mix.equals(Config.get().presets.get("Mix")), "preset saved, got " + Config.get().presets));
        click(c, "p:");         // outside the window closes it
        click(c, "b:Presets");
        c.takeScreenshot("w2-presets");
        click(c, "p:");
        click(c, "b:Reset");
        c.runOnClient(m -> check(Config.get().selected.isEmpty(), "Reset clears everything"));
        click(c, "b:Presets");
        click(c, "b:LoadMix");
        c.runOnClient(m -> check(mix.equals(Config.get().selected), "preset loaded, got " + Config.get().selected));
        click(c, "b:Random");
        c.runOnClient(m -> check(Config.get().selected.size() > 10, "Random picks from every page"));
        click(c, "l:Settings");
        click(c, "s:Menu sounds");
        c.runOnClient(m -> check(!Config.get().sounds, "menu sounds can be turned off"));
        click(c, "s:Menu sounds");
        c.runOnClient(m -> { check(Config.get().sounds, "and on again"); Config.get().presets.remove("Mix"); Config.get().selected = before; Config.get().save(); });
        click(c, "l:Themes");
        click(c, "t:3");
        c.runOnClient(m -> check(Config.get().theme == 3, "a theme can be picked"));
        click(c, "t:0");
        click(c, "l:Preview");
        click(c, "l:Packs");
        click(c, "r:Crystal");
    }
}
