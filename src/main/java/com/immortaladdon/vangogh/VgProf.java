package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcPlayerData;
import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.api.DlcProfession;
import com.tearhpi.immortal.profession.Profession;
import com.tearhpi.immortal.profession.ProfessionSavedData;
import com.tearhpi.immortal.profession.ProfessionService;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/** 职业「星夜画师」与资源「颜料」（含 45/60 色调迟滞与向日葵领域锁光）。 */
public final class VgProf {

    public static final String NS = VangoghDLC.NS;
    public static final String PATH = "starry_painter";
    public static final String TITLE = "星夜画师";
    public static final String ICON = "vangogh_profession";
    public static final int COLOR = 0xFFF2C230;

    public static final int PIGMENT_BASE_MAX = VgBalance.PIGMENT_BASE_MAX;
    public static final int YELLOW_THRESHOLD = VgBalance.PIGMENT_YELLOW_ENTER;
    private static final String KEY_PIGMENT = "vangogh.pigment";

    static final String PASSIVE =
            "双色共鸣：无属性近战转为当前色调元素（星夜=暗 / 向日葵=光），所有光/暗伤害结算取两者最高倍率。\n"
                    + "命中敌人叠加「色斑」（近战 1 层、非近战 1 层/0.2s、暴击 +1），最多 8 层，持续 10s；每层使目标受伤 +5%。\n"
                    + "满 8 层触发「厚涂引爆」（单目标冷却 0.6s，继承 60% 武器突破）：造成 550% 攻击力伤害并留下 6s「干裂画布」（+20% 受伤且下次叠层 +1）。\n"
                    + "星夜（暗）：5 格溅射 65% 并叠 +3 层，叠满触发连锁引爆；向日葵（光，颜料 ≥60 进入 / <45 回落）：伤害 ×1.45、无视 30% 防御并回 4% 生命（过量转护盾）。\n"
                    + "近战 +5 / 暴击 +4 / 引爆 +10 / 击杀 +12 / 进战 +30 颜料，战斗中不衰减。";
    static final String PASSIVE_UPGRADED =
            "双色共鸣：无属性近战转为当前色调元素，光/暗伤害统一取两者最高倍率。\n"
                    + "近战命中叠加 2 层「色斑」（非近战 1 层/0.2s、暴击 +1），上限保持 8 层，持续 12s；每层使目标受伤 +6%（满 +48%）。\n"
                    + "满 8 层触发「厚涂·重涂」引爆（单目标冷却 0.4s，每溢出 1 层伤害 +18%）：造成 750% 攻击力伤害并留下 6s「干裂画布」（+24% 受伤且下次叠层 +1）。\n"
                    + "星夜（暗）：6 格溅射 65% 并叠 +3 层连锁引爆；向日葵（光）：伤害 ×1.55、无视 30% 防御并回 5% 生命（过量转护盾）。";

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

    // ------------------------------------------------------------ 颜料与色调

    public static int pigment(ServerPlayer player) {
        return Math.min(pigmentMax(player), Math.max(0, DlcPlayerData.number(player, KEY_PIGMENT)));
    }

    public static int pigmentMax(ServerPlayer player) {
        int max = PIGMENT_BASE_MAX;
        if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
            max += VgBalance.SUNFLOWER_PIGMENT_MAX_BONUS;
        }
        return max;
    }

    public static void setPigment(ServerPlayer player, int value) {
        int clamped = Math.max(0, Math.min(pigmentMax(player), value));
        boolean prevTone = VgStacks.isYellowTone(player);
        boolean nextTone = VgStacks.updateTone(player, clamped);
        if (DlcPlayerData.number(player, KEY_PIGMENT) != clamped || prevTone != nextTone) {
            DlcPlayerData.setNumber(player, KEY_PIGMENT, clamped);
            VgNetwork.sync(player);
        }
    }

    public static void addPigment(ServerPlayer player, int delta) {
        if (delta == 0) {
            return;
        }
        setPigment(player, pigment(player) + delta);
    }

    /**
     * 当前色调：
     * 1. 若处于自身「向日葵」领域内，锁定为光态（避免开大清颜料打回暗态）；
     * 2. 否则按 45/60 迟滞状态判定（≥60 切光态，<45 回落暗态）。
     */
    public static boolean yellow(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        if (VgDomain.isYellowLocked(player)) {
            return true;
        }
        int cur = pigment(player);
        return VgStacks.updateTone(player, cur);
    }
}
