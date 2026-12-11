package com.immortaladdon.vangogh.mixin;

import com.immortaladdon.vangogh.VgProf;
import com.immortaladdon.vangogh.VgTalents;
import com.immortaladdon.vangogh.VgTeam;
import com.tearhpi.immortal.profession.Profession;
import com.tearhpi.immortal.profession.ProfessionMenu;
import com.tearhpi.immortal.profession.ProfessionService;
import com.tearhpi.immortal.profession.Talent;
import com.tearhpi.uikit.layout.UiRect;
import com.tearhpi.uikit.screen.UiDialog;
import com.tearhpi.uikit.screen.UiMenuScreen;
import com.tearhpi.uikit.widget.UiButton;
import com.tearhpi.uikit.widget.UiWidget;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在已有天赋页为「群星共绘」提供与雷狱一致的能量激活按钮与确认弹窗。 */
@Mixin(targets = "com.tearhpi.immortal.profession.ProfessionOwnedScreen", remap = false)
public abstract class VgTeamOwnedScreenMixin extends UiMenuScreen<ProfessionMenu> {

    @Shadow @Final private Map<Talent, UiWidget> actions;
    @Shadow private List<Talent> entries;

    @Shadow protected abstract void send(int action);
    @Shadow protected abstract boolean takenByOther(Talent talent);

    protected VgTeamOwnedScreenMixin(ProfessionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "layout(Lcom/tearhpi/uikit/layout/UiRect;)V", at = @At("RETURN"))
    private void vangogh$teamButton(UiRect window, CallbackInfo ci) {
        if (menu == null || menu.view == null || menu.readOnly()) {
            return;
        }
        Profession prof = VgProf.PROFESSION;
        Talent talent = VgTalents.STAR_CHORUS;
        if (prof == null || talent == null || entries == null || actions == null) {
            return;
        }
        if (Profession.byId(menu.view.m_128451_("Profession")) != prof) {
            return;
        }
        if (!entries.contains(talent) || actions.containsKey(talent)) {
            return;
        }
        if (ProfessionService.hasSpecial(menu.view, prof)) {
            return;
        }
        boolean reserved = takenByOther(talent);
        int energy = menu.view.m_128451_("Energy");
        Component label = Component.m_237113_(reserved ? "已被启用" : "启用");
        UiButton button = new UiButton(0, 0, label, UiButton.Variant.PRIMARY, UiButton.Size.M,
                () -> openPopover(new UiDialog(this,
                        Component.m_237113_("启用团队天赋 · " + talent.title()),
                        Component.m_237113_("确定消耗 " + VgTeam.COST + " 点天赋能量启用团队天赋「" + talent.title() + "」吗？"),
                        Component.m_237113_("确认启用"),
                        () -> send(VgTeam.ACTION_ENABLE))));
        button.m_93674_(76);
        button.f_93623_ = !reserved && energy >= VgTeam.COST;
        button.f_93624_ = false;
        this.m_142416_(button);
        actions.put(talent, button);
    }
}
