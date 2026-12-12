package com.suwako.northstarplanetaddon.venus.command;

import com.suwako.northstarplanetaddon.venus.combat.DamageKind;
import com.suwako.northstarplanetaddon.venus.combat.DamageTrace;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;

/**
 * {@code /phosphoros debug dps|boss|classify}（设计草案第 14 章调试命令，仅 OP）。
 *
 * <p>输出全部走语言键（{@code commands.northstar_planet_addon.debug.*}），
 * 数字由代码格式化后作为参数传入 —— 指令里不再有硬编码文案，也不再靠 {@code §} 颜色码上色。</p>
 */
public final class PhosphorosCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("northstar_planet_addon")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("debug")
                        .then(Commands.literal("boss").executes(context -> debugBoss(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("dps").executes(context -> debugDps(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("classify").executes(context -> debugClassify(context.getSource().getPlayerOrException())))));
    }

    private static AbstractBossEntity findBoss(ServerPlayer player) {
        return player.level().getEntitiesOfClass(AbstractBossEntity.class,
                        player.getBoundingBox().inflate(64.0D)).stream()
                .findFirst().orElse(null);
    }

    private static int debugBoss(ServerPlayer player) {
        AbstractBossEntity boss = findBoss(player);
        if (boss == null) {
            player.sendSystemMessage(Component.translatable(
                    "commands.northstar_planet_addon.debug.no_boss").withStyle(ChatFormatting.RED));
            return 0;
        }
        player.sendSystemMessage(Component.translatable(
                "commands.northstar_planet_addon.debug.boss", boss.getDisplayName())
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal(boss.debugLines()).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int debugDps(ServerPlayer player) {
        AbstractBossEntity boss = findBoss(player);
        if (boss == null) {
            player.sendSystemMessage(Component.translatable(
                    "commands.northstar_planet_addon.debug.no_boss").withStyle(ChatFormatting.RED));
            return 0;
        }
        for (DamageKind kind : new DamageKind[]{DamageKind.BALLISTIC, DamageKind.MELEE}) {
            float[] data = boss.debugDps(player.getUUID(), kind);
            player.sendSystemMessage(Component.translatable(
                            "commands.northstar_planet_addon.debug.dps",
                            kind.name().toLowerCase(Locale.ROOT),
                            String.format("%.1f", data[0]),
                            String.format("%.1f", data[1]))
                    .withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private static int debugClassify(ServerPlayer player) {
        AbstractBossEntity boss = findBoss(player);
        if (boss == null) {
            player.sendSystemMessage(Component.translatable(
                    "commands.northstar_planet_addon.debug.no_boss").withStyle(ChatFormatting.RED));
            return 0;
        }
        DamageTrace trace = boss.getLastTrace();
        player.sendSystemMessage(Component.translatable(
                        "commands.northstar_planet_addon.debug.trace",
                        trace.kind().name().toLowerCase(Locale.ROOT),
                        String.format("%.2f", trace.raw()),
                        String.format("%.2f", trace.plate()),
                        String.format("%.2f", trace.core()),
                        trace.note())
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private PhosphorosCommands() {
    }
}
