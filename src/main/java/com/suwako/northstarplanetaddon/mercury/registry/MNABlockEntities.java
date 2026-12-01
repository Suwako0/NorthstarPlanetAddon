package com.suwako.northstarplanetaddon.mercury.registry;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.block.BossAltarBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 水星模块的方块实体类型。
 *
 * <p>目前只有一个：{@link BossAltarBlockEntity}，两个祭坛方块共用（冷却存 NBT）。
 * 两个祭坛在行为上完全一致，只有「钥匙物品 / 召唤实体」不同，所以没必要拆两种类型。</p>
 */
public final class MNABlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MercuryModule.NAMESPACE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BossAltarBlockEntity>> BOSS_ALTAR =
            BLOCK_ENTITY_TYPES.register("boss_altar", () -> BlockEntityType.Builder
                    .of(BossAltarBlockEntity::new,
                            MNABlocks.MERCURIUS_ALTAR.get(),
                            MNABlocks.JANUS_ALTAR.get())
                    .build(null));

    private MNABlockEntities() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITY_TYPES.register(modEventBus);
    }
}
