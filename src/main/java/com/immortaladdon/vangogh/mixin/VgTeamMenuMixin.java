package com.immortaladdon.vangogh.mixin;

import com.immortaladdon.vangogh.VgTeam;
import com.tearhpi.immortal.profession.ProfessionMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 处理「群星共绘」团队天赋的能量激活按钮事件（对齐雷狱 DlcTeamMenuMixin）。 */
@Mixin(value = ProfessionMenu.class, remap = false)
public abstract class VgTeamMenuMixin {

    @Shadow @Final private ServerPlayer owner;

    @Inject(method = "m_6366_", at = @At("HEAD"), cancellable = true)
    private void vangogh$activateTeamTalent(Player player, int action, CallbackInfoReturnable<Boolean> cir) {
        if (action != VgTeam.ACTION_ENABLE) {
            return;
        }
        ProfessionMenu menu = (ProfessionMenu) (Object) this;
        if (player instanceof ServerPlayer serverPlayer && serverPlayer == owner && player.f_36096_ == menu
                && !menu.readOnly() && !menu.selection() && !menu.card() && menu.m_6875_(player)) {
            cir.setReturnValue(VgTeam.activate(serverPlayer));
        } else {
            cir.setReturnValue(false);
        }
    }
}
