package dev.stylevault;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/** The virtual resource pack made of all selected styles. Always sits on top of the normal packs. */
public final class MixPack implements PackResources {
    private final Map<String, Style.Bytes> files = new TreeMap<>();
    private final Set<String> namespaces = new HashSet<>();

    public static MixPack compile() {
        MixPack m = new MixPack();
        Map<String, String> sel = Config.get().selected;
        if (sel.isEmpty()) return m;
        Library.Snapshot lib = Library.await();
        Set<String> blocks = new HashSet<>(), items = new HashSet<>();
        for (Map.Entry<String, String> e : sel.entrySet()) {
            Style st = e.getKey().startsWith("tex:") ? lib.byId().get(e.getValue()) : null;
            if (st == null) continue;
            m.files.putAll(st.files);
            sprites(st, st.key.startsWith("tex:item/") ? items : blocks);
            for (String t : st.parts) if (t.startsWith("item/")) { m.vanillaFile("items/" + t.substring(5) + ".json"); m.vanillaFile("models/" + t + ".json"); }
        }
        for (Slot s : Slot.values()) {
            Style st = sel.containsKey(s.name()) ? lib.byId().get(sel.get(s.name())) : null;
            if (st == null || s == Slot.SKY) continue;
            m.files.putAll(st.files);
            if (s.models == null) continue;
            boolean block = switch (s.kind) { case BLOCK, GRASS, FIRE -> true; default -> s == Slot.COBWEB; };
            sprites(st, block ? blocks : items);
            m.vanillaModels(s);
        }
        atlas(m, "blocks", blocks);
        atlas(m, "items", items);
        for (String f : m.files.keySet()) m.namespaces.add(f.substring(0, f.indexOf('/')));
        return m;
    }

    /** Textures in unusual folders are only found by the game when the atlas lists them. */
    private static void sprites(Style st, Set<String> atlas) {
        if (st.key.startsWith("tex:") && !st.key.startsWith("tex:item/") && !st.key.startsWith("tex:block/")) return;
        for (String f : st.files.keySet()) {
            int i = f.indexOf("/textures/");
            if (i < 0 || !f.endsWith(".png")) continue;
            String t = f.substring(i + 10, f.length() - 4);
            if (!t.startsWith("block/") && !t.startsWith("item/") && !t.startsWith("entity/") && !t.startsWith("colormap/")) atlas.add(f.substring(0, i) + ":" + t);
        }
    }

    private void vanillaFile(String p) {
        IoSupplier<InputStream> src = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace(p));
        if (src != null) files.putIfAbsent("minecraft/" + p, () -> { try (InputStream in = src.get()) { return in.readAllBytes(); } });
    }

    /** Keeps models of other enabled packs from leaking into a slot that has its own style. */
    private void vanillaModels(Slot s) {
        for (String dir : new String[]{"models/item", "models/block", "items", "blockstates"})
            Minecraft.getInstance().getVanillaPackResources().listResources(PackType.CLIENT_RESOURCES, "minecraft", dir, (id, src) -> {
                String p = id.getPath();
                if (!p.endsWith(".json")) return;
                String n = p.substring(0, p.length() - 5);
                n = n.startsWith("models/") ? n.substring(7) : n.startsWith("items/") ? "item/" + n.substring(6) : "block/" + n.substring(12);
                if (s.models.matcher(n).matches()) files.putIfAbsent("minecraft/" + p, () -> { try (InputStream in = src.get()) { return in.readAllBytes(); } });
            });
    }

    private static void atlas(MixPack m, String name, Set<String> sprites) {
        if (sprites.isEmpty()) return;
        JsonArray a = new JsonArray();
        for (String s : sprites) {
            JsonObject o = new JsonObject();
            o.addProperty("type", "minecraft:single");
            o.addProperty("resource", s);
            a.add(o);
        }
        JsonObject r = new JsonObject();
        r.add("sources", a);
        byte[] b = r.toString().getBytes(StandardCharsets.UTF_8);
        m.files.put("minecraft/atlases/" + name + ".json", () -> b);
    }

    public boolean isEmpty() { return files.isEmpty(); }

    private static IoSupplier<InputStream> supply(String path, Style.Bytes b) {
        return () -> {
            try { return new ByteArrayInputStream(b.get()); }
            catch (IOException e) { throw e; }
            catch (RuntimeException e) { throw new IOException("Texture Lab could not build " + path, e); }
        };
    }

    @Override public IoSupplier<InputStream> getRootResource(String... p) { return null; }

    @Override public IoSupplier<InputStream> getResource(PackType t, Identifier id) {
        String p = id.getNamespace() + "/" + id.getPath();
        Style.Bytes b = t == PackType.CLIENT_RESOURCES ? files.get(p) : null;
        return b == null ? null : supply(p, b);
    }

    @Override public void listResources(PackType t, String ns, String dir, ResourceOutput out) {
        if (t != PackType.CLIENT_RESOURCES) return;
        String pre = ns + "/" + dir + (dir.isEmpty() || dir.endsWith("/") ? "" : "/");
        for (Map.Entry<String, Style.Bytes> e : files.entrySet())
            if (e.getKey().startsWith(pre)) out.accept(Identifier.fromNamespaceAndPath(ns, e.getKey().substring(ns.length() + 1)), supply(e.getKey(), e.getValue()));
    }

    @Override public Set<String> getNamespaces(PackType t) { return t == PackType.CLIENT_RESOURCES ? namespaces : Set.of(); }
    @Override public <T> T getMetadataSection(MetadataSectionType<T> type) { return null; }
    @Override public PackLocationInfo location() { return new PackLocationInfo("stylevault_mix", Component.literal("Texture Lab mix"), PackSource.BUILT_IN, Optional.empty()); }
    @Override public void close() { }
}
