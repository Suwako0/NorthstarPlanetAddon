package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.machine.MinerStatus;
import com.suwako.northstarplanetaddon.industry.menu.PureMinerMenu;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 纯净集矿器界面。
 *
 * <p>面板完全由代码绘制（不再复用 {@code machine.png} 的固定槽位图）：旧版本背景图自带的槽位和
 * {@link PureMinerMenu} 里的自定义槽位坐标对不上，导致槽位错位、相互重叠。</p>
 *
 * <p>布局（相对面板左上角，面板 176×166）：</p>
 * <pre>
 *   左栏 y=18/30/42/54/66  状态 / 档位 / 转速 / 间隔 / 进度
 *   y=76                   采掘进度条
 *   右栏 x=100             「钻头」标签 y=8 → 钻头槽 y=16 → 耐久条 y=35
 *                          「输出缓存」标签 y=43 → 3 格缓存 y=53
 *   y=84 起                玩家背包（3×9）+ 快捷栏
 * </pre>
 *
 * <p>槽位坐标必须与 {@link PureMinerMenu} 里的常量保持一致。</p>
 */
public class PureMinerScreen extends AbstractContainerScreen<PureMinerMenu> {

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9AA7B4;
    private static final int WARN_COLOR = 0xFFC94D;
    private static final int RUNNING_COLOR = 0x8FE08A;

    /** 面板配色。 */
    private static final int PANEL_BORDER = 0xFF10141A;
    private static final int PANEL_BORDER_INNER = 0xFF5A6672;
    private static final int PANEL_BG = 0xFF262D36;
    private static final int PANEL_HEADER = 0xFF1C222A;

    private static final int SLOT_FRAME_DARK = 0xFF0B0E12;
    private static final int SLOT_FRAME_LIGHT = 0xFF8C97A3;
    private static final int SLOT_FILL = 0xFF161B21;

    private static final int BAR_BACK = 0xFF10141A;
    private static final int BAR_PROGRESS = 0xFF3FA9C8;
    private static final int DURABILITY_OK = 0xFF7FD46A;
    private static final int DURABILITY_LOW = 0xFFE0C24A;
    private static final int DURABILITY_CRITICAL = 0xFFD4553F;

    // ---- 与 PureMinerMenu 一致的槽位坐标 ----
    private static final int DRILL_X = 100;
    private static final int DRILL_Y = 16;
    private static final int CACHE_X = 100;
    private static final int CACHE_Y = 53;
    private static final int CACHE_STEP = 20;
    private static final int CACHE_COUNT = PureMinerMenu.SLOT_CACHE_END - PureMinerMenu.SLOT_CACHE_START;

    /** 钻头耐久条（钻头槽正下方）。 */
    private static final int DURABILITY_X = DRILL_X;
    private static final int DURABILITY_Y = 35;
    private static final int DURABILITY_W = 18;
    private static final int DURABILITY_H = 3;

    /** 进度条（左栏底部）。 */
    private static final int BAR_X = 8;
    private static final int BAR_Y = 76;
    private static final int BAR_W = 84;
    private static final int BAR_H = 4;

    /**
     * 进度条在面板里的位置（对外公开）。
     *
     * <p>JEI 的 {@code registerGuiHandlers} 要用这三个数把「点这里查配方」的热区对到进度条上，
     * 所以它们必须是 {@code public static}，并且和上面三个绘制用常量保持同一个值。</p>
     */
    public static final int PROGRESS_BAR_X = BAR_X;
    public static final int PROGRESS_BAR_Y = BAR_Y;
    public static final int PROGRESS_BAR_W = BAR_W;
    public static final int PROGRESS_BAR_H = BAR_H;

    /** 玩家背包槽位起点（与 {@link PureMinerMenu} 的 8 + col*18 / 84 + row*18 一致）。 */
    private static final int INV_X = 8;
    private static final int INV_Y = 84;
    private static final int INV_COLS = 9;
    private static final int INV_ROWS = 3;
    private static final int HOTBAR_Y = 142;

    /** 左栏文字可用宽度（右侧 x=98 起是槽位区）。 */
    private static final int TEXT_MAX_WIDTH = 88;

