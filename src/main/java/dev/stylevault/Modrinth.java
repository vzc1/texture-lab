package dev.stylevault;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;

/** Searches Modrinth's public list of resource packs and downloads the ones the player picks. */
final class Modrinth {
    record Pack(String id, String slug, String title, String author, long downloads, String icon, int color) { }
    record Page(List<Pack> packs, int total) { }

    static final int PAGE = 20;
    private static final String API = "https://api.modrinth.com/v2/";
    private static final long MAX = 512L << 20;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
    /** Percent done of running downloads, by project. */
    static final Map<String, Integer> RUNNING = new ConcurrentHashMap<>();
    private static final Map<String, Img> ICONS = new ConcurrentHashMap<>();

    static String game() { return SharedConstants.getCurrentVersion().name(); }

    private static HttpRequest.Builder request(String url) {
        FabricLoader l = FabricLoader.getInstance();
        String agent = l.isDevelopmentEnvironment() ? "minecraft-mod-test" : "TextureLab/" + l.getModContainer("stylevault").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", agent);
    }

    private static JsonElement json(String path) throws IOException, InterruptedException {
        HttpResponse<String> r = HTTP.send(request(API + path).build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("Modrinth answered " + r.statusCode());
        return JsonParser.parseString(r.body());
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String str(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null; }

    static Page search(String query, boolean anyVersion, int offset) throws IOException, InterruptedException {
        String facets = "[[\"project_type:resourcepack\"]" + (anyVersion ? "" : ",[\"versions:" + game() + "\"]") + "]";
        JsonObject o = json("search?limit=" + PAGE + "&offset=" + offset + "&query=" + enc(query) + "&facets=" + enc(facets)).getAsJsonObject();
        List<JsonObject> hits = new ArrayList<>();
        o.getAsJsonArray("hits").forEach(h -> hits.add(h.getAsJsonObject()));
        Map<String, String> icons = new HashMap<>();
        if (!hits.isEmpty()) try {
            // The list only has WebP icons, which Java can't read. The projects know the original picture.
            String ids = hits.stream().map(h -> "\"" + str(h, "project_id") + "\"").collect(Collectors.joining(",", "[", "]"));
            for (JsonElement e : json("projects?ids=" + enc(ids)).getAsJsonArray()) icons.put(str(e.getAsJsonObject(), "id"), str(e.getAsJsonObject(), "raw_icon_url"));
        } catch (IOException | RuntimeException e) { StyleVault.LOG.warn("No pack icons: {}", e.toString()); }
        List<Pack> out = new ArrayList<>();
        for (JsonObject h : hits) {
            String id = str(h, "project_id"), c = str(h, "color");
            out.add(new Pack(id, str(h, "slug"), Importer.clean(str(h, "title")), String.valueOf(str(h, "author")), h.get("downloads").getAsLong(), icons.get(id), 0xFF000000 | (c == null ? 0x6A5ACD : Integer.parseInt(c))));
        }
        return new Page(out, o.get("total_hits").getAsInt());
    }

    /** Good PvP packs to start with: project, maker, what it is good for. They download from their makers' own pages. */
    static final String[][] PICKS = {
        {"roQwWt6y", "KhayHank", "Swords, tools, armor, crystals"}, {"kYum4T1S", "CapTommy", "Pink sword and armor"}, {"r1IbSpu7", "CapTommy", "Black and red sword, armor, obsidian"},
        {"hcM7Hdmg", "Renzskeleton", "Purple sword, armor, pearls"}, {"KraPDiLv", "Upwqrd", "Lavender anchor, sword, pickaxe"}, {"hs3gDSlS", "DracoWitDaBeam", "Crystals, glowstone, snow"},
        {"c61ycFgR", "MR_POPCORN_9234", "Totem, obsidian, crystals"}, {"Dah9yFTO", "Scroutop", "Red crystals, blue armor"}, {"ZyP8Tf2u", "yxusuf05", "Everything in black and white"},
        {"hk7hq7I5", "Suds", "Neon outline obsidian and anchor"}, {"tNa7YnOF", "Potatojr2", "Anchors, armor"}, {"6Az463GF", "Potatojr2", "Anchors"},
        {"G1PZf4kK", "sixuii", "Clean crystals and GUI"}, {"sNXMFm93", "Falkeg_VN", "Glowstone, armor"}, {"hrXd9p7e", "O3kar", "Low fire, snow"},
        {"bmXYfnCK", "xGomme", "Low fire"}, {"a62IoXHw", "Void__Q", "Very low fire"}, {"sXPrNn9A", "arox7y", "Purple fire"},
        {"RXi11d74", "peaceful", "Skies: purple, sunset, clouds"}, {"Zrixe2pD", "PandaDEV", "Skies: blue, pink"}};

    static List<Pack> picks() throws IOException, InterruptedException {
        Map<String, JsonObject> got = new HashMap<>();
        String ids = java.util.Arrays.stream(PICKS).map(p -> "\"" + p[0] + "\"").collect(Collectors.joining(",", "[", "]"));
        for (JsonElement e : json("projects?ids=" + enc(ids)).getAsJsonArray()) got.put(str(e.getAsJsonObject(), "id"), e.getAsJsonObject());
        List<Pack> out = new ArrayList<>();
        for (String[] p : PICKS) {
            JsonObject o = got.get(p[0]);
            if (o == null) continue; // its maker took it down
            String c = str(o, "color");
            out.add(new Pack(p[0], str(o, "slug"), Importer.clean(str(o, "title")), p[1], o.get("downloads").getAsLong(), str(o, "raw_icon_url"), 0xFF000000 | (c == null ? 0x6A5ACD : Integer.parseInt(c))));
        }
        return out;
    }
    static String note(String id) { for (String[] p : PICKS) if (p[0].equals(id)) return p[2]; return ""; }

    /** 48 px picture; a transparent dot if there is none that can be read. */
    static Img icon(Pack p) {
        return ICONS.computeIfAbsent(p.icon, u -> {
            try {
                HttpResponse<InputStream> r = HTTP.send(request(cdn(u)).build(), HttpResponse.BodyHandlers.ofInputStream());
                byte[] b;
                try (InputStream in = r.body()) { b = in.readNBytes(4 << 20); }
                try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
                    var readers = ImageIO.getImageReaders(in);
                    if (r.statusCode() != 200 || !readers.hasNext()) return new Img(1, 1);
                    var reader = readers.next();
                    try {
                        reader.setInput(in);
                        if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000L) return new Img(1, 1);
                        BufferedImage i = reader.read(0);
                        // average, so big pictures don't turn grainy
                        Img o = new Img(48, 48);
                        for (int y = 0; y < 48; y++) for (int x = 0; x < 48; x++) {
                            int x0 = x * i.getWidth() / 48, x1 = Math.max(x0 + 1, (x + 1) * i.getWidth() / 48), y0 = y * i.getHeight() / 48, y1 = Math.max(y0 + 1, (y + 1) * i.getHeight() / 48);
                            long a = 0, red = 0, gr = 0, bl = 0; int n = 0;
                            for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++, n++) {
                                int c = i.getRGB(xx, yy), al = c >>> 24;
                                a += al; red += (long) (c >> 16 & 255) * al; gr += (long) (c >> 8 & 255) * al; bl += (long) (c & 255) * al;
                            }
                            if (a > 0) o.set(x, y, (int) (a / n) << 24 | (int) (red / a) << 16 | (int) (gr / a) << 8 | (int) (bl / a));
                        }
                        return o;
                    } finally { reader.dispose(); }
                }
            } catch (IOException | RuntimeException e) { return new Img(1, 1); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return new Img(1, 1); }
        });
    }

    /** Only Modrinth's own file server is ever asked for files. */
    private static String cdn(String url) throws IOException {
        URI u = URI.create(url);
        if (!"https".equals(u.getScheme()) || !"cdn.modrinth.com".equals(u.getHost())) throw new IOException("not a Modrinth file: " + url);
        return url;
    }

    static String safe(String name) throws IOException {
        String n = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).replaceAll("[\\x00-\\x1f<>:\"|?*]", "_");
        if (!n.toLowerCase(java.util.Locale.ROOT).endsWith(".zip") || n.length() < 5 || n.length() > 200) throw new IOException("not a zip: " + name);
        return n;
    }

    /** Downloads the newest file of a pack and puts it into the resource pack folder. */
    static Downloads.Result install(Pack p, boolean anyVersion) throws Exception {
        if (RUNNING.putIfAbsent(p.id, 0) != null) return new Downloads.Result(0, 1, 0);
        Path tmp = null;
        try {
            var list = json("project/" + enc(p.id) + "/version" + (anyVersion ? "" : "?game_versions=" + enc("[\"" + game() + "\"]"))).getAsJsonArray();
            JsonObject file = null;
            for (JsonElement v : list) {
                for (JsonElement f : v.getAsJsonObject().getAsJsonArray("files")) {
                    JsonObject o = f.getAsJsonObject();
                    if (str(o, "filename").toLowerCase(java.util.Locale.ROOT).endsWith(".zip") && (file == null || o.get("primary").getAsBoolean())) file = o;
                }
                if (file != null) break;
            }
            if (file == null) throw new IOException("no zip file");
            long size = file.get("size").getAsLong();
            if (size > MAX) throw new IOException("too big");
            tmp = Files.createTempDirectory("texturelab");
            Path to = tmp.resolve(safe(str(file, "filename")));
            HttpResponse<InputStream> r = HTTP.send(request(cdn(str(file, "url"))).build(), HttpResponse.BodyHandlers.ofInputStream());
            MessageDigest sha = MessageDigest.getInstance("SHA-512");
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(to)) {
                if (r.statusCode() != 200) throw new IOException("Modrinth answered " + r.statusCode());
                byte[] b = new byte[1 << 16];
                long got = 0;
                for (int n; (n = in.read(b)) > 0; ) {
                    if ((got += n) > size) throw new IOException("file is longer than expected");
                    out.write(b, 0, n);
                    sha.update(b, 0, n);
                    RUNNING.put(p.id, (int) (got * 100 / size));
                }
            }
            if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(str(file.getAsJsonObject("hashes"), "sha512"))) throw new IOException("the download is damaged");
            Downloads.Result res = Downloads.add(List.of(to));
            if (res.bad() == 0) synchronized (Config.get()) { Config.get().modrinth.put(p.id, res.name() != null ? res.name() : to.getFileName().toString()); }
            Config.get().save();
            return res;
        } finally {
            RUNNING.remove(p.id);
            if (tmp != null) try (var s = Files.list(tmp)) { for (Path f : s.toList()) Files.deleteIfExists(f); Files.deleteIfExists(tmp); } catch (IOException ignored) { }
        }
    }
}
