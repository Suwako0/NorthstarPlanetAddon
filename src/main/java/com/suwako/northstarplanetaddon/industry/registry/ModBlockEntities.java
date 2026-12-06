package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.MachineRelayBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.PureMinerBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.VacuumSensorBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线方块实体类型。 */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, IndustryModule.NAMESPACE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RefuelingDockBlockEntity>> REFUELING_DOCK =
            BLOCK_ENTITY_TYPES.register("refueling_dock", () -> BlockEntityType.Builder
                    .of(RefuelingDockBlockEntity::new, ModBlocks.REFUELING_DOCK.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShuttleControllerBlockEntity>> SHUTTLE_CONTROLLER =
            BLOCK_ENTITY_TYPES.register("shuttle_controller", () -> BlockEntityType.Builder
                    .of(ShuttleControllerBlockEntity::new, ModBlocks.SHUTTLE_CONTROLLER.get())
                    .build(null));

    /** 火箭装卸平台：9 格缓存 + 装卸周期。 */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketLoadingPlatformBlockEntity>> ROCKET_LOADING_PLATFORM =
            BLOCK_ENTITY_TYPES.register("rocket_loading_platform", () -> BlockEntityType.Builder
                    .of(RocketLoadingPlatformBlockEntity::new, ModBlocks.ROCKET_LOADING_PLATFORM.get())
                    .build(null));

    // ================================================================== 真空线

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VacuumPumpBlockEntity>> VACUUM_PUMP =
            BLOCK_ENTITY_TYPES.register("vacuum_pump", () -> BlockEntityType.Builder
                    .of(VacuumPumpBlockEntity::new, ModBlocks.VACUUM_PUMP.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VacuumSensorBlockEntity>> VACUUM_SENSOR =
            BLOCK_ENTITY_TYPES.register("vacuum_sensor", () -> BlockEntityType.Builder
                    .of(VacuumSensorBlockEntity::new, ModBlocks.VACUUM_SENSOR.get())
                    .build(null));

    // ================================================================== 加工线
    // 钛离心机仍是两格高；纯净集矿器已改为单体 1×1×1。

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TitaniumCentrifugeBlockEntity>> TITANIUM_CENTRIFUGE =
            BLOCK_ENTITY_TYPES.register("titanium_centrifuge", () -> BlockEntityType.Builder
                    .of(TitaniumCentrifugeBlockEntity::new, ModBlocks.TITANIUM_CENTRIFUGE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PureMinerBlockEntity>> PURE_MINER =
            BLOCK_ENTITY_TYPES.register("pure_miner", () -> BlockEntityType.Builder
                    .of(PureMinerBlockEntity::new, ModBlocks.PURE_MINER.get())
                    .build(null));

    /**
     * 两格高机器「上半格」的动能中继（钛离心机使用）。
     *
     * <p>Create 的传动逐格传播，只有下半格有方块实体时，把轴接到上半格不会产生任何连接。
     * 这个中继让上半格也能接轴/齿轮，并把速度转发给下半格的宿主，见
     * {@link com.suwako.northstarplanetaddon.industry.blockentity.MachineRelayBlockEntity}。</p>
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MachineRelayBlockEntity>> MACHINE_RELAY =
            BLOCK_ENTITY_TYPES.register("machine_relay", () -> BlockEntityType.Builder
                    .of(MachineRelayBlockEntity::new,
                            ModBlocks.TITANIUM_CENTRIFUGE.get(),
                            ModBlocks.PURE_MINER.get())
                    .build(null));

    private ModBlockEntities() {
    }
}
