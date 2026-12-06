package com.immortaladdon.vangogh;

import com.tearhpi.immortal.mainmap.MainMapNodeType;
import net.minecraft.server.level.ServerPlayer;

/** 节点进入分发（商店 → 夜间露天咖啡座）。 */
public final class VgNodes {

    private VgNodes() {
    }

    public static void onMainNode(ServerPlayer player, MainMapNodeType type) {
        if (player == null || type == null) {
            return;
        }
        try {
            if (type == MainMapNodeType.SHOP) {
                VgEvents.onShopNode(player);
            }
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] 节点处理异常", t);
        }
    }
}
