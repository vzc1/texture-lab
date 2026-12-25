package dev.stylevault;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Splits any resource pack (zip or folder, 1.8 up to now) into one style per slot. */
public final class Importer implements AutoCloseable {
    private static final int MAX_FILE = 48 * 1024 * 1024;
    private static final int FORMAT = 75;
    private static final Map<String, String> RENAMES = new HashMap<>();
    static {
        String[] r = {"item/apple_golden", "item/golden_apple", "item/totem", "item/totem_of_undying", "block/web", "block/cobweb",
            "block/grass_top", "block/grass_block_top", "block/grass_side", "block/grass_block_side", "block/grass_side_overlay", "block/grass_block_side_overlay",
            "block/fire_layer_0", "block/fire_0", "block/fire_layer_1", "block/fire_1", "item/bow_standby", "item/bow", "block/stonebrick", "block/stone_bricks",
            "block/stone_andesite", "block/andesite", "block/stone_diorite", "block/diorite", "block/stone_granite", "block/granite",
            "entity/endercrystal/endercrystal", "entity/end_crystal/end_crystal"};
        for (int i = 0; i < r.length; i += 2) RENAMES.put(r[i], r[i + 1]);
        for (String t : new String[]{"sword", "axe", "pickaxe", "shovel"}) {
            RENAMES.put("item/gold_" + t, "item/golden_" + t);
            RENAMES.put("item/wood_" + t, "item/wooden_" + t);
        }
    }

    public final Path path;
    public final String packName;
    private final ZipFile zip;
    /** Canonical path below assets/ to its reader. */
    private final Map<String, Style.Bytes> files = new TreeMap<>();
    private int format = FORMAT;

