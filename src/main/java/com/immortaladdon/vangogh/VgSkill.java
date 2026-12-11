package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcSkill;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;

/** 主动「星夜降临 / 向日葵升起」：自动按颜料阈值决定形态，双形态随等级成长且蓝调享满档底座。 */
public final class VgSkill implements DlcSkill {

    public static final double BASE_COOLDOWN_SECONDS = VgBalance.SKILL_CD_BASE;
    public static final double MIN_COOLDOWN_SECONDS = VgBalance.SKILL_CD_MIN;
    public static final int BLUE_SECONDS = VgBalance.BLUE_DOMAIN_SECONDS;
    public static final int YELLOW_SECONDS = VgBalance.YELLOW_DOMAIN_SECONDS;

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
        double seconds = Math.max(MIN_COOLDOWN_SECONDS, BASE_COOLDOWN_SECONDS - Math.max(0, level));
        return (int) Math.round(seconds * 20.0);
    }

    @Override
    public int manaCost(int level) {
        return VgBalance.SKILL_MANA_BASE;
    }

    @Override
    public int manaCost(ServerPlayer player, int level) {
        int max = (int) Math.max(1.0,
                player.m_21133_(com.tearhpi.immortal.attribute.ModAttributes
                        .IMMORTAL_PLAYER_MAGIC_POINT_MAX.get()));
        return max > VgBalance.SKILL_MANA_HIGH_THRESHOLD
                ? (int) Math.floor(max * VgBalance.SKILL_MANA_HIGH_RATIO)
                : VgBalance.SKILL_MANA_BASE;
    }

    @Override
    public String description(int level, int battles) {
        String blueBurst = pct(VgBalance.initialBurstRate(false, level));
        String bluePulse = pct(VgBalance.domainPulseRate(false, level));
        String yellowBurst = pct(VgBalance.initialBurstRate(true, level));
        String yellowPulse = pct(VgBalance.domainPulseRate(true, level));
        return "瞬发，按当前颜料阈值展开双形态画境领域（消耗全部颜料灌注）：\n"
                + "【颜料 <60 · 星夜降临（暗）】（18s，半径 15×技能范围，每 15 颜料再 +1 格/+1s 最多 +3）："
                + "首段造成 " + blueBurst + " 暗伤，每秒产生 " + bluePulse + " 暗伤星涡脉冲并叠 2 层色斑、轻牵引与减速 30%；"
                + "友方光/暗 +30%、每 2s 净化、每 0.5s 回 2% 生命并点亮 1 层「星河」（每层光/暗 +4%、技能伤 +3%，至多 8 层，关域后保留 8s 余韵）。\n"
                + "【颜料 ≥60 · 向日葵升起（光）】（12s，半径 10×技能范围，每 20 颜料 +1 格/+1s 最多 +5）："
                + "领域期间自身锁定处于「向日葵·光」态；首段造成 " + yellowBurst + " 光伤，每秒绽放 " + yellowPulse + " 光伤笔触并叠 2 层色斑；"
                + "友方攻击 +35%、攻速 +35%、暴伤 +40%、每秒回 6% 生命（过量转护盾）。\n"
                + "领域内敌人每 1.5s 叠 1 层「涂抹」（最高 8 层）：非 Boss 每层 -5% 上限并在 ≤(10%+1%/层) 直接抹杀；Boss 改为每层受引爆与技能伤 +8%、无视 2% 防御。\n"
                + "领域内触发厚涂引爆延长 0.5s（最多 +4s）并追加 150% 落笔技能伤；领域自然结束时自动触发「终笔破画」引爆全场色斑。";
    }

    @Override
    public String upgradeDescription() {
        return "每级：冷却 -1s（最低 18s），大幅提升领域首段爆发与每秒脉冲伤害倍率。";
    }

    @Override
    public boolean cast(ServerPlayer player, int level) {
        return VgDomain.begin(player, level);
    }

    private static String pct(double ratio) {
        return String.format(Locale.ROOT, "%.0f%%", ratio * 100.0);
    }
}
