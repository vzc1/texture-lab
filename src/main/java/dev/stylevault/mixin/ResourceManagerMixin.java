package dev.stylevault.mixin;

import dev.stylevault.MixPack;
import dev.stylevault.StyleVault;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ReloadableResourceManager.class)
abstract class ResourceManagerMixin {
    @Shadow @Final private PackType type;

    @ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true)
    private List<PackResources> stylevault$addMix(List<PackResources> packs) {
        if (type != PackType.CLIENT_RESOURCES) return packs;
        try {
            MixPack mix = StyleVault.buildPack();
            if (mix.isEmpty()) return packs;
            List<PackResources> out = new ArrayList<>(packs);
            out.add(mix);
            return out;
        } catch (RuntimeException e) {
            StyleVault.LOG.error("Could not build the style mix, loading without it", e);
            return packs;
        }
    }
}
