package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 火箭运输系统 S2C 客户端包处理器与跨维度缓存的回归测试。
 *
 * <p>曾发生过 S2C 处理器把 {@code context.player()} 强判成 {@code ServerPlayer} 导致客户端
 * 100% 丢包的阻断级 Bug：本测试直接钉死三个客户端处理方法接受通用 {@link Player}
 * （而非 {@code ServerPlayer}），并验证多维度同坐标缓存互不串台。</p>
 */
class ShuttleNetworkAndCacheTest {

    private static final ResourceKey<Level> OVERWORLD = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"));
    private static final ResourceKey<Level> MOON = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("northstar", "moon"));

    @AfterEach
    void clearCaches() {
        ShuttleStatusCache.clear();
        ShuttleBindOptionsCache.clear();
        RocketLoadingPlatformStatusCache.clear();
    }

    @Test
    void clientPayloadHandlersAcceptBasePlayerAndGuardNull() throws NoSuchMethodException {
        Method statusHandler = IndustryNetwork.class.getDeclaredMethod(
                "handleClientStatus", Player.class, ShuttleStatusPayload.class);
        Method optionsHandler = IndustryNetwork.class.getDeclaredMethod(
                "handleClientBindOptions", Player.class, ShuttleBindOptionsPayload.class);
        Method platformHandler = IndustryNetwork.class.getDeclaredMethod(
                "handleClientLoadingStatus", Player.class, RocketLoadingPlatformStatusPayload.class);

        assertEquals(Player.class, statusHandler.getParameterTypes()[0]);
        assertEquals(Player.class, optionsHandler.getParameterTypes()[0]);
        assertEquals(Player.class, platformHandler.getParameterTypes()[0]);

        BlockPos pos = new BlockPos(10, 64, 20);
        assertFalse(IndustryNetwork.handleClientStatus(null, sampleStatus(pos, ShuttleState.REFUELING)));
        assertFalse(IndustryNetwork.handleClientBindOptions(null,
                new ShuttleBindOptionsPayload(pos, 1L, List.of(), List.of())));
        assertFalse(IndustryNetwork.handleClientLoadingStatus(null, samplePlatformStatus(pos, true)));
    }

    @Test
    void clientCachesIsolateSameCoordinatesAcrossDimensions() {
        BlockPos samePos = new BlockPos(16, 70, -8);

        ShuttleStatusPayload overworldStatus = sampleStatus(samePos, ShuttleState.REFUELING);
        ShuttleStatusPayload moonStatus = sampleStatus(samePos, ShuttleState.IN_FLIGHT);
        ShuttleStatusCache.accept(OVERWORLD, overworldStatus);
        ShuttleStatusCache.accept(MOON, moonStatus);

        assertEquals(ShuttleState.REFUELING, ShuttleStatusCache.get(OVERWORLD, samePos).state());
        assertEquals(ShuttleState.IN_FLIGHT, ShuttleStatusCache.get(MOON, samePos).state());
        assertNull(ShuttleStatusCache.get(null, samePos));

        ShuttleBindOptionsCache.accept(OVERWORLD, new ShuttleBindOptionsPayload(samePos, 1L, List.of(), List.of()));
        ShuttleBindOptionsCache.accept(MOON, new ShuttleBindOptionsPayload(samePos, 2L, List.of(), List.of()));
        assertEquals(1L, ShuttleBindOptionsCache.get(OVERWORLD, samePos).revision());
        assertEquals(2L, ShuttleBindOptionsCache.get(MOON, samePos).revision());

        RocketLoadingPlatformStatusCache.accept(OVERWORLD, samplePlatformStatus(samePos, true));
        RocketLoadingPlatformStatusCache.accept(MOON, samplePlatformStatus(samePos, false));
        assertNotNull(RocketLoadingPlatformStatusCache.get(OVERWORLD, samePos));
        assertEquals(true, RocketLoadingPlatformStatusCache.get(OVERWORLD, samePos).bound());
        assertEquals(false, RocketLoadingPlatformStatusCache.get(MOON, samePos).bound());
    }

    private static ShuttleStatusPayload sampleStatus(BlockPos pos, ShuttleState state) {
        return new ShuttleStatusPayload(pos, ShuttleStatusPayload.KIND_CONTROLLER,
                true, true, true, false, state, ShuttleError.NONE,
                "minecraft:overworld", pos, "northstar:moon", pos,
                600, 300L, 5, 1000, 2000, 800, "northstar:biofuel",
                true, true, 0, 0, 0, 0, "", "",
                false, ShuttleStatusPayload.NO_LOADING_PLATFORM, BlockPos.ZERO, false, false);
    }

    private static RocketLoadingPlatformStatusPayload samplePlatformStatus(BlockPos pos, boolean bound) {
        return new RocketLoadingPlatformStatusPayload(pos, bound, 0, 15, 0, false, false, 0, 0,
                bound ? "10, 64, 20" : "", false, false, 0);
    }
}
