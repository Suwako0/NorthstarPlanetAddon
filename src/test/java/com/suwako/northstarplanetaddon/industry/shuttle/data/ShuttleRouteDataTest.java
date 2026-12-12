package com.suwako.northstarplanetaddon.industry.shuttle.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动航线数据 {@link ShuttleRouteData} 的 NBT 往返测试。
 *
 * <p>航线是<b>存档数据</b>：服务器重启、区块卸载、维度切换之后，控制台必须还能接着上一次的状态
 * 继续跑。所以「写下去什么、读回来还是什么」是这个类的核心契约。历史事故全部出在这里：</p>
 * <ul>
 *   <li>早期版本把安全系数（倍率）改成了应急余量（百分比），旧存档没有该键时要按默认 5% 处理；</li>
 *   <li>{@code RedstonePowered} 缺失时要按「有信号」处理，否则旧存档的航线一读档就永久停机；</li>
 *   <li>停靠等待时长与余量都有上下限，读档时也必须被夹住（改配置/手改 NBT 不能绕过）。</li>
 * </ul>
 */
class ShuttleRouteDataTest {

    private static final ResourceKey<Level> MOON = ResourceKey.create(
            net.minecraft.core.registries.Registries.DIMENSION,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("northstar", "moon"));
    private static final ResourceKey<Level> VENUS = ResourceKey.create(
            net.minecraft.core.registries.Registries.DIMENSION,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("northstar", "venus"));

    private static ShuttleRouteData fullyPopulated() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 400, 12);
        data.setControllerPos(GlobalPos.of(MOON, new BlockPos(10, 64, -20)));
        data.setEndpoint(ShuttleEndpointSide.A, GlobalPos.of(MOON, new BlockPos(11, 64, -21)));
        data.setEndpoint(ShuttleEndpointSide.B, GlobalPos.of(VENUS, new BlockPos(-7, 90, 33)));
        data.setLoadingPlatformPos(GlobalPos.of(MOON, new BlockPos(12, 64, -20)));
        UUID rocket = UUID.randomUUID();
        data.setRocketIdentity(rocket);
        data.setCurrentEndpoint(ShuttleEndpointSide.B);
        data.setNextEndpoint(ShuttleEndpointSide.A);
        data.setEnabled(true);
        data.setRedstonePowered(false);
        data.setStopAfterReturn(true);
        data.setPendingCleanupAfterLanding(true);
        data.setState(ShuttleState.IN_FLIGHT);
        data.setError(ShuttleError.REFUEL_TRANSFER_FAILED);
        data.setRemainingDwellTicks(1234L);
        data.setLaunchRequestPending(true);
        data.setSelectedFuel(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                "northstar_planet_addon", "lunar_extract"));
        data.setLastObservedGameTime(98765L);
        return data;
    }

    @Test
    void roundTripsEveryField() {
        ShuttleRouteData original = fullyPopulated();
        ShuttleRouteData loaded = ShuttleRouteData.load(original.save());

        assertEquals(original.routeId(), loaded.routeId());
        assertEquals(original.controllerPos(), loaded.controllerPos());
        assertEquals(original.endpointA(), loaded.endpointA());
        assertEquals(original.endpointB(), loaded.endpointB());
        assertEquals(original.loadingPlatformPos(), loaded.loadingPlatformPos());
        assertEquals(original.rocketIdentity(), loaded.rocketIdentity());
        assertEquals(ShuttleEndpointSide.B, loaded.currentEndpoint());
        assertEquals(ShuttleEndpointSide.A, loaded.nextEndpoint());
        assertTrue(loaded.enabled());
        assertFalse(loaded.redstonePowered());
        assertTrue(loaded.stopAfterReturn());
        assertTrue(loaded.pendingCleanupAfterLanding());
        assertEquals(ShuttleState.IN_FLIGHT, loaded.state());
        assertEquals(ShuttleError.REFUEL_TRANSFER_FAILED, loaded.error());
        assertEquals(1234L, loaded.remainingDwellTicks());
        assertTrue(loaded.launchRequestPending());
        assertEquals(original.selectedFuel(), loaded.selectedFuel());
        assertEquals(98765L, loaded.lastObservedGameTime());
        assertEquals(400, loaded.dwellTicks());
        assertEquals(12, loaded.reservePercent());
        assertEquals(ShuttleRouteData.DATA_VERSION, loaded.save().getInt("DataVersion"));
    }

    @Test
    void optionalPositionsStayNull() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 200, 5);
        ShuttleRouteData loaded = ShuttleRouteData.load(data.save());

        assertNull(loaded.controllerPos());
        assertNull(loaded.endpointA());
        assertNull(loaded.endpointB());
        assertNull(loaded.loadingPlatformPos());
        assertNull(loaded.rocketIdentity());
        assertNull(loaded.selectedFuel());
        assertFalse(loaded.hasLoadingPlatform());
        assertFalse(loaded.endpointsConfigured());
    }

    @Test
    void legacySaveWithoutReservePercentFallsBackToDefault() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 400, 12);
        var tag = data.save();
        tag.remove("ReservePercent");

        assertEquals(ShuttleRouteData.DEFAULT_RESERVE_PERCENT, ShuttleRouteData.load(tag).reservePercent());
    }

    @Test
    void legacySaveWithoutRedstoneFlagIsTreatedAsPowered() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 400, 5);
        data.setRedstonePowered(false);
        var tag = data.save();
        tag.remove("RedstonePowered");

        // 旧存档没有这个键 → 默认「有信号」，避免读档后航线直接停机。
        assertTrue(ShuttleRouteData.load(tag).redstonePowered());
    }

    @Test
    void dwellAndReserveAreClampedOnBothWriteAndRead() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 1, 999);
        assertEquals(ShuttleRouteData.MIN_DWELL_TICKS, data.dwellTicks());
        assertEquals(100, data.reservePercent());

        // 手改 NBT 也不能绕过下限：读档时同样夹住。
        var tag = data.save();
        tag.putInt("DwellTicks", 0);
        assertEquals(ShuttleRouteData.MIN_DWELL_TICKS, ShuttleRouteData.load(tag).dwellTicks());
    }

    @Test
    void routeWithoutIdIsRejected() {
        var tag = new net.minecraft.nbt.CompoundTag();
        assertThrows(IllegalStateException.class, () -> ShuttleRouteData.load(tag));
    }

    @Test
    void unknownEnumNamesFallBackToSafeDefaults() {
        ShuttleRouteData data = new ShuttleRouteData(UUID.randomUUID(), 400, 5);
        var tag = data.save();
        tag.putString("State", "THIS_STATE_DOES_NOT_EXIST");
        tag.putString("Error", "THIS_ERROR_DOES_NOT_EXIST");

        ShuttleRouteData loaded = ShuttleRouteData.load(tag);
        assertEquals(ShuttleState.DISABLED, loaded.state());
        assertEquals(ShuttleError.NONE, loaded.error());
    }

    @Test
    void resetRuntimeStateKeepsConfiguration() {
        ShuttleRouteData data = fullyPopulated();
        data.resetRuntimeState();

        assertNotNull(data.routeId());
        assertEquals(0L, data.remainingDwellTicks());
        assertFalse(data.launchRequestPending());
        assertNull(data.selectedFuel());
        // 配置类字段不受影响。
        assertTrue(data.enabled());
        assertTrue(data.endpointsConfigured());
    }
}
