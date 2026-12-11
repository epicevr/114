package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.api.DlcTalent;
import com.tearhpi.immortal.profession.ProfessionService;
import com.tearhpi.immortal.profession.Talent;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 14 条天赋：1 团队 + 3 专属 + 10 通用。 */
public final class VgTalents {

    public static Talent STAR_CHORUS;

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

    public static Talent IMPASTO_KNIFE;
    public static Talent POINTILLISM;
    public static Talent GOLDEN_WHEAT;

    private static final Map<String, Talent> BY_ID = Collections.synchronizedMap(new LinkedHashMap<>());

    private VgTalents() {
    }

    public static void register(DlcRegistrar r) {
        if (STARRY_RIVER != null) {
            return;
        }
        STAR_CHORUS = defineTeam(r, "star_chorus", "群星共绘",
                "消耗 1 天赋能量启用。队友攻击带有「色斑」或「干裂画布」的敌人时最终伤害 +25%；"
                        + "队友每次暴击为目标叠加 1 层色斑并给同场画师回复 3 点颜料（0.5s 冷却）；"
                        + "星夜/向日葵领域内全队移速 +20%、最终伤害 +15%。");

        STARRY_RIVER = define(r, "starry_river", "罗纳河上的星夜", 7, true, "元素,伤害",
                "常驻：暴击率 +20%；星夜引爆溅射半径 +3 格、溅射比例 65%→90%、连锁上限 +1。\n"
                        + "星夜领域内：敌人每秒额外 +1 层色斑；友方暴击率 +25%、暴击伤害 +30%；"
                        + "领域内每次引爆额外降下 3 道星光笔触，每道造成 180% 暗属性技能伤害。");
        SUNFLOWER = define(r, "sunflower", "向日葵", 6, true, "伤害,暴击",
                "常驻：颜料上限 +40；每拥有 10 点当前颜料，最终伤害 +2.5%（向日葵领域锁光期间按满颜料计算，最多 +35%）。\n"
                        + "光态期间（颜料 ≥60 或向日葵领域内）：攻击 +30%、攻速 +20%、暴伤 +35%；"
                        + "光态引爆伤害再 +50%、额外无视 25% 防御，并额外回复 5% 生命。");
        SELF_PORTRAIT = define(r, "self_portrait", "自画像·1889", 6, true, "生存,暴击",
                "常驻：暴击伤害 +35%；每触发 4 次厚涂引爆，进入 4s「灵感狂热」（引爆必暴且伤害 ×1.4）。\n"
                        + "生命低于 45% 时自动触发（冷却 45s）：获得 60 点颜料、30% 最大生命护盾，"
                        + "8s 内厚涂引爆与技能必定暴击且伤害翻倍。");

        CROWS = define(r, "crows", "麦田群鸦", 5, false, "伤害",
                "对生命低于 45% 的敌人最终伤害 +35%；击杀敌人后 6s 内移速 +20%、攻速 +20%、攻击力 +20%。");
        BEDROOM = define(r, "bedroom", "阿尔勒的卧室", 4, false, "生存,伤害",
                "进入战斗房间获得 25% 最大生命护盾，且每 20s 脱伤或击杀 3 名敌人补回 10% 护盾；"
                        + "拥有护盾期间最终伤害 +20%、攻速 +12%。");
        ABSINTHE = define(r, "absinthe", "苦艾酒", 3, false, "生存",
                "受到的治疗 +35%，过量治疗的 50% 转化为护盾（上限 25% 最大生命）；受治疗后 4s 内攻击力 +15%。");
        IRISES = define(r, "irises", "鸢尾花", 3, false, "生存,伤害",
                "每进入 1 个节点，永久获得 1 项随机加成（攻击 +8% / 最大生命 +10% / 暴击率 +6% / 额外减伤 +5% / 暴伤 +12%），最多 8 层。");
        CYPRESS = define(r, "cypress", "柏树", 4, false, "生存,伤害",
                "常驻：额外减伤 +8%、攻击力 +10%。生命低于 60% 时：额外减伤再 +15%、攻速 +25%、最终伤害 +25%。");
        RHONE = define(r, "rhone", "星空下的罗纳河", 5, false, "元素",
                "白天全伤害 +15%；夜晚或虚无之域中主动冷却 -15%，且光/暗伤害 +45%（若无光/暗来源则改为全伤害 +28%）。");
        CAFE = define(r, "cafe", "夜间露天咖啡座", 4, false, "资源,伤害",
                "进入商店节点时，团队获得 80 金币；并获得 1 层「暖意」（最多 5 层）：每层受到伤害 −5%、最终伤害 +6%。");

        IMPASTO_KNIFE = define(r, "impasto_knife", "厚涂刀法", 3, false, "伤害",
                "攻击速度 +18%，近战最终伤害 +20%；星夜画师本职额外使厚涂引爆伤害 +20%。");
        POINTILLISM = define(r, "pointillism", "点彩派", 4, false, "伤害,元素",
                "攻击有 40% 概率追加一段 60% 攻击力的光/暗折射笔触（0.4s 冷却）；"
                        + "星夜画师本职改为叠色斑时 50% 概率额外 +1 层，且溢彩增伤提升至每层 +25%。");
        GOLDEN_WHEAT = define(r, "golden_wheat", "金黄麦浪", 5, false, "伤害,暴击",
                "暴击伤害 +35%，无视目标 20% 防御；每次暴击使下一次技能或厚涂引爆最终伤害 +15%（最多 4 层 +60%，释放后消耗）。");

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

    private static Talent defineTeam(DlcRegistrar r, String key, String title, String description) {
        String id = "vangogh_" + key;
        DlcTalent talent = r.talent(id)
                .title(title)
                .theme(VgProf.DLC)
                .rarity(Talent.SPECIAL_RARITY)
                .exclusive(true)
                .team(true)
                .cost(1)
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

    public static Collection<Talent> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    public static boolean has(ServerPlayer player, Talent talent) {
        if (talent == null || player == null || !VgOrderGuard.talentsEnabled()) {
            return false;
        }
        if (ProfessionService.has(player, talent)) {
            return true;
        }
        return talent == STAR_CHORUS && VgProf.PROFESSION != null
                && ProfessionService.hasSpecial(player, VgProf.PROFESSION);
    }

    /** 玩家自身是否拥有团队天赋「群星共绘」。 */
    public static boolean hasTeamChorus(ServerPlayer player) {
        return has(player, STAR_CHORUS);
    }

    /** 同维度队伍内是否有人激活了「群星共绘」。 */
    public static boolean teamHasChorus(ServerPlayer player) {
        if (player == null || !VgOrderGuard.talentsEnabled()) {
            return false;
        }
        if (hasTeamChorus(player)) {
            return true;
        }
        MinecraftServer server = player.m_20194_();
        if (server == null) {
            return false;
        }
        for (ServerPlayer mate : server.m_6846_().m_11314_()) {
            if (mate != null && mate.m_6084_() && mate.m_9236_() == player.m_9236_() && hasTeamChorus(mate)) {
                return true;
            }
        }
        return false;
    }
}
