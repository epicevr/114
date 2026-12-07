package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcSkill;
import net.minecraft.server.level.ServerPlayer;

/** 主动「星夜降临 / 向日葵升起」：冷却与耗蓝由框架 SkillRuntime 处理。 */
public final class VgSkill implements DlcSkill {

    public static final double BASE_COOLDOWN_SECONDS = 45.0;
    public static final double MIN_COOLDOWN_SECONDS = 30.0;
    public static final int BLUE_SECONDS = 16;
    public static final int YELLOW_SECONDS = 10;

    @Override
    public String title() {
        return "星夜降临";
    }

    @Override
    public String icon() {
        return "vangogh_skill";
    }

    @Override
    public int cooldownTicks(int level) {
        double seconds = Math.max(MIN_COOLDOWN_SECONDS, BASE_COOLDOWN_SECONDS - (Math.max(1, level) - 1));
        return (int) Math.round(seconds * 20.0);
    }

    @Override
    public int manaCost(int level) {
        return 60;
    }

    @Override
    public int manaCost(ServerPlayer player, int level) {
        int max = (int) Math.max(1.0,
                player.m_21133_(com.tearhpi.immortal.attribute.ModAttributes
                        .IMMORTAL_PLAYER_MAGIC_POINT_MAX.get()));
        return max > 200 ? (int) Math.floor(max * 0.35) : 60;
    }

    @Override
    public String description(int level, int battles) {
        return "瞬发，展开以自身为中心的「星夜」领域（16s，半径 12×技能范围）："
                + "敌人每秒叠加 1 层色斑并减速 15%；友方光/暗伤害 +25%、每 2s 净化、持续回复生命；"
                + "每 0.25s 点亮 1 层「星河」（每层光/暗 +3%，至多 6 层）。\n"
                + "颜料 ≥60 时改为「向日葵」（10s，半径 10）：友方攻击 +35%、攻速 +35%、每秒回复 8% 生命上限，敌人每秒叠 1 层色斑。\n"
                + "领域内敌人每 1.5s 叠加 1 层「涂抹」（最高 8 层，每层 -5% 生命值上限），每次叠层 5% 概率直接清空生命值；对 BOSS 无效。\n"
                + "施放消耗全部颜料：每 20 点使半径 +1、持续 +1s（最多 +5）。冷却 45s（每级 -1s），耗蓝 60。";
    }

    @Override
    public String upgradeDescription() {
        return "每级：冷却 -1s（最低 30s）。领域持续与半径不随等级变化，改由颜料灌注决定。";
    }

    @Override
    public boolean cast(ServerPlayer player, int level) {
        return VgDomain.begin(player, level);
    }
}
