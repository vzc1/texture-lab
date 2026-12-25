package dev.stylevault;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A look for one slot. Files are produced on demand, keyed by path below assets/ ("minecraft/textures/item/mace.png"). */
public final class Style {
    public interface Bytes { byte[] get() throws IOException; }
    public interface SkyMaker { Sky.Data make(int faceSize) throws IOException; }

    public final String id, name, source;
    public final Slot slot;
    public final Map<String, Bytes> files = new LinkedHashMap<>();
    public SkyMaker sky;
    /** What this style is saved under: the slot name, or "tex:block/oak_planks" for single textures. */
    public final String key;
    /** Textures to look at first when drawing the preview. */
    public final List<String> parts;

    public Style(String id, String name, String source, Slot slot) {
        this(id, name, source, slot, slot.name(), slot.textures);
    }

    public Style(String id, String name, String source, Slot slot, String key, List<String> parts) {
        this.id = id; this.name = name; this.source = source; this.slot = slot; this.key = key; this.parts = parts;
    }

    /** Stand-in used to draw the default look. */
    public static Style vanilla(Slot s) { return new Style("vanilla:" + s.name(), "Vanilla", "Minecraft", s); }

    public static String tex(String t) { return "minecraft/textures/" + t + ".png"; }

    /** Texture of this style, falling back to vanilla. */
    public Img image(String texture) throws IOException {
        Bytes b = files.get(tex(texture));
        return b != null ? Img.decode(b.get()) : Vanilla.image(texture);
    }

    public boolean has(String texture) { return files.containsKey(tex(texture)); }
}
