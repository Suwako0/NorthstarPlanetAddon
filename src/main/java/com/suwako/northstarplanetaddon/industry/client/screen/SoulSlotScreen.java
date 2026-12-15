package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 宇宙合金装备的魂灵插槽界面。
 *
 * <p>与纯净集矿器界面一样<b>纯代码绘制</b>：面板、槽位框、分隔线都在这里画，不依赖 png 底图，
 * 槽位坐标与 {@link SoulSlotMenu} 的常量一一对应。</p>
 *
 * <pre>
 *   标题 y=6            左侧：装备预览（x=28,y=28）+ 装备名（y=48）
 *                       右侧：「魂灵」标签 + 魂灵槽（x=100,y=28）
 *   y=58 / y=70         两行提示（仅可放入魂灵 / 潜行 + 右键打开）
 *   y=84                分隔线
 *   y=90 起             物品栏标题 → 3×9 主背包（y=100）→ 快捷栏（y=158）
 * </pre>
 */
public class SoulSlotScreen extends AbstractContainerScreen<SoulSlotMenu> {

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9AA7B4;
    private static final int FAINT_COLOR = 0x5E6B78;

    private static final int PANEL_BORDER = 0xFF10141A;
    private static final int PANEL_BORDER_INNER = 0xFF5A6672;
    private static final int PANEL_BG = 0xFF262D36;
    private static final int PANEL_HEADER = 0xFF1C222A;

    private static final int SLOT_FRAME_DARK = 0xFF0B0E12;
    private static final int SLOT_FRAME_LIGHT = 0xFF8C97A3;
    private static final int SLOT_FILL = 0xFF161B21;

    // ---- 与 SoulSlotMenu 一致的槽位坐标 ----
    private static final int SOUL_X = SoulSlotMenu.SOUL_SLOT_X;
    private static final int SOUL_Y = SoulSlotMenu.SOUL_SLOT_Y;
    private static final int INV_X = SoulSlotMenu.INV_X;
    private static final int INV_Y = SoulSlotMenu.INV_Y;
    private static final int HOTBAR_Y = SoulSlotMenu.HOTBAR_Y;

    /** 左侧装备预览与名称。 */
    private static final int ARMOR_ICON_X = 28;
    private static final int ARMOR_ICON_Y = 28;
    private static final int ARMOR_NAME_X = 8;
    private static final int ARMOR_NAME_Y = 48;
    private static final int ARMOR_NAME_WIDTH = 70;

    /** 提示文字区。 */
    private static final int HINT_ONLY_Y = 58;
    private static final int HINT_OPEN_Y = 70;
    private static final int SEPARATOR_Y = 84;
    /** 物品栏标题（原版写在玩家背包上方）。 */
    private static final int INVENTORY_LABEL_Y = 90;

    public SoulSlotScreen(SoulSlotMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 184;
        this.inventoryLabelY = INVENTORY_LABEL_Y;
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

        // 玩家背包 3×9 + 快捷栏
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, INV_X + col * 18, INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, INV_X + col * 18, HOTBAR_Y);
        }

        // 魂灵槽
        slotFrame(graphics, SOUL_X, SOUL_Y);

        // 被镶嵌装备的预览图标
        ItemStack armor = menu.armorPreview();
        if (!armor.isEmpty()) {
            graphics.renderItem(armor, left + ARMOR_ICON_X, top + ARMOR_ICON_Y);
        }

        // 分隔线（提示区与物品栏之间）
        graphics.fill(left + 7, top + SEPARATOR_Y, right - 7, top + SEPARATOR_Y + 1, PANEL_BORDER);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 5, TEXT_COLOR, false);

        // 左侧：被镶嵌装备的名称
        ItemStack armor = menu.armorPreview();
        if (!armor.isEmpty()) {
            String name = font.plainSubstrByWidth(armor.getHoverName().getString(), ARMOR_NAME_WIDTH);
            graphics.drawString(font, name, ARMOR_NAME_X, ARMOR_NAME_Y, LABEL_COLOR, false);
        }

        // 右侧：魂灵槽标签；空槽时在槽内画一个淡淡的「魂」字作为占位
        graphics.drawString(font,
                Component.translatable("northstar_planet_addon.industry.gui.soul_slot.slot"),
                SOUL_X, 18, LABEL_COLOR, false);
        if (!this.menu.getSlot(SoulSlotMenu.SLOT_SOUL).hasItem()) {
            graphics.drawCenteredString(font,
                    Component.translatable("northstar_planet_addon.industry.gui.soul_slot.empty_glyph"),
                    SOUL_X + 8, SOUL_Y + 4, FAINT_COLOR);
        }

        // 提示区
        graphics.drawString(font,
                Component.translatable("northstar_planet_addon.industry.gui.soul_slot.hint.only"),
                8, HINT_ONLY_Y, LABEL_COLOR, false);
        graphics.drawString(font,
                Component.translatable("northstar_planet_addon.industry.gui.soul_slot.hint.open"),
                8, HINT_OPEN_Y, FAINT_COLOR, false);

        // 物品栏标题
        graphics.drawString(font, playerInventoryTitle, 8, INVENTORY_LABEL_Y, LABEL_COLOR, false);
    }

    /** 空槽位悬停提示（有物品时交给原版渲染魂灵自己的 tooltip）。 */
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot == null || hoveredSlot.hasItem()) {
            return;
        }
        if (hoveredSlot.index == SoulSlotMenu.SLOT_SOUL) {
            graphics.renderTooltip(font,
                    Component.translatable("northstar_planet_addon.industry.gui.soul_slot.empty.tip"),
                    mouseX, mouseY);
        }
    }

    /** 一个 18×18 的槽位底框（深色内凹 + 亮色边）。 */
    private void slotFrame(GuiGraphics graphics, int x, int y) {
        int left = leftPos + x - 1;
        int top = topPos + y - 1;
        graphics.fill(left, top, left + 18, top + 18, SLOT_FRAME_DARK);
        graphics.fill(left + 1, top + 1, left + 19, top + 19, SLOT_FRAME_LIGHT);
        graphics.fill(left + 2, top + 2, left + 18, top + 18, SLOT_FILL);
    }
}
