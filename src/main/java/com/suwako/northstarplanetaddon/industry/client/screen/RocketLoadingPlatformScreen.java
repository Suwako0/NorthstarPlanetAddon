package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.menu.RocketLoadingPlatformMenu;
import com.suwako.northstarplanetaddon.industry.network.IndustryNetwork;
import com.suwako.northstarplanetaddon.industry.network.RocketLoadingPlatformStatusCache;
import com.suwako.northstarplanetaddon.industry.network.RocketLoadingPlatformStatusPayload;
import com.suwako.northstarplanetaddon.industry.network.ShuttleActionPayload;
import com.suwako.northstarplanetaddon.industry.shuttle.data.LoadingPlatformMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 火箭装卸平台界面。
 *
 * <p>布局（面板 200×230，与 {@code shuttle_panel.png} 同尺寸）。竖向分区，互不重叠：</p>
 * <pre>
 *   5–14    标题
 *   16–32   装货 / 卸货 / 切换模式
 *   34–50   -5s / +5s / 刷新
 *   54      模式
 *   64      等待时长 + 剩余秒数
 *   74      控制器绑定（已绑定 / 未被绑定 + 控制器坐标）
 *   84      火箭识别 + 保险库数量 + 缓存件数
 *   94      周期状态（等待停靠 / 就绪 / 装卸中 / 已完成 / 缓存未清空）
 *   104     进度条（3px）
 *   110     「物品缓存」标签
 *   120     缓存 9 格
 *   142     「背包」标签
 *   152     背包 3×9
 *   210     快捷栏
 * </pre>
 *
 * <p><b>所有文字都读服务端快照</b>（{@link RocketLoadingPlatformStatusPayload}），
 * 不读 {@code ContainerData} 也不读客户端的方块实体 —— 后者是"控制器说已绑定、平台说未绑定"
 * 这类自相矛盾显示的根因。</p>
 */
public class RocketLoadingPlatformScreen extends AbstractContainerScreen<RocketLoadingPlatformMenu> {

    private static final ResourceLocation TEXTURE = IndustryModule.id("textures/gui/shuttle_panel.png");

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9FB0C4;
    private static final int OK_COLOR = 0x8FE08A;
    private static final int WARN_COLOR = 0xFFC94D;

    private static final int SLOT_FRAME_DARK = 0xFF0B0E12;
    private static final int SLOT_FRAME_LIGHT = 0xFF8C97A3;
    private static final int SLOT_FILL = 0xFF161B21;

    private static final int BAR_BACK = 0xFF10141A;
    private static final int BAR_FILL = 0xFF3FA9C8;

    private static final int BUTTON_HEIGHT = 16;

    /** 缓存 9 格与玩家背包的槽位坐标（必须与 {@link RocketLoadingPlatformMenu} 一致）。 */
    private static final int CACHE_X = RocketLoadingPlatformMenu.CACHE_X;
    private static final int CACHE_Y = RocketLoadingPlatformMenu.CACHE_Y;
    private static final int CACHE_STEP = RocketLoadingPlatformMenu.CACHE_STEP;
    private static final int CACHE_LABEL_Y = RocketLoadingPlatformMenu.CACHE_LABEL_Y;
    private static final int INV_X = RocketLoadingPlatformMenu.INV_X;
    private static final int INV_Y = RocketLoadingPlatformMenu.INV_Y;
    private static final int INV_LABEL_Y = RocketLoadingPlatformMenu.INV_LABEL_Y;
    private static final int HOTBAR_Y = RocketLoadingPlatformMenu.HOTBAR_Y;

    // ---- 文字行（与上面注释里的分区表一致，改这里要顺手核对不重叠） ----
    private static final int ROW_MODE = 54;
    private static final int ROW_WAIT = 64;
    private static final int ROW_BINDING = 74;
    private static final int ROW_ROCKET = 84;
    private static final int ROW_STATUS = 94;
    private static final int BAR_Y = 104;
    private static final int BAR_HEIGHT = 3;

