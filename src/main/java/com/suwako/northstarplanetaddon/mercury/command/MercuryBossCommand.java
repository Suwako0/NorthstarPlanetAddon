package com.suwako.northstarplanetaddon.mercury.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuryArenaBuilder;
import com.suwako.northstarplanetaddon.mercury.boss.MercuryBossEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;

/**
 * {@code /mercuryboss} —— 水星 Boss 的开发 / 验收指令。
 *
 * <pre>
 * /mercuryboss arena messenger      在当前脚下搭晨昏线竞技场（半径 24 + 3 格围墙）
 * /mercuryboss arena janus          在当前脚下搭双面神殿（24×24×20，上下两层）
 * /mercuryboss summon mercurius     在准星前方 3 格召唤墨丘利，并把当前位置登记为场地中心
 * /mercuryboss summon janus         同上，召唤雅努斯
 * /mercuryboss summon sunfish_king  召唤灼阳鱼王（精英）
 * /mercuryboss expose 15            强制让最近的 Boss 破防 15 秒（验收「破防期伤害一致」用）
 * /mercuryboss state                打印最近的 Boss 状态（阶段 / 破防 / 冷却 / 形态）
 * </pre>
 *
 * <p>权限等级 2，与 {@code /solarstorm} 一致。这些指令不进玩家玩法，只是让设计案的验收清单
 * 在没有结构 JSON、没有参考图的情况下也能一条条验。</p>
 */
public final class MercuryBossCommand {

    private MercuryBossCommand() {
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("mercuryboss")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("arena")
                        .then(Commands.literal("messenger").executes(context -> arena(context, true)))
                        .then(Commands.literal("janus").executes(context -> arena(context, false))))
                .then(Commands.literal("summon")
                        .then(Commands.literal("mercurius").executes(context -> summon(context, "mercurius")))
                        .then(Commands.literal("janus").executes(context -> summon(context, "janus")))
                        .then(Commands.literal("sunfish_king").executes(context -> summon(context, "sunfish_king"))))
                .then(Commands.literal("expose")
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 60))
                                .executes(context -> expose(context, IntegerArgumentType.getInteger(context, "seconds")))))
                .then(Commands.literal("state").executes(MercuryBossCommand::state)));
    }

    private static int arena(CommandContext<CommandSourceStack> context, boolean messenger) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        if (messenger) {
            MercuryArenaBuilder.buildMessengerArena(level, center);
        } else {
            MercuryArenaBuilder.buildJanusTemple(level, center);
        }
        source.sendSuccess(() -> Component.translatable("commands." + MercuryModule.NAMESPACE
                + ".mercuryboss.arena", messenger ? "messenger_path" : "janus_temple",
                center.getX(), center.getY(), center.getZ()), true);
        return 1;
    }

    private static int summon(CommandContext<CommandSourceStack> context, String which) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 origin = source.getPosition();
        net.minecraft.world.phys.Vec2 rotation = source.getRotation();
        double yawRadians = Math.toRadians(rotation.y);
        Vec3 forward = new Vec3(-Math.sin(yawRadians), 0.0D, Math.cos(yawRadians));
        Vec3 target = origin.add(forward.scale(3.0D));
        BlockPos pos = BlockPos.containing(target);

        Entity entity = switch (which) {
            case "janus" -> MNAEntityTypes.JANUS.get().create(level);
            case "sunfish_king" -> MNAEntityTypes.BLAZING_SUNFISH_KING.get().create(level);
            default -> MNAEntityTypes.MERCURIUS.get().create(level);
        };
        if (entity == null) {
            source.sendFailure(Component.translatable("commands." + MercuryModule.NAMESPACE
                    + ".mercuryboss.summon_failed", which));
            return 0;
        }
        entity.moveTo(target.x, pos.getY(), target.z, rotation.y, 0.0F);
        if (entity instanceof MercuryBossEntity boss) {
            boss.setArena(target, 32.0D);
        }
        level.addFreshEntity(entity);
        source.sendSuccess(() -> Component.translatable("commands." + MercuryModule.NAMESPACE
                + ".mercuryboss.summoned", entity.getDisplayName()), true);
        return 1;
    }

    private static int expose(CommandContext<CommandSourceStack> context, int seconds) {
        CommandSourceStack source = context.getSource();
        List<AbstractBossEntity> bosses = nearestBosses(source);
        if (bosses.isEmpty()) {
            source.sendFailure(Component.translatable("commands." + MercuryModule.NAMESPACE
                    + ".mercuryboss.no_boss"));
            return 0;
        }
        int ticks = seconds * 20;
        for (AbstractBossEntity boss : bosses) {
            boss.expose(ticks);
        }
        source.sendSuccess(() -> Component.translatable("commands." + MercuryModule.NAMESPACE
                + ".mercuryboss.exposed", seconds, bosses.size()), true);
        return 1;
    }

    private static int state(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<AbstractBossEntity> bosses = nearestBosses(source);
        if (bosses.isEmpty()) {
            // 灼阳鱼王不是 AbstractBossEntity，单独照顾一下
            List<BlazingSunfishKingEntity> kings = source.getLevel().getEntitiesOfClass(
                    BlazingSunfishKingEntity.class,
                    AABB.ofSize(source.getPosition(), 128.0D, 128.0D, 128.0D));
            if (kings.isEmpty()) {
                source.sendFailure(Component.translatable("commands." + MercuryModule.NAMESPACE
                        + ".mercuryboss.no_boss"));
                return 0;
            }
            for (BlazingSunfishKingEntity king : kings) {
                source.sendSuccess(() -> Component.literal("king exposed=" + king.getExposedTicks()
                        + " regenBlocked=" + king.isRegenBlocked()
                        + " hp=" + king.getHealth() + "/" + king.getMaxHealth()), false);
            }
            return 1;
        }
        for (AbstractBossEntity boss : bosses) {
            String line = boss.getDisplayName().getString() + " :: " + boss.debugLines();
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static List<AbstractBossEntity> nearestBosses(CommandSourceStack source) {
        return source.getLevel().getEntitiesOfClass(AbstractBossEntity.class,
                AABB.ofSize(source.getPosition(), 128.0D, 128.0D, 128.0D));
    }
}
