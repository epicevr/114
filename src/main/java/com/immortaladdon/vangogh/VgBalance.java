package com.immortaladdon.vangogh;

/**
 * 「星夜画师」集中数值调参表（对齐永生公测 1.3 本体一线职业与同生态 DLC）。
 * 所有职业被动、主动领域、14 条天赋与道具的关键系数均集中在此，便于协作微调。
 */
public final class VgBalance {

    private VgBalance() {
    }

    // ---- 颜料与色调 ----
    public static final int PIGMENT_BASE_MAX = 100;
    public static final int PIGMENT_YELLOW_ENTER = 60;          // 达到 60 进入向日葵（光）
    public static final int PIGMENT_YELLOW_EXIT = 45;           // 低于 45 回落星夜（暗），防 59/60 抖动
    public static final int PIGMENT_GAIN_MELEE = 5;
    public static final int PIGMENT_GAIN_NON_MELEE = 3;
    public static final int PIGMENT_NON_MELEE_CD_TICKS = 4;     // 0.2s
    public static final int PIGMENT_GAIN_CRIT = 4;
    public static final int PIGMENT_GAIN_DETONATE = 10;
    public static final int PIGMENT_GAIN_KILL = 12;
    public static final int PIGMENT_GAIN_ROOM_START = 30;
    public static final int PIGMENT_COMBAT_HOLD_TICKS = 100;    // 5s 战斗内不衰减
    public static final int PIGMENT_OUT_OF_COMBAT_DECAY = 2;    // 脱战后每秒 -2

    // ---- 色斑与厚涂引爆 ----
    public static final int PAINT_CAP = 8;                      // 升级前后统一保持 8 层轻快节奏
    public static final double PAINT_DURATION_BASE = 10.0;
    public static final double PAINT_DURATION_UPGRADED = 12.0;
    public static final double PAINT_VULN_BASE = 0.05;          // 每层 +5%（满 +40%）
    public static final double PAINT_VULN_UPGRADED = 0.06;      // 每层 +6%（满 +48%）

    public static final double DETONATE_MULT_BASE = 5.50;       // 550%
    public static final double DETONATE_MULT_UPGRADED = 7.50;   // 750%
    public static final double DETONATE_YELLOW_BONUS_BASE = 1.45;     // 光调基础 ×1.45（797.5%）
    public static final double DETONATE_YELLOW_BONUS_UPGRADED = 1.55; // 光调升级 ×1.55（1162.5%）
    public static final double DETONATE_YELLOW_IGNORE_DEF = 0.30;     // 光调引爆无视 30% 防御
    public static final double DETONATE_YELLOW_HEAL_BASE = 0.04;
    public static final double DETONATE_YELLOW_HEAL_UPGRADED = 0.05;
    public static final double OVERHEAL_TO_ABSORPTION = 0.50;         // 过量治疗 50% 转吸收护盾
    public static final double ABSORPTION_CAP_RATIO = 0.30;           // 吸收护盾上限 30% 最大生命

    public static final double DETONATE_BLUE_SPLASH_BASE = 0.65;      // 蓝调溅射 65%
    public static final double DETONATE_BLUE_SPLASH_RIVER = 0.90;     // 罗纳河加强至 90%
    public static final double DETONATE_BLUE_RADIUS_BASE = 5.0;
    public static final double DETONATE_BLUE_RADIUS_UPGRADED = 6.0;
    public static final int DETONATE_BLUE_SPLASH_MARKS = 3;
    public static final int DETONATE_CHAIN_DELAY_TICKS = 3;
    public static final int DETONATE_CHAIN_LIMIT_BASE = 2;
    public static final int DETONATE_CHAIN_LIMIT_RIVER = 3;

