package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcPlayerData;
import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.api.DlcProfession;
import com.tearhpi.immortal.profession.Profession;
import com.tearhpi.immortal.profession.ProfessionSavedData;
import com.tearhpi.immortal.profession.ProfessionService;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/** 职业「星夜画师」与资源「颜料」。 */
public final class VgProf {

    public static final String NS = VangoghDLC.NS;
    public static final String PATH = "starry_painter";
    public static final String TITLE = "星夜画师";
    public static final String ICON = "vangogh_profession";
    public static final int COLOR = 0xFFF2C230;

    public static final int PIGMENT_BASE_MAX = 100;
    public static final int YELLOW_THRESHOLD = 60;
    private static final String KEY_PIGMENT = "vangogh.pigment";

    static final String PASSIVE =
            "近战命中时为目标叠加 1 层「色斑」（暴击额外 +1），最多 8 层，持续 10s；每层使目标受到的伤害 +4%。\n"
                    + "色斑满层时，下一次命中触发「厚涂引爆」：造成 480% 攻击力的伤害，元素随当前色调"
                    + "（颜料 <60 为暗「星夜」，≥60 为光「向日葵」）；暗色调对 4 格内敌人溅射 50%，"
                    + "光色调伤害 +40% 并回复 3% 生命。引爆后清空层数，内置冷却 1.5s。";
    static final String PASSIVE_UPGRADED =
            "近战命中时叠加 2 层「色斑」（暴击额外 +1），最多 12 层，持续 12s；每层使目标受到的伤害 +4%。\n"
                    + "色斑满层时，下一次命中触发「厚涂引爆」：造成 620% 攻击力的伤害；暗色调溅射 5 格，"
                    + "光色调伤害 +50% 并回复 4% 生命。引爆后获得 6 点颜料，内置冷却 1.2s。";

    public static DlcProfession DLC;
    public static Profession PROFESSION;

    private VgProf() {
    }

    public static void register(DlcRegistrar r) {
        if (DLC != null) {
            return;
        }
        DLC = r.profession(PATH)
                .title(TITLE)
                .icon(ICON)
                .color(COLOR)
                .passive(PASSIVE)
                .passiveUpgraded(PASSIVE_UPGRADED)
                .skill(new VgSkill())
                .register();
        PROFESSION = DLC.handle();
        VangoghDLC.LOGGER.info("[Vangogh] 注册职业 {} ordinal={}", TITLE,
                PROFESSION == null ? -1 : PROFESSION.ordinal());
    }

    public static boolean registered() {
        return PROFESSION != null;
    }

    public static boolean matches(@Nullable Profession profession) {
        return profession != null && profession == PROFESSION;
    }

    public static boolean is(@Nullable ServerPlayer player) {
        return player != null && matches(ProfessionService.profession(player));
    }

    static boolean active(@Nullable ServerPlayer player) {
        return VgOrderGuard.eventsEnabled() && is(player);
    }

    public static boolean upgraded(ServerPlayer player) {
        try {
            return ProfessionSavedData.get(player.m_20194_()).upgraded();
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------ 颜料

    public static int pigment(ServerPlayer player) {
        return Math.min(pigmentMax(player), Math.max(0, DlcPlayerData.number(player, KEY_PIGMENT)));
    }

    public static int pigmentMax(ServerPlayer player) {
        int max = PIGMENT_BASE_MAX;
        if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
            max += 30;
        }
        return max;
    }

    public static void setPigment(ServerPlayer player, int value) {
        int clamped = Math.max(0, Math.min(pigmentMax(player), value));
        if (DlcPlayerData.number(player, KEY_PIGMENT) != clamped) {
            DlcPlayerData.setNumber(player, KEY_PIGMENT, clamped);
            VgNetwork.sync(player);
        }
    }

    public static void addPigment(ServerPlayer player, int delta) {
        setPigment(player, pigment(player) + delta);
    }

    /** 当前色调：颜料达到阈值即「向日葵」（光），否则「星夜」（暗）。 */
    public static boolean yellow(ServerPlayer player) {
        return pigment(player) >= YELLOW_THRESHOLD;
    }
}
