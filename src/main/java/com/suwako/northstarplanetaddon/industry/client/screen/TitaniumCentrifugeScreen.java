package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.machine.CentrifugeStatus;
import com.suwako.northstarplanetaddon.industry.menu.TitaniumCentrifugeMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 钛离心机界面（需求 3.1.3 / 4.3）：进度、转速、罐内萃取液、固体输出、状态文案。
 *
 * <p>与 {@link PureMinerScreen} 一致：面板、槽位底框、进度条和液体罐全部由代码绘制。
 * 旧的 {@code textures/gui/machine.png} 自带一组固定深色方块，和菜单里的槽位坐标对不上，
 * 既造成画面错乱，也没有给玩家背包画格子，因此不再使用那张背景图。</p>
 *
 * <p>布局（相对面板左上角，面板 176×166）：</p>
 * <pre>
 *   左栏 x=8     y=18/30/42/54  状态 / 萃取液 / 转速 / 进度
 *                y=66           加工进度条
 *   右栏 x=100   「输入」标签 y=6 → 输入槽 y=16
 *   右栏 x=140   「输出」标签 y=6 → 输出槽 y=16
 *                「萃取液」标签 y=38 → 液体罐 y=44
 *   y=80 起      玩家背包分隔线与 3×9 + 快捷栏
 * </pre>
 *
 * <p>槽位坐标必须与 {@link TitaniumCentrifugeMenu} 里的常量保持一致。</p>
 */
public class TitaniumCentrifugeScreen extends AbstractContainerScreen<TitaniumCentrifugeMenu> {

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9AA7B4;
    private static final int WARN_COLOR = 0xFFC94D;
    private static final int RUNNING_COLOR = 0x8FE08A;

    /** 面板配色（与 PureMinerScreen 相同）。 */
    private static final int PANEL_BORDER = 0xFF10141A;
    private static final int PANEL_BORDER_INNER = 0xFF5A6672;
    private static final int PANEL_BG = 0xFF262D36;
    private static final int PANEL_HEADER = 0xFF1C222A;

    private static final int SLOT_FRAME_DARK = 0xFF0B0E12;
    private static final int SLOT_FRAME_LIGHT = 0xFF8C97A3;
    private static final int SLOT_FILL = 0xFF161B21;

    private static final int BAR_BACK = 0xFF10141A;
    private static final int BAR_PROGRESS = 0xFF3FA9C8;
    /** 月华萃取液在界面里的显示色（月蓝带淡紫，见贴图 block/lunar_extract_still.png）。 */
    private static final int TANK_FLUID = 0xFF8FB8E8;
    /** 真空灯「本条不是真空配方」的颜色。 */
    private static final int VACUUM_IDLE = 0xFF4A525C;

    // ---- 与 TitaniumCentrifugeMenu 一致的槽位坐标 ----
    private static final int INPUT_X = 100;
    private static final int INPUT_Y = 16;
    private static final int OUTPUT_X = 140;
    private static final int OUTPUT_Y = 16;

    /** 竖直流体罐（输出槽正下方）。 */
    private static final int TANK_X = 140;
    private static final int TANK_Y = 44;
    private static final int TANK_W = 18;
    private static final int TANK_H = 28;

    /** 真空配方指示小方块（输出槽右侧）。 */
    private static final int VACUUM_X = 162;
    private static final int VACUUM_Y = 18;
    private static final int VACUUM_SIZE = 6;

    /** 加工进度条（左栏底部）。 */
    private static final int BAR_X = 8;
    private static final int BAR_Y = 66;
    private static final int BAR_W = 84;
    private static final int BAR_H = 4;

    /**
     * 进度条在面板里的位置（对外公开）。
     *
     * <p>JEI 的 {@code registerGuiHandlers} 要用这几个数把「点这里查配方」的热区对到进度条上，
     * 所以它们必须是 {@code public static}，并且和上面绘制用的常量保持同一个值。</p>
     */
    public static final int PROGRESS_BAR_X = BAR_X;
    public static final int PROGRESS_BAR_Y = BAR_Y;
    public static final int PROGRESS_BAR_W = BAR_W;
    public static final int PROGRESS_BAR_H = BAR_H;

    /** 玩家背包槽位起点（与 TitaniumCentrifugeMenu 的 8 + col*18 / 84 + row*18 一致）。 */
    private static final int INV_X = 8;
    private static final int INV_Y = 84;
    private static final int INV_COLS = 9;
    private static final int INV_ROWS = 3;
    private static final int HOTBAR_Y = 142;