    public PureMinerScreen(PureMinerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /**
     * 1.21.1 的 {@code AbstractContainerScreen#render} 不再自动调用 {@code renderTooltip}，
     * 原版界面都是在各自的 {@code render} 里手动补一次；漏掉这一步，槽位里的物品就永远不会弹悬浮信息。
     */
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

        // 玩家背包 3×9 + 快捷栏：原来靠背景贴图画框，改成纯代码后必须自己画，否则格子和物品都看不清
        for (int row = 0; row < INV_ROWS; row++) {
            for (int col = 0; col < INV_COLS; col++) {
                slotFrame(graphics, INV_X + col * 18, INV_Y + row * 18);
            }
        }
        for (int col = 0; col < INV_COLS; col++) {
            slotFrame(graphics, INV_X + col * 18, HOTBAR_Y);
        }

        slotFrame(graphics, DRILL_X, DRILL_Y);
        for (int i = 0; i < CACHE_COUNT; i++) {
            slotFrame(graphics, CACHE_X + i * CACHE_STEP, CACHE_Y);
        }

        // 钻头耐久条
        graphics.fill(left + DURABILITY_X, top + DURABILITY_Y,
                left + DURABILITY_X + DURABILITY_W, top + DURABILITY_Y + DURABILITY_H, BAR_BACK);
        float durability = menu.drillDurabilityFraction();
        int durabilityFilled = Math.round(DURABILITY_W * durability);
        if (durabilityFilled > 0) {
            graphics.fill(left + DURABILITY_X, top + DURABILITY_Y,
                    left + DURABILITY_X + durabilityFilled, top + DURABILITY_Y + DURABILITY_H,
                    durabilityColor(durability));
        }

        // 采掘进度条
        graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + BAR_W, top + BAR_Y + BAR_H, BAR_BACK);
        int filled = Math.round(BAR_W * menu.progressFraction());
        if (filled > 0) {
            graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + filled, top + BAR_Y + BAR_H, BAR_PROGRESS);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("block.northstar_planet_addon.pure_miner"),
                8, 5, TEXT_COLOR, false);

        Component statusLine = Component.translatable("northstar_planet_addon.industry.gui.pure_miner.status")
                .append(": ")
                .append(Component.translatable(menu.status().translationKey()));
        graphics.drawString(font, trunc(statusLine.getString()), 8, 18, statusColor(), false);

        graphics.drawString(font, trunc(tr("northstar_planet_addon.industry.gui.pure_miner.tier")
                + ": " + tierName()), 8, 30, LABEL_COLOR, false);

        graphics.drawString(font, trunc(tr("northstar_planet_addon.industry.gui.pure_miner.speed")
                + ": " + menu.speed() + " RPM"), 8, 42, LABEL_COLOR, false);

        graphics.drawString(font, trunc(tr("northstar_planet_addon.industry.gui.pure_miner.interval")
                + ": " + intervalText()), 8, 54, LABEL_COLOR, false);

        graphics.drawString(font, trunc(tr("northstar_planet_addon.industry.gui.pure_miner.progress")
                + ": " + Math.round(menu.progressFraction() * 100.0F) + "%"), 8, 66, LABEL_COLOR, false);

        // 槽位标注：让玩家一眼看出哪个是钻头、哪个是输出
        graphics.drawString(font, Component.translatable("northstar_planet_addon.industry.gui.pure_miner.slot.drill"),
                DRILL_X, 6, LABEL_COLOR, false);
        graphics.drawString(font, Component.translatable("northstar_planet_addon.industry.gui.pure_miner.slot.cache"),
                CACHE_X, 43, LABEL_COLOR, false);
    }

    /** 空槽位也给出说明（有物品时交给原版物品悬浮信息）。 */
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot == null || hoveredSlot.hasItem()) {
            return;
        }
        int index = hoveredSlot.index;
        if (index == PureMinerMenu.SLOT_DRILL) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.pure_miner.slot.drill.tip"),
                    mouseX, mouseY);
        } else if (index >= PureMinerMenu.SLOT_CACHE_START && index < PureMinerMenu.SLOT_CACHE_END) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.pure_miner.slot.cache.tip"),
                    mouseX, mouseY);
        }
    }

    /** 没有钻头时显示「—」，否则显示该钻头对应的矿池等级（低级 / 高级）。 */
    private String tierName() {
        DrillPoolTier tier = menu.drillTier();
        if (tier == null) {
            return "-";
        }
        return tr(tier == DrillPoolTier.HIGH
                ? "northstar_planet_addon.industry.gui.pure_miner.tier.high"
                : "northstar_planet_addon.industry.gui.pure_miner.tier.low");
    }

    /** 不工作时（间隔 0）显示「不工作」，否则显示 `N tick`。 */
    private String intervalText() {
        int interval = menu.intervalTicks();
        if (interval <= 0) {
            return tr("northstar_planet_addon.industry.gui.pure_miner.interval.none");
        }
        return interval + " t";
    }

    private int statusColor() {
        MinerStatus status = menu.status();
        if (status == MinerStatus.WORKING) {
            return RUNNING_COLOR;
        }
        if (status == MinerStatus.NO_POWER || status == MinerStatus.NOT_VACUUM
                || status == MinerStatus.NO_GROUND || status == MinerStatus.NO_DRILL
                || status == MinerStatus.OUTPUT_FULL) {
            return WARN_COLOR;
        }
        return LABEL_COLOR;
    }

    private static int durabilityColor(float fraction) {
        if (fraction > 0.5F) {
            return DURABILITY_OK;
        }
        if (fraction > 0.2F) {
            return DURABILITY_LOW;
        }
        return DURABILITY_CRITICAL;
    }

    /** 一个 18×18 的槽位底框（深色内凹 + 亮色边）。 */
    private void slotFrame(GuiGraphics graphics, int x, int y) {
        int left = leftPos + x - 1;
        int top = topPos + y - 1;
        graphics.fill(left, top, left + 18, top + 18, SLOT_FRAME_DARK);
        graphics.fill(left + 1, top + 1, left + 19, top + 19, SLOT_FRAME_LIGHT);
        graphics.fill(left + 2, top + 2, left + 18, top + 18, SLOT_FILL);
    }

    private String trunc(String text) {
        return font.plainSubstrByWidth(text, TEXT_MAX_WIDTH);
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }
}
