package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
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

    private ModBlockEntities() {
    }
}
