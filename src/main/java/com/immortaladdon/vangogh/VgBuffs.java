package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcEffect;
import com.immortaldlc.api.DlcRegistrar;
import com.tearhpi.immortal.attribute.ModAttributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 4 个自定义效果：色斑 / 自画像 / 时滞 / 涂抹（星河、暖意与干裂画布由自管状态维护）。 */
public final class VgBuffs {

    /** 减益：每层目标受到的伤害 +5%（升级后 +6%），满 8 层引爆，溢层转化为溢彩增伤。 */
    public static DlcEffect PAINT;
    /** 增益：暴击率 +100、暴击伤害 +100%（自画像·1889）。 */
    public static DlcEffect SELF_PORTRAIT;
    /** 减益：移动速度 −30%（星夜降临「时间被抽空」）。 */
    public static DlcEffect TIME_STALL;
    /** 减益：领域「涂抹」（非 Boss -5% 上限并斩杀；Boss 转化为每层 +8% 技能/引爆受伤与 -2% 防御）。 */
    public static DlcEffect SMEAR;

    private VgBuffs() {
    }

    public static void register(DlcRegistrar r) {
        if (PAINT != null) {
            return;
        }
        PAINT = r.effect("paint_mark")
                .title("色斑")
                .description("每层使受到的伤害 +5%（升级后 +6%），满 8 层触发厚涂引爆。")
                .harmful(true)
                .color(0xF2C230)
                .invisible()
                .maxLevel(14)
                .icon("vangogh:textures/mob_effect/paint_mark.png")
                .register();

        SELF_PORTRAIT = r.effect("self_portrait")
                .title("自画像·1889")
                .description("厚涂引爆与技能必定暴击且伤害翻倍。")
                .color(0xF5F1E6)
                .maxLevel(1)
                .undispellable()
                .icon("vangogh:textures/mob_effect/self_portrait.png")
                .attribute(ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE, 100.0,
                        AttributeModifier.Operation.ADDITION)
                .attribute(ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE, 1.0,
                        AttributeModifier.Operation.ADDITION)
                .register();

        TIME_STALL = r.effect("time_stall")
                .title("时滞")
                .description("移动速度 −30%。")
                .harmful(true)
                .color(0x0B1B3A)
                .maxLevel(1)
                .icon("vangogh:textures/mob_effect/time_stall.png")
                .register();

        SMEAR = r.effect("smear")
                .title("涂抹")
                .description("非 Boss 每层 -5% 生命上限并在 10%+1%/层斩杀；Boss 转化为每层 +8% 引爆/技能受伤与 -2% 防御。")
                .harmful(true)
                .color(0x1F3F8F)
                .maxLevel(VgBalance.SMEAR_MAX)
                .icon("vangogh:textures/mob_effect/smear.png")
                .register();
    }
}
