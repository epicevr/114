package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcCombat;
import com.immortaldlc.core.DlcEffects;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.item.weapon.WeaponBreakthroughProgress;
import com.tearhpi.immortal.profession.ProfessionCombat;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** 职业被动「厚涂 / 厚涂·重涂」：叠色斑、溢彩、独立目标引爆、干裂画布与蓝调连锁。 */
public final class VgPassive {

    private static final ThreadLocal<Integer> INTERNAL_DEPTH = ThreadLocal.withInitial(() -> 0);

    private VgPassive() {
    }

    static boolean inInternalDamage() {
        return INTERNAL_DEPTH.get() > 0;
    }

    static void runInternal(Runnable action) {
        int prev = INTERNAL_DEPTH.get();
        INTERNAL_DEPTH.set(prev + 1);
        try {
            action.run();
        } finally {
            if (prev == 0) {
                INTERNAL_DEPTH.remove();
            } else {
                INTERNAL_DEPTH.set(prev);
            }
        }
    }

    public static void attach(DlcRegistrar r) {
        r.onMeleeHit((player, target, damage, origin) -> {
            if (inInternalDamage() || !VgProf.active(player) || !(target instanceof Mob mob)) {
                return;
            }
            if (!ProfessionCombat.enemy(mob)) {
                return;
            }
            VgStacks.markCombat(player);
            boolean upgraded = VgProf.upgraded(player);
            double seconds = upgraded ? VgBalance.PAINT_DURATION_UPGRADED : VgBalance.PAINT_DURATION_BASE;

            // 调色刀「破画一刀」：无视层数立即满额引爆 + 获得 40 颜料
            if (VgStacks.consumePaletteKnifeStrike(player)) {
                VgProf.addPigment(player, VgBalance.PALETTE_KNIFE_PIGMENT_GAIN);
                DlcBuffs.apply(mob, VgBuffs.PAINT, seconds, cap(player));
                VgEnemyMarks.refreshPaint(mob, upgraded);
                PaintVfxNetwork.mark(player, mob);
                detonate(player, mob, 0, 0, true, VgBalance.PALETTE_KNIFE_DETONATE_MULT);
                return;
            }

            int add = upgraded ? 2 : 1;
            if (VgEnemyMarks.tryConsumeCrackedBonus(mob)) {
                add += 1;
            }
            if (VgTalents.has(player, VgTalents.POINTILLISM)
                    && ThreadLocalRandom.current().nextDouble() < VgBalance.POINTILLISM_NATIVE_EXTRA_STACK_CHANCE) {
                add += 1;
            }
            int rawTotal = addPaint(player, mob, add, seconds, upgraded);
            VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_MELEE);
            if (rawTotal >= cap(player)) {
                int overflow = upgraded ? Math.max(0, rawTotal - cap(player)) : 0;
                detonate(player, mob, overflow, 0, false, 1.0);
            }
        });

