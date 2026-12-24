package dev.stylevault.mixin;

import dev.stylevault.VaultScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The glass menu needs a frosted world behind it, whatever the blur setting for other menus is. */
@Mixin(Options.class)
public class OptionsMixin {
    @Inject(method = "getMenuBackgroundBlurriness", at = @At("HEAD"), cancellable = true)
    private void stylevault$frost(CallbackInfoReturnable<Integer> r) {
        Minecraft m = Minecraft.getInstance();
        if (m != null && m.screen instanceof VaultScreen) r.setReturnValue(Math.max(8, m.getWindow().getHeight() / 72));
    }
}
