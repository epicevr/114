package com.immortaladdon.vangogh.mixin;

import com.immortaladdon.vangogh.VgOrderGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Advertise the painter's own gameplay gate to the optional manager on both sides. */
@Pseudo
@Mixin(targets = "com.immortaladdon.orderguard.content.ContentCapabilityCatalog", remap = false)
abstract class VgOrderGuardCapabilityMixin {

    @Inject(method = "supported(Ljava/lang/String;Lcom/immortaladdon/orderguard/content/ContentCategory;)Z",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void vangogh$supportsEvents(String profession, @Coerce Object category,
                                               CallbackInfoReturnable<Boolean> result) {
        if (category instanceof Enum<?> value && "EVENT".equals(value.name())
                && VgOrderGuard.supportsEvents(profession)) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "noWeapons(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true,
            require = 0, remap = false)
    private static void vangogh$noIndependentWeapons(String profession, CallbackInfoReturnable<Boolean> result) {
        if (VgOrderGuard.PROFESSION.equals(profession)) result.setReturnValue(true);
    }
}
