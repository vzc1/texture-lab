package dev.stylevault;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** Finds resource packs in the Downloads folder and copies packs into the game. */
final class Downloads {
    record Found(Path path, String name, long size, long time, boolean added) { }
    /** name: the last file that was added */
    record Result(int added, int had, int bad, String name) { Result(int added, int had, int bad) { this(added, had, bad, null); } }

    static Path dir = Path.of(System.getProperty("user.home", "."), "Downloads");
    /** Zips that were already looked into, by path, size and date. */
    private static final Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

    private static boolean zip(Path p) { return p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"); }

    /** A pack has an assets folder at the top or inside one wrapping folder. */
    static boolean isPack(Path p) {
        try {
            if (Files.isDirectory(p)) return Files.isDirectory(p.resolve("assets"));
            if (!zip(p) || !Files.isRegularFile(p)) return false;
            return KNOWN.computeIfAbsent(p + "|" + Files.size(p) + "|" + Files.getLastModifiedTime(p).toMillis(), k -> {
                try (ZipFile z = new ZipFile(p.toFile())) {
                    return z.stream().anyMatch(e -> e.getName().replace('\\', '/').matches("([^/]+/)?assets/.+"));
                } catch (IOException | RuntimeException e) { return false; }
            });
        } catch (IOException e) { return false; }
    }

    private static Set<String> installed() {
        Set<String> s = new HashSet<>();
        for (Path d : List.of(Library.resourcePacks(), Config.packs())) if (Files.isDirectory(d)) try (Stream<Path> l = Files.list(d)) {
            for (Path p : (Iterable<Path>) l::iterator) if (Files.isRegularFile(p)) s.add(p.getFileName() + "|" + Files.size(p));
        } catch (IOException ignored) { }
        return s;
    }

    /** Files in the resource pack folder. */
    static Set<String> names() {
        Set<String> s = new HashSet<>();
        if (Files.isDirectory(Library.resourcePacks())) try (Stream<Path> l = Files.list(Library.resourcePacks())) { l.forEach(p -> s.add(p.getFileName().toString())); } catch (IOException ignored) { }
        return s;
    }

    /** Packs in the Downloads folder, newest first. */
    static List<Found> scan() {
        List<Found> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        Set<String> have = installed();
        try (Stream<Path> l = Files.list(dir)) {
            for (Path p : (Iterable<Path>) l::iterator) try {
                if (!zip(p) || !isPack(p)) continue;
                long size = Files.size(p);
                out.add(new Found(p, Importer.clean(p.getFileName().toString()), size, Files.getLastModifiedTime(p).toMillis(), have.contains(p.getFileName() + "|" + size)));
            } catch (IOException gone) { }
        } catch (IOException e) { StyleVault.LOG.warn("Could not look into {}: {}", dir, e.toString()); }
        out.sort(Comparator.comparingLong(Found::time).reversed());
        return out;
    }

    /** Copies packs into the resource pack folder. Never replaces one that is already there. */
    static Result add(List<Path> files) {
        int n = 0, had = 0, bad = 0;
        String last = null;
        for (Path p : files) try {
            if (!isPack(p)) { bad++; continue; }
            Path into = Library.resourcePacks();
            Files.createDirectories(into);
            if (p.toAbsolutePath().startsWith(into.toAbsolutePath())) { had++; continue; }
            boolean folder = Files.isDirectory(p);
            String name = p.getFileName().toString();
            if (folder ? Files.exists(into.resolve(name)) : installed().contains(name + "|" + Files.size(p))) { had++; continue; }
            Path to = into.resolve(name);
            for (int i = 2; Files.exists(to); i++) to = into.resolve(name.substring(0, name.length() - 4) + " (" + i + ").zip");
            if (folder) copyFolder(p, to);
            else {
                Path part = into.resolve(to.getFileName() + ".part");
                try { Files.copy(p, part, StandardCopyOption.REPLACE_EXISTING); Files.move(part, to); }
                finally { Files.deleteIfExists(part); }
            }
            n++;
            last = to.getFileName().toString();
        } catch (Exception e) { bad++; StyleVault.LOG.warn("Could not add {}: {}", p, e.toString()); }
        return new Result(n, had, bad, last);
    }

    private static void copyFolder(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from, 24)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                Path t = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t);
            }
        }
    }

    /** The computer's own file window. Blocks until it is closed, so never call it on the game thread. */
    static List<Path> browse() {
        try (MemoryStack s = MemoryStack.stackPush()) {
            PointerBuffer f = s.mallocPointer(1);
            f.put(s.UTF8("*.zip")).flip();
            String r = TinyFileDialogs.tinyfd_openFileDialog("Pick texture packs", dir + java.io.File.separator, f, "Texture packs (.zip)", true);
            List<Path> out = new ArrayList<>();
            if (r != null) for (String p : r.split("\\|")) if (!p.isBlank()) out.add(Path.of(p));
            return out;
        }
    }
}
