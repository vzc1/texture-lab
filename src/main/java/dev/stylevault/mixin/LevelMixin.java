package dev.stylevault.mixin;

import dev.stylevault.Config;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LevelMixin {
    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void stylevault$time(CallbackInfoReturnable<Long> cir) {
        int t = Config.get().time;
        if (t >= 0 && (Object) this instanceof ClientLevel) cir.setReturnValue((long) t);
    }
}
