package dev.stylevault;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    /** Slot name to style id. */
    /** Picks from versions that sorted some textures differently. */
    private static void moved(Map<String, String> m) {
        m.remove("CRYING");
        for (String t : new String[]{"tex:item/potion", "tex:item/splash_potion", "tex:item/lingering_potion", "tex:item/potion_overlay"}) {
            String id = m.remove(t);
            if (id != null) m.putIfAbsent("POTIONS", id.replace(":" + t, ":POTIONS"));
        }
    }

    public Map<String, String> selected = new LinkedHashMap<>();
    public Set<String> favorites = new LinkedHashSet<>();
    public Map<String, Map<String, String>> presets = new LinkedHashMap<>();
    /** Modrinth project to the file it was saved as. */
    public Map<String, String> modrinth = new LinkedHashMap<>();
    public int theme = 0;
    public boolean sounds = true;
    public boolean clearBackground, rotateSky, dimSky;
    /** -1 follows the server. */
    public int time = -1;
    public String cape = "", head = "", aura = "";
    public int color = 0;
    public boolean rainbow;

    public static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("stylevault"); }
    public static Path packs() { return dir().resolve("packs"); }
    public static Path capes() { return dir().resolve("capes"); }

    public static synchronized Config get() {
        if (instance == null) {
            try {
                Files.createDirectories(packs());
                Files.createDirectories(capes());
                Path f = dir().resolve("config.json");
                if (Files.exists(f)) instance = GSON.fromJson(Files.readString(f), Config.class);
            } catch (Exception e) { StyleVault.LOG.warn("Config could not be read, using defaults: {}", e.toString()); }
            if (instance == null) instance = new Config();
            if (instance.selected == null) instance.selected = new LinkedHashMap<>();
            if (instance.favorites == null) instance.favorites = new LinkedHashSet<>();
            if (instance.modrinth == null) instance.modrinth = new LinkedHashMap<>();
            if (instance.presets == null) instance.presets = new LinkedHashMap<>();
            // styles that shipped with 1.0.0 are gone
            instance.selected.values().removeIf(v -> v.startsWith("gen:"));
            moved(instance.selected);
            instance.presets.values().forEach(Config::moved);
            instance.favorites.removeIf(v -> v.startsWith("gen:"));
            instance.presets.values().forEach(p -> p.values().removeIf(v -> v.startsWith("gen:")));
        }
        return instance;
    }

    public synchronized void save() {
        try {
            Path t = dir().resolve("config.json.tmp");
            Files.writeString(t, GSON.toJson(this));
            Files.move(t, dir().resolve("config.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { StyleVault.LOG.warn("Config could not be saved: {}", e.toString()); }
    }
}
