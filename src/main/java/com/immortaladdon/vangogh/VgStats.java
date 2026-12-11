package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.game.GameWorldTime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/** 每 tick 刷新的属性：双形态领域光环、专属天赋、通用与团队天赋。 */
public final class VgStats {

    private VgStats() {
    }

    public static void refresh(ServerPlayer p) {
        try {
            boolean yellowDomain = false;
            boolean blueDomain = false;
            if (VgOrderGuard.eventsEnabled()) {
                for (VgDomain.Dom d : VgDomain.active(p).values()) {
                    if (VgDomain.inside(p, d)) {
                        if (d.yellow) {
                            yellowDomain = true;
                        } else {
                            blueDomain = true;
                        }
                    }
                }
            }

            boolean yellowTone = VgProf.active(p) && VgProf.yellow(p);
            boolean sunflower = VgTalents.has(p, VgTalents.SUNFLOWER);
            // 修复 Bug：向日葵在光态期间（颜料 ≥60、45~59 迟滞或向日葵领域锁光）全时段生效
            boolean sunActive = sunflower && (yellowTone || yellowDomain);
            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_sun_atk",
                    sunActive ? VgBalance.SUNFLOWER_YELLOW_ATK : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_sun_aspd",
                    sunActive ? VgBalance.SUNFLOWER_YELLOW_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE.get(), "vg_sun_cdmg",
                    sunActive ? VgBalance.SUNFLOWER_YELLOW_CRIT_DMG : 0.0, AttributeModifier.Operation.ADDITION);

            // 罗纳河上的星夜：常驻 +20 暴击；星夜领域内全队再 +25 暴击、+30% 暴伤
            boolean starryOwn = VgTalents.has(p, VgTalents.STARRY_RIVER);
            boolean starryField = VgDomain.inStarryRiverDomain(p);
            double starryCrit = (starryOwn ? VgBalance.RIVER_BASE_CRIT : 0.0)
                    + (starryField ? VgBalance.RIVER_DOMAIN_CRIT : 0.0);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE.get(), "vg_starry_crit",
                    starryCrit, AttributeModifier.Operation.ADDITION);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE.get(), "vg_starry_cdmg",
                    starryField ? VgBalance.RIVER_DOMAIN_CRIT_DMG : 0.0, AttributeModifier.Operation.ADDITION);

            // 自画像·1889：常驻暴伤 +35%
            boolean selfPortrait = VgTalents.has(p, VgTalents.SELF_PORTRAIT);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE.get(), "vg_portrait_cdmg",
                    selfPortrait ? VgBalance.PORTRAIT_BASE_CRIT_DMG : 0.0, AttributeModifier.Operation.ADDITION);

            // 阿尔勒的卧室：有吸收护盾或核心护盾期间攻速 +12%
            boolean bedroomShield = VgTalents.has(p, VgTalents.BEDROOM) && hasAnyShield(p);
            DlcStats.set(p, Attributes.f_22283_, "vg_bedroom_aspd",
                    bedroomShield ? VgBalance.BEDROOM_SHIELD_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 柏树：常驻 -8% 受伤/+10% 攻击；生命 <60% 时额外 -15% 受伤/+25% 攻速
            boolean hasCypress = VgTalents.has(p, VgTalents.CYPRESS);
            boolean cypressLow = hasCypress && p.m_21223_() < p.m_21233_() * VgBalance.CYPRESS_LOW_HP;
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), "vg_cypress_base_prot",
                    hasCypress ? VgBalance.CYPRESS_BASE_PROT : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_cypress_base_atk",
                    hasCypress ? VgBalance.CYPRESS_BASE_ATK : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), "vg_cypress_prot",
                    cypressLow ? VgBalance.CYPRESS_LOW_PROT : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_cypress_aspd",
                    cypressLow ? VgBalance.CYPRESS_LOW_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 苦艾酒不再有最大生命惩罚
            DlcStats.set(p, ModAttributes.IMMORTAL_MAX_HEALTH.get(), "vg_absinthe_hp",
                    0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 星空下的罗纳河：白天兜底 +15% 全伤；夜晚/虚无 -15% 技能冷却 + 45% 光/暗（无光暗则 +28% 全伤）
            boolean night = isNight(p.m_9236_());
            boolean voidDim = isVoid(p);
            boolean cond = night || voidDim;
            double lightNow = withoutRhone(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_rhone_light");
            double darkNow = withoutRhone(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_rhone_dark");
            boolean hasElement = lightNow > 1.001 || darkNow > 1.001 || VgProf.is(p);
            boolean rhone = VgTalents.has(p, VgTalents.RHONE);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_rhone_light",
                    rhone && cond && hasElement ? VgBalance.RHONE_NIGHT_ELEMENT : 0.0,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_rhone_dark",
                    rhone && cond && hasElement ? VgBalance.RHONE_NIGHT_ELEMENT : 0.0,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
            double rhoneFallback = !rhone ? 0.0
                    : (cond ? (!hasElement ? VgBalance.RHONE_NIGHT_FALLBACK : 0.0) : VgBalance.RHONE_DAY_FALLBACK);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_MDAMAGE.get(), "vg_rhone_fallback",
                    rhoneFallback, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_SKILL_COOLDOWN_IMMUNE.get(), "vg_rhone_cdr",
                    rhone && cond ? VgBalance.RHONE_NIGHT_CDR : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 新增通用天赋：厚涂刀法（攻速 +18%）、金黄麦浪（暴伤 +35%）
            boolean impastoKnife = VgTalents.has(p, VgTalents.IMPASTO_KNIFE);
            DlcStats.set(p, Attributes.f_22283_, "vg_knife_aspd",
                    impastoKnife ? VgBalance.KNIFE_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            boolean goldenWheat = VgTalents.has(p, VgTalents.GOLDEN_WHEAT);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE.get(), "vg_wheat_cdmg",
                    goldenWheat ? VgBalance.WHEAT_CRIT_DMG : 0.0, AttributeModifier.Operation.ADDITION);

            // 团队天赋：群星共绘（领域内全队移速 +20%）
            boolean chorusField = VgDomain.inChorusDomain(p);
            DlcStats.set(p, Attributes.f_22279_, "vg_chorus_speed",
                    chorusField ? VgBalance.CHORUS_DOMAIN_SPEED : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 双形态领域光环
            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_dom_atk",
                    yellowDomain ? VgBalance.YELLOW_AURA_ATK : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_dom_aspd",
                    yellowDomain ? VgBalance.YELLOW_AURA_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE.get(), "vg_dom_cdmg",
                    yellowDomain ? VgBalance.YELLOW_AURA_CRIT_DMG : 0.0, AttributeModifier.Operation.ADDITION);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_dom_light",
                    blueDomain ? VgBalance.BLUE_AURA_ELEMENT : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_dom_dark",
                    blueDomain ? VgBalance.BLUE_AURA_ELEMENT : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] 属性刷新异常", t);
        }
    }

    static boolean hasAnyShield(ServerPlayer player) {
        return player != null && (player.m_6103_() > 0.01f || DlcEffects.shield(player) > 0);
    }

    private static double withoutRhone(ServerPlayer p, Attribute attribute, String key) {
        double value = p.m_21133_(attribute);
        AttributeInstance instance = p.m_21051_(attribute);
        if (instance == null) {
            return value;
        }
        AttributeModifier modifier = instance.m_22111_(DlcStats.id(key));
        if (modifier != null && modifier.m_22217_() == AttributeModifier.Operation.MULTIPLY_TOTAL) {
            value = withoutModifier(value, modifier);
        }
        return value;
    }

    static double withoutModifier(double value, AttributeModifier modifier) {
        if (modifier == null || modifier.m_22217_() != AttributeModifier.Operation.MULTIPLY_TOTAL) {
            return value;
        }
        double factor = 1.0 + modifier.m_22218_();
        return Math.abs(factor) > 1.0e-9 ? value / factor : value;
    }

    static boolean isNight(Level level) {
        if (GameWorldTime.isNightLocked(level)) {
            return true;
        }
        long time = Math.floorMod(level.m_46468_(), 24000L);
        return time >= 13000L && time <= 23000L;
    }

    private static boolean isVoid(ServerPlayer p) {
        try {
            String path = p.m_9236_().m_46472_().m_135782_().m_135815_();
            return path.contains("void") || path.contains("unknown");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
