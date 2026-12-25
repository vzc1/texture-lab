package dev.stylevault;

import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/** Reads textures straight out of the player's own game files. */
public final class Vanilla {
    private Vanilla() {}

    public static byte[] bytes(String path) throws IOException {
        IoSupplier<InputStream> s = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace(path));
        if (s == null) throw new IOException("missing vanilla resource " + path);
        try (InputStream in = s.get()) { return in.readAllBytes(); }
    }

    public static Img image(String texture) throws IOException { return Img.decode(bytes("textures/" + texture + ".png")); }
}
