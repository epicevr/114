package com.immortaladdon.vangogh;

import com.tearhpi.immortal.game.GameController;
import com.tearhpi.immortal.game.settlement.SettlementData;
import com.tearhpi.immortal.profession.Profession;
import com.tearhpi.immortal.profession.ProfessionCombat;
import com.tearhpi.immortal.profession.ProfessionService;
import com.tearhpi.immortal.profession.Talent;
import com.tearhpi.immortal.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 星夜画师团队天赋「群星共绘」的能量激活逻辑（对齐雷狱/墨剑团队天赋规则）。 */
public final class VgTeam {

    public static final int COST = 1;
    /** 独立按钮动作编号，避开核心 0..99、职业合集 108..112 及框架 ≥200 段。 */
    public static final int ACTION_ENABLE = 178;

    private VgTeam() {
    }

    public static boolean canUse(ServerPlayer player) {
        if (player == null || !player.m_6084_() || player.m_5833_()) {
            return false;
        }
        GameController game = GameController.getInstance();
        if (game.isGameStarted() && !game.isAliveParticipant(player.m_20148_())) {
            return false;
        }
        return !TutorialService.active(player) && !ProfessionService.settlementPractice(player);
    }

    public static boolean activate(ServerPlayer player) {
        if (!canUse(player) || !VgProf.active(player) || !VgOrderGuard.talentsEnabled()) {
            return false;
        }
        Profession prof = VgProf.PROFESSION;
        Talent talent = VgTalents.STAR_CHORUS;
        if (prof == null || talent == null) {
            return false;
        }
        CompoundTag record = ProfessionService.data(player);
        int energy = ProfessionService.energy(player);
        if (energy < COST
                || ProfessionService.hasSpecial(player, prof)
                || ProfessionService.specialTakenByOther(player, prof)) {
            ProfessionService.sync(player);
            return false;
        }

        List<Profession> specials = new ArrayList<>(ProfessionService.specials(record));
        if (!specials.contains(prof)) {
            specials.add(prof);
        }
        record.m_128385_("Specials", specials.stream().mapToInt(Enum::ordinal).toArray());
        record.m_128379_("Special", true);
        record.m_128405_("Energy", energy - COST);

        MinecraftServer server = player.m_20194_();
        if (server != null) {
            if (GameController.getInstance().isAliveParticipant(player.m_20148_())) {
                SettlementData.get(server).addTalents(player.m_20148_(), 1);
            }
            ProfessionCombat.refreshAll(server);
            for (ServerPlayer mate : server.m_6846_().m_11314_()) {
                ProfessionService.sync(mate);
            }
        } else {
            ProfessionService.sync(player);
        }
        player.m_5661_(Component.m_237113_("§6已启用团队天赋：" + talent.title()), true);
        return true;
    }
}
