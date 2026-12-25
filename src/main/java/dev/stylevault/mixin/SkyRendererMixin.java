package dev.stylevault.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stylevault.Sky;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void stylevault$sky(int color, CallbackInfo ci) {
        if (Sky.active()) ci.cancel();
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void stylevault$sunrise(PoseStack p, float sunAngle, int color, CallbackInfo ci) {
        if (!Sky.active()) return;
        Sky.render(sunAngle);
        ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void stylevault$bodies(PoseStack p, float a, float b, float c, MoonPhase m, float d, float e, CallbackInfo ci) {
        if (Sky.active()) ci.cancel();
    }

    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void stylevault$dark(CallbackInfo ci) {
        if (Sky.active()) ci.cancel();
    }
}
