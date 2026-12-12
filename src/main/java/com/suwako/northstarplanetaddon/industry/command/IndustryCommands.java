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
 * <p>所有面向玩家的文本都走语言键（{@code command.northstar_planet_addon.shuttle.*}），
 * 中英文都齐全；指令本身不拼中文，只有「快照里有多少方块」这类纯数字才在代码里格式化。</p>
 *
 * <p>需要权限等级 2。</p>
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
            source.sendSuccess(() -> Component.translatable(
                    "command.northstar_planet_addon.shuttle.list.empty").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        ShuttleRocketBackup backups = ShuttleRocketBackup.get(source.getServer());
        for (ShuttleRouteData route : data.routes()) {
            ShuttleRocketBackup.Entry backup = backups.get(route.routeId());
            Component rocket = route.rocketIdentity() == null
                    ? Component.translatable("command.northstar_planet_addon.shuttle.list.no_rocket")
                    : Component.literal(route.rocketIdentity().toString().substring(0, 8));
            Component backupText = backup == null
                    ? Component.translatable("command.northstar_planet_addon.shuttle.list.no_backup")
                    : Component.translatable("command.northstar_planet_addon.shuttle.list.backup",
                    backup.blockCount(), backup.dimension());
            Component entry = Component.translatable("command.northstar_planet_addon.shuttle.list.entry",
                    route.routeId().toString().substring(0, 8),
                    Component.translatable(route.enabled()
                            ? "command.northstar_planet_addon.shuttle.list.enabled"
                            : "command.northstar_planet_addon.shuttle.list.disabled"),
                    Component.translatable(route.state().translationKey()),
                    route.stopAfterReturn()
                            ? Component.translatable(
                            "command.northstar_planet_addon.shuttle.list.stop_after_return")
                            : Component.empty(),
                    Component.translatable(route.error().translationKey()),
                    rocket,
                    backupText);
            source.sendSuccess(() -> entry.copy()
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
            source.sendFailure(Component.translatable(routeArg == null
                    ? "command.northstar_planet_addon.shuttle.no_route_near"
                    : "command.northstar_planet_addon.shuttle.no_route_id", routeArg));
            return 0;
        }

        RocketRecovery.Result result = RocketRecovery.restore(server, route);
        switch (result) {
            case OK -> {
                source.sendSuccess(() -> Component.translatable(
                                "command.northstar_planet_addon.shuttle.restore.ok",
                                route.routeId().toString().substring(0, 8))
                        .withStyle(ChatFormatting.GREEN), true);
                return Command.SINGLE_SUCCESS;
            }
            case NO_BACKUP -> source.sendFailure(Component.translatable(
                    "command.northstar_planet_addon.shuttle.restore.no_backup"));
            case ALREADY_PRESENT -> source.sendFailure(Component.translatable(
                    "command.northstar_planet_addon.shuttle.restore.already_present"));
            case NO_LEVEL -> source.sendFailure(Component.translatable(
                    "command.northstar_planet_addon.shuttle.restore.no_level"));
            case FAILED -> source.sendFailure(Component.translatable(
                    "command.northstar_planet_addon.shuttle.restore.failed"));
        }
        return 0;
    }

    private static int backup(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        ShuttleRouteData route = nearestRoute(ShuttleRouteSavedData.get(server), sourcePlayer(ctx));
        if (route == null) {
            source.sendFailure(Component.translatable("command.northstar_planet_addon.shuttle.no_route_near"));
            return 0;
        }
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null) {
            source.sendFailure(Component.translatable("command.northstar_planet_addon.shuttle.backup.no_rocket"));
            return 0;
        }
        boolean ok = RocketRecovery.snapshotBeforeLaunch(server, route, rocket);
        if (ok) {
            source.sendSuccess(() -> Component.translatable("command.northstar_planet_addon.shuttle.backup.ok")
                    .withStyle(ChatFormatting.GREEN), true);
            return Command.SINGLE_SUCCESS;
        }
        source.sendFailure(Component.translatable("command.northstar_planet_addon.shuttle.backup.failed"));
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
