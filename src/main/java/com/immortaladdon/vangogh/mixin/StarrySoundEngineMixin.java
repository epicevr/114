package com.immortaladdon.vangogh.mixin;

import com.immortaladdon.vangogh.client.vfx.StarryAtmosphere;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Must be listed in the mixin config's client array, never its common mixins array. */
@OnlyIn(Dist.CLIENT)
@Mixin(value = SoundEngine.class, remap = false)
public abstract class StarrySoundEngineMixin {
    @Inject(method = "m_235257_(FLnet/minecraft/sounds/SoundSource;)F", at = @At("RETURN"),
            cancellable = true, remap = false)
    private void starry$duck(float sourceVolume, SoundSource source, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(cir.getReturnValueF() * StarryAtmosphere.volumeMultiplier(source));
    }
}