    public Importer(Path path) throws IOException {
        this.path = path;
        this.packName = clean(path.getFileName().toString());
        Map<String, Style.Bytes> raw = new HashMap<>();
        if (Files.isDirectory(path)) {
            zip = null;
            try (Stream<Path> s = Files.walk(path, 24)) {
                for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator)
                    raw.put(path.relativize(p).toString().replace('\\', '/'), () -> {
                        if (Files.size(p) > MAX_FILE) throw new IOException("file too large");
                        return Files.readAllBytes(p);
                    });
            }
        } else {
            zip = new ZipFile(path.toFile());
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) raw.put(e.getName().replace('\\', '/'), () -> {
                    try { return read(zip, e); }
                    catch (IllegalStateException closed) {
                        // Minecraft loads some textures late, when a rescan has already closed this pack
                        try (ZipFile again = new ZipFile(path.toFile())) { return read(again, e); }
                    }
                });
            }
        }
        index(raw);
    }

    private static byte[] read(ZipFile z, ZipEntry e) throws IOException {
        ZipEntry now = z.getEntry(e.getName());
        if (now == null) throw new IOException(e.getName() + " is gone");
        try (InputStream in = z.getInputStream(now)) {
            byte[] b = in.readNBytes(MAX_FILE + 1);
            if (b.length > MAX_FILE) throw new IOException("file too large");
            return b;
        }
    }

    @Override public void close() { try { if (zip != null) zip.close(); } catch (IOException ignored) { } }

    static String clean(String n) {
        n = n.replaceAll("(?i)\\.zip$", "").replaceAll("§.", "").replaceAll("[^\\x20-\\x7E\\u00A1-\\u024F]", "").replaceAll("[_]+", " ").replaceAll("^[!\\s\\-.]+", "").replaceAll("\\s+", " ").trim();
        return n.isEmpty() ? "Unnamed pack" : n;
    }

    private void index(Map<String, Style.Bytes> raw) {
        // Some downloads wrap the pack in an extra folder.
        String root = null;
        for (String k : raw.keySet()) {
            String r = k.equals("pack.mcmeta") ? "" : k.endsWith("/pack.mcmeta") ? k.substring(0, k.length() - 11) : null;
            if (r == null && (k.startsWith("assets/") || k.contains("/assets/"))) r = k.startsWith("assets/") ? "" : k.substring(0, k.indexOf("/assets/") + 1);
            if (r != null && (root == null || r.length() < root.length())) root = r;
        }
        if (root == null) return;
        List<String> layers = new ArrayList<>(List.of(root + "assets/"));
        try {
            Style.Bytes m = raw.get(root + "pack.mcmeta");
            if (m != null) {
                JsonObject meta = json(m.get());
                JsonObject pack = meta.getAsJsonObject("pack");
                if (pack != null) {
                    if (pack.has("pack_format")) format = pack.get("pack_format").getAsInt();
                    else if (pack.has("min_format")) format = major(pack.get("min_format"));
                }
                if (meta.has("overlays")) for (JsonElement e : meta.getAsJsonObject("overlays").getAsJsonArray("entries")) {
                    JsonObject o = e.getAsJsonObject();
                    int[] range = range(o);
                    if (range[0] <= FORMAT && FORMAT <= range[1]) layers.add(root + o.get("directory").getAsString() + "/assets/");
                }
            }
        } catch (Exception e) {
            StyleVault.LOG.warn("Odd pack.mcmeta in {}: {}", packName, e.toString());
        }
        for (String layer : layers) for (Map.Entry<String, Style.Bytes> e : raw.entrySet())
            if (e.getKey().startsWith(layer)) {
                String c = canonical(e.getKey().substring(layer.length()));
                if (c != null) files.put(c, e.getValue());
            }
        sliceLegacyGui();
    }

    private static int major(JsonElement e) { return e.isJsonArray() ? e.getAsJsonArray().get(0).getAsInt() : e.getAsInt(); }

    private static int[] range(JsonObject o) {
        if (o.has("min_format") && o.has("max_format")) return new int[]{major(o.get("min_format")), major(o.get("max_format"))};
        JsonElement f = o.get("formats");
        if (f == null) return new int[]{1, 0};
        if (f.isJsonPrimitive()) return new int[]{f.getAsInt(), f.getAsInt()};
        if (f.isJsonArray()) return new int[]{f.getAsJsonArray().get(0).getAsInt(), f.getAsJsonArray().get(1).getAsInt()};
        return new int[]{f.getAsJsonObject().get("min_inclusive").getAsInt(), f.getAsJsonObject().get("max_inclusive").getAsInt()};
    }

    static JsonObject json(byte[] b) {
        String s = new String(b, StandardCharsets.UTF_8);
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        return JsonParser.parseString(s).getAsJsonObject();
    }

    /** Lower-cases and maps old file names to current ones; null when the game could not address the file. */
    private static String canonical(String p) {
        p = p.toLowerCase(Locale.ROOT);
        if (p.startsWith("minecraft/textures/")) {
            String ext = p.endsWith(".png.mcmeta") ? ".png.mcmeta" : p.endsWith(".png") ? ".png" : null;
            if (ext != null) {
                String t = p.substring(19, p.length() - ext.length());
                if (t.startsWith("items/")) t = "item/" + t.substring(6);
                else if (t.startsWith("blocks/")) t = "block/" + t.substring(7);
                else if (t.startsWith("models/armor/") && t.endsWith("_layer_1")) t = "entity/equipment/humanoid/" + t.substring(13, t.length() - 8);
                else if (t.startsWith("models/armor/") && t.endsWith("_layer_2")) t = "entity/equipment/humanoid_leggings/" + t.substring(13, t.length() - 8);
                p = "minecraft/textures/" + RENAMES.getOrDefault(t, legacy(t)) + ext;
            }
        }
        return p.matches("[a-z0-9_.-]+/[a-z0-9_./-]+") ? p : null;
    }

    /** Names from before 1.13 that follow a pattern, like planks_oak or wool_colored_silver. */
    private static String legacy(String t) {
        if (!t.startsWith("block/") && !t.startsWith("item/")) return t;
        String r = t.replaceFirst("^block/(planks|leaves|sapling)_(oak|spruce|birch|jungle|acacia|big_oak)$", "block/$2_$1")
            .replaceFirst("^block/log_(oak|spruce|birch|jungle|acacia|big_oak)(_top)?$", "block/$1_log$2")
            .replaceFirst("^block/wool_colored_(\\w+)$", "block/$1_wool")
            .replaceFirst("^block/hardened_clay_stained_(\\w+)$", "block/$1_terracotta")
            .replaceFirst("^block/glass_(white|orange|magenta|light_blue|yellow|lime|pink|gray|silver|cyan|purple|blue|brown|green|red|black)$", "block/$1_stained_glass")
            .replaceFirst("^item/(beef|porkchop|chicken|mutton|rabbit)_cooked$", "item/cooked_$1")
            .replaceFirst("^item/(beef|porkchop|chicken|mutton|rabbit)_raw$", "item/$1");
        return r.equals(t) ? t : r.replace("/big_oak", "/dark_oak").replace("/silver_", "/light_gray_");
    }

    /** Before 1.20.2 the HUD lived on two shared sheets. */
    private void sliceLegacyGui() {
        String w = "gui/widgets", i = "gui/icons", h = "gui/sprites/hud/";
        slice(w, h + "hotbar", 0, 0, 182, 22);
        slice(w, h + "hotbar_selection", 0, 22, 24, 23);
        slice(w, h + "hotbar_offhand_left", 24, 22, 29, 24);
        slice(w, h + "hotbar_offhand_right", 53, 22, 29, 24);
        slice(i, h + "crosshair", 0, 0, 15, 15);
        slice(i, h + "experience_bar_background", 0, 64, 182, 5);
        slice(i, h + "experience_bar_progress", 0, 69, 182, 5);
        slice(i, h + "heart/container", 16, 0, 9, 9);
        slice(i, h + "heart/container_blinking", 25, 0, 9, 9);
        String[] kinds = {"", "poisoned_", "withered_", "absorbing_"};
        int[] xs = {52, 88, 124, 160};
        for (int k = 0; k < 4; k++) {
            slice(i, h + "heart/" + kinds[k] + "full", xs[k], 0, 9, 9);
            slice(i, h + "heart/" + kinds[k] + "half", xs[k] + 9, 0, 9, 9);
            int blink = k == 3 ? 0 : 18;
            slice(i, h + "heart/" + kinds[k] + "full_blinking", xs[k] + blink, 0, 9, 9);
            slice(i, h + "heart/" + kinds[k] + "half_blinking", xs[k] + blink + 9, 0, 9, 9);
        }
        slice(i, h + "food_empty", 16, 27, 9, 9);
        slice(i, h + "food_full", 52, 27, 9, 9);
        slice(i, h + "food_half", 61, 27, 9, 9);
        slice(i, h + "armor_empty", 16, 9, 9, 9);
        slice(i, h + "armor_half", 25, 9, 9, 9);
        slice(i, h + "armor_full", 34, 9, 9, 9);
    }

    private void slice(String sheet, String target, int x, int y, int w, int h) {
        Style.Bytes src = files.get(Style.tex(sheet));
        if (src != null) files.putIfAbsent(Style.tex(target), () -> Img.decode(src.get()).cropRef(256, 256, x, y, w, h).encode());
    }

    public List<Style> styles() {
        List<Style> out = new ArrayList<>();
        for (Slot s : Slot.values()) {
            if (s == Slot.SKY || s == Slot.OTHER) continue;
            // 1.8 containers have no off-hand slot, so they would not line up.
            if (s == Slot.INVENTORY && format < 3) continue;
            try {
                Style st = new Style("pack:" + path.getFileName() + ":" + s.name(), packName, packName, s);
                collect(s, st.files);
                if (st.files.keySet().stream().anyMatch(k -> k.endsWith(".png"))) out.add(st);
            } catch (Exception e) {
                StyleVault.LOG.warn("Could not read {} from {}: {}", s.label, packName, e.toString());
            }
        }
        skies(out);
        return out;
    }

    private void collect(Slot s, Map<String, Style.Bytes> to) {
        for (String t : s.textures) addTexture("minecraft", t, to);
        if (s.models == null || format < 9) return; // ancient model files rarely load on current versions
        Deque<String> models = new ArrayDeque<>();
        for (String f : files.keySet()) {
            if (!f.endsWith(".json")) continue;
            String base = f.substring(0, f.length() - 5);
            if (base.startsWith("minecraft/models/") && s.models.matcher(base.substring(17)).matches()) models.add("minecraft:" + base.substring(17));
            else if (base.startsWith("minecraft/items/") && s.models.matcher("item/" + base.substring(16)).matches()
                || base.startsWith("minecraft/blockstates/") && s.models.matcher("block/" + base.substring(22)).matches()) {
                try {
                    modelRefs(json(files.get(f).get()), models);
                    to.put(f, files.get(f));
                } catch (Exception ignored) { }
            }
        }
        follow(models, to);
    }

    /** One style per texture (or family, like furnace_front and furnace_top) that has no slot of its own. */
    public List<Style> others(Set<String> vanilla) {
        Map<String, Set<String>> families = new TreeMap<>();
        for (String f : files.keySet()) {
            String t = null;
            if (f.startsWith("minecraft/textures/") && f.endsWith(".png")) t = f.substring(19, f.length() - 4);
            else if (format >= 9 && f.endsWith(".json")) {
                String b = f.substring(0, f.length() - 5);
                if (b.startsWith("minecraft/models/")) t = b.substring(17);
                else if (b.startsWith("minecraft/items/")) t = "item/" + b.substring(16);
                else if (b.startsWith("minecraft/blockstates/")) t = "block/" + b.substring(22);
            }
            if (t != null && vanilla.contains(t) && !Slot.owned(t)) families.computeIfAbsent(family(t), k -> new java.util.TreeSet<>()).add(t);
        }
        List<Style> out = new ArrayList<>();
        families.forEach((fam, parts) -> {
            Style st = new Style("pack:" + path.getFileName() + ":tex:" + fam, packName, packName, Slot.OTHER, "tex:" + fam, List.copyOf(parts));
            Deque<String> models = new ArrayDeque<>();
            for (String t : parts) {
                addTexture("minecraft", t, st.files);
                if (format < 9) continue;
                if (files.containsKey("minecraft/models/" + t + ".json")) models.add("minecraft:" + t);
                String def = t.startsWith("item/") ? "minecraft/items/" + t.substring(5) + ".json" : t.startsWith("block/") ? "minecraft/blockstates/" + t.substring(6) + ".json" : null;
                if (def != null && files.containsKey(def)) try {
                    modelRefs(json(files.get(def).get()), models);
                    st.files.put(def, files.get(def));
                } catch (Exception ignored) { }
            }
            follow(models, st.files);
            if (!st.files.isEmpty()) out.add(st);
        });
        return out;
    }

    private static final java.util.regex.Pattern ENDING = java.util.regex.Pattern.compile(
        "(_(top|bottom|sides?|front|back|end|inner|outer|on|off|lit|open|still|flow|overlay|base|upper|lower|head|foot|tip|frustum|middle|corner|cast|stage|side\\d|stage\\d+|\\d+))+$");

    static String family(String t) {
        return t.startsWith("block/") || t.startsWith("item/") ? ENDING.matcher(t).replaceFirst("") : t;
    }

    /** Adds the given models with their parents and textures, as far as the pack has them. */
    private void follow(Deque<String> models, Map<String, Style.Bytes> to) {
        Set<String> seen = new HashSet<>();
        while (!models.isEmpty()) {
            String m = models.poll();
            if (!seen.add(m)) continue;
            String f = m.replaceFirst(":", "/models/") + ".json";
            Style.Bytes b = files.get(f);
            if (b == null) continue;
            try {
                JsonObject j = json(b.get());
                if (j.has("parent")) models.add(id(j.get("parent").getAsString()));
                if (j.has("textures")) for (Map.Entry<String, JsonElement> e : j.getAsJsonObject("textures").entrySet()) {
                    JsonElement v = e.getValue();
                    String r = v.isJsonPrimitive() ? v.getAsString() : v.isJsonObject() && v.getAsJsonObject().has("sprite") ? v.getAsJsonObject().get("sprite").getAsString() : "#";
                    if (r.startsWith("#")) continue;
                    String[] ns = id(r).split(":", 2);
                    addTexture(ns[0], ns[1], to);
                }
                to.put(f, b);
            } catch (Exception ignored) { }
        }
    }

    private void addTexture(String ns, String t, Map<String, Style.Bytes> to) {
        String p = ns + "/textures/" + t + ".png";
        Style.Bytes b = files.get(p);
        if (b == null) return;
        to.put(p, b);
        Style.Bytes m = files.get(p + ".mcmeta");
        if (m != null) to.put(p + ".mcmeta", m);
    }

    private static String id(String s) { s = s.toLowerCase(Locale.ROOT); return s.indexOf(':') < 0 ? "minecraft:" + s : s; }

    private static void modelRefs(JsonElement e, Deque<String> out) {
        if (e.isJsonArray()) for (JsonElement c : (JsonArray) e) modelRefs(c, out);
        else if (e.isJsonObject()) for (Map.Entry<String, JsonElement> c : e.getAsJsonObject().entrySet()) {
            if ((c.getKey().equals("model") || c.getKey().equals("base")) && c.getValue().isJsonPrimitive()) out.add(id(c.getValue().getAsString()));
            else modelRefs(c.getValue(), out);
        }
    }

    private void skies(List<Style> out) {
        int n = 0;
        Set<Integer> seen = new HashSet<>();
        // OptiFine / MCPatcher layout: one 3x2 sheet per layer
        for (String f : files.keySet()) {
            if (!f.matches("minecraft/(optifine|mcpatcher)/sky/world0/.*\\.png") && !f.matches("(fabricskyboxes|nuit|minecraft)/.*sky.*/.*\\.png")) continue;
            if (f.contains("/textures/environment/")) continue;
            Style.Bytes b = files.get(f);
            int[] size = size(b);
            if (size[0] < 96 || size[0] * 2 != size[1] * 3) continue;
            // The number is part of the saved choice, so skipped sheets still count.
            if (blank(f, b, size) || !seen.add(Arrays.hashCode(data(b)))) { n++; continue; }
            sky(out, n++, face -> Sky.Data.sheet(Sky.solid(Img.decode(b.get()))));
        }
        // FabricSkyBoxes / Nuit: six separate faces
        for (String f : files.keySet()) {
            if (!f.endsWith(".json") || !f.contains("/sky/")) continue;
            try {
                JsonObject t = json(files.get(f).get());
                if (!t.has("textures") || !t.get("textures").isJsonObject()) continue;
                t = t.getAsJsonObject("textures");
                Style.Bytes[] six = new Style.Bytes[6];
                String[] names = {"bottom", "north", "south", "top", "east", "west"};
                boolean ok = true;
                for (int i = 0; i < 6; i++) {
                    six[i] = t.has(names[i]) ? files.get(id(t.get(names[i]).getAsString()).replaceFirst(":", "/")) : null;
                    ok &= six[i] != null;
                }
                if (ok) sky(out, n++, face -> {
                    Img[] im = new Img[6];
                    for (int i = 0; i < 6; i++) im[i] = Img.decode(six[i].get());
                    return Sky.Data.faces(im);
                });
            } catch (Exception ignored) { }
        }
    }

    /** Packs keep star, sun glow and shooting star layers next to the real skies. Alone they are just black or white. */
    private static boolean blank(String f, Style.Bytes b, int[] size) {
        if (f.matches(".*(shootingstar|northstar|sunflare|starfield0?1?)[0-9]?(night)?\\.png") && data(b).length < size[0] * size[1] / 20) return true;
        return size[0] >= 1024 && data(b).length < size[0] * size[1] / 30;
    }

    private static byte[] data(Style.Bytes b) { try { return b.get(); } catch (Exception e) { return new byte[0]; } }

    private void sky(List<Style> out, int n, Style.SkyMaker m) {
        int k = 1;
        for (Style o : out) if (o.slot == Slot.SKY) k++;
        Style s = new Style("pack:" + path.getFileName() + ":SKY:" + n, k == 1 ? packName : packName + " #" + k, packName, Slot.SKY);
        s.sky = m;
        out.add(s);
    }

    private static int[] size(Style.Bytes b) {
        try {
            byte[] d = b.get();
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(d);
            return new int[]{bb.getInt(16), bb.getInt(20)};
        } catch (Exception e) { return new int[]{0, 1}; }
    }
}
