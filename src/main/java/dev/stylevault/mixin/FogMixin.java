package dev.stylevault.mixin;

import dev.stylevault.Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets distant terrain fade into the custom sky instead of the vanilla fog colour. */
@Mixin(FogRenderer.class)
abstract class FogMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
    private void stylevault$fog(Camera camera, float a, ClientLevel level, int b, float c, CallbackInfoReturnable<Vector4f> cir) {
        if (!Sky.active() || camera.getFluidInCamera() != FogType.NONE || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
        var p = Minecraft.getInstance().player;
        if (p != null && (p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS))) return;
        cir.setReturnValue(Sky.fog(cir.getReturnValue().w));
    }
}
