package dev.stylevault;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

/** Every known style. */
public final class Library {
    public record Snapshot(Map<Slot, List<Style>> bySlot, Map<String, Style> byId, List<Importer> packs, List<Group> others) {
        public int count() { return byId.size() - bySlot.get(Slot.OTHER).size(); }
    }

    /** One texture family outside the fixed slots and every pack that changes it. */
    public record Group(String key, String label, String kind, Style vanilla, List<Style> styles) { }

    private static List<Group> group(List<Style> all, Set<String> vanilla) {
        Map<String, List<Style>> by = new TreeMap<>();
        for (Style s : all) by.computeIfAbsent(s.key, k -> new ArrayList<>()).add(s);
        Map<String, List<String>> parts = new HashMap<>();
        for (String t : new java.util.TreeSet<>(vanilla)) parts.computeIfAbsent("tex:" + Importer.family(t), k -> new ArrayList<>()).add(t);
        List<Group> out = new ArrayList<>();
        by.forEach((k, l) -> {
            String t = k.substring(4), n = t.substring(t.lastIndexOf('/') + 1).replace('_', ' ');
            String kind = switch (t.substring(0, Math.max(0, t.indexOf('/')))) { case "block" -> "Blocks"; case "item" -> "Items"; case "entity" -> "Mobs"; case "gui" -> "Menus"; default -> "Other"; };
            out.add(new Group(k, Character.toUpperCase(n.charAt(0)) + n.substring(1), kind, new Style("vanilla:" + k, "Vanilla", "Minecraft", Slot.OTHER, k, parts.getOrDefault(k, l.get(0).parts)), l));
        });
        out.sort(java.util.Comparator.comparing(Group::label));
        return out;
    }

    /** Every texture name the game itself has, like "block/oak_planks". */
    private static Set<String> vanillaTextures() {
        Set<String> s = new java.util.HashSet<>();
        Minecraft.getInstance().getVanillaPackResources().listResources(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, "minecraft", "textures", (id, in) -> {
            String p = id.getPath();
            if (p.endsWith(".png") && !p.startsWith("textures/font/")) s.add(p.substring(9, p.length() - 4));
        });
        return s;
    }

    private static volatile CompletableFuture<Snapshot> current;

    public static synchronized CompletableFuture<Snapshot> scan() {
        CompletableFuture<Snapshot> old = current;
        CompletableFuture<Snapshot> next = CompletableFuture.supplyAsync(Library::load);
        current = next;
        // Zips of the previous scan stay readable until the new one is ready.
        if (old != null) next.thenRun(() -> old.thenAccept(s -> CompletableFuture.delayedExecutor(30, java.util.concurrent.TimeUnit.SECONDS).execute(() -> s.packs.forEach(Importer::close))));
        return next;
    }

    /** First scan; not before the game knows its own folders. */
    public static synchronized void start() { if (current == null) scan(); }

    /** Waits for the scan; only for loading code. */
    public static Snapshot await() { CompletableFuture<Snapshot> c = current; return (c != null ? c : scan()).join(); }

    public static Snapshot now() { CompletableFuture<Snapshot> c = current; return c != null && c.isDone() && !c.isCompletedExceptionally() ? c.join() : null; }

    /** The game's own pack folder. */
    public static Path resourcePacks() { return Minecraft.getInstance().getResourcePackDirectory(); }

    private static List<Path> dirs() {
        return List.of(resourcePacks(), Config.packs());
    }

    /** Names, sizes and dates of everything in the pack folders; changes when a pack is added, replaced or removed. */
    public static String fingerprint() {
        StringBuilder b = new StringBuilder();
        for (Path d : dirs()) if (Files.isDirectory(d)) try (Stream<Path> s = Files.list(d)) {
            for (Path p : s.sorted().toList()) b.append(p).append('|').append(Files.size(p)).append('|').append(Files.getLastModifiedTime(p).toMillis()).append('\n');
        } catch (Exception e) { b.append(e.getClass()); }
        return b.toString();
    }

    private static Snapshot load() {
        long t = System.currentTimeMillis();
        List<Importer> packs = new ArrayList<>();
        Set<String> vanilla = vanillaTextures();
        Map<Slot, List<Style>> by = new EnumMap<>(Slot.class);
        for (Slot s : Slot.values()) by.put(s, new ArrayList<>());
        for (Path d : dirs()) {
            if (!Files.isDirectory(d)) continue;
            List<Path> list;
            try (Stream<Path> s = Files.list(d)) { list = s.sorted().toList(); } catch (Exception e) { continue; }
            for (Path p : list) {
                if (!Files.isDirectory(p) && !p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
                try {
                    Importer i = new Importer(p);
                    packs.add(i);
                    for (Style s : i.styles()) by.get(s.slot).add(s);
                    by.get(Slot.OTHER).addAll(i.others(vanilla));
                } catch (Exception e) { StyleVault.LOG.warn("Skipping {}: {}", p.getFileName(), e.toString()); }
            }
        }
        Map<String, Style> ids = new HashMap<>();
        by.values().forEach(l -> l.removeIf(s -> ids.putIfAbsent(s.id, s) != null));
        List<Group> others = group(by.get(Slot.OTHER), vanilla);
        StyleVault.LOG.info("{} styles and {} other textures from {} packs in {} ms", ids.size() - by.get(Slot.OTHER).size(), others.size(), packs.size(), System.currentTimeMillis() - t);
        return new Snapshot(by, ids, packs, others);
    }

    public static Style selected(Slot s) { return selected(s.name()); }

    public static Style selected(String key) {
        String id = Config.get().selected.get(key);
        Snapshot n = id == null ? null : now();
        return n == null ? null : n.byId.get(id);
    }
}
