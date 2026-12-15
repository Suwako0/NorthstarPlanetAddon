package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.menu.VacuumPumpMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 真空装置界面：开关按钮 + 状态 / 转速 / 空间大小（需求 3.1.1「UI 与开关」）。
 *
 * <p>按钮点击走原版 {@code ServerboundContainerButtonClickPacket} → 服务端的
 * {@link VacuumPumpMenu#clickMenuButton}，因此不需要新增网络包。</p>
 */
public class VacuumPumpScreen extends AbstractContainerScreen<VacuumPumpMenu> {

    private static final ResourceLocation TEXTURE = IndustryModule.id("textures/gui/shuttle_panel.png");
    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9AA7B4;

    /**
     * 贴图里整块面板的高度，以及底边边框的厚度。
     *
     * <p>{@code shuttle_panel.png} 画的是 200×230 的完整面板（上下边框 + 中间分隔线）。
     * 真空装置界面只有 166 高，直接 {@code blit(…, 166)} 等于把面板底部连同底边框一起裁掉，
     * 界面上就会看到「下面被切了一刀」。这里改成两段贴：先贴顶部整段，再把贴图最下面的
     * {@link #BOTTOM_BORDER} 行补到面板底边，边框因此总是完整的。</p>
     */
    private static final int PANEL_TEXTURE_HEIGHT = 230;
    private static final int BOTTOM_BORDER = 8;

    private Button toggleButton;

    public VacuumPumpScreen(VacuumPumpMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 200;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        // 开关按钮放在「叠加」信息行（y=78）下方，避免多行状态时压住文字。
        this.toggleButton = Button.builder(toggleLabel(), button -> sendToggle())
                .bounds(leftPos + 8, topPos + 96, 120, 20)
                .build();
        addRenderableWidget(this.toggleButton);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.toggleButton != null) {
            this.toggleButton.setMessage(toggleLabel());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        // 1.21.1 的容器界面不会自动渲染悬浮信息，必须在 render 末尾自己调一次。
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    private Component toggleLabel() {
        return Component.translatable(menu.enabled()
                ? "northstar_planet_addon.industry.gui.vacuum_pump.enabled"
                : "northstar_planet_addon.industry.gui.vacuum_pump.disabled");
    }

    private void sendToggle() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return;
        }
        connection.send(new ServerboundContainerButtonClickPacket(menu.containerId, VacuumPumpMenu.BUTTON_TOGGLE));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // 顶部整段（含标题条与左右边框），再补上贴图最下方的底边框，避免面板底边被裁掉。
        int keep = Math.max(0, imageHeight - BOTTOM_BORDER);
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, keep);
        int remaining = imageHeight - keep;
        if (remaining > 0) {
            graphics.blit(TEXTURE, leftPos, topPos + keep,
                    0, PANEL_TEXTURE_HEIGHT - remaining, imageWidth, remaining);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("block.northstar_planet_addon.vacuum_pump"),
                8, 6, TEXT_COLOR, false);

        Component statusLabel = Component.translatable("northstar_planet_addon.industry.gui.vacuum_pump.status")
                .append(": ")
                .append(Component.translatable(menu.status().translationKey()));
        graphics.drawString(font, statusLabel, 8, 22, TEXT_COLOR, false);

        Component speedLabel = Component.translatable("northstar_planet_addon.industry.gui.vacuum_pump.speed")
                .append(": " + menu.speed() + " RPM");
        graphics.drawString(font, speedLabel, 8, 36, LABEL_COLOR, false);

        // 实测格数 / 当前档位上限：玩家看到「超限」时能立刻明白是房间太大还是转速太低。
        Component spaceLabel = Component.translatable("northstar_planet_addon.industry.gui.vacuum_pump.space")
                .append(": " + menu.spaceSize() + " / " + menu.capacity());
        graphics.drawString(font, spaceLabel, 8, 50, LABEL_COLOR, false);

        Component limitLabel = Component.translatable("northstar_planet_addon.industry.gui.vacuum_pump.limit")
                .append(": " + menu.capacity() + " (" + menu.speed() + " RPM)");
        graphics.drawString(font, limitLabel, 8, 64, LABEL_COLOR, false);

        // 叠加来源：同密闭空间里其它工作中的装置加的容量
        if (menu.capacity() > menu.baseCapacity()) {
            int stacked = menu.capacity() - menu.baseCapacity();
            Component stackLabel = Component.translatable("northstar_planet_addon.industry.gui.vacuum_pump.stacked")
                    .append(": +" + stacked + " (" + menu.baseCapacity() + " + " + stacked + ")");
            graphics.drawString(font, stackLabel, 8, 78, TEXT_COLOR, false);
        }
    }
}