    /** 左栏文字可用宽度（右侧 x=98 起是槽位区）。 */
    private static final int TEXT_MAX_WIDTH = 88;

    public TitaniumCentrifugeScreen(TitaniumCentrifugeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /** 1.21.1 的容器界面不会自动渲染悬浮信息，必须在 render 末尾自己调一次。 */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        int right = left + imageWidth;
        int bottom = top + imageHeight;

        // 面板：外暗边 → 亮边 → 底色 → 顶部标题条
        graphics.fill(left - 1, top - 1, right + 1, bottom + 1, PANEL_BORDER);
        graphics.fill(left, top, right, bottom, PANEL_BORDER_INNER);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, PANEL_BG);
        graphics.fill(left + 1, top + 1, right - 1, top + 16, PANEL_HEADER);
        // 玩家背包分隔线
        graphics.fill(left + 7, top + 80, right - 7, top + 81, PANEL_BORDER);

        // 玩家背包 3×9 + 快捷栏：必须自己画，否则只能看到物品、看不到格子
        for (int row = 0; row < INV_ROWS; row++) {
            for (int col = 0; col < INV_COLS; col++) {
                slotFrame(graphics, INV_X + col * 18, INV_Y + row * 18);
            }
        }
        for (int col = 0; col < INV_COLS; col++) {
            slotFrame(graphics, INV_X + col * 18, HOTBAR_Y);
        }

        slotFrame(graphics, INPUT_X, INPUT_Y);
        slotFrame(graphics, OUTPUT_X, OUTPUT_Y);

