package com.immortaladdon.vangogh.client;

import com.immortaladdon.vangogh.VgBuffs;
import com.immortaladdon.vangogh.VgNetwork;
import com.immortaladdon.vangogh.VgProf;
import com.immortaldlc.core.DlcBuffs;
import com.mojang.blaze3d.systems.RenderSystem;
import com.tearhpi.uikit.render.UiPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 紧凑版「颜料」HUD：左下角小胶囊，无外发光。 */
@Mod.EventBusSubscriber(modid = "vangogh", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VgHud {

    private static final int PANEL_W = 132;
    private static final int PANEL_H = 32;
    private static final int MARGIN_X = 6;
    private static final int MARGIN_BOTTOM = 72;

    private static final int GOLD = 0xFFF2C230;
    private static final int BLUE = 0xFF1F3F8F;
    private static final int DEEP = 0xD90C1424;
    private static final int TEXT = 0xFFF5F1E6;
    private static final int TEXT_DIM = 0x99A9B4C9;
    private static final int TRACK = 0xFF16203A;
    private static final ResourceLocation WARMTH_ICON =
            new ResourceLocation("vangogh", "textures/mob_effect/warmth.png");
    private static final ResourceLocation GALAXY_ICON =
            new ResourceLocation("vangogh", "textures/mob_effect/galaxy.png");

    private VgHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91074_ == null || mc.f_91080_ != null || mc.f_91066_.f_92063_) {
            return;
        }
        if (!VgNetwork.active()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.f_91062_;
        int screenH = event.getWindow().m_85446_();
        int x = MARGIN_X;
        int y = screenH - MARGIN_BOTTOM;

        int value = VgNetwork.value();
        int max = VgNetwork.max();
        float ratio = Math.max(0.0f, Math.min(1.0f, (float) value / (float) max));
        boolean sunny = value >= VgProf.YELLOW_THRESHOLD;
        int accent = sunny ? GOLD : BLUE;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            UiPaint.fill(g, x, y, PANEL_W, PANEL_H, 6.0f, DEEP);
            UiPaint.stroke(g, x + 0.5f, y + 0.5f, PANEL_W - 1.0f, PANEL_H - 1.0f, 6.0f, 1.0f,
                    sunny ? 0x44F2C230 : 0x443F6FD8);
            UiPaint.fill(g, x + 1, y + 8, 1.5f, PANEL_H - 16, 0.75f, accent);

            // 小环形表
            float cx = x + 16.0f;
            float cy = y + PANEL_H / 2.0f;
            float radius = 10.0f;
            UiPaint.circle(g, cx, cy, radius, 0xFF111A30);
            drawArc(g, cx, cy, radius - 1.2f, ratio, accent);
            UiPaint.circle(g, cx, cy, 2.4f, accent);

            // 第一行：标题 + 数值
            String title = "颜料";
            UiPaint.flush(g);
            g.m_280056_(font, title, x + 30, y + 3, TEXT, false);
            String count = value + "/" + max;
            int countW = font.m_92895_(count);
            g.m_280056_(font, count, x + PANEL_W - 7 - countW, y + 3, sunny ? GOLD : TEXT, false);

            // 颜料条
            int barX = x + 30;
            int barY = y + 15;
            int barW = PANEL_W - 38;
            UiPaint.fill(g, barX, barY, barW, 4.0f, 2.0f, TRACK);
            float filled = barW * ratio;
            if (filled > 0.6f) {
                UiPaint.gradientH(g, barX, barY, filled, 4.0f, 2.0f,
                        0xFFE08A2B, sunny ? GOLD : 0xFF3F6FD8);
            }
            int tickX = barX + Math.round(barW * (float) VgProf.YELLOW_THRESHOLD / (float) max);
            UiPaint.fill(g, tickX, barY - 1, 1.0f, 6.0f, 0.0f, 0xAAFFFFFF);

            // 第三行：色调
            String state = sunny ? "向日葵 · 光" : "星夜 · 暗";
            UiPaint.flush(g);
            g.m_280056_(font, state, x + 30, y + 21, sunny ? GOLD : 0xFF7FA4E8, false);
        } finally {
            UiPaint.flush(g);
            RenderSystem.disableBlend();
        }

        drawBuffRow(g, font, x, y - 22, mc, VgBuffs.WARMTH, WARMTH_ICON, "暖意", GOLD);
        drawBuffRow(g, font, x, y - 44, mc, VgBuffs.GALAXY, GALAXY_ICON, "星河", 0xFF7FA4E8);
    }

    /**
     * 左下角的层数小胶囊：暖意 / 星河。
     * 这两个 effect 都是 invisible（原生 HUD 不显示），层数改由这里画；层数归零自动消失。
     */
    private static void drawBuffRow(GuiGraphics g, Font font, int x, int y, Minecraft mc,
                                    com.immortaldlc.api.DlcEffect effect, ResourceLocation icon,
                                    String label, int color) {
        int stacks;
        try {
            stacks = DlcBuffs.level(mc.f_91074_, effect);
        } catch (Throwable t) {
            return;
        }
        if (stacks <= 0) {
            return;
        }
        String text = label + " x" + stacks;
        int w = 20 + font.m_92895_(text) + 6;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            UiPaint.fill(g, x, y, w, 18, 5.0f, DEEP);
            UiPaint.stroke(g, x + 0.5f, y + 0.5f, w - 1.0f, 17.0f, 5.0f, 1.0f, (color & 0x00FFFFFF) | 0x44000000);
            UiPaint.flush(g);
            g.m_280163_(icon, x + 2, y + 1, 0.0f, 0.0f, 16, 16, 32, 32);
            g.m_280056_(font, text, x + 20, y + 5, color, false);
        } finally {
            UiPaint.flush(g);
            RenderSystem.disableBlend();
        }
    }

    private static void drawArc(GuiGraphics g, float cx, float cy, float r, float ratio, int color) {
        int segments = Math.max(1, Math.round(48 * Math.max(0.02f, ratio)));
        for (int i = 0; i <= segments; ++i) {
            double angle = -Math.PI / 2.0 + Math.PI * 2.0 * (i / 48.0);
            float px = (float) (cx + Math.cos(angle) * r);
            float py = (float) (cy + Math.sin(angle) * r);
            UiPaint.circle(g, px, py, 1.05f, color);
        }
    }
}
