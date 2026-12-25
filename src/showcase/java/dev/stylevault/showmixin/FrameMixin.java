package dev.stylevault.showmixin;
import dev.stylevault.Showcase;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Minecraft.class)
abstract class FrameMixin {
    @Inject(method = "runTick", at = @At("HEAD")) private void sc$pre(boolean b, CallbackInfo ci) { Showcase.pre(); }
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V")) private void sc$cam(boolean b, CallbackInfo ci) { Showcase.beforeRender(); }
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V", shift = At.Shift.AFTER)) private void sc$post(boolean b, CallbackInfo ci) { Showcase.afterRender(); }
}
