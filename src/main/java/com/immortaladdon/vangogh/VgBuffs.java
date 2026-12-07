package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcEffect;
import com.immortaldlc.api.DlcRegistrar;
import com.tearhpi.immortal.attribute.ModAttributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 5 个自定义效果：色斑 / 星河 / 自画像 / 时滞 / 暖意。 */
public final class VgBuffs {

    /** 减益：每层目标受到的伤害 +4%（上限 14 层，实际按职业层数上限使用）。 */
    public static DlcEffect PAINT;
    /** 增益：每层光/暗伤害 +3%。 */
    public static DlcEffect GALAXY;
    /** 增益：暴击率 +100、暴击伤害 +100%（自画像·1889）。 */
    public static DlcEffect SELF_PORTRAIT;
    /** 减益：移动速度 −30%（星夜降临开场「时间被抽空」）。 */
    public static DlcEffect TIME_STALL;
    /** 增益：每层受到伤害 −4%（夜间露天咖啡座的暖意）。 */
    public static DlcEffect WARMTH;
    /** 减益：星夜领域「涂抹」，每层 −10% 生命值上限。 */
    public static DlcEffect SMEAR;

    private VgBuffs() {
    }

    public static void register(DlcRegistrar r) {
        if (PAINT != null) {
            return;
        }
        PAINT = r.effect("paint_mark")
                .title("色斑")
                .description("每层使受到的伤害 +4%。")
                .harmful(true)
                .color(0xF2C230)
                .invisible()
                .maxLevel(14)
                .icon("vangogh:textures/mob_effect/paint_mark.png")
                .attribute(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION, 0.04,
                        AttributeModifier.Operation.ADDITION)
                .register();

        GALAXY = r.effect("galaxy")
                .title("星河")
                .description("每层使光/暗伤害 +3%。")
                .color(0x1F3F8F)
                .maxLevel(6)
                .invisible()
                .icon("vangogh:textures/mob_effect/galaxy.png")
                .attribute(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT, 0.03,
                        AttributeModifier.Operation.MULTIPLY_TOTAL)
                .attribute(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS, 0.03,
                        AttributeModifier.Operation.MULTIPLY_TOTAL)
                .register();

        SELF_PORTRAIT = r.effect("self_portrait")
                .title("自画像·1889")
                .description("引爆必定暴击且伤害翻倍。")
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
                .attribute(() -> net.minecraft.world.entity.ai.attributes.Attributes.f_22279_, -0.30,
                        AttributeModifier.Operation.MULTIPLY_TOTAL)
                .register();

        WARMTH = r.effect("warmth")
                .title("暖意")
                .description("每层受到伤害 −4%。")
                .color(0xF2C230)
                .maxLevel(4)
                .invisible()
                .icon("vangogh:textures/mob_effect/warmth.png")
                .attribute(ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION, -0.04,
                        AttributeModifier.Operation.ADDITION)
                .register();

        // 「涂抹」：星夜领域叠层，每层压低 10% 生命值上限（对 BOSS 不生效，由 VgDomain 过滤）
        SMEAR = r.effect("smear")
                .title("涂抹")
                .description("每层减少 10% 生命值上限；每秒 7% 概率直接清空生命值。")
                .harmful(true)
                .color(0x1F3F8F)
                .maxLevel(8)
                .icon("vangogh:textures/mob_effect/smear.png")
                .attribute(() -> net.minecraft.world.entity.ai.attributes.Attributes.f_22276_, -0.10,
                        AttributeModifier.Operation.MULTIPLY_TOTAL)
                .register();
    }
}