    public static final int DETONATE_TARGET_CD_BASE = 12;       // 单目标独立 0.6s
    public static final int DETONATE_TARGET_CD_UPGRADED = 8;    // 单目标独立 0.4s
    public static final double OVERFLOW_BONUS_BASE = 0.18;      // 溢彩：每超出 1 层 +18% 最终伤
    public static final double OVERFLOW_BONUS_POINTILLISM = 0.25;
    public static final double DETONATE_BREAKTHROUGH_SHARE = 0.60; // 引爆继承 60% 武器突破独立倍率

    // ---- 干裂画布（引爆后烙印） ----
    public static final long CRACKED_CANVAS_TICKS = 120L;       // 6s
    public static final double CRACKED_VULN_BASE = 0.20;        // 保留 20% 受伤加深
    public static final double CRACKED_VULN_UPGRADED = 0.24;    // 升级保留 24%
    public static final long CRACKED_BONUS_STACK_CD = 10L;      // 0.5s 叠层加速冷却

    // ---- 主动技能「星夜降临 / 向日葵升起」 ----
    public static final double SKILL_CD_BASE = 30.0;
    public static final double SKILL_CD_MIN = 18.0;
    public static final int SKILL_MANA_BASE = 45;
    public static final double SKILL_MANA_HIGH_RATIO = 0.20;
    public static final int SKILL_MANA_HIGH_THRESHOLD = 225;

    public static final int BLUE_DOMAIN_SECONDS = 18;           // 蓝调满档底座，不受 <60 颜料吃亏
    public static final double BLUE_DOMAIN_RADIUS = 15.0;
    public static final int BLUE_INFUSION_STEP = 15;
    public static final int BLUE_INFUSION_CAP = 3;

    public static final int YELLOW_DOMAIN_SECONDS = 12;
    public static final double YELLOW_DOMAIN_RADIUS = 10.0;
    public static final int YELLOW_INFUSION_STEP = 20;
    public static final int YELLOW_INFUSION_CAP = 5;

    public static final long DOMAIN_EXTEND_PER_DETONATE = 10L;  // +0.5s
    public static final long DOMAIN_EXTEND_MAX = 80L;           // 单次最多 +4.0s
    public static final double DOMAIN_FOLLOWUP_RATE = 1.50;     // 领域内引爆追加 150% 落笔技能伤
    public static final double DOMAIN_CLOSING_FULL_BONUS = 1.20; // 终笔破画满层 120% 加强

    public static final double BLUE_AURA_ELEMENT = 0.30;        // 蓝域光/暗 +30%
    public static final double BLUE_HEAL_RATIO = 0.02;          // 每 0.5s 回 2%
    public static final double YELLOW_AURA_ATK = 0.35;
    public static final double YELLOW_AURA_ASPD = 0.35;
    public static final double YELLOW_AURA_CRIT_DMG = 0.40;
    public static final double YELLOW_HEAL_RATIO = 0.06;        // 每秒回 6%（过量转盾）

    // ---- 星河与涂抹 ----
    public static final int GALAXY_MAX = 8;
    public static final double GALAXY_ELEMENT_PER = 0.04;       // 每层 +4% 光/暗（满 +32%）
    public static final double GALAXY_SKILL_PER = 0.03;         // 每层 +3% 技能伤（满 +24%）
    public static final long GALAXY_STEP_TICKS = 10L;           // 每 0.5s 叠 1 层
    public static final long GALAXY_AFTERGLOW_TICKS = 160L;     // 领域结束后保留 8s 余韵

    public static final int SMEAR_MAX = 8;
    public static final double SMEAR_HP_PER = -0.05;
    public static final double SMEAR_EXEC_BASE = 0.10;          // 10% + 1%/层 确定性斩杀（最高 18%）
    public static final double SMEAR_EXEC_PER = 0.01;
    public static final double SMEAR_BOSS_SKILL_VULN_PER = 0.08; // Boss 每层受引爆/技能伤 +8%（满 +64%）
    public static final double SMEAR_BOSS_DEF_SHRED_PER = 0.02;  // Boss 每层无视防御 +2%（满 16%）

