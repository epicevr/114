package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.client.tooltip.ImmortalRarity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 11 件收藏品（id 260000 起，避开其他 DLC 的 200000 段）。 */
public final class VgTreasures {

    private VgTreasures() {
    }

    public static void register(DlcRegistrar r) {
        treasure(r, "starry_night", "星月夜", ImmortalRarity.DIVINE,
                ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS, 0.08, "深蓝的夜在旋转。");
        treasure(r, "sunflowers", "向日葵", ImmortalRarity.DIVINE,
                ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT, 0.08, "铬黄比太阳更烫。");
        treasure(r, "starry_river", "罗纳河上的星月夜", ImmortalRarity.RARE,
                ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS, 0.06, "星光落到水面上，碎成两半。");
        treasure(r, "wheatfield_crows", "麦田群鸦", ImmortalRarity.LEGENDARY,
                ModAttributes.IMMORTAL_PLAYER_DAMAGE_ELITE_ENEMY, 0.06, "乌鸦先于风暴到达。");
        treasure(r, "arles_bedroom", "阿尔勒的卧室", ImmortalRarity.RARE,
                ModAttributes.IMMORTAL_MAX_HEALTH, 0.06, "一张床，两把椅子，一扇窗。");
        treasure(r, "cafe_terrace", "夜间露天咖啡座", ImmortalRarity.LEGENDARY,
                ModAttributes.IMMORTAL_PLAYER_SKILL_DAMAGE_BONUS, 0.05, "灯串亮着，夜就还不算晚。");
        treasure(r, "irises", "鸢尾花", ImmortalRarity.UNCOMMON,
                ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE, 4.0,
                AttributeModifier.Operation.ADDITION, "紫色的花在风里像一群蝴蝶。");
        treasure(r, "dr_gachet", "加歇医生像", ImmortalRarity.DIVINE,
                ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION, -0.03, "他治不好耳朵，但能治心。");
        treasure(r, "auvers_church", "奥维尔教堂", ImmortalRarity.EPIC,
                ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE, 0.20, "教堂尖顶刺进钴蓝的天。");
        treasure(r, "self_portrait", "自画像", ImmortalRarity.RARE,
                ModAttributes.IMMORTAL_PLAYER_MAGIC_POINT_MAX, 40.0,
                AttributeModifier.Operation.ADDITION, "他一生画了三十多张自己。");

        try {
            r.treasure("wheatfield_cypress")
                    .id(260010)
                    .rarity(ImmortalRarity.EPIC)
                    .attribute(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT, 0.10,
                            AttributeModifier.Operation.MULTIPLY_TOTAL)
                    .name("麦田与柏树")
                    .lore("柏树是绿色的火。")
                    .specialExchange(true)
                    .excludedFromPools(true)
                    .register();
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] 特殊收藏品注册失败（ID 冲突？id=260010）", t);
        }
    }

    private static void treasure(DlcRegistrar r, String path, String name, ImmortalRarity rarity,
                                 net.minecraftforge.registries.RegistryObject<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                 double amount, String lore) {
        treasure(r, path, name, rarity, attribute, amount, AttributeModifier.Operation.MULTIPLY_TOTAL, lore);
    }

    private static void treasure(DlcRegistrar r, String path, String name, ImmortalRarity rarity,
                                 net.minecraftforge.registries.RegistryObject<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                 double amount, AttributeModifier.Operation operation, String lore) {
        int base = 260000 + indexOf(path);
        try {
            r.treasure(path)
                    .id(base)
                    .rarity(rarity)
                    .attribute(attribute, amount, operation)
                    .name(name)
                    .lore(lore)
                    .register();
        } catch (Throwable t) {
            // 其它 DLC 可能占用同一 id 段：记一条警告即可，不要让整个模组加载失败
            VangoghDLC.LOGGER.warn("[Vangogh] 收藏品注册失败（ID 冲突？{} id={}）", path, base, t);
        }
    }

    private static int indexOf(String path) {
        return switch (path) {
            case "starry_night" -> 0;
            case "sunflowers" -> 1;
            case "starry_river" -> 2;
            case "wheatfield_crows" -> 3;
            case "arles_bedroom" -> 4;
            case "cafe_terrace" -> 5;
            case "irises" -> 6;
            case "dr_gachet" -> 7;
            case "auvers_church" -> 8;
            case "self_portrait" -> 9;
            default -> 10;
        };
    }
}
