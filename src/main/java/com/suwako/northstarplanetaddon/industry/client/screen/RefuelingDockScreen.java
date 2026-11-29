package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.menu.RefuelingDockMenu;
import com.suwako.northstarplanetaddon.industry.network.IndustryNetwork;
import com.suwako.northstarplanetaddon.industry.network.ShuttleActionPayload;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusCache;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusPayload;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 加注接口界面：别名编辑 + 缓存燃料 + 目标量 + 端点归属 + 火箭识别状态。
 *
 * <p>别名是控制器列表里显示的名字（配合维度 + 坐标），所以在这里改名最直观。</p>
 */
public class RefuelingDockScreen extends AbstractContainerScreen<RefuelingDockMenu> {

    private static final ResourceLocation TEXTURE = IndustryModule.id("textures/gui/shuttle_panel.png");

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9FB0C4;
    private static final int ERROR_COLOR = 0xFF7A6B;
    private static final int BAR_BACK = 0xFF10141A;
    private static final int BAR_FILL = 0xFF3FA9C8;
    private static final int LINE = 10;

    @Nullable
    private EditBox aliasBox;
    private boolean aliasLoaded;

    public RefuelingDockScreen(RefuelingDockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 200;
        this.imageHeight = 230;
    }

    @Override
    protected void init() {
        super.init();

        aliasBox = new EditBox(this.font, leftPos + 8, topPos + 96, 120, 16,
                Component.translatable("gui.northstar_planet_addon.dock.label.alias"));
        aliasBox.setMaxLength(32);
        aliasBox.setValue("");
        addRenderableWidget(aliasBox);

        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.dock.button.save_alias"),
                        button -> {
                            String alias = aliasBox == null ? "" : aliasBox.getValue();
                            PacketDistributor.sendToServer(new ShuttleActionPayload(
                                    menu.pos(), ShuttleActionPayload.ACTION_SET_ALIAS, 0, alias));
                        })
                .bounds(leftPos + 132, topPos + 96, 60, 16).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.dock.button.refresh"),
                        button -> IndustryNetwork.sendStatusRequest(menu.pos()))
                .bounds(leftPos + 8, topPos + 120, 88, 16).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.dock.button.unbind"),
                        button -> PacketDistributor.sendToServer(
                                new ShuttleActionPayload(menu.pos(), ShuttleActionPayload.ACTION_DOCK_UNBIND, 0)))
                .bounds(leftPos + 100, topPos + 120, 92, 16).build());

        IndustryNetwork.sendStatusRequest(menu.pos());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ShuttleStatusPayload status = ShuttleStatusCache.get(menu.pos());
        if (!aliasLoaded && status != null && aliasBox != null) {
            // 只在第一次拿到服务端别名时回填，避免覆盖玩家正在输入的内容。
            aliasBox.setValue(status.alias());
            aliasLoaded = true;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        ShuttleStatusPayload status = ShuttleStatusCache.get(menu.pos());
        int x = 8;
        int y = 6;

        graphics.drawString(font, Component.translatable("block.northstar_planet_addon.refueling_dock"),
                x, y, TEXT_COLOR, false);

        if (status == null) {
            graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.shuttle.waiting_data"),
                    x, 20, LABEL_COLOR, false);
            return;
        }

        int line = 17;

        String fluidName = status.bufferFluid().isEmpty()
                ? Component.translatable("gui.northstar_planet_addon.dock.label.empty").getString()
                : shortenFluid(status.bufferFluid());
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.dock.label.buffer",
                        fluidName + "   " + status.bufferMb() + " / " + status.bufferCapacity() + " mB")),
                x, line, TEXT_COLOR, false);

        // 缓存进度条
        int barWidth = 184;
        graphics.fill(x, line + 9, x + barWidth, line + 9 + 6, BAR_BACK);
        if (status.bufferCapacity() > 0) {
            int filled = Math.round(barWidth * Math.min(1.0F, status.bufferMb() / (float) status.bufferCapacity()));
            graphics.fill(x, line + 9, x + filled, line + 9 + 6, BAR_FILL);
        }
        line = 38;

        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.dock.label.target",
                        status.currentMb() + " / " + status.targetMb() + " mB")),
                x, line, TEXT_COLOR, false);
        line += LINE;

        ShuttleEndpointSide side = sideFromOrdinal(status.side());
        String roleKey = side == ShuttleEndpointSide.A
                ? "gui.northstar_planet_addon.dock.role.home"
                : side == ShuttleEndpointSide.B
                ? "gui.northstar_planet_addon.dock.role.remote"
                : null;
        String endpointText = Component.translatable(side.translationKey()).getString()
                + (roleKey == null ? "" : " · " + tr(roleKey));
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.dock.label.endpoint", endpointText)),
                x, line, side == ShuttleEndpointSide.UNKNOWN ? LABEL_COLOR : 0x8FE08A, false);
        line += LINE;

        graphics.drawString(font, line("gui.northstar_planet_addon.dock.label.rocket",
                        Component.translatable(status.rocketPresent()
                                ? "gui.northstar_planet_addon.dock.label.detected"
                                : "gui.northstar_planet_addon.dock.label.not_detected").getString()),
                x, line, status.rocketPresent() ? 0x8FE08A : LABEL_COLOR, false);
        line += LINE;

        graphics.drawString(font, line("gui.northstar_planet_addon.dock.label.binding",
                        Component.translatable(status.rocketBound()
                                ? "gui.northstar_planet_addon.dock.label.bound"
                                : "gui.northstar_planet_addon.dock.label.unbound").getString()),
                x, line, status.rocketBound() ? 0x8FE08A : LABEL_COLOR, false);
        line += LINE;

        boolean paused = status.enabled() && !status.redstonePowered() && !status.state().inFlightLike();
        String stateText = Component.translatable(status.state().translationKey()).getString();
        if (paused) {
            stateText = stateText + " · " + tr("gui.northstar_planet_addon.shuttle.label.redstone_paused");
        }
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.shuttle.label.state", stateText)),
                x, line, paused ? 0xFFC94D : TEXT_COLOR, false);
        line += LINE;

        Component errorText = status.error() == ShuttleError.NONE
                ? Component.translatable("gui.northstar_planet_addon.shuttle.label.none")
                : Component.translatable(status.error().translationKey());
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.shuttle.label.error", errorText.getString())),
                x, line, status.error() == ShuttleError.NONE ? LABEL_COLOR : ERROR_COLOR, false);

        graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.dock.label.alias_hint"),
                x, 85, LABEL_COLOR, false);
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    /** {@code 标签: 值}，标签来自语言文件，值由调用方拼好。 */
    private static String line(String labelKey, String value) {
        return tr(labelKey) + ": " + value;
    }

    private String trunc(String text) {
        return font.plainSubstrByWidth(text, 184);
    }

    private static String shortenFluid(String fluidId) {
        String result = fluidId;
        int colon = result.indexOf(':');
        if (colon >= 0) {
            result = result.substring(colon + 1);
        }
        return result;
    }

    private static ShuttleEndpointSide sideFromOrdinal(int ordinal) {
        ShuttleEndpointSide[] values = ShuttleEndpointSide.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : ShuttleEndpointSide.UNKNOWN;
    }
}
