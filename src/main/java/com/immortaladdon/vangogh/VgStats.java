package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.game.GameWorldTime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/** 每 tick 刷新的属性：领域光环、专属天赋、通用天赋。 */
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

            boolean sunflower = VgTalents.has(p, VgTalents.SUNFLOWER);
            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_sun_atk",
                    sunflower && yellowDomain ? 0.20 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_sun_aspd",
                    sunflower && yellowDomain ? 0.08 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            boolean starry = VgTalents.has(p, VgTalents.STARRY_RIVER);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE.get(), "vg_starry_crit",
                    starry && blueDomain ? 15.0 : 0.0, AttributeModifier.Operation.ADDITION);

            boolean cypress = VgTalents.has(p, VgTalents.CYPRESS)
                    && p.m_21223_() < p.m_21233_() * 0.5;
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), "vg_cypress_prot",
                    cypress ? -0.15 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_cypress_aspd",
                    cypress ? 0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            // 苦艾酒不再有「最大生命 −10%」的负面效果
            DlcStats.set(p, ModAttributes.IMMORTAL_MAX_HEALTH.get(), "vg_absinthe_hp",
                    0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            boolean night = isNight(p.m_9236_());
            boolean voidDim = isVoid(p);
            boolean cond = night || voidDim;
            // Exclude only Rhone's own previous bonus; domain bonuses remain valid element sources.
            double lightNow = withoutRhone(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_rhone_light");
            double darkNow = withoutRhone(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_rhone_dark");
            boolean hasElement = lightNow > 1.001 || darkNow > 1.001;
            boolean rhone = VgTalents.has(p, VgTalents.RHONE);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_rhone_light",
                    rhone && cond && hasElement ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_rhone_dark",
                    rhone && cond && hasElement ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_MDAMAGE.get(), "vg_rhone_fallback",
                    rhone && cond && !hasElement ? 0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_dom_atk",
                    yellowDomain ? 0.35 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_dom_aspd",
                    yellowDomain ? 0.35 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_dom_light",
                    blueDomain ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_dom_dark",
                    blueDomain ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] 属性刷新异常", t);
        }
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
        if (GameWorldTime.isNightLocked(level)) return true;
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
