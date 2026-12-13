package com.suwako.northstarplanetaddon.mars.registry;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.entity.AresEntity;
import com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity;
import com.suwako.northstarplanetaddon.mars.entity.IceGrubEntity;
import com.suwako.northstarplanetaddon.mars.entity.RustScorpionEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 本模组实体。
 *
 * <p>恶魔蛾继承原版幻翼（复用模型/贴图与飞行手感），阿瑞斯继承原版铁傀儡
 * （复用模型/贴图，符合「熔核巨像」设定）。</p>
 */
public final class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MarsModule.NAMESPACE);

    public static final DeferredHolder<EntityType<?>, EntityType<DemonMothEntity>> DEMON_MOTH =
            ENTITY_TYPES.register("demon_moth", () -> EntityType.Builder
                    .of(DemonMothEntity::new, MobCategory.MONSTER)
                    .sized(1.4F, 0.8F)
                    .eyeHeight(0.5F)
                    .clientTrackingRange(10)
                    .build("demon_moth"));

    public static final DeferredHolder<EntityType<?>, EntityType<AresEntity>> ARES =
            ENTITY_TYPES.register("ares", () -> EntityType.Builder
                    .of(AresEntity::new, MobCategory.MONSTER)
                    .sized(1.6F, 3.2F)
                    .eyeHeight(2.9F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build("ares"));

    /**
     * 赤锈巨蝎：赤色荒原的地面威胁。
     *
     * <p>体型 1.5 × 1.1 格：模型体长 2.7 格、最宽 1.75 格，尾钩抬到 1.16 格。判定盒不照着体长给
     * （那样玩家会隔着半个身位打到空气），超出的螯尖与尾钩靠 {@code getPickRadius()} 补。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<RustScorpionEntity>> RUST_SCORPION =
            ENTITY_TYPES.register("rust_scorpion", () -> EntityType.Builder
                    .of(RustScorpionEntity::new, MobCategory.MONSTER)
                    .sized(1.5F, 1.1F)
                    .eyeHeight(0.8F)
                    .clientTrackingRange(10)
                    .build("rust_scorpion"));

    /**
     * 冰壳尺蠖：火星极地冰原的雪下伏击者。
     *
     * <p>体型 0.8 × 0.55 格（模型体长 1.13 格、宽 0.75 格、高 0.5 格）。钻到雪下时判定盒会缩成
     * 0.8 × 0.22 格（只留露在雪面上的那一小截），由实体自己的 {@code getDefaultDimensions} 切换，
     * 这里给的是地表尺寸。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<IceGrubEntity>> ICE_GRUB =
            ENTITY_TYPES.register("ice_grub", () -> EntityType.Builder
                    .of(IceGrubEntity::new, MobCategory.MONSTER)
                    .sized(0.8F, 0.55F)
                    .eyeHeight(0.4F)
                    .clientTrackingRange(8)
                    .build("ice_grub"));

    private ModEntities() {
    }
}