    // ---- 14 条天赋常数 ----
    // R999 团队：群星共绘
    public static final double CHORUS_MARKED_DAMAGE = 1.25;
    public static final int CHORUS_CRIT_PIGMENT = 3;
    public static final long CHORUS_CRIT_CD_TICKS = 10L;
    public static final double CHORUS_DOMAIN_SPEED = 0.20;
    public static final double CHORUS_DOMAIN_DAMAGE = 1.15;

    // R7 专属神话：罗纳河上的星夜
    public static final double RIVER_BASE_CRIT = 20.0;
    public static final double RIVER_SPLASH_RADIUS_BONUS = 3.0;
    public static final double RIVER_DOMAIN_CRIT = 25.0;
    public static final double RIVER_DOMAIN_CRIT_DMG = 0.30;
    public static final int RIVER_STARLIGHT_COUNT = 3;
    public static final double RIVER_STARLIGHT_RATE = 1.80;

    // R6 专属传说：向日葵
    public static final int SUNFLOWER_PIGMENT_MAX_BONUS = 40;
    public static final double SUNFLOWER_DAMAGE_PER_10_PIGMENT = 0.025; // 满 140 颜料 +35%
    public static final double SUNFLOWER_YELLOW_ATK = 0.30;
    public static final double SUNFLOWER_YELLOW_ASPD = 0.20;
    public static final double SUNFLOWER_YELLOW_CRIT_DMG = 0.35;
    public static final double SUNFLOWER_YELLOW_DETONATE_MULT = 1.50;
    public static final double SUNFLOWER_YELLOW_IGNORE_DEF = 0.25;
    public static final double SUNFLOWER_YELLOW_EXTRA_HEAL = 0.05;

    // R6 专属传说：自画像·1889
    public static final double PORTRAIT_BASE_CRIT_DMG = 0.35;
    public static final int PORTRAIT_FERVOR_EVERY = 4;          // 每 4 次引爆触发 4s 灵感狂热
    public static final long PORTRAIT_FERVOR_TICKS = 80L;
    public static final double PORTRAIT_FERVOR_MULT = 1.40;
    public static final double PORTRAIT_LOW_HP_THRESHOLD = 0.45;
    public static final long PORTRAIT_MAJOR_CD_TICKS = 900L;    // 45s 冷却
    public static final double PORTRAIT_MAJOR_DURATION_SEC = 8.0;
    public static final double PORTRAIT_MAJOR_MULT = 2.00;
    public static final double PORTRAIT_MAJOR_SHIELD = 0.30;

    // R5 通用：麦田群鸦
    public static final double CROWS_LOW_HP = 0.45;
    public static final double CROWS_EXEC_MULT = 1.35;
    public static final long CROWS_BUFF_TICKS = 120L;           // 6s
    public static final double CROWS_BUFF_SPEED = 0.20;
    public static final double CROWS_BUFF_ASPD = 0.20;
    public static final double CROWS_BUFF_ATK = 0.20;

    // R5 通用：星空下的罗纳河
    public static final double RHONE_DAY_FALLBACK = 0.15;
    public static final double RHONE_NIGHT_ELEMENT = 0.45;
    public static final double RHONE_NIGHT_FALLBACK = 0.28;
    public static final double RHONE_NIGHT_CDR = -0.15;

    // R4 通用：阿尔勒的卧室
    public static final double BEDROOM_START_SHIELD = 0.25;
    public static final double BEDROOM_REFRESH_SHIELD = 0.10;
    public static final long BEDROOM_REFRESH_TICKS = 400L;      // 20s 脱伤补盾
    public static final int BEDROOM_KILL_REFRESH = 3;
    public static final double BEDROOM_SHIELD_DMG_MULT = 1.20;
    public static final double BEDROOM_SHIELD_ASPD = 0.12;

    // R4 通用：柏树
    public static final double CYPRESS_BASE_PROT = -0.08;
    public static final double CYPRESS_BASE_ATK = 0.10;
    public static final double CYPRESS_LOW_HP = 0.60;
    public static final double CYPRESS_LOW_PROT = -0.15;
    public static final double CYPRESS_LOW_ASPD = 0.25;
    public static final double CYPRESS_LOW_DMG_MULT = 1.25;

