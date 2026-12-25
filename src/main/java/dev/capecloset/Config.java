package dev.capecloset;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    /** Empty for your own cape. */
    public String cape = "";
    public Set<String> favorites = new LinkedHashSet<>();
    public boolean sounds = true;

    public static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("capecloset"); }
    /** Put your own 64x32 PNG capes in here. */
    public static Path capes() { return dir().resolve("capes"); }

    public static synchronized Config get() {
        if (instance == null) {
            try {
                Files.createDirectories(capes());
                Path f = dir().resolve("config.json");
                if (Files.exists(f)) instance = GSON.fromJson(Files.readString(f), Config.class);
            } catch (Exception e) { CapeCloset.LOG.warn("Config could not be read, using defaults: {}", e.toString()); }
            if (instance == null) instance = new Config();
            if (instance.cape == null) instance.cape = "";
            if (instance.favorites == null) instance.favorites = new LinkedHashSet<>();
        }
        return instance;
    }

    public synchronized void save() {
        try {
            Path t = dir().resolve("config.json.tmp");
            Files.writeString(t, GSON.toJson(this));
            Files.move(t, dir().resolve("config.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { CapeCloset.LOG.warn("Config could not be saved: {}", e.toString()); }
    }
}
