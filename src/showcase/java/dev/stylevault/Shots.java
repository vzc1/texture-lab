package dev.stylevault;
import static dev.stylevault.Showcase.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

final class Shots {
    static final Map<String, String> HERO = new LinkedHashMap<>();
    static { String[] h = {"CRYSTAL","Ice","OBSIDIAN","Lavender","ANCHOR","Blossom","GLOWSTONE","Gold","ARMOR_NETHERITE","Galaxy","ARMOR_DIAMOND","Aqua","SWORDS","Fire & Ice","AXES PICKAXES SHOVELS SPEARS BOWS","Aurora","GAPS","Blossom","PEARLS XP","Rainbow","TOTEM","Ice","HOTBAR INVENTORY","Lavender","HEARTS","Blossom","CROSSHAIR","Ice","FIRE SOUL_FIRE","Galaxy","SKY","Aurora","GRASS","Lavender","DEEPSLATE STONE","Midnight","SNOW","Ice","SHIELD","Galaxy","MACE","Ember","COBWEB","Ice"};
        for (int i = 0; i < h.length; i += 2) HERO.put(h[i], h[i + 1]); }
    static final String[] TEN = {"Lavender","Ember","Ice","Toxic","Blossom","Galaxy","Gold","Rainbow"};

    static void world() {
        cmd("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule fire_spread_radius_around_player 0", "time set 6000", "kill @e[type=!player]",
            "tp @p 0.5 -58 0.5 180 0", "clear @p");
        // stage: raised ring with crystals and anchors around the middle
        cmd("fill -3 -61 -3 3 -61 3 obsidian", "fill -1 -61 -1 1 -61 1 crying_obsidian");
        int[][] p = {{0,-9},{8,-4},{8,5},{0,9},{-8,5},{-8,-4}};
        for (int i = 0; i < 6; i++) { int x = p[i][0], z = p[i][1];
            cmd("fill " + (x-1) + " -60 " + (z-1) + " " + (x+1) + " -60 " + (z+1) + " obsidian", "setblock " + x + " -59 " + z + " obsidian",
                i % 2 == 0 ? "summon end_crystal " + (x + .5) + " -58 " + (z + .5) + " {ShowBottom:0b}" : "setblock " + x + " -58 " + z + " respawn_anchor[charges=4]",
                "setblock " + (x+1) + " -59 " + (z+1) + " glowstone", "setblock " + (x-1) + " -59 " + (z+1) + " deepslate_tiles", "setblock " + (x+1) + " -59 " + (z-1) + " snow_block"); }
        for (int[] q : new int[][]{{22,-26},{-24,-23},{32,8},{-31,12},{3,-34},{-8,33},{23,26},{-26,30},{34,-10}}) cmd("place feature minecraft:cherry " + q[0] + " -60 " + q[1], "place feature minecraft:cherry_bees_005 " + q[0] + " -60 " + q[1]);
        cmd("setblock 5 -61 -7 netherrack", "setblock 5 -60 -7 fire", "setblock -5 -61 -7 netherrack", "setblock -5 -60 -7 fire", "setblock 5 -60 7 cobweb", "setblock -5 -60 7 cobweb");
        // blast pad, far from everything else
        cmd("fill 90 -61 -10 110 -61 10 obsidian", "fill 99 -60 -1 101 -60 1 obsidian", "summon end_crystal 100.5 -59 0.5 {ShowBottom:0b}");
        gear();
    }
    static void gear() {
        cmd("item replace entity @p armor.head with netherite_helmet", "item replace entity @p armor.chest with netherite_chestplate", "item replace entity @p armor.legs with netherite_leggings", "item replace entity @p armor.feet with netherite_boots",
            "item replace entity @p weapon.offhand with totem_of_undying", "item replace entity @p hotbar.0 with netherite_sword", "item replace entity @p hotbar.1 with end_crystal 64", "item replace entity @p hotbar.2 with obsidian 64", "item replace entity @p hotbar.3 with respawn_anchor 64", "item replace entity @p hotbar.4 with glowstone 64", "item replace entity @p hotbar.5 with golden_apple 64", "item replace entity @p hotbar.6 with ender_pearl 16", "item replace entity @p hotbar.7 with experience_bottle 64", "item replace entity @p hotbar.8 with mace");
    }
    static void third(Shot s, double t0, double from, double speed, double pitch, double body) {
        Runnable old = s.setup;
        s.setup = () -> { old.run(); mc().options.setCameraType(CameraType.THIRD_PERSON_BACK); mc().options.hideGui = true; };
        s.t0 = t0;
        s.cam = t -> { pose(.5, -60, .5, from + speed * t, pitch); body(body, body + Math.sin(t) * 12); mc().player.getAbilities().flying = false; mc().player.setOnGround(true); };
    }
    /** Free camera: hidden hud and hand, circling the point (cx,cz). */
    static void orbit(Shot s, double t0, double cx, double cy, double cz, double r, double a0, double speed, double h) {
        s.setup = () -> mc().options.hideGui = true;
        s.t0 = t0;
        s.cam = t -> { double a = Math.toRadians(a0 + speed * t), x = cx + Math.sin(a) * r, z = cz + Math.cos(a) * r, eye = cy + h;
            pose(x, eye - 1.62, z, Math.toDegrees(Math.atan2(-(cx - x), cz - z)), Math.toDegrees(Math.atan2(h, r))); };
    }
    /** A big sword floating over the stage. */
    static void hero(Shot s, double t0) {
        s.settle = 40; s.t0 = t0;
        s.setup = () -> { mc().options.hideGui = true; cmd("summon item_display .5 -56.4 .5 {item:{id:\"minecraft:netherite_sword\",count:1},brightness:{sky:15,block:15},transformation:{left_rotation:[0f,0f,-0.3827f,0.9239f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[3.7f,3.7f,3.7f]}}"); };
        s.cam = t -> { double a = Math.sin(t * 1.25) * .75, r = 5.2, x = .5 + Math.sin(a) * r, z = .5 + Math.cos(a) * r; pose(x, -56.9 - 1.62, z, Math.toDegrees(Math.atan2(x - .5, .5 - z)), -3); };
    }
    static void first(Shot s, double yaw, double pitch, double drift) {
        s.setup = () -> mc().player.getInventory().setSelectedSlot(0);
        s.cam = t -> pose(.5, -60, .5, yaw + drift * t, pitch + Math.sin(t * 1.5) * .8);
    }
    static Shot shot(String n, double l, Map<String, String> look) { Shot s = new Shot(n, l); s.look = look; shots.add(s); return s; }
    static void menu(Shot s, Collection c) { Runnable old = s.setup; s.setup = () -> { old.run(); VaultScreen v = new VaultScreen(); mc().setScreen(v); v.show(c); mouse(960, 560); }; s.settle = 60; }
    static Map<String, String> with(String k, String v) { Map<String, String> m = new LinkedHashMap<>(HERO); m.put(k, v); return m; }
    static double[] p(double... d) { return d; }
    /** Centre of style cell n (0 = Vanilla), in menu units. */
    static double[] cell(double t, int n, int row, double y0) { int w = 640 - 164 - 134, cols = w / 62, cw = (w - 6 * (cols - 1)) / cols, ch = (int) (cw * .82) + 15; int k = n; return new double[]{t, 134 + k % cols * (cw + 6) + cw / 2.0, y0 + (k / cols + row) * (ch + 6) + 22, 1}; }
    static double side(int i) { return 60 + i * Math.max(11, Math.min(17, (360 - 24 - 62 - 6) / 19)) + 7; }