    // R4 通用：夜间露天咖啡座
    public static final long CAFE_COINS = 80L;
    public static final int WARMTH_MAX = 5;
    public static final double WARMTH_PROT_PER = -0.05;         // 每层 -5% 受伤（满 -25%）
    public static final double WARMTH_DMG_PER = 0.06;           // 每层 +6% 最终伤害（满 +30%）

    // R3 通用：苦艾酒
    public static final double ABSINTHE_HEAL_MULT = 1.35;
    public static final double ABSINTHE_ABSORB_CAP = 0.25;
    public static final long ABSINTHE_ATK_TICKS = 80L;          // 4s
    public static final double ABSINTHE_ATK_BONUS = 0.15;

    // R3 通用：鸢尾花
    public static final int IRIS_MAX = 8;

    // R3 新增通用：厚涂刀法
    public static final double KNIFE_ASPD = 0.18;
    public static final double KNIFE_MELEE_MULT = 1.20;
    public static final double KNIFE_DETONATE_MULT = 1.20;

    // R4 新增通用：点彩派
    public static final double POINTILLISM_FOREIGN_CHANCE = 0.40;
    public static final double POINTILLISM_FOREIGN_RATE = 0.60;
    public static final long POINTILLISM_FOREIGN_CD_TICKS = 8L; // 0.4s
    public static final double POINTILLISM_NATIVE_EXTRA_STACK_CHANCE = 0.50;

    // R5 新增通用：金黄麦浪
    public static final double WHEAT_CRIT_DMG = 0.35;
    public static final double WHEAT_IGNORE_DEF = 0.20;
    public static final int WHEAT_MAX_STACKS = 4;
    public static final double WHEAT_SKILL_BONUS_PER = 0.15;    // 满 4 层下一次技能/引爆 +60%

    // ---- 道具：调色刀 ----
    public static final long PALETTE_KNIFE_CD_TICKS = 600L;     // 30s
    public static final long PALETTE_KNIFE_WINDOW_TICKS = 120L; // 6s
    public static final double PALETTE_KNIFE_DETONATE_MULT = 1.35;
    public static final int PALETTE_KNIFE_PIGMENT_GAIN = 40;

    // ---- 主动技能等级成长公式（对齐本体纵火者/冰武士） ----
    public static double initialBurstRate(boolean yellow, int level) {
        double lv = Math.max(0, level);
        return yellow
                ? (2.20 + 0.20 * lv) * (1.0 + 0.08 * lv)
                : (2.60 + 0.25 * lv) * (1.0 + 0.08 * lv);
    }

    public static double domainPulseRate(boolean yellow, int level) {
        double lv = Math.max(0, level);
        return yellow
                ? (1.00 + 0.10 * lv) * (1.0 + 0.06 * lv)
                : (0.85 + 0.08 * lv) * (1.0 + 0.06 * lv);
    }

    /** 向日葵专属天赋按当前颜料提供的独立增伤倍率（向日葵领域锁光期间按满颜料算）。 */
    public static double sunflowerPigmentMultiplier(int pigment, int maxPigment, boolean yellowDomainLocked) {
        int effective = yellowDomainLocked ? Math.max(0, maxPigment) : Math.max(0, Math.min(maxPigment, pigment));
        return 1.0 + (effective / 10) * SUNFLOWER_DAMAGE_PER_10_PIGMENT;
    }

    /** 确定性涂抹斩杀阈值（仅对非 Boss 生效）。 */
    public static double smearExecuteThreshold(int smearLevel) {
        int clamped = Math.max(0, Math.min(SMEAR_MAX, smearLevel));
        return clamped <= 0 ? 0.0 : SMEAR_EXEC_BASE + clamped * SMEAR_EXEC_PER;
    }
}
