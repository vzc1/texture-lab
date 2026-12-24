package dev.stylevault;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

/** Every known style. */
public final class Library {
    public record Snapshot(Map<Slot, List<Style>> bySlot, Map<String, Style> byId, List<Importer> packs) {
        public int count() { return byId.size(); }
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
                } catch (Exception e) { StyleVault.LOG.warn("Skipping {}: {}", p.getFileName(), e.toString()); }
            }
        }
        Map<String, Style> ids = new HashMap<>();
        by.values().forEach(l -> l.removeIf(s -> ids.putIfAbsent(s.id, s) != null));
        StyleVault.LOG.info("{} styles from {} packs in {} ms", ids.size(), packs.size(), System.currentTimeMillis() - t);
        return new Snapshot(by, ids, packs);
    }

    public static Style selected(Slot s) {
        String id = Config.get().selected.get(s.name());
        Snapshot n = id == null ? null : now();
        return n == null ? null : n.byId.get(id);
    }
}