    public RocketLoadingPlatformScreen(RocketLoadingPlatformMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 200;
        this.imageHeight = 230;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /** 1.21.1 的容器界面不会自动渲染悬浮信息，必须在 render 末尾自己调一次。 */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.loading_platform.mode.load"),
                        button -> send(ShuttleActionPayload.ACTION_LOADING_PLATFORM_SET_MODE,
                                LoadingPlatformMode.LOAD.ordinal(), ""))
                .bounds(x + 8, y + 16, 60, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.loading_platform.mode.unload"),
                        button -> send(ShuttleActionPayload.ACTION_LOADING_PLATFORM_SET_MODE,
                                LoadingPlatformMode.UNLOAD.ordinal(), ""))
                .bounds(x + 72, y + 16, 60, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.loading_platform.button.toggle"),
                        button -> send(ShuttleActionPayload.ACTION_LOADING_PLATFORM_TOGGLE_MODE, 0, ""))
                .tooltip(Tooltip.create(Component.translatable("gui.northstar_planet_addon.loading_platform.button.toggle.tip")))
                .bounds(x + 136, y + 16, 56, BUTTON_HEIGHT).build());

        addRenderableWidget(Button.builder(Component.literal("-5s"),
                        button -> send(ShuttleActionPayload.ACTION_LOADING_PLATFORM_ADJUST_WAIT,
                                -RocketLoadingPlatformBlockEntity.WAIT_STEP_SECONDS, ""))
                .bounds(x + 8, y + 34, 40, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal("+5s"),
                        button -> send(ShuttleActionPayload.ACTION_LOADING_PLATFORM_ADJUST_WAIT,
                                RocketLoadingPlatformBlockEntity.WAIT_STEP_SECONDS, ""))
                .bounds(x + 52, y + 34, 40, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.loading_platform.button.refresh"),
                        button -> IndustryNetwork.sendStatusRequest(menu.pos()))
                .bounds(x + 136, y + 34, 56, BUTTON_HEIGHT).build());

        IndustryNetwork.sendStatusRequest(menu.pos());
    }

    private void send(int action, int value, String text) {
        PacketDistributor.sendToServer(new ShuttleActionPayload(menu.pos(), action, value, text));
    }

    // ------------------------------------------------------------------ 渲染

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);

        // 缓存 9 格 + 玩家背包 3×9 + 快捷栏：机器槽的框必须自己画，否则物品与格子看不清。
        for (int i = 0; i < RocketLoadingPlatformBlockEntity.CACHE_SIZE; i++) {
            slotFrame(graphics, CACHE_X + i * CACHE_STEP, CACHE_Y);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, INV_X + col * 18, INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, INV_X + col * 18, HOTBAR_Y);
        }

        // 装卸进度条（ROW_STATUS 下方独立一条，不压文字也不压槽位）
        RocketLoadingPlatformStatusPayload status = status();
        graphics.fill(leftPos + 8, topPos + BAR_Y, leftPos + 192, topPos + BAR_Y + BAR_HEIGHT, BAR_BACK);
        int filled = Math.round(184 * progressFraction(status));
        if (filled > 0) {
            graphics.fill(leftPos + 8, topPos + BAR_Y, leftPos + 8 + filled, topPos + BAR_Y + BAR_HEIGHT, BAR_FILL);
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

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("block.northstar_planet_addon.rocket_loading_platform"),
                8, 5, TEXT_COLOR, false);

        RocketLoadingPlatformStatusPayload status = status();
        if (status == null) {
            graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.shuttle.waiting_data"),
                    8, ROW_MODE, LABEL_COLOR, false);
            slotLabels(graphics);
            return;
        }

        LoadingPlatformMode mode = LoadingPlatformMode.byOrdinal(status.mode());

        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.loading_platform.label.mode",
                        Component.translatable(mode.translationKey()).getString())),
                8, ROW_MODE, mode == LoadingPlatformMode.LOAD ? OK_COLOR : WARN_COLOR, false);

        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.loading_platform.label.wait",
                        status.waitSeconds() + "s   " + tr("gui.northstar_planet_addon.loading_platform.label.remaining",
                                Math.max(0, Mth.ceil(status.remainingTicks() / 20.0F)) + "s"))),
                8, ROW_WAIT, TEXT_COLOR, false);

        String bindText = tr(status.bound()
                ? "gui.northstar_planet_addon.loading_platform.label.bound"
                : "gui.northstar_planet_addon.loading_platform.label.unbound");
        String controller = status.controllerPos().isEmpty() ? "" : " · " + status.controllerPos();
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.loading_platform.label.binding",
                        bindText + controller)),
                8, ROW_BINDING, status.bound() ? OK_COLOR : LABEL_COLOR, false);

        String rocketText = tr(status.rocketPresent()
                ? "gui.northstar_planet_addon.loading_platform.label.rocket_present"
                : "gui.northstar_planet_addon.loading_platform.label.rocket_absent");
        String vaults = tr("gui.northstar_planet_addon.loading_platform.label.vaults", status.vaultCount());
        String cached = tr("gui.northstar_planet_addon.loading_platform.label.cached", status.cachedItems());
        graphics.drawString(font, trunc(rocketText + "   " + vaults + "   " + cached),
                8, ROW_ROCKET, status.rocketPresent() ? OK_COLOR : LABEL_COLOR, false);

        // 周期状态一行
        graphics.drawString(font, trunc(statusLine(status)), 8, ROW_STATUS, statusColor(status), false);

        slotLabels(graphics);
    }

    private void slotLabels(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.loading_platform.label.cache"),
                CACHE_X, CACHE_LABEL_Y, LABEL_COLOR, false);
        graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.loading_platform.label.inventory"),
                INV_X, INV_LABEL_Y, LABEL_COLOR, false);
    }

    /** 周期状态文本：不绑控制器时直接说明"不会装卸"。 */
    private String statusLine(RocketLoadingPlatformStatusPayload status) {
        if (!status.bound()) {
            return tr("gui.northstar_planet_addon.loading_platform.status.no_controller");
        }
        if (status.done()) {
            return tr("gui.northstar_planet_addon.loading_platform.status.done",
                    status.movedCount());
        }
        if (status.cacheBlocked()) {
            return tr("gui.northstar_planet_addon.loading_platform.status.cache_full");
        }
        if (status.working()) {
            return tr("gui.northstar_planet_addon.loading_platform.status.working");
        }
        if (status.rocketPresent()) {
            return tr("gui.northstar_planet_addon.loading_platform.status.ready");
        }
        return tr("gui.northstar_planet_addon.loading_platform.status.waiting_rocket");
    }

    private int statusColor(RocketLoadingPlatformStatusPayload status) {
        if (status.done()) {
            return OK_COLOR;
        }
        if (status.cacheBlocked()) {
            return WARN_COLOR;
        }
        if (status.working() || status.rocketPresent()) {
            return TEXT_COLOR;
        }
        return LABEL_COLOR;
    }

    /** 空槽位给出说明（有物品时交给原版物品悬浮信息）。 */
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot == null || hoveredSlot.hasItem()) {
            return;
        }
        if (hoveredSlot.index >= RocketLoadingPlatformMenu.SLOT_CACHE_START
                && hoveredSlot.index < RocketLoadingPlatformMenu.SLOT_CACHE_END) {
            graphics.renderTooltip(font,
                    Component.translatable("gui.northstar_planet_addon.loading_platform.cache.tip"),
                    mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ 工具

    @Nullable
    private RocketLoadingPlatformStatusPayload status() {
        return RocketLoadingPlatformStatusCache.get(ClientCacheKey.current(), menu.pos());
    }

    /** 进度（0..1）：等待阶段按剩余时间反推；已完成满格；正在搬运时接近满格。 */
    private float progressFraction(@Nullable RocketLoadingPlatformStatusPayload status) {
        if (status == null) {
            return 0.0F;
        }
        if (status.done()) {
            return 1.0F;
        }
        int total = Math.max(1, status.waitSeconds()) * 20;
        int remaining = status.remainingTicks();
        if (remaining > 0) {
            return Mth.clamp(1.0F - remaining / (float) total, 0.0F, 1.0F);
        }
        return status.working() ? 0.95F : 0.0F;
    }

    private String trunc(String text) {
        return font.plainSubstrByWidth(text, 184);
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static String line(String labelKey, String value) {
        return tr(labelKey) + ": " + value;
    }
}
