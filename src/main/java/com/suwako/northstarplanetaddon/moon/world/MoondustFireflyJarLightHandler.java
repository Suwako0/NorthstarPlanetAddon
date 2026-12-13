package com.suwako.northstarplanetaddon.moon.world;

import com.suwako.northstarplanetaddon.moon.registry.NMAItems;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 月尘萤瓶的「手持光源」。
 *
 * <p>原版没有物品动态光：{@code Item} 无法影响它所在位置的方块光。这里用原版
 * {@code minecraft:light}（不可见、无碰撞、可被方块替换）在玩家脚下放一个 10 级光源，
 * 玩家移动 / 切手 / 退出时把旧的移除。服务端权威、多人可用，也不依赖 OptiFine 或 Sodium
 * 的动态光源插件。</p>
 *
 * <p>每 4 tick 才检查一次，正常站着不动时不会反复写方块；只有目标格真正变化时才做 <code>setBlock</code>。
 * 记录里带维度 key，换维度时去旧维度清理，避免在新维度误删同位坐标的光源。</p>
 */
public final class MoondustFireflyJarLightHandler {

    private static final int LIGHT_LEVEL = 10;
    private static final int CHECK_INTERVAL = 4;
    private static final Map<UUID, LitLight> LIGHTS = new ConcurrentHashMap<>();

    private MoondustFireflyJarLightHandler() {
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        UUID id = player.getUUID();
        LitLight old = LIGHTS.get(id);
        boolean holding = player.getMainHandItem().is(NMAItems.MOONDUST_FIREFLY_JAR.get())
                || player.getOffhandItem().is(NMAItems.MOONDUST_FIREFLY_JAR.get());
        if (!holding) {
            clear(player, old);
            LIGHTS.remove(id);
            return;
        }

        BlockPos target = player.blockPosition();
        if (!level.getBlockState(target).isAir()) {
            target = target.above();
        }
        if (!level.getBlockState(target).isAir()) {
            return;
        }
        BlockPos immutableTarget = target.immutable();
        if (old != null && old.dimension().equals(level.dimension()) && old.pos().equals(immutableTarget)) {
            return;
        }

        clear(player, old);
        level.setBlock(immutableTarget,
                Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LIGHT_LEVEL), 3);
        LIGHTS.put(id, new LitLight(level.dimension(), immutableTarget));
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity(), LIGHTS.remove(event.getEntity().getUUID()));
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clear(event.getEntity(), LIGHTS.remove(event.getEntity().getUUID()));
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        for (LitLight light : LIGHTS.values()) {
            clear(event.getServer(), light);
        }
        LIGHTS.clear();
    }

    private static void clear(Player player, LitLight light) {
        clear(player.getServer(), light);
    }

    private static void clear(MinecraftServer server, LitLight light) {
        if (light == null || server == null) {
            return;
        }
        ServerLevel level = server.getLevel(light.dimension());
        if (level == null || !level.isLoaded(light.pos())) {
            return;
        }
        BlockState state = level.getBlockState(light.pos());
        if (state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) == LIGHT_LEVEL) {
            level.removeBlock(light.pos(), false);
        }
    }

    private record LitLight(ResourceKey<Level> dimension, BlockPos pos) {
    }
}
