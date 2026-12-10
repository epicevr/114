package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.api.DlcTalent;
import com.tearhpi.immortal.profession.ProfessionService;
import com.tearhpi.immortal.profession.Talent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/** 3 条专属 + 7 条通用天赋。 */
public final class VgTalents {

    public static Talent STARRY_RIVER;
    public static Talent SUNFLOWER;
    public static Talent SELF_PORTRAIT;

    public static Talent CROWS;
    public static Talent BEDROOM;
    public static Talent ABSINTHE;
    public static Talent IRISES;
    public static Talent CYPRESS;
    public static Talent RHONE;
    public static Talent CAFE;

    private static final Map<String, Talent> BY_ID = new ConcurrentHashMap<String, Talent>();

    private VgTalents() {
    }

    public static void register(DlcRegistrar r) {
        if (STARRY_RIVER != null) {
            return;
        }
        STARRY_RIVER = define(r, "starry_river", "罗纳河上的星夜", 7, true, "元素,伤害",
                "星夜领域内，敌人每秒额外叠加 1 层色斑；引爆溅射半径 +2 格；领域内友方暴击率 +15%。");
        SUNFLOWER = define(r, "sunflower", "向日葵", 6, true, "伤害,暴击",
                "向日葵领域期间攻击 +20%、攻击速度 +8%；光形态引爆伤害再 +40%，并额外回复 5% 生命；颜料上限 +30。");
        SELF_PORTRAIT = define(r, "self_portrait", "自画像·1889", 6, true, "生存,暴击",
                "生命首次低于 40% 时自动触发（每场战斗一次）：获得 60 点颜料，8s 内引爆必定暴击且伤害翻倍，"
                        + "并获得 20% 最大生命的护盾。");

        CROWS = define(r, "crows", "麦田群鸦", 5, false, "伤害",
                "对生命低于 30% 的敌人造成伤害 +20%；击杀敌人后 5s 内移动速度 +15%。");
        BEDROOM = define(r, "bedroom", "阿尔勒的卧室", 4, false, "生存",
                "进入战斗房间时获得一层可吸收 20% 最大生命的护盾；每场战斗仅一次。");
        ABSINTHE = define(r, "absinthe", "苦艾酒", 3, false, "生存",
                "受到的治疗 +25%。");
        IRISES = define(r, "irises", "鸢尾花", 3, false, "生存",
                "每进入 1 个节点，永久获得 1 项随机加成（攻击 +4% / 最大生命 +5% / 暴击率 +3% / 减伤 +3% / 移速 +3%），最多 5 层。");
        CYPRESS = define(r, "cypress", "柏树", 4, false, "生存",
                "生命低于 50% 时：额外减伤 +15%，攻击速度 +10%。");
        RHONE = define(r, "rhone", "星空下的罗纳河", 5, false, "元素",
                "夜晚或虚无之域中：光/暗伤害 +25%；若自身没有任何光/暗伤害来源，改为全部伤害 +10%。");
        CAFE = define(r, "cafe", "夜间露天咖啡座", 4, false, "资源",
                "进入商店节点时，团队获得 60 金币；并获得 1 层「暖意」：受到伤害 −4%，最多 4 层。");

        VangoghDLC.LOGGER.info("[Vangogh] 天赋就绪：{} 条", BY_ID.size());
    }

    private static Talent define(DlcRegistrar r, String key, String title, int rarity,
                                 boolean exclusive, String tags, String description) {
        String id = "vangogh_" + key;
        DlcTalent talent = r.talent(id)
                .title(title)
                .theme(VgProf.DLC)
                .rarity(rarity)
                .exclusive(exclusive)
                .tags(tags.split(","))
                .description(description)
                .icon("vangogh_" + key)
                .register();
        Talent handle = talent.handle();
        if (handle != null) {
            BY_ID.put(id, handle);
        }
        return handle;
    }

    public static Talent byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static boolean has(ServerPlayer player, Talent talent) {
        return talent != null && player != null && VgOrderGuard.talentsEnabled()
                && ProfessionService.has(player, talent);
    }
}