    static void define() {
        // 01 the problem: Minecraft's own pack list
        Shot s = shot("01-list", 4.2, Map.of());
        s.setup = () -> { mc().setScreen(new net.minecraft.client.gui.screens.packs.PackSelectionScreen(mc().getResourcePackRepository(), r -> { }, mc().getResourcePackDirectory(), Component.translatable("resourcePack.title"))); mouse(700, 600); };
        s.settle = 60; s.cam = t -> pose(.5, -60, .5, 200 + t * 3, 5);
        s.frame = t -> { mouse(700 + Math.sin(t * 2) * 40, 600 + Math.cos(t * 3) * 50); if (t > .5 && ((int) (t * 60)) % 5 == 0) mc().screen.mouseScrolled(700 / 4.0, 600 / 4.0, 0, -1); };
        s = shot("02-sword", 1.6, Map.of("SWORDS", "Fire & Ice")); hero(s, 1);
        s = shot("03-sky", 1.4, Map.of("SKY", "Aurora")); orbit(s, 0, .5, -52, .5, 16, 30, 9, -4);
        s = shot("04-boom", 2.2, Map.of("CRYSTAL", "Ember", "SKY", "Galaxy")); orbit(s, 0, 100.5, -57.7, .5, 4.6, 200, 18, .7);
        s.at(1.0, () -> cmd("damage @e[type=end_crystal,x=100,y=-59,z=0,distance=..4,limit=1] 5"));

        s = shot("05-logo", 6.2, HERO); orbit(s, 0, .5, -57.5, .5, 14, 20, 9, 4);

        // menu tour
        s = shot("06-open", 8.2, Map.of("SKY", "Sunset"));
        first(s, 205, 3, 0); s.settle = 60;
        s.at(1.0, () -> { ev = "open"; VaultScreen v = new VaultScreen(); mc().setScreen(v); v.show(Collection.CRYSTAL); mouse(960, 640); });
        path(s, p(0, 320, 215), p(1.9, 66, side(2), 1), p(2.7, 66, side(3), 1), p(3.5, 66, side(4), 1), p(4.3, 66, side(5), 1), p(5.1, 66, side(7), 1), p(5.9, 66, side(9), 1), p(6.7, 66, side(10), 1), p(7.5, 330, 150));
        // pick a mix
        s = shot("07-pick", 8.2, Map.of()); first(s, 205, 3, 0); menu(s, Collection.CRYSTAL);
        path(s, p(0, 320, 215), pc(.6, Slot.CRYSTAL, "Ice", 0), p(1.5, 66, side(4), 1), pc(2.3, Slot.SWORDS, "Fire & Ice", 1), p(3.2, 66, side(3), 1), pc(4.0, Slot.ARMOR_NETHERITE, "Galaxy", 1), p(4.9, 66, side(10), 1), pc(5.7, Slot.SKY, "Aurora", 2), p(6.9, 550, 344, 0), p(8, 550, 344));
        s = shot("08-result", 4.2, HERO); third(s, 0, 150, 32, 6, 0);

        for (int i = 0; i < 8; i++) { s = shot("10-crystal" + i, 1.05, with("CRYSTAL ANCHOR OBSIDIAN", TEN[i])); s.look.keySet().removeAll(List.of("CRYSTAL", "OBSIDIAN", "ANCHOR")); s.look.put("SKY", i % 2 == 0 ? "Midnight" : "Lavender"); orbit(s, i, .5, -57.4, -8.5, 5.2, 0, 16, .9); }
        String[] sw = {"Rainbow","Crimson","Lavender","Emerald","Sunset","Ice","Gold","Fire & Ice"};
        for (int i = 0; i < 8; i++) { s = shot("11-sword" + i, 1.05, with("SWORDS", sw[i])); s.look.put("SKY", new String[]{"Ocean","Sunset"}[i / 4]); hero(s, i); }
        String[] ar = {"Blossom","Ocean","Gold","Galaxy","Mint","Crimson","Snowfall","Aurora"};
        for (int i = 0; i < 8; i++) { s = shot("12-armor" + i, 1.05, with("ARMOR_NETHERITE", ar[i])); s.look.put("SKY", "Sunset"); third(s, i, 130, 22, 4, 0); }
        String[] sk = {"Blossom","Aurora","Fire & Ice","Midnight","Gold","Galaxy","Ember","Sunset","Ice","Lavender","Toxic","Snowfall"};
        for (int i = 0; i < 12; i++) { s = shot("13-sky" + i, 1.05, Map.of("SKY", sk[i], "GRASS", sk[i])); orbit(s, i, .5, -53, .5, 19, -10, 5, -3.2); }
        String[] hu = {"Lavender","Ember","Ice"};
        for (int i = 0; i < 3; i++) { s = shot("14-hud" + i, 2.05, with("HOTBAR INVENTORY", hu[i])); String h = hu[i]; s.look.put("HEARTS", h); s.look.put("TOTEM GAPS PEARLS XP", h); s.look.keySet().removeAll(List.of("GAPS", "TOTEM", "PEARLS XP")); first(s, 205, 3, 4); s.settle = 40;
            Runnable o = s.setup; s.setup = () -> { o.run(); Config.get().clearBackground = true; mouse(1100, 700); cmd("gamemode survival @p"); }; s.at(.7, () -> { ev = "open"; mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)); mc().setScreen(mc().screen); }); }

        // new pack shows up
        s = shot("15-drop", 8.2, Map.of()); first(s, 205, 3, 0);
        s.setup = () -> { Config.get().selected.clear(); hide(true); Library.scan().join(); VaultScreen v = new VaultScreen(); mc().setScreen(v); v.show(Collection.TOOLS); mouse(1000, 900); };
        s.settle = 90;
        int[] k = {0};
        for (double t : new double[]{1.6, 3.0, 4.4}) { int n = k[0]++; s.at(t, () -> { ev = "drop"; mc().screen.onFilesDrop(HIDDEN.subList(n * 4, n * 4 + 4).stream().map(f -> STASH.resolve(f + ".zip")).toList()); }); }
        path(s, p(0, 330, 300), p(1.6, 300, 180), p(2.4, 330, 290), p(3.0, 310, 185), p(3.8, 330, 290), p(4.4, 320, 180), p(6.0, 66, side(0), 1), p(7.0, 330, 170));

        s = shot("16-tools", 10.2, Map.of("CRYSTAL", "Ice")); s.setup = () -> { hide(false); Library.scan().join(); }; first2(s); menu(s, Collection.TOOLS);
        // buttons sit in the footer: PACKSMC, ADD PACKS, PRESETS, RANDOM, RESET
        path(s, p(0, 320, 215), p(1.0, 180, 344, 0), p(1.05, bx(3), 344, 1), p(1.6, bx(3), 344, 1), p(2.1, bx(3), 344, 1), p(3.0, 330, 47, 0), p(5.4, 580, 47, 0), p(5.45, 512 + 60, 47, 1), p(6.0, 560, 90, 1), p(6.5, 560, 109, 1), p(7.0, 560, 128, 1), p(7.5, 560, 147, 1), p(8.0, 560, 70, 1), p(9.0, 330, 180));
        s.at(3.1, () -> click(0));
        String w = "ember"; for (int i = 0; i < w.length(); i++) { String c = "" + w.charAt(i); s.at(3.45 + i * .13, () -> type(c)); }
        s = shot("17-cosm", 4.2, HERO); first2(s); s.settle = 60;
        s.setup = () -> { VaultScreen v = new VaultScreen(); mc().setScreen(v); v.showCosmetics(0); mouse(960, 700); };
        path(s, p(0, 400, 250), p(.5, 335, 92, 1), p(1.0, 393, 92, 1), p(1.5, 335, 165, 1), p(1.9, 298, 56, 1), p(2.3, 335, 82, 1), p(2.7, 452, 82, 1), p(3.1, 351, 56, 1), p(3.5, 452, 82, 1), p(4.1, 452, 92));
        String[][] co = {{"Galaxy","Halo","Sparkles"},{"Sunset","Crown","Cherry"},{"Bolt","Devil Horns","Flames"}};
        for (int i = 0; i < 3; i++) { String[] c = co[i]; s = shot("18-wear" + i, 2.05, HERO); third(s, 0, i % 2 == 0 ? -40 : 220, 40, 8, 0); Runnable o = s.setup; s.settle = 60; s.setup = () -> { o.run(); Config.get().cape = c[0]; Config.get().head = c[1]; Config.get().aura = c[2]; Config.get().rainbow = c[2].equals("Sparkles"); }; }

        ui("u1", v -> v.show(Collection.CRYSTAL)); ui("u2", v -> v.show(Collection.TOOLS)); ui("u3", v -> v.showOther(null)); ui("u4", v -> v.showOther("tex:block/oak_planks")); ui("u5", VaultScreen::showSettings); ui("u6", v -> v.showCosmetics(0)); ui("u7", v -> v.showCosmetics(1)); ui("u8", v -> v.show(Collection.SKY));
        s = shot("19-before", 8.2, Map.of()); orbit(s, 0, .5, -57.5, .5, 15, -30, 10, 3.6);
        s = shot("20-after", 8.2, HERO); orbit(s, 0, .5, -57.5, .5, 15, -30, 10, 3.6);
        s = shot("21-end", 8.2, HERO); orbit(s, 0, .5, -55, .5, 20, 100, 6, 1.5);
    }
    static void ui(String n, java.util.function.Consumer<VaultScreen> f) {
        Shot s = shot(n, .1, HERO); first2(s); s.settle = 60;
        s.setup = () -> { VaultScreen v = new VaultScreen(); mc().setScreen(v); f.accept(v); mouse(800, 420); };
    }
    static void first2(Shot s) { s.cam = t -> pose(.5, -60, .5, 205, 3); }
    static double bx(int i) { String[] n = {"PACKSMC", "ADD PACKS", "PRESETS", "RANDOM", "RESET"}; double x = 10; for (int k = 0; k < i; k++) x += mc().font.width(n[k]) + 17; return x + 20; }
    static double[] pc(double t, Slot s, String pack, int kind) {
        List<Style> l = Library.await().bySlot().get(s); int n = 0; for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(id(s.name(), pack))) n = i + 1;
        return cell(t, n, 0, 66 + (kind == 1 ? 13 : kind == 2 ? 18 : 0));
    }
    static final java.nio.file.Path STASH = OUT.resolve("stash");
    static final List<String> HIDDEN = new ArrayList<>();
    static { for (String n : new String[]{"Lavender","Blossom","Ice","Ocean","Emerald","Gold","Ember","Crimson","Galaxy","Rainbow","Aurora","Fire & Ice"}) HIDDEN.add(DemoPacks.file(n)); }
    static void hide(boolean h) {
        try { java.nio.file.Files.createDirectories(STASH);
            for (String n : HIDDEN) { var a = mc().getResourcePackDirectory().resolve(n + ".zip"); var b = STASH.resolve(n + ".zip");
                if (h) { if (!java.nio.file.Files.exists(b)) java.nio.file.Files.copy(a, b); java.nio.file.Files.deleteIfExists(a); } else if (!java.nio.file.Files.exists(a) && java.nio.file.Files.exists(b)) java.nio.file.Files.copy(b, a); }
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
}
