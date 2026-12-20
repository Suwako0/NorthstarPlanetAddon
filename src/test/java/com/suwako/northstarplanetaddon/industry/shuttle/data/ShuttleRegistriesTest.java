package com.suwako.northstarplanetaddon.industry.shuttle.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 航线 / 加注接口 / 装卸平台登记表的绑定一致性与持久化测试。
 */
class ShuttleRegistriesTest {

    private static final ResourceKey<Level> OVERWORLD = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"));
    private static final ResourceKey<Level> MOON = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("northstar", "moon"));

    @Test
    void routeSavedDataPreventsDuplicateRocketOwnership() {
        ShuttleRouteSavedData data = new ShuttleRouteSavedData();
        ShuttleRouteData route1 = data.create(GlobalPos.of(OVERWORLD, new BlockPos(0, 64, 0)), 400, 5);
        ShuttleRouteData route2 = data.create(GlobalPos.of(OVERWORLD, new BlockPos(10, 64, 0)), 400, 5);

        UUID rocketA = UUID.randomUUID();
        UUID rocketB = UUID.randomUUID();
        route1.setRocketIdentity(rocketA);

        // 本航线重新绑定自己的火箭允许通过
        assertNull(data.ownerOfRocket(rocketA, route1.routeId()));
        // 另一条航线尝试绑定同一艘火箭必须被识别为已占用
        assertEquals(route1, data.ownerOfRocket(rocketA, route2.routeId()));
        // 未被占用的火箭可自由绑定
        assertNull(data.ownerOfRocket(rocketB, route2.routeId()));
        assertNull(data.ownerOfRocket(null, route2.routeId()));
    }

    @Test
    void loadingPlatformRegistryHandlesTwoAdjacentControllersWithoutDeadlock() {
        RocketLoadingPlatformRegistry registry = new RocketLoadingPlatformRegistry();
        GlobalPos controller1 = GlobalPos.of(OVERWORLD, new BlockPos(0, 64, 0));
        GlobalPos controller2 = GlobalPos.of(OVERWORLD, new BlockPos(2, 64, 0));
        GlobalPos platform0 = GlobalPos.of(OVERWORLD, new BlockPos(0, 64, 1));
        GlobalPos platform1 = GlobalPos.of(OVERWORLD, new BlockPos(1, 64, 0));

        // 控制器 1 先绑定平台 0
        assertTrue(registry.claim(platform0, controller1));
        assertEquals(controller1, registry.controllerOf(platform0));

        // 平台 1 紧贴控制器 1 和控制器 2：尝试认领控制器 1 失败，应可成功认领控制器 2
        assertFalse(registry.claim(platform1, controller1));
        assertTrue(registry.claim(platform1, controller2));
        assertEquals(controller2, registry.controllerOf(platform1));
        assertEquals(platform1, registry.platformOf(controller2));

        // NBT 往返后绑定关系保持完整
        CompoundTag saved = registry.save(new CompoundTag(), null);
        RocketLoadingPlatformRegistry loaded = RocketLoadingPlatformRegistry.load(saved, null);
        assertEquals(controller1, loaded.controllerOf(platform0));
        assertEquals(controller2, loaded.controllerOf(platform1));

        // 解绑只清除匹配的控制器，不误伤别的控制器
        loaded.unbind(platform1, controller1);
        assertEquals(controller2, loaded.controllerOf(platform1));
        loaded.unbind(platform1, controller2);
        assertNull(loaded.controllerOf(platform1));
    }

    @Test
    void refuelingDockRegistryRoundTripsAndProtectsBindings() {
        RefuelingDockRegistry registry = new RefuelingDockRegistry();
        GlobalPos dockA = GlobalPos.of(OVERWORLD, new BlockPos(5, 70, 5));
        GlobalPos dockB = GlobalPos.of(MOON, new BlockPos(-12, 80, 30));
        UUID route1 = UUID.randomUUID();
        UUID route2 = UUID.randomUUID();

        registry.setAlias(dockA, "  Earth Pad  ");
        assertTrue(registry.bind(dockA, route1, ShuttleEndpointSide.A));
        assertTrue(registry.bind(dockB, route1, ShuttleEndpointSide.B));
        // 已被 route1 占用的接口拒绝被 route2 抢绑
        assertFalse(registry.bind(dockA, route2, ShuttleEndpointSide.A));

        CompoundTag saved = registry.save(new CompoundTag(), null);
        RefuelingDockRegistry loaded = RefuelingDockRegistry.load(saved, null);
        RefuelingDockRegistry.DockRecord recordA = loaded.get(dockA);
        assertNotNull(recordA);
        assertEquals("Earth Pad", recordA.alias());
        assertEquals(route1, recordA.routeId());
        assertEquals(ShuttleEndpointSide.A, recordA.side());

        // 清理 route1 绑定后两个接口均恢复空闲
        loaded.clearBindingsOfRoute(route1);
        assertNull(loaded.get(dockA).routeId());
        assertNull(loaded.get(dockB).routeId());
        assertTrue(loaded.bind(dockA, route2, ShuttleEndpointSide.A));
    }
}