        r.onEntityDamaged((entity, ctx, amount) -> {
            if (inInternalDamage() || amount <= 0.0 || !(entity instanceof Mob mob) || !ProfessionCombat.enemy(mob)) {
                return;
            }
            if (!(ctx.getAttacker() instanceof ServerPlayer player)) {
                return;
            }
            VgStacks.markCombat(player);

            // 非星夜画师持有「点彩派」：攻击 40% 概率追加 60% 光/暗折射笔触（0.4s CD）
            if (!VgProf.is(player)) {
                if (VgTalents.has(player, VgTalents.POINTILLISM)
                        && ThreadLocalRandom.current().nextDouble() < VgBalance.POINTILLISM_FOREIGN_CHANCE
                        && VgStacks.allowPointillismProc(player)) {
                    DamageElement el = ThreadLocalRandom.current().nextBoolean()
                            ? DamageElement.LIGHT : DamageElement.DARKNESS;
                    runInternal(() -> {
                        DamageContext extra = DlcCombat.skill(player, mob, el, VgBalance.POINTILLISM_FOREIGN_RATE);
                        DlcCombat.label(extra, "vangogh:pointillism");
                        DlcCombat.hit(extra);
                    });
                }
                return;
            }

            if (!VgProf.active(player) || ctx.isMelee()) {
                return;
            }
            boolean upgraded = VgProf.upgraded(player);
            double seconds = upgraded ? VgBalance.PAINT_DURATION_UPGRADED : VgBalance.PAINT_DURATION_BASE;

            // 非近战攻击也支持触发调色刀「破画一刀」
            if (VgStacks.consumePaletteKnifeStrike(player)) {
                VgProf.addPigment(player, VgBalance.PALETTE_KNIFE_PIGMENT_GAIN);
                DlcBuffs.apply(mob, VgBuffs.PAINT, seconds, cap(player));
                VgEnemyMarks.refreshPaint(mob, upgraded);
                PaintVfxNetwork.mark(player, mob);
                detonate(player, mob, 0, 0, true, VgBalance.PALETTE_KNIFE_DETONATE_MULT);
                return;
            }

            if (VgStacks.allowNonMeleePigment(player)) {
                VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_NON_MELEE);
            }
            if (!VgStacks.allowNonMeleeMark(player, mob.m_20148_())) {
                return;
            }
            int add = 1;
            if (VgEnemyMarks.tryConsumeCrackedBonus(mob)) {
                add += 1;
            }
            if (VgTalents.has(player, VgTalents.POINTILLISM)
                    && ThreadLocalRandom.current().nextDouble() < VgBalance.POINTILLISM_NATIVE_EXTRA_STACK_CHANCE) {
                add += 1;
            }
            int rawTotal = addPaint(player, mob, add, seconds, upgraded);
            if (rawTotal >= cap(player)) {
                int overflow = upgraded ? Math.max(0, rawTotal - cap(player)) : 0;
                detonate(player, mob, overflow, 0, false, 1.0);
            }
        });

        r.onCritical((player, target, ctx) -> {
            if (!(target instanceof Mob mob) || !ProfessionCombat.enemy(mob)) {
                return;
            }
            VgStacks.markCombat(player);

            // 金黄麦浪：每次暴击充能 1 层下一次技能/引爆 +15%（最高 4 层）
            if (VgTalents.has(player, VgTalents.GOLDEN_WHEAT)) {
                VgStacks.addWheatStack(player);
            }

            // 群星共绘（团队天赋）：队友暴击为目标叠 1 层色斑并给同场画师 +3 颜料（0.5s CD）
            if (!inInternalDamage() && VgOrderGuard.eventsEnabled() && VgOrderGuard.talentsEnabled()
                    && !VgProf.is(player) && VgStacks.allowChorusCrit(player) && player.m_20194_() != null) {
                boolean anyChorus = false;
                for (ServerPlayer mate : player.m_20194_().m_6846_().m_11314_()) {
                    if (mate != null && mate != player && mate.m_6084_() && mate.m_9236_() == player.m_9236_()
                            && VgProf.active(mate) && VgTalents.hasTeamChorus(mate)) {
                        anyChorus = true;
                        VgProf.addPigment(mate, VgBalance.CHORUS_CRIT_PIGMENT);
                        addPaint(mate, mob, 1, VgBalance.PAINT_DURATION_BASE, VgProf.upgraded(mate));
                    }
                }
                if (anyChorus) {
                    return;
                }
            }

            if (inInternalDamage() || !VgProf.active(player)) {
                return;
            }
            boolean upgraded = VgProf.upgraded(player);
            double seconds = upgraded ? VgBalance.PAINT_DURATION_UPGRADED : VgBalance.PAINT_DURATION_BASE;
            addPaint(player, mob, 1, seconds, upgraded);
            VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_CRIT);
        });
    }

    /** 正确叠加色斑（current + add），返回叠加前的原始总层数用于溢彩计算。 */
    public static int addPaint(ServerPlayer owner, Mob mob, int add, double seconds, boolean upgraded) {
        int current = DlcBuffs.level(mob, VgBuffs.PAINT);
        int rawTotal = current + Math.max(1, add);
        int applied = Math.min(VgBuffs.PAINT.maxLevel(), rawTotal);
        DlcBuffs.apply(mob, VgBuffs.PAINT, seconds, applied);
        VgEnemyMarks.refreshPaint(mob, upgraded);
        PaintVfxNetwork.mark(owner, mob);
        return rawTotal;
    }

    public static int cap(ServerPlayer player) {
        return VgBalance.PAINT_CAP;
    }

    /** 兼容旧调用入口的厚涂引爆。 */
    public static boolean detonate(ServerPlayer player, Mob mob) {
        return detonate(player, mob, 0, 0, false, 1.0);
    }

    /**
     * 厚涂引爆：
     * - ignoreTargetCd: 调色刀强行引爆或终笔破画无视单目标内置冷却
     * - extraMult: 额外倍率（调色刀 1.35 / 终笔破画比例）
     */
    public static boolean detonate(ServerPlayer player, Mob mob, int overflow, int chainDepth,
                                   boolean ignoreTargetCd, double extraMult) {
        return detonate(player, mob, overflow, chainDepth, ignoreTargetCd, extraMult, false);
    }

    static boolean detonate(ServerPlayer player, Mob mob, int overflow, int chainDepth,
                            boolean ignoreTargetCd, double extraMult, boolean closingStroke) {
        if (!VgOrderGuard.eventsEnabled() || player == null || mob == null || !mob.m_6084_()) {
            return false;
        }
        boolean upgraded = VgProf.upgraded(player);
        int targetCd = upgraded ? VgBalance.DETONATE_TARGET_CD_UPGRADED : VgBalance.DETONATE_TARGET_CD_BASE;
        if (!ignoreTargetCd && !VgStacks.beginTargetDetonationCooldown(player, mob.m_20148_(), targetCd)) {
            return false;
        }

        boolean yellow = VgProf.yellow(player);
        DamageElement element = yellow ? DamageElement.LIGHT : DamageElement.DARKNESS;
        double mult = upgraded ? VgBalance.DETONATE_MULT_UPGRADED : VgBalance.DETONATE_MULT_BASE;

        // 修复 Bug：实装光色调基础 +45% / +55% 引爆增伤，再与向日葵天赋 +50% 乘算
        if (yellow) {
            mult *= upgraded ? VgBalance.DETONATE_YELLOW_BONUS_UPGRADED : VgBalance.DETONATE_YELLOW_BONUS_BASE;
            if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
                mult *= VgBalance.SUNFLOWER_YELLOW_DETONATE_MULT;
            }
        }
        if (extraMult != 1.0) {
            mult *= Math.max(0.1, extraMult);
        }

        DamageContext ctx = DlcCombat.skill(player, mob, element, mult);
        DlcCombat.label(ctx, "vangogh:detonate");

        // 继承 60% 武器突破独立倍率，防止后期高阶武器下被动引爆掉队
        double wb = WeaponBreakthroughProgress.damageMultiplier(player.m_21205_());
        if (wb > 1.0) {
            ctx.setWeaponBreakthroughMultiplier(1.0 + (wb - 1.0) * VgBalance.DETONATE_BREAKTHROUGH_SHARE);
        }

        // 溢彩增伤
        if (overflow > 0) {
            double per = VgTalents.has(player, VgTalents.POINTILLISM)
                    ? VgBalance.OVERFLOW_BONUS_POINTILLISM : VgBalance.OVERFLOW_BONUS_BASE;
            ctx.multiplyFinalDamage("vangogh:overflow", 1.0 + overflow * per);
        }

        // 光调引爆无视 30% 防御；持有向日葵再无视 25% 剩余防御
        if (yellow) {
            ctx.multiplyRemainingDefense(1.0 - VgBalance.DETONATE_YELLOW_IGNORE_DEF);
            if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
                ctx.multiplyRemainingDefense(1.0 - VgBalance.SUNFLOWER_YELLOW_IGNORE_DEF);
            }
        }

        // 厚涂刀法（本职引爆 +20%）
        if (VgTalents.has(player, VgTalents.IMPASTO_KNIFE)) {
            ctx.multiplyFinalDamage("vangogh:impasto_knife_detonate", VgBalance.KNIFE_DETONATE_MULT);
        }

        // 金黄麦浪（消耗暴击层数强化本次引爆）
        if (VgTalents.has(player, VgTalents.GOLDEN_WHEAT)) {
            int wheat = VgStacks.consumeWheatStacks(player);
            if (wheat > 0) {
                ctx.multiplyFinalDamage("vangogh:golden_wheat", 1.0 + wheat * VgBalance.WHEAT_SKILL_BONUS_PER);
            }
        }

        // 自画像·1889（大自画像 ×2.0 必暴 / 每 4 次引爆触发的灵感狂热 ×1.4 必暴）
        if (VgTalents.has(player, VgTalents.SELF_PORTRAIT)) {
            if (DlcBuffs.has(player, VgBuffs.SELF_PORTRAIT)) {
                ctx.setNonAttackCriticalStats(100.0, Double.NaN);
                ctx.setCriticalHit(true);
                ctx.multiplyFinalDamage("vangogh:self_portrait", VgBalance.PORTRAIT_MAJOR_MULT);
            } else if (VgStacks.inFervor(player)) {
                ctx.setNonAttackCriticalStats(100.0, Double.NaN);
                ctx.setCriticalHit(true);
                ctx.multiplyFinalDamage("vangogh:self_portrait_fervor", VgBalance.PORTRAIT_FERVOR_MULT);
            }
        }

        runInternal(() -> DlcCombat.hit(ctx));

        // 清空色斑并留下 6s「干裂画布」保持一半易伤与叠层加速
        DlcBuffs.remove(mob, VgBuffs.PAINT);
        VgEnemyMarks.applyCrackedCanvas(mob, upgraded);

        double visualRadius = (upgraded ? VgBalance.DETONATE_BLUE_RADIUS_UPGRADED : VgBalance.DETONATE_BLUE_RADIUS_BASE)
                + (!yellow && VgTalents.has(player, VgTalents.STARRY_RIVER) ? VgBalance.RIVER_SPLASH_RADIUS_BONUS : 0.0);

        if (!yellow) {
            boolean hasRiver = VgTalents.has(player, VgTalents.STARRY_RIVER);
            double splashRatio = hasRiver ? VgBalance.DETONATE_BLUE_SPLASH_RIVER : VgBalance.DETONATE_BLUE_SPLASH_BASE;
            double splashMult = mult * splashRatio;
            int maxChain = hasRiver ? VgBalance.DETONATE_CHAIN_LIMIT_RIVER : VgBalance.DETONATE_CHAIN_LIMIT_BASE;
            double duration = upgraded ? VgBalance.PAINT_DURATION_UPGRADED : VgBalance.PAINT_DURATION_BASE;
            for (LivingEntity other : mob.m_9236_().m_45976_(Mob.class,
                    mob.m_20191_().m_82400_(visualRadius))) {
                if (other == mob || !(other instanceof Mob splashTarget) || !ProfessionCombat.enemy(splashTarget)) {
                    continue;
                }
                runInternal(() -> {
                    DamageContext sc = DlcCombat.skill(player, splashTarget, element, splashMult);
                    DlcCombat.label(sc, "vangogh:detonate_splash");
                    if (wb > 1.0) {
                        sc.setWeaponBreakthroughMultiplier(1.0 + (wb - 1.0) * VgBalance.DETONATE_BREAKTHROUGH_SHARE);
                    }
                    DlcCombat.hit(sc);
                });
                // 修复 Bug：真正叠加 +3 层色斑而非覆盖为 2 层；叠满触发 3 tick 延时连锁引爆
                if (splashTarget.m_6084_()) {
                    int total = addPaint(player, splashTarget, VgBalance.DETONATE_BLUE_SPLASH_MARKS, duration, upgraded);
                    if (!closingStroke && total >= cap(player) && chainDepth < maxChain) {
                        VgStacks.scheduleChainDetonation(player, splashTarget, chainDepth + 1);
                    }
                }
            }
        } else {
            double healRatio = upgraded ? VgBalance.DETONATE_YELLOW_HEAL_UPGRADED : VgBalance.DETONATE_YELLOW_HEAL_BASE;
            if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
                healRatio += VgBalance.SUNFLOWER_YELLOW_EXTRA_HEAL;
            }
            VgEvents.healWithOverhealShield(player, player.m_21233_() * healRatio, VgBalance.ABSORPTION_CAP_RATIO);
        }

        VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_DETONATE);
        if (VgTalents.has(player, VgTalents.SELF_PORTRAIT) && !closingStroke) {
            VgStacks.recordDetonationForFervor(player);
        }
        PaintVfxNetwork.detonate(player, mob, yellow, visualRadius);

        // 领域内引爆正循环（延长时间 + 落笔追击 + 罗纳河星光追踪）
        if (!closingStroke && chainDepth == 0) {
            VgDomain.onDetonationInside(player, mob, yellow);
        }
        return true;
    }
}
