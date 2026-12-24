package dev.stylevault;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
/** Writes the resource packs used in the footage: recolours of the vanilla textures, made for this video. */
final class DemoPacks {
    static final String[] SKIES = {"Lavender Haze","Cherry Sunset","Frost","Clear Blue","Cloudy Sea","Mint Morning","Moonlit","Toxic Storm","Golden Hour","Emberfall","Crimson Dusk","Daydream","Galaxy","Starry Night","Void","Overcast","Red Synth","Spectral","Violet Aurora","Retro Wave","Aurora","Blue Desert"};
    static final String[] NAMES = {"Lavender","Blossom","Ice","Ocean","Aqua","Mint","Emerald","Toxic","Gold","Ember","Crimson","Rose Gold","Galaxy","Midnight","Blackout","Snowfall","Rainbow","Sunset","Cotton Candy","Fire & Ice","Aurora"};
    static final String[] SFX = {" 16x"," PvP"," Pack"," Overlay"," V2"," Private"," Edit"};
    static String file(String n) { int i = Arrays.asList(NAMES).indexOf(n); return n + SFX[i % SFX.length]; }
    static Style pick(Slot s, List<Style> l, String n, int i) {
        boolean few = List.of("Lavender","Blossom","Ice","Ember","Galaxy","Snowfall").contains(n);
        List<String> want = new ArrayList<>();
        switch (s) {
            case SKY -> want.add(SKIES[i]);
            case CROSSHAIR -> want.add(l.get(i % l.size()).name);
            case FIRE -> want.add(i % 2 == 0 ? "Low " + n : n);
            case SWORDS -> { if (few && i % 2 == 0) want.add("Short " + n); }
            case COBWEB -> want.add(n + " outline");
            case HOTBAR -> want.add(n + " clear");
            case INVENTORY -> want.add(n + " glass");
            case OBSIDIAN, GLOWSTONE -> want.add(n + " outline");
            default -> { }
        }
        want.add(n); want.add("Lavender");
        if (s == Slot.SKY || s == Slot.CROSSHAIR || true) for (String w : want) for (Style st : l) if (st.name.equals(w)) return st;
        return null;
    }
    static void write(Path dir) throws Exception {
        Files.createDirectories(dir);
        Map<Slot, List<Style>> all = new EnumMap<>(Slot.class);
        for (Slot s : Slot.values()) all.put(s, Generator.styles(s));
        java.util.stream.IntStream.range(0, NAMES.length).parallel().forEach(i -> { try {
            Path p = dir.resolve(file(NAMES[i]) + ".zip");
            if (Files.exists(p)) return;
            Path tmp = dir.resolveSibling("tmp" + i + "-" + ProcessHandle.current().pid());
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(tmp))) {
                Set<String> done = new HashSet<>();
                String[] more = "block/oak_planks block/birch_planks block/spruce_planks block/bookshelf block/bricks block/diamond_ore block/deepslate_diamond_ore block/iron_ore block/gold_ore block/coal_ore block/redstone_ore block/emerald_ore block/furnace_front block/furnace_side block/furnace_top block/crafting_table_front block/crafting_table_side block/crafting_table_top block/tnt_side block/tnt_top block/oak_log block/oak_log_top block/hay_block_side block/hay_block_top block/glass block/lantern block/torch block/netherrack block/quartz_block_side block/white_wool block/red_wool block/sand block/gravel block/end_stone block/purpur_block block/sea_lantern block/anvil block/anvil_top item/cooked_beef item/bread item/apple item/golden_carrot item/fishing_rod item/diamond item/emerald item/netherite_ingot item/iron_ingot item/gold_ingot item/arrow item/water_bucket item/lava_bucket item/bucket item/flint_and_steel item/elytra item/firework_rocket item/stick item/book item/enchanted_book item/potion item/splash_potion item/trident entity/creeper/creeper entity/zombie/zombie entity/skeleton/skeleton entity/enderman/enderman entity/spider/spider particle/heart particle/critical_hit particle/flame gui/title/minecraft environment/rain environment/snow mob_effect/speed mob_effect/strength".split(" ");
                for (String t : more) if ((t.hashCode() * 31 + i * 7) % 3 != 0) try { final int fi = i; put(z, "assets/minecraft/textures/" + t + ".png", Generator.tint(Vanilla.image(t), Generator.spot(Arrays.stream(Generator.PALS).filter(q -> q.name().equals(NAMES[fi])).findFirst().orElse(Generator.PALS[0])), Slot.SNOW, t).encode()); } catch (IOException e) { }
                put(z, "pack.mcmeta", ("{\"pack\":{\"min_format\":75,\"max_format\":75,\"description\":\"Demo pack\"}}").getBytes());
                for (Slot s : Slot.values()) {
                    Style st = pick(s, all.get(s), NAMES[i], i);
                    if (st == null) continue;
                    if (s == Slot.SKY) { put(z, "assets/minecraft/optifine/sky/world0/sky1.png", st.sky.make(512).sheet().encode()); continue; }
                    if (s == Slot.TOTEM) put(z, "pack.png", scale(st.image("item/totem_of_undying"), 64).encode());
                    for (var f : st.files.entrySet()) if (done.add(f.getKey())) put(z, "assets/" + f.getKey(), f.getValue().get());
                }
            }
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { throw new RuntimeException(e); } });
    }
    static Img scale(Img i, int n) { Img o = new Img(n, n); o.draw(i, 0, 0, n, n); return o; }
    static void put(ZipOutputStream z, String n, byte[] b) throws Exception { z.putNextEntry(new ZipEntry(n)); z.write(b); z.closeEntry(); }
}
