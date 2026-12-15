package com.suwako.northstarplanetaddon.industry.client.screen;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
import com.suwako.northstarplanetaddon.industry.network.IndustryNetwork;
import com.suwako.northstarplanetaddon.industry.network.ShuttleActionPayload;
import com.suwako.northstarplanetaddon.industry.network.ShuttleBindOptionsCache;
import com.suwako.northstarplanetaddon.industry.network.ShuttleBindOptionsPayload;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusCache;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusPayload;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * 自动航线控制器界面。
 *
 * <p>三块区域：状态显示 → 绑定目标（端点 A / 端点 B / 火箭核心）与可选列表 → 运行参数。</p>
 *
 * <p>绑定不在方块上右键完成：服务端把登记过的<b>所有火箭加注接口</b>（别名 + 维度 + 坐标）
 * 与附近可绑定的火箭列出来，玩家点一行就完成绑定。</p>
 */
public class ShuttleControllerScreen extends AbstractContainerScreen<ShuttleControllerMenu> {

    private static final ResourceLocation TEXTURE = IndustryModule.id("textures/gui/shuttle_panel.png");

    private static final int TEXT_COLOR = 0xE6EDF5;
    private static final int LABEL_COLOR = 0x9FB0C4;
    private static final int ERROR_COLOR = 0xFF7A6B;
    private static final int OK_COLOR = 0x8FE08A;
    private static final int WARN_COLOR = 0xFFC94D;

    private static final int BUTTON_HEIGHT = 16;
    private static final int ROWS_PER_PAGE = 5;
    private static final int LIST_ROW_HEIGHT = 13;
    private static final int LIST_ROW_TOP = 112;

    private static final int MODE_ENDPOINT_A = 0;
    private static final int MODE_ENDPOINT_B = 1;
    private static final int MODE_ROCKET = 2;

    private int mode = MODE_ENDPOINT_A;
    private int page;
    private long builtRevision = Long.MIN_VALUE;
    /** 上次构建按钮时的“火箭核心是否已绑定”，用于让模式按钮跟着变色。 */
    private boolean builtRocketBound;
    /** 上次构建按钮时的“航线是否启用”，用于切换启停按钮的文案。 */
    private boolean builtEnabled;

    public ShuttleControllerScreen(ShuttleControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 200;
        this.imageHeight = 230;
    }

    // ------------------------------------------------------------------ 控件

    @Override
    protected void init() {
        super.init();
        rebuildUi();
        IndustryNetwork.sendStatusRequest(menu.pos());
        IndustryNetwork.sendOptionsRequest(menu.pos());
    }

