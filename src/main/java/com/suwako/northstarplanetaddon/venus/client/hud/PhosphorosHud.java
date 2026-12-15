package com.suwako.northstarplanetaddon.venus.client.hud;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.network.BarometerCache;
import com.suwako.northstarplanetaddon.venus.network.ClientMonsoonCache;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * 客户端 HUD：气压计读数（5 秒自动淡出）+ Boss 弱点提示。
 *
 * <p>只注册在 {@code Dist.CLIENT} + mod bus，服务端不会加载本类。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PhosphorosHud {

    private static final int TEXT_COLOR = 0xFFE8F4FF;
    private static final int ICON_COLOR = 0xFF5D9BD6;

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(VenusModule.id("hud"), PhosphorosHud::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        int width = graphics.guiWidth();

        // ---------------- 气压计读数（温度 / 腐蚀 / 季风） ----------------
        boolean barometerVisible = BarometerCache.isVisible();
        if (barometerVisible) {
            // 季风进行中显示剩余秒数，否则显示距下一次的天数（数据来自酸雨季风状态机）
            Component monsoon = ClientMonsoonCache.isActive()
                    ? Component.translatable("hud.northstar_planet_addon.monsoon.active",
                    ClientMonsoonCache.remainingSeconds())
                    : Component.translatable("hud.northstar_planet_addon.monsoon.next",
                    BarometerCache.daysToMonsoon());
            Component barometer = Component.translatable("hud.northstar_planet_addon.barometer",
                    Math.round(BarometerCache.temperature()),
                    BarometerCache.corrosion(),
                    monsoon);
            // WP-9（9.2.4）：整行按实际文本宽度右对齐。旧实现把左边界写死在 width-152，
            // 季风文案一变长（中文 + 三位数秒数）就会从屏幕右边裁掉。
            int barometerWidth = minecraft.font.width(barometer);
            int x = Math.max(8, width - 8 - barometerWidth);
            int y = 8;
            graphics.fill(x - 2, y + 2, x + barometerWidth + 2, y + 8, 0xAA000000);
            graphics.fill(x - 1, y + 3, x + barometerWidth + 1, y + 7, ICON_COLOR);
            graphics.drawString(minecraft.font, barometer, x, y + 12, TEXT_COLOR, false);
        }

        // ---------------- Boss 状态提示（轨道四态循环优先；无四态循环的 Boss 显示弱点提示） ----------------
        AbstractBossEntity boss = minecraft.level == null ? null : minecraft.level.getEntitiesOfClass(
                AbstractBossEntity.class, minecraft.player.getBoundingBox().inflate(48.0D),
                entity -> entity.isAlive() && !entity.isDormant()
                        && (entity.usesOrbitalCycle() || !entity.getWeakPoints().isEmpty()))
                .stream().findFirst().orElse(null);
        if (boss == null) {
            return;
        }
        int lineY = barometerVisible ? 8 + 12 + 12 : 8;
        if (boss.usesOrbitalCycle()) {
            AbstractBossEntity.OrbitalCycleState state = boss.getOrbitalCycleState();
            String key = "hud.northstar_planet_addon.orbital_state."
                    + state.name().toLowerCase(java.util.Locale.ROOT);
            int color = switch (state) {
                case RECOVERING -> 0xFFFFD35A;
                case VULNERABLE -> 0xFF7DF9FF;
                case NOVA_CAST -> 0xFFFF5E5E;
                case COMBAT -> 0xFFB8C4D4;
            };
            Component line = Component.translatable(key);
            int lineX = width - 8 - minecraft.font.width(line);
            graphics.drawString(minecraft.font, line, Math.max(8, lineX), lineY, color, true);
            return;
        }
        int exposed = 0;
        for (int i = 0; i < boss.getWeakPoints().size(); i++) {
            if (boss.isWeakPointExposed(i)) {
                exposed++;
            }
        }
        Component line = Component.translatable("hud.northstar_planet_addon.weak_points", exposed,
                boss.getWeakPoints().size());
        int lineX = width - 8 - minecraft.font.width(line);
        graphics.drawString(minecraft.font, line, Math.max(8, lineX), lineY,
                exposed > 0 ? 0xFFFFD37A : 0xFF8A9098, true);
    }

    private PhosphorosHud() {
    }
}
