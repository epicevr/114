package com.immortaladdon.vangogh.mixin;

import com.immortaladdon.vangogh.VgNodes;
import com.tearhpi.immortal.mainmap.route.RouteMap;
import com.tearhpi.immortal.mainmap.route.RouteMapSavedData;
import com.tearhpi.immortal.mainmap.route.RouteMapService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 把主世界节点类型交给 DLC（商店节点 → 夜间露天咖啡座）。 */
@Mixin(value = RouteMapService.class, remap = false)
public abstract class VgRouteMapMixin {

    @Inject(method = "enterNode", at = @At("RETURN"), remap = false)
    private static void vangogh$enterNode(MinecraftServer server, RouteMapSavedData data, RouteMap map,
                                          int index, ServerPlayer player, boolean reenter,
                                          CallbackInfoReturnable<String> cir) {
        if (reenter || cir.getReturnValue() != null) {
            return;
        }
        VgNodes.onMainNode(player, map.node(index).type());
    }
}