        // 加工进度条
        graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + BAR_W, top + BAR_Y + BAR_H, BAR_BACK);
        int filled = Math.round(BAR_W * menu.progressFraction());
        if (filled > 0) {
            graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + filled, top + BAR_Y + BAR_H, BAR_PROGRESS);
        }

        // 流体罐：底对齐的液面
        graphics.fill(left + TANK_X, top + TANK_Y, left + TANK_X + TANK_W, top + TANK_Y + TANK_H, BAR_BACK);
        int capacity = menu.tankCapacity();
        if (capacity > 0) {
            int height = Math.min(TANK_H, Math.round(TANK_H * (menu.tankAmount() / (float) capacity)));
            if (height > 0) {
                graphics.fill(left + TANK_X, top + TANK_Y + TANK_H - height,
                        left + TANK_X + TANK_W, top + TANK_Y + TANK_H, TANK_FLUID);
            }
        }
        outline(graphics, left + TANK_X, top + TANK_Y, TANK_W, TANK_H, SLOT_FRAME_DARK);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("block.northstar_planet_addon.titanium_centrifuge"),
                8, 5, TEXT_COLOR, false);

        Component statusLine = Component.translatable("northstar_planet_addon.industry.gui.titanium_centrifuge.status")
                .append(": ")
                .append(Component.translatable(menu.status().translationKey()));
        graphics.drawString(font, trunc(statusLine.getString()), 8, 18, statusColor(), false);

        String tankLine = tr("northstar_planet_addon.industry.gui.titanium_centrifuge.tank")
                + ": " + menu.tankAmount() + " / " + menu.tankCapacity() + " mB";
        graphics.drawString(font, trunc(tankLine), 8, 30, TEXT_COLOR, false);

        String speedLine = tr("northstar_planet_addon.industry.gui.titanium_centrifuge.speed")
                + ": " + menu.speed() + " RPM";
        graphics.drawString(font, trunc(speedLine), 8, 42, LABEL_COLOR, false);

        String progressLine = tr("northstar_planet_addon.industry.gui.titanium_centrifuge.progress")
                + ": " + Math.round(menu.progressFraction() * 100.0F) + "%";
        graphics.drawString(font, trunc(progressLine), 8, 54, LABEL_COLOR, false);

        // 槽位标注：让玩家一眼看出哪个是输入、哪个是固体输出、哪个是液体罐。
        // 右栏只剩 36px（x=140 到面板右沿 176），"Solid output" / "Output tank" 这类长文案会画到面板外，
        // 所以右栏两处一律用短标签键，并在超宽时再截一次（英文短键也留足余量）。
        graphics.drawString(font, Component.translatable("northstar_planet_addon.industry.gui.titanium_centrifuge.slot.input"),
                INPUT_X, 6, LABEL_COLOR, false);
        graphics.drawString(font, truncAt(Component.translatable(
                        "northstar_planet_addon.industry.gui.titanium_centrifuge.slot.output.short").getString(),
                        OUTPUT_X, 4), OUTPUT_X, 6, LABEL_COLOR, false);
        graphics.drawString(font, truncAt(Component.translatable(
                        "northstar_planet_addon.industry.gui.titanium_centrifuge.tank.short").getString(),
                        TANK_X, 4), TANK_X, 38, LABEL_COLOR, false);

        // 真空灯恒显示：灰 = 本条不是真空配方，淡蓝 = 正在真空里工作，橙色 = 真空配方但真空已失效。
        // 原来「非真空配方」时整灯不画，玩家会以为这台机器没有真空判定。
        int vacuumColor = !menu.requiresVacuum()
                ? VACUUM_IDLE
                : menu.status() == CentrifugeStatus.RUNNING_VACUUM ? TANK_FLUID : WARN_COLOR;
        graphics.fill(VACUUM_X, VACUUM_Y, VACUUM_X + VACUUM_SIZE, VACUUM_Y + VACUUM_SIZE, vacuumColor);
    }

    /** 空槽位也给出说明（有物品时交给原版物品悬浮信息）。储罐与真空灯同样有悬停提示。 */
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        // 鼠标坐标是屏幕坐标，槽位/储罐/灯都是「面板内相对坐标」，所以要减掉面板左上角。
        int localX = mouseX - leftPos;
        int localY = mouseY - topPos;

        if (inside(localX, localY, TANK_X, TANK_Y, TANK_W, TANK_H)) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.titanium_centrifuge.tank")
                            .append("\n")
                            .append(Component.translatable(
                                    "northstar_planet_addon.industry.gui.titanium_centrifuge.tank.tip",
                                    menu.tankAmount(), menu.tankCapacity())),
                    mouseX, mouseY);
            return;
        }
        if (inside(localX, localY, VACUUM_X, VACUUM_Y, VACUUM_SIZE, VACUUM_SIZE)) {
            String key = !menu.requiresVacuum()
                    ? "northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.idle"
                    : menu.status() == CentrifugeStatus.RUNNING_VACUUM
                    ? "northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.active"
                    : "northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.lost";
            graphics.renderTooltip(font, Component.translatable(key), mouseX, mouseY);
            return;
        }

        if (hoveredSlot == null || hoveredSlot.hasItem()) {
            return;
        }
        int index = hoveredSlot.index;
        if (index == TitaniumCentrifugeMenu.SLOT_INPUT) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.titanium_centrifuge.slot.input.tip"),
                    mouseX, mouseY);
        } else if (index == TitaniumCentrifugeMenu.SLOT_OUTPUT) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.titanium_centrifuge.slot.output.tip"),
                    mouseX, mouseY);
        }
    }

    private static boolean inside(int x, int y, int boxX, int boxY, int boxW, int boxH) {
        return x >= boxX && x < boxX + boxW && y >= boxY && y < boxY + boxH;
    }

    private int statusColor() {
        CentrifugeStatus status = menu.status();
        if (status == CentrifugeStatus.RUNNING || status == CentrifugeStatus.RUNNING_VACUUM) {
            return RUNNING_COLOR;
        }
        if (status == CentrifugeStatus.NO_POWER || status == CentrifugeStatus.PAUSED_NO_VACUUM
                || status == CentrifugeStatus.OUTPUT_FULL) {
            return WARN_COLOR;
        }
        return LABEL_COLOR;
    }

    /** 一个 18×18 的槽位底框（深色内凹 + 亮色边）。 */
    private void slotFrame(GuiGraphics graphics, int x, int y) {
        int left = leftPos + x - 1;
        int top = topPos + y - 1;
        graphics.fill(left, top, left + 18, top + 18, SLOT_FRAME_DARK);
        graphics.fill(left + 1, top + 1, left + 19, top + 19, SLOT_FRAME_LIGHT);
        graphics.fill(left + 2, top + 2, left + 18, top + 18, SLOT_FILL);
    }

    private void outline(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y, x + 1, y + height, color);
        graphics.fill(x + width - 1, y, x + width, y + height, color);
    }

    private String trunc(String text) {
        return font.plainSubstrByWidth(text, TEXT_MAX_WIDTH);
    }

    /**
     * 从 {@code x} 画到面板右沿（留 4px 内边距）能放下多少画多少。
     *
     * <p>右栏标签的可用宽度随 x 变化（输入槽 36px、输出槽/储罐 32px），写死常量很容易在
     * 英文语言下越界，所以统一按「右沿 - x - 4」截断。</p>
     */
    private String truncAt(String text, int x, int rightPadding) {
        int available = Math.max(8, imageWidth - rightPadding - x);
        return font.plainSubstrByWidth(text, available);
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }
}
