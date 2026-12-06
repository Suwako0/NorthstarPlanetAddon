package com.suwako.northstarplanetaddon.industry.command;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.recovery.RocketRecovery;
import com.suwako.northstarplanetaddon.industry.shuttle.recovery.ShuttleRocketBackup;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * {@code /northstar_shuttle ...}：航线诊断与**火箭恢复**。
 *
 * <p>火箭是高价值资产。自动往返每次发射前都会给整艘火箭留一份快照
 * （{@link ShuttleRocketBackup}），万一实体真丢了，用
 * {@code /northstar_shuttle restore} 就能把它原样放回始发站加注接口上方。</p>
 *
 * <ul>
 *   <li>{@code list}：列出所有航线、状态、绑定火箭、是否有快照；</li>
 *   <li>{@code restore [航线] [x y z]}：从快照恢复（不带参数时取控制器最近的那条航线）；</li>
 *   <li>{@code backup}：立刻为最近的航线存一份快照。</li>
 * </ul>
 *
 * 需要权限等级 2。
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID)
public final class IndustryCommands {

    private static final String ARG_ROUTE = "route";
    private static final double NEAREST_RADIUS = 64.0D;

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("northstar_shuttle")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("list").executes(IndustryCommands::list))
                .then(Commands.literal("status").executes(IndustryCommands::list))
                .then(Commands.literal("restore")
                        .executes(ctx -> restore(ctx, sourcePlayer(ctx), null))
                        .then(Commands.argument(ARG_ROUTE, StringArgumentType.string())
                                .executes(ctx -> restore(ctx, sourcePlayer(ctx),
                                        StringArgumentType.getString(ctx, ARG_ROUTE)))))
                .then(Commands.literal("backup").executes(IndustryCommands::backup)));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(source.getServer());
        if (data.size() == 0) {
            source.sendSuccess(() -> Component.literal("没有自动航线").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        ShuttleRocketBackup backups = ShuttleRocketBackup.get(source.getServer());
        for (ShuttleRouteData route : data.routes()) {
            ShuttleRocketBackup.Entry backup = backups.get(route.routeId());
            String rocket = route.rocketIdentity() == null ? "未绑定" : route.rocketIdentity().toString().substring(0, 8);
            String backupText = backup == null
                    ? "无快照"
                    : "快照 " + backup.blockCount() + " 方块 @ " + backup.dimension();
            source.sendSuccess(() -> Component.literal(
                            "#" + route.routeId().toString().substring(0, 8)
                                    + "  " + (route.enabled() ? "运行中" : "已停止")
                                    + "  " + route.state()
                                    + (route.stopAfterReturn() ? "(返航后停止)" : "")
                                    + "  错误=" + route.error()
                                    + "  火箭=" + rocket
                                    + "  " + backupText)
                    .withStyle(route.enabled() ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int restore(CommandContext<CommandSourceStack> ctx, @Nullable ServerPlayer player,
                               @Nullable String routeArg) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);

        ShuttleRouteData route = routeArg == null
                ? nearestRoute(data, player)
                : findByArg(data, routeArg);
        if (route == null) {
            source.sendFailure(Component.literal(routeArg == null
                    ? "附近（64 格内）没有自动航线控制器，请站到控制器旁或用 #航線ID 指定"
                    : "找不到航线 " + routeArg));
            return 0;
        }

        RocketRecovery.Result result = RocketRecovery.restore(server, route);
        switch (result) {
            case OK -> {
                source.sendSuccess(() -> Component.literal("已从快照恢复火箭，并重新绑定到航线 #"
                                + route.routeId().toString().substring(0, 8))
                        .withStyle(ChatFormatting.GREEN), true);
                return Command.SINGLE_SUCCESS;
            }
            case NO_BACKUP -> source.sendFailure(Component.literal(
                    "这条航线还没有火箭快照（快照在每次自动起飞前生成）"));
            case ALREADY_PRESENT -> source.sendFailure(Component.literal(
                    "绑定的火箭还在世界里，不需要恢复；如果位置不对请手动找回"));
            case NO_LEVEL -> source.sendFailure(Component.literal("找不到可用的维度来放置火箭"));
            case FAILED -> source.sendFailure(Component.literal("恢复失败，详见日志"));
        }
        return 0;
    }

    private static int backup(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        ShuttleRouteData route = nearestRoute(ShuttleRouteSavedData.get(server), sourcePlayer(ctx));
        if (route == null) {
            source.sendFailure(Component.literal("附近（64 格内）没有自动航线控制器"));
            return 0;
        }
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null) {
            source.sendFailure(Component.literal("这条航线绑定的火箭当前找不到，无法生成快照"));
            return 0;
        }
        boolean ok = RocketRecovery.snapshotBeforeLaunch(server, route, rocket);
        if (ok) {
            source.sendSuccess(() -> Component.literal("已保存火箭快照").withStyle(ChatFormatting.GREEN), true);
            return Command.SINGLE_SUCCESS;
        }
        source.sendFailure(Component.literal("快照失败，详见日志"));
        return 0;
    }

    // ------------------------------------------------------------------ 查找

    @Nullable
    private static ServerPlayer sourcePlayer(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getPlayer();
    }

    /** 玩家附近（同维度、64 格内）控制器最近的那条航线。 */
    @Nullable
    private static ShuttleRouteData nearestRoute(ShuttleRouteSavedData data, @Nullable ServerPlayer player) {
        if (player == null) {
            return null;
        }
        ShuttleRouteData best = null;
        double bestDistance = NEAREST_RADIUS * NEAREST_RADIUS;
        for (ShuttleRouteData route : data.routes()) {
            GlobalPos controller = route.controllerPos();
            if (controller == null || !controller.dimension().equals(player.level().dimension())) {
                continue;
            }
            double distance = controller.pos().distSqr(player.blockPosition());
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = route;
            }
        }
        return best;
    }

    @Nullable
    private static ShuttleRouteData findByArg(ShuttleRouteSavedData data, String arg) {
        String trimmed = arg.startsWith("#") ? arg.substring(1) : arg;
        for (ShuttleRouteData route : data.routes()) {
            String id = route.routeId().toString();
            if (id.equalsIgnoreCase(trimmed) || id.startsWith(trimmed.toLowerCase())) {
                return route;
            }
        }
        try {
            return data.byId(UUID.fromString(trimmed));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private IndustryCommands() {
    }
}