    private void rebuildUi() {
        clearWidgets();

        int x = leftPos;
        int y = topPos;

        // 启停按钮的文案取决于快照里的 enabled：必须在建按钮之前先同步一次，
        // 否则按钮上显示的还是上一次构建时的状态。
        ShuttleStatusPayload snapshot = ShuttleStatusCache.get(ClientCacheKey.current(), menu.pos());
        builtEnabled = snapshot != null && snapshot.enabled();

        addRenderableWidget(Button.builder(modeLabel(MODE_ENDPOINT_A),
                        button -> setMode(MODE_ENDPOINT_A))
                .bounds(x + 8, y + 92, 56, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(modeLabel(MODE_ENDPOINT_B),
                        button -> setMode(MODE_ENDPOINT_B))
                .bounds(x + 68, y + 92, 56, BUTTON_HEIGHT).build());
        // 火箭核心这一栏和其它两个端点按钮一样走 modeLabel：绑定后同样要变绿 / 选中态加下划线，
        // 直接用 translatable 会丢掉这两层状态提示。
        addRenderableWidget(Button.builder(modeLabel(MODE_ROCKET),
                        button -> setMode(MODE_ROCKET))
                .bounds(x + 128, y + 92, 64, BUTTON_HEIGHT).build());

        addRenderableWidget(Button.builder(Component.literal("<"), button -> changePage(-1))
                .bounds(x + 8, y + 182, 36, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> changePage(1))
                .bounds(x + 48, y + 182, 36, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(enableLabel(),
                        button -> send(ShuttleActionPayload.ACTION_TOGGLE_ENABLE, 0, ""))
                .bounds(x + 88, y + 182, 56, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.northstar_planet_addon.shuttle.button.retry"),
                        button -> send(ShuttleActionPayload.ACTION_RETRY, 0, ""))
                .bounds(x + 152, y + 182, 44, BUTTON_HEIGHT).build());

        addRenderableWidget(Button.builder(Component.literal("-10s"),
                        button -> send(ShuttleActionPayload.ACTION_ADJUST_DWELL, -10, ""))
                .bounds(x + 8, y + 202, 40, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal("+10s"),
                        button -> send(ShuttleActionPayload.ACTION_ADJUST_DWELL, 10, ""))
                .bounds(x + 52, y + 202, 40, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal("-5%"),
                        button -> send(ShuttleActionPayload.ACTION_ADJUST_RESERVE, -5, ""))
                .tooltip(Tooltip.create(Component.translatable("gui.northstar_planet_addon.shuttle.reserve.tooltip")))
                .bounds(x + 96, y + 202, 40, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal("+5%"),
                        button -> send(ShuttleActionPayload.ACTION_ADJUST_RESERVE, 5, ""))
                .tooltip(Tooltip.create(Component.translatable("gui.northstar_planet_addon.shuttle.reserve.tooltip")))
                .bounds(x + 140, y + 202, 40, BUTTON_HEIGHT).build());

        rebuildList();
    }

    private void rebuildList() {
        ShuttleBindOptionsPayload options = ShuttleBindOptionsCache.get(ClientCacheKey.current(), menu.pos());

        if (mode == MODE_ROCKET) {
            List<ShuttleBindOptionsPayload.RocketOption> rockets =
                    options == null ? List.of() : options.rockets();
            int pages = pageCount(rockets.size());
            if (page >= pages) {
                page = pages - 1;
            }
            int start = page * ROWS_PER_PAGE;
            for (int row = 0; row < ROWS_PER_PAGE; row++) {
                int index = start + row;
                if (index >= rockets.size()) {
                    break;
                }
                ShuttleBindOptionsPayload.RocketOption rocket = rockets.get(index);
                addListButton(row, rocketLabel(rocket), rocketTooltip(rocket),
                        button -> send(ShuttleActionPayload.ACTION_BIND_ROCKET, 0, rocket.uuid()));
            }
            return;
        }

        List<ShuttleBindOptionsPayload.DockOption> docks = options == null ? List.of() : options.docks();
        int pages = pageCount(docks.size());
        if (page >= pages) {
            page = pages - 1;
        }
        int start = page * ROWS_PER_PAGE;
        for (int row = 0; row < ROWS_PER_PAGE; row++) {
            int index = start + row;
            if (index >= docks.size()) {
                break;
            }
            ShuttleBindOptionsPayload.DockOption dock = docks.get(index);
            int sideValue = mode == MODE_ENDPOINT_B ? 1 : 0;
            addListButton(row, dockLabel(dock), dockTooltip(dock),
                    button -> send(ShuttleActionPayload.ACTION_BIND_DOCK, sideValue, dockAddress(dock)));
        }
    }

    private void addListButton(int row, Component label, Component tooltip, Button.OnPress onPress) {
        addRenderableWidget(Button.builder(label, onPress)
                .bounds(leftPos + 8, topPos + LIST_ROW_TOP + row * LIST_ROW_HEIGHT, 184, LIST_ROW_HEIGHT - 1)
                .tooltip(Tooltip.create(tooltip))
                .build());
    }

    private int pageCount(int size) {
        return Math.max(1, Mth.ceil(size / (double) ROWS_PER_PAGE));
    }

    private void setMode(int newMode) {
        if (mode == newMode) {
            return;
        }
        mode = newMode;
        page = 0;
        rebuildUi();
    }

    private void changePage(int delta) {
        ShuttleBindOptionsPayload options = ShuttleBindOptionsCache.get(ClientCacheKey.current(), menu.pos());
        int size = options == null ? 0
                : (mode == MODE_ROCKET ? options.rockets().size() : options.docks().size());
        int next = Mth.clamp(page + delta, 0, pageCount(size) - 1);
        if (next != page) {
            page = next;
            rebuildUi();
        }
    }

    private void send(int action, int value, String text) {
        PacketDistributor.sendToServer(new ShuttleActionPayload(menu.pos(), action, value, text));
    }

    private Component modeLabel(int buttonMode) {
        Component base = Component.translatable(buttonMode == MODE_ROCKET
                ? "gui.northstar_planet_addon.shuttle.mode.rocket"
                : buttonMode == MODE_ENDPOINT_A
                ? "gui.northstar_planet_addon.shuttle.mode.a"
                : "gui.northstar_planet_addon.shuttle.mode.b");

        boolean active = mode == buttonMode;
        boolean bound = buttonMode == MODE_ROCKET
                ? builtRocketBound
                : endpointBound(buttonMode == MODE_ENDPOINT_A ? ShuttleEndpointSide.A : ShuttleEndpointSide.B);

        if (bound) {
            base = base.copy().withStyle(ChatFormatting.GREEN);
        }
        return active ? base.copy().withStyle(ChatFormatting.UNDERLINE) : base;
    }

    /** 启停按钮文案跟着航线状态走：已启用时显示「暂停」，已停止时显示「启用」。 */
    private Component enableLabel() {
        return Component.translatable(builtEnabled
                ? "gui.northstar_planet_addon.shuttle.button.disable"
                : "gui.northstar_planet_addon.shuttle.button.enable");
    }

    /** 该端点是否已经绑定（用状态快照里的 GlobalPos 判断）。 */
    private boolean endpointBound(ShuttleEndpointSide side) {
        ShuttleStatusPayload status = ShuttleStatusCache.get(ClientCacheKey.current(), menu.pos());
        if (status == null) {
            return false;
        }
        return side == ShuttleEndpointSide.A ? !status.dimA().isEmpty() : !status.dimB().isEmpty();
    }

    /** 端点接口的别名（从服务端下发的接口列表里按维度 + 坐标反查）。 */
    private String endpointAlias(String dimension, BlockPos pos) {
        ShuttleBindOptionsPayload options = ShuttleBindOptionsCache.get(ClientCacheKey.current(), menu.pos());
        if (options == null || dimension == null || dimension.isEmpty()) {
            return "";
        }
        for (ShuttleBindOptionsPayload.DockOption dock : options.docks()) {
            if (dock.dimension().equals(dimension)
                    && dock.x() == pos.getX() && dock.y() == pos.getY() && dock.z() == pos.getZ()) {
                return dock.alias();
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ 渲染

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean needsRebuild = false;

        ShuttleBindOptionsPayload options = ShuttleBindOptionsCache.get(ClientCacheKey.current(), menu.pos());
        if (options != null && options.revision() != builtRevision) {
            builtRevision = options.revision();
            needsRebuild = true;
        }

        ShuttleStatusPayload status = ShuttleStatusCache.get(ClientCacheKey.current(), menu.pos());
        boolean bound = status != null && status.rocketBound();
        if (bound != builtRocketBound) {
            builtRocketBound = bound;
            needsRebuild = true;
        }

        // 启停按钮的文案也要跟着 enabled 走，否则点了「启用」按钮上还写着「启用」。
        boolean enabled = status != null && status.enabled();
        if (enabled != builtEnabled) {
            builtEnabled = enabled;
            needsRebuild = true;
        }

        if (needsRebuild) {
            rebuildUi();
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        // 1.21.1 的容器界面不会自动渲染悬浮信息，必须在 render 末尾自己调一次。
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        ShuttleStatusPayload status = ShuttleStatusCache.get(ClientCacheKey.current(), menu.pos());
        int x = 8;

        graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.shuttle.title"),
                x, 6, TEXT_COLOR, false);

        if (status == null) {
            graphics.drawString(font, Component.translatable("gui.northstar_planet_addon.shuttle.waiting_data"),
                    x, 20, LABEL_COLOR, false);
            return;
        }

        int line = 17;

        boolean paused = status.enabled() && !status.redstonePowered() && !status.state().inFlightLike();
        String stateText = Component.translatable(status.state().translationKey()).getString();
        if (paused) {
            stateText = stateText + " · " + tr("gui.northstar_planet_addon.shuttle.label.redstone_paused");
        } else if (status.stopAfterReturn()) {
            stateText = stateText + " · " + tr("gui.northstar_planet_addon.shuttle.label.stop_after_return");
        }
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.shuttle.label.state", stateText)),
                x, line, paused || status.stopAfterReturn() ? WARN_COLOR : status.enabled() ? OK_COLOR : LABEL_COLOR, false);
        line += 9;

        Component errorText = status.error() == ShuttleError.NONE
                ? Component.translatable("gui.northstar_planet_addon.shuttle.label.none")
                : Component.translatable(status.error().translationKey());
        graphics.drawString(font, trunc(line("gui.northstar_planet_addon.shuttle.label.error", errorText.getString())),
                x, line, status.error() == ShuttleError.NONE ? LABEL_COLOR : ERROR_COLOR, false);
        line += 9;

        graphics.drawString(font, endpointLine(ShuttleEndpointSide.A, status.dimA(), status.posA()),
                x, line, TEXT_COLOR, false);
        line += 9;
        graphics.drawString(font, endpointLine(ShuttleEndpointSide.B, status.dimB(), status.posB()),
                x, line, TEXT_COLOR, false);
        line += 9;

        ShuttleEndpointSide current = sideFromOrdinal(status.side());
        graphics.drawString(font, trunc(
                        line("gui.northstar_planet_addon.shuttle.label.direction",
                                current.name() + " -> " + current.opposite().name())
                                + "   " + line("gui.northstar_planet_addon.shuttle.label.fuel",
                                status.currentMb() + " / " + status.targetMb() + " mB")),
                x, line, TEXT_COLOR, false);
        line += 9;

        int dwellSeconds = status.dwellTicks() / 20;
        int remainingSeconds = Mth.ceil(status.remainingDwell() / 20.0F);
        graphics.drawString(font, trunc(
                        line("gui.northstar_planet_addon.shuttle.label.dwell", dwellSeconds + "s")
                                + "   " + line("gui.northstar_planet_addon.shuttle.label.remaining",
                                Math.max(0, remainingSeconds) + "s")),
                x, line, TEXT_COLOR, false);
        line += 9;

        // 应急余量：把百分比和“本程实际要留多少 mB”一起写出来，玩家不用自己换算。
        graphics.drawString(font, trunc(reserveLine(status)), x, line, LABEL_COLOR, false);
        line += 9;

        // 装卸平台绑定状态：绑了平台时本程要等它返回「装卸完成」；没绑就是原始流程。
        graphics.drawString(font, trunc(loadingPlatformLine(status)), x, line,
                status.loadingPlatformBound() ? OK_COLOR : LABEL_COLOR, false);

        ShuttleBindOptionsPayload options = ShuttleBindOptionsCache.get(ClientCacheKey.current(), menu.pos());
        boolean empty = options == null
                || (mode == MODE_ROCKET ? options.rockets().isEmpty() : options.docks().isEmpty());
        if (empty) {
            graphics.drawString(font,
                    Component.translatable(mode == MODE_ROCKET
                                    ? "gui.northstar_planet_addon.shuttle.list.no_rockets"
                                    : "gui.northstar_planet_addon.shuttle.list.no_docks"),
                    x, LIST_ROW_TOP + 4, WARN_COLOR, false);
        }
    }

    /**
     * 装卸平台一行：绑定状态 + 方位 + 本程装卸进度。
     *
     * <p>把"现在是不是在等装卸"直接写出来，否则玩家只会看到状态停在
     * 「发射前检查」而不知道为什么不起飞。</p>
     */
    private String loadingPlatformLine(ShuttleStatusPayload status) {
        if (!status.loadingPlatformBound()) {
            return line("gui.northstar_planet_addon.shuttle.label.loading_platform",
                    tr("gui.northstar_planet_addon.shuttle.label.loading_platform_none"));
        }
        String sideKey = status.loadingPlatformSideKey();
        String head = line("gui.northstar_planet_addon.shuttle.label.loading_platform",
                sideKey.isEmpty()
                        // 平台不在同一维度时拿不到方位：只报"已绑定"。
                        ? tr("gui.northstar_planet_addon.shuttle.label.loading_platform_bound_simple")
                        : tr("gui.northstar_planet_addon.shuttle.label.loading_platform_bound", tr(sideKey)));
        if (status.loadingRequired() && !status.loadingDone()) {
            head = head + " · " + tr("gui.northstar_planet_addon.shuttle.label.loading_wait");
        } else if (status.loadingDone()) {
            head = head + " · " + tr("gui.northstar_planet_addon.shuttle.label.loading_done");
        }
        return head;
    }

    /** 应急余量一行：百分比 + 本程需求的换算值。 */
    private String reserveLine(ShuttleStatusPayload status) {
        String head = line("gui.northstar_planet_addon.shuttle.label.reserve", status.reservePercent() + "%");
        int requiredMb = status.requiredMb();
        if (requiredMb <= 0 || status.reservePercent() <= 0) {
            return head;
        }
        int reserveMb = Mth.ceil(requiredMb * status.reservePercent() / 100.0F);
        return head + "   " + tr("gui.northstar_planet_addon.shuttle.label.reserve_value",
                reserveMb + " mB", requiredMb + " mB");
    }

    // ------------------------------------------------------------------ 文本工具

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    /** 带格式参数的语言键（语言文件里用 %1$s / %2$s）。 */
    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    /** {@code 标签: 值}，标签来自语言文件，值由调用方拼好。 */
    private static String line(String labelKey, String value) {
        return tr(labelKey) + ": " + value;
    }

    private String trunc(String text) {
        return font.plainSubstrByWidth(text, 184);
    }

    private Component endpointLine(ShuttleEndpointSide side, String dimension, BlockPos pos) {
        String prefix = tr(side == ShuttleEndpointSide.A
                ? "gui.northstar_planet_addon.shuttle.label.endpoint_home"
                : "gui.northstar_planet_addon.shuttle.label.endpoint_remote") + ": ";
        if (dimension == null || dimension.isEmpty()) {
            return Component.literal(prefix + tr("gui.northstar_planet_addon.shuttle.label.not_set"))
                    .withStyle(ChatFormatting.GRAY);
        }
        String alias = endpointAlias(dimension, pos);
        String label = alias.isEmpty() ? "" : alias + " · ";
        return Component.literal(font.plainSubstrByWidth(
                        prefix + label + shortenDimension(dimension) + " @ "
                                + pos.getX() + " " + pos.getY() + " " + pos.getZ(), 184))
                .withStyle(ChatFormatting.GREEN);
    }

    private static String shortenDimension(String dimension) {
        String result = dimension;
        if (result.startsWith("minecraft:")) {
            result = result.substring("minecraft:".length());
        } else if (result.startsWith("northstar_planet_addon:")) {
            result = result.substring("northstar_planet_addon:".length());
        }
        return result;
    }

    private static ShuttleEndpointSide sideFromOrdinal(int ordinal) {
        ShuttleEndpointSide[] values = ShuttleEndpointSide.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : ShuttleEndpointSide.UNKNOWN;
    }

    // ------------------------------------------------------------------ 列表文本

    private Component dockLabel(ShuttleBindOptionsPayload.DockOption dock) {
        String prefix = switch (dock.boundSide()) {
            case 0 -> "[A]";
            case 1 -> "[B]";
            case 2 -> "[!]";
            default -> "[-]";
        };
        String name = dock.alias().isEmpty()
                ? tr("gui.northstar_planet_addon.dock.label.unnamed")
                : dock.alias();
        String text = prefix + " " + name + " · " + shortenDimension(dock.dimension())
                + " " + dock.x() + " " + dock.y() + " " + dock.z();
        Component label = Component.literal(font.plainSubstrByWidth(text, 180));
        // 已经绑到本航线这一端的接口用绿色，被其它航线占用的用红色，其余保持默认白色。
        return switch (dock.boundSide()) {
            case 0, 1 -> label.copy().withStyle(ChatFormatting.GREEN);
            case 2 -> label.copy().withStyle(ChatFormatting.RED);
            default -> label;
        };
    }

    private Component dockTooltip(ShuttleBindOptionsPayload.DockOption dock) {
        String name = dock.alias().isEmpty()
                ? tr("gui.northstar_planet_addon.dock.label.unnamed")
                : dock.alias();
        String bound;
        switch (dock.boundSide()) {
            case 0 -> bound = tr("gui.northstar_planet_addon.shuttle.list.bound_a");
            case 1 -> bound = tr("gui.northstar_planet_addon.shuttle.list.bound_b");
            case 2 -> bound = tr("gui.northstar_planet_addon.shuttle.list.bound_other");
            default -> bound = tr("gui.northstar_planet_addon.shuttle.list.free");
        }
        return join(
                Component.literal(name).withStyle(ChatFormatting.AQUA),
                Component.literal(dock.dimension() + " @ " + dock.x() + " " + dock.y() + " " + dock.z())
                        .withStyle(ChatFormatting.GRAY),
                Component.literal(bound).withStyle(dock.boundSide() == 2 ? ChatFormatting.RED : ChatFormatting.GRAY),
                Component.translatable("gui.northstar_planet_addon.shuttle.list.click_to_bind")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private Component rocketLabel(ShuttleBindOptionsPayload.RocketOption rocket) {
        String prefix = rocket.selected() ? "[*]" : "[R]";
        String text = prefix + " " + shortenDimension(rocket.dimension())
                + " " + rocket.x() + " " + rocket.y() + " " + rocket.z();
        boolean unusable = rocket.problem() != ShuttleError.NONE.ordinal();
        if (unusable) {
            text = text + " · " + tr(errorKey(rocket.problem()));
        }
        Component label = Component.literal(font.plainSubstrByWidth(text, 180));
        // 已绑定的火箭核心用绿色；其余不可用的用红色提示。
        if (rocket.selected()) {
            return label.copy().withStyle(ChatFormatting.GREEN);
        }
        return unusable ? label.copy().withStyle(ChatFormatting.RED) : label;
    }

    private Component rocketTooltip(ShuttleBindOptionsPayload.RocketOption rocket) {
        Component usability = rocket.problem() == ShuttleError.NONE.ordinal()
                ? Component.translatable("gui.northstar_planet_addon.shuttle.list.usable")
                        .withStyle(ChatFormatting.GREEN)
                : Component.literal(tr(errorKey(rocket.problem()))).withStyle(ChatFormatting.RED);
        return join(
                Component.literal(rocket.uuid()).withStyle(ChatFormatting.DARK_GRAY),
                Component.literal(rocket.dimension() + " @ " + rocket.x() + " " + rocket.y() + " " + rocket.z())
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("gui.northstar_planet_addon.shuttle.list.launch_status",
                        launchStatusName(rocket.status())).withStyle(ChatFormatting.GRAY),
                usability,
                Component.translatable("gui.northstar_planet_addon.shuttle.list.click_to_bind")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component join(Component... lines) {
        Component result = Component.empty();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                result = result.copy().append("\n");
            }
            result = result.copy().append(lines[i]);
        }
        return result;
    }

    private static String errorKey(int ordinal) {
        ShuttleError[] values = ShuttleError.values();
        ShuttleError error = ordinal >= 0 && ordinal < values.length ? values[ordinal] : ShuttleError.NONE;
        return error.translationKey();
    }

    /**
     * 火箭原生 {@code LaunchStatus} 的序号 → 语言键。
     *
     * <p>顺序与 Northstar 的枚举完全一致（WAITING → COUNTDOWN → ASCENDING → DESCENDING），
     * 所以这里只做「序号 → 后缀」映射，不复制任何状态判定逻辑。</p>
     */
    private static final String[] LAUNCH_STATUS_SUFFIXES =
            {"waiting", "countdown", "ascending", "descending"};

    private static String launchStatusName(int ordinal) {
        String suffix = ordinal >= 0 && ordinal < LAUNCH_STATUS_SUFFIXES.length
                ? LAUNCH_STATUS_SUFFIXES[ordinal]
                : null;
        return suffix == null
                ? tr("gui.northstar_planet_addon.shuttle.label.none")
                : tr("gui.northstar_planet_addon.shuttle.launch." + suffix);
    }

    private static String dockAddress(ShuttleBindOptionsPayload.DockOption dock) {
        return dock.dimension() + "|" + dock.x() + "|" + dock.y() + "|" + dock.z();
    }
}
