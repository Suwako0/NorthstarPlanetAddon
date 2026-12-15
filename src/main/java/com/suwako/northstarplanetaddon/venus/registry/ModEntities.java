package com.suwako.northstarplanetaddon.venus.registry;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.AcidJellyEntity;
import com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity;
import com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity;
import com.suwako.northstarplanetaddon.venus.entity.FrostStalkerEntity;
import com.suwako.northstarplanetaddon.venus.entity.ThunderChickEntity;
import com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity;
import com.suwako.northstarplanetaddon.venus.entity.BrassDeaconEntity;
import com.suwako.northstarplanetaddon.venus.entity.CloudRayEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 实体类型。 */
public final class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, VenusModule.NAMESPACE);

    // ------------------------------------------------------------------ Boss
    /** 阿佛洛狄忒 · 启明星圣骸（规格书 §3.1）：金星终局飞行 Boss，三阶段统一 3.2×5.8 神像碰撞箱。 */
    public static final DeferredHolder<EntityType<?>, EntityType<AphroditeEntity>> APHRODITE =
            ENTITY_TYPES.register("aphrodite", () -> EntityType.Builder
                    .of(AphroditeEntity::new, MobCategory.MONSTER)
                    .sized(AphroditeEntity.STATUE_WIDTH, AphroditeEntity.STATUE_HEIGHT)
                    .eyeHeight(4.8F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .build("aphrodite"));

    /**
     * 赫菲斯托斯巨像（第 4.3 节）：地表型，缓慢逼近。
     *
     * <p>判定箱 11.0×9.9 与重制后模型的真实外廓一致（模型 176×158 模型单位）：双拳/前臂
     * 在 ±4.1 格外，旧版 6×9 的盒子把它们排除在判定之外 —— 玩家照着拳头打会打空。
     * 巨像不走寻路（见 {@code HephaestusEntity#tickBossAi}），宽判定箱不会造成卡路。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<HephaestusEntity>> HEPHAESTUS =
            ENTITY_TYPES.register("hephaestus", () -> EntityType.Builder
                    .of(HephaestusEntity::new, MobCategory.MONSTER)
                    .sized(11.0F, 9.9F)
                    .eyeHeight(8.6F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .build("hephaestus"));

    /** 涅斐勒，云鲸（第 4.2 节）：7×4.8 碰撞箱（模型主体高 4.7 格，4.0 会让箭矢穿过背甲），飞行。 */
    public static final DeferredHolder<EntityType<?>, EntityType<NepheleEntity>> NEPHELE =
            ENTITY_TYPES.register("nephele", () -> EntityType.Builder
                    .of(NepheleEntity::new, MobCategory.MONSTER)
                    .sized(7.0F, 4.8F)
                    .eyeHeight(3.2F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .build("nephele"));

    // ------------------------------------------------------------------ 生物
    /**
     * 云帆鳐（第 5 章 #5）：飞行，25 HP，掉落云帆膜 / 云藻。
     *
     * <p>判定箱 2.0×0.6 与重制后的模型一致：模型 74.4×9.2×63.95 模型单位，渲染器 0.5 缩放后约
     * 2.33×0.29×2.0 格，翼尖比判定箱略宽（薄翼，允许），模型中心正好落在判定箱上半部，
     * 不再出现旧版“模型浮在判定箱上方 0.9 格”的偏移。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<CloudRayEntity>> CLOUD_RAY =
            ENTITY_TYPES.register("cloud_ray", () -> EntityType.Builder
                    .of(CloudRayEntity::new, MobCategory.CREATURE)
                    .sized(2.0F, 0.6F)
                    .eyeHeight(0.35F)
                    .clientTrackingRange(10)
                    .build("cloud_ray"));

    /**
     * 酸潮水母（第 5 章 #1）：漂浮，12 HP，命中附加腐蚀。
     *
     * <p>判定箱 1.4×1.75 与重制后的模型一致：模型 26.8×32 模型单位，渲染器 0.85 缩放后约 1.42×1.70 格，
     * 视高放在伞盖中心（1.45 格）。旧版 0.8×1.2 的盒子只包得住伞盖，四条触手全在判定之外。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<AcidJellyEntity>> ACID_JELLY =
            ENTITY_TYPES.register("acid_jelly", () -> EntityType.Builder
                    .of(AcidJellyEntity::new, MobCategory.MONSTER)
                    .sized(1.4F, 1.75F)
                    .eyeHeight(1.45F)
                    .clientTrackingRange(10)
                    .build("acid_jelly"));


    // ------------------------------------------------------------------ 生物（第 5 章）
    /**
     * 孢子行者（第 5 章 #2）：20 HP / 6 伤害 / 护甲 2，真菌森林成群出现。
     *
     * <p>判定箱 0.9×1.95 与重制后的模型一致：模型 31 模型单位高（1.94 格），躯干 9.4 单位宽、
     * 双肩苔藓最宽 16 单位，渲染器不缩放。旧版 0.6 宽（沿用僵尸）只包得住躯干中轴，
     * 两侧垂肩的苔藓与手臂全在判定之外。视高 1.55 格落在伞盖阴影里。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<SporeWalkerEntity>> SPORE_WALKER =
            ENTITY_TYPES.register("spore_walker", () -> EntityType.Builder
                    .of(SporeWalkerEntity::new, MobCategory.MONSTER)
                    .sized(0.9F, 1.95F)
                    .eyeHeight(1.55F)
                    .clientTrackingRange(10)
                    .build("spore_walker"));

    /**
     * 菌伞蛾（第 5 章 #3）：8 HP / 无伤害 / 速度 0.3（飞行）。
     *
     * <p>{@link MobCategory#CREATURE}：与 {@code fungal_forest.json} 的 {@code spawners.creature}
     * 桶保持一致（原来是 AMBIENT，群系把权重写进 creature 桶，两边对不上就永远刷不出）。</p>
     *
     * <p>判定箱 0.72×0.70（视高 0.45）与重制后的 GeckoLib 模型一致：模型成品高 0.656 格、
     * 伞盖宽 0.63 格，翅展 1.13 格是薄片、按原版蜜蜂的处理放在判定箱外（{@code getPickRadius}
     * 给了 0.35 的准星余量，剔除盒也外扩过）。旧值 0.7×0.6 是照抄蜜蜂的，
     * 会让伞盖顶部与菌伞的翻转动画顶出判定箱。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MushroomMothEntity>> MUSHROOM_MOTH =
            ENTITY_TYPES.register("mushroom_moth", () -> EntityType.Builder
                    .of(MushroomMothEntity::new, MobCategory.CREATURE)
                    .sized(0.72F, 0.7F)
                    .eyeHeight(0.45F)
                    .clientTrackingRange(8)
                    .build("mushroom_moth"));

    /**
     * 霜甲潜行者（第 5 章 #4）：30 HP / 9 伤害 / 护甲 8，金属霜原高地的伏击者。
     *
     * <p>判定箱 1.75×0.95 与重制后的 GeckoLib 模型一致：模型 13.5 单位高（0.84 格）、
     * 八足展开 1.75 格宽。旧值 1.4×0.9 是照抄原版蜘蛛的，腿尖与帽檐都在判定箱外 ——
     * 玩家照着甲片打会打空。视高 0.5 格落在帽檐阴影里（甲下小眼的高度）。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<FrostStalkerEntity>> FROST_STALKER =
            ENTITY_TYPES.register("frost_stalker", () -> EntityType.Builder
                    .of(FrostStalkerEntity::new, MobCategory.MONSTER)
                    .sized(1.75F, 0.95F)
                    .eyeHeight(0.5F)
                    .clientTrackingRange(10)
                    .build("frost_stalker"));

    /**
     * 雷羽雏鸟（第 5 章 #6）：16 HP / 7.0 连锁闪电 / 飞行，云海群岛与金属霜原高地的群居鸟。
     *
     * <p>{@link MobCategory#AMBIENT}：与 {@code cloud_archipelago.json} /
     * {@code metal_frost_highlands.json} 的 {@code spawners.ambient} 桶保持一致
     * （两边对不上就永远刷不出）。</p>
     *
     * <p>判定箱 0.75×0.85（视高 0.62）与正式 GeckoLib 模型对齐：模型总高约 0.9 格、
     * 身体约 0.7 格宽，判定箱略大于身体本体；翅展 1.25 格与尾后三根长雷羽都是薄片，
     * 按原版蜜蜂的处理放在判定箱之外（{@code getPickRadius} 给了 0.4 的准星余量，
     * 剔除盒也外扩过）。旧值 0.5×0.9 是照抄蝙蝠的，0.5 宽只包得住模型的中轴，
     * 玩家照着身体两侧打会打空。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<ThunderChickEntity>> THUNDER_CHICK =
            ENTITY_TYPES.register("thunder_chick", () -> EntityType.Builder
                    .of(ThunderChickEntity::new, MobCategory.AMBIENT)
                    .sized(0.75F, 0.85F)
                    .eyeHeight(0.62F)
                    .clientTrackingRange(8)
                    .build("thunder_chick"));

    /**
     * 熔管蠕虫（第 5 章 #7）：40 HP / 12 伤害 / 护甲 6，熔管长廊的钻地伏击者。
     *
     * <p>判定箱 1.0×0.42 与重制后的 GeckoLib 模型一致：模型长 17.9 模型单位（1.12 格）、
     * 高 5.8 单位（0.36 格），三层体节最宽 6.3 单位。旧值 0.4×0.3 是照抄蠹虫的 ——
     * 那时它渲染的就是原版蠹虫，而现在的模型比那个盒子长三倍，玩家照着身体打会整个打空。
     * 视高 0.24 落在背管下方（它是盲的，没有眼睛）。</p>
     *
     * <p>{@code fireImmune()}：它是熔管层里泡岩浆长大的，火/岩浆/岩浆块全免疫
     * （旧版名字里带「熔岩」却不免疫火，是实装遗漏）。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<LavaWormEntity>> LAVA_WORM =
            ENTITY_TYPES.register("lava_worm", () -> EntityType.Builder
                    .of(LavaWormEntity::new, MobCategory.MONSTER)
                    .sized(1.0F, 0.42F)
                    .eyeHeight(0.24F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("lava_worm"));

    /**
     * 黄铜执事（第 5 章 #8）：60 HP / 14 伤害 / 护甲 10 / 速度 0.2，云港遗迹的守门人。
     *
     * <p>判定箱 0.9×1.96 与正式 GeckoLib 模型一致（模型实测 0.958×1.956×0.459 模型格）；
     * 旧值 0.6×1.95 是照抄卫道士的 —— 0.6 宽连两侧肩甲都包不住，玩家照着肩膀砍会整个打空。
     * 视高 1.72 落在面罩那条横向观察缝的高度。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<BrassDeaconEntity>> BRASS_DEACON =
            ENTITY_TYPES.register("brass_deacon", () -> EntityType.Builder
                    .of(BrassDeaconEntity::new, MobCategory.MONSTER)
                    .sized(0.9F, 1.96F)
                    .eyeHeight(1.72F)
                    .clientTrackingRange(8)
                    .build("brass_deacon"));

    // ------------------------------------------------------------------ 投掷物
    /** 酸蚀矛投掷体：三叉戟式投掷的落点实体（命中留在地面可捡回）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.suwako.northstarplanetaddon.venus.entity.ThrownAcidSpear>>
            THROWN_ACID_SPEAR = ENTITY_TYPES.register("acidic_spear", () -> EntityType.Builder
                    .<com.suwako.northstarplanetaddon.venus.entity.ThrownAcidSpear>of(
                            com.suwako.northstarplanetaddon.venus.entity.ThrownAcidSpear::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(6)
                    .updateInterval(10)
                    .build("acidic_spear"));

    /**
     * 酸潮水母吐出的酸囊（{@link com.suwako.northstarplanetaddon.venus.entity.AcidGlobEntity}）。
     *
     * <p>{@link MobCategory#MISC} + 0.35 格判定：只是水母的远程攻击载具，不参与刷怪、不掉落、不挡路。</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<com.suwako.northstarplanetaddon.venus.entity.AcidGlobEntity>>
            ACID_GLOB = ENTITY_TYPES.register("acid_glob", () -> EntityType.Builder
                    .<com.suwako.northstarplanetaddon.venus.entity.AcidGlobEntity>of(
                            com.suwako.northstarplanetaddon.venus.entity.AcidGlobEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(6)
                    .updateInterval(10)
                    .build("acid_glob"));

    /** mod bus：EntityAttributeCreationEvent。 */
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(NEPHELE.get(), NepheleEntity.createAttributes().build());
        event.put(HEPHAESTUS.get(), HephaestusEntity.createAttributes().build());
        event.put(APHRODITE.get(), AphroditeEntity.createAttributes().build());
        event.put(CLOUD_RAY.get(), CloudRayEntity.createAttributes().build());
        event.put(ACID_JELLY.get(), AcidJellyEntity.createAttributes().build());
        event.put(SPORE_WALKER.get(), com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity.createAttributes().build());
        event.put(MUSHROOM_MOTH.get(), com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity.createAttributes().build());
        event.put(FROST_STALKER.get(), com.suwako.northstarplanetaddon.venus.entity.FrostStalkerEntity.createAttributes().build());
        event.put(THUNDER_CHICK.get(), com.suwako.northstarplanetaddon.venus.entity.ThunderChickEntity.createAttributes().build());
        event.put(LAVA_WORM.get(), com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity.createAttributes().build());
        event.put(BRASS_DEACON.get(), com.suwako.northstarplanetaddon.venus.entity.BrassDeaconEntity.createAttributes().build());
    }

    private ModEntities() {
    }
}
