package com.suwako.northstarplanetaddon.mercury.registry;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusCloneEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import com.suwako.northstarplanetaddon.mercury.entity.BlazingSunfishEntity;
import com.suwako.northstarplanetaddon.mercury.entity.CoolantBombEntity;
import com.suwako.northstarplanetaddon.mercury.entity.MessengerBeaconEntity;
import com.suwako.northstarplanetaddon.mercury.entity.MeteorEntity;
import com.suwako.northstarplanetaddon.mercury.entity.SandMantisEntity;
import com.suwako.northstarplanetaddon.mercury.entity.ScorchSkinkEntity;
import com.suwako.northstarplanetaddon.mercury.entity.SunfishEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types added by the mod. */
public final class MNAEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MercuryModule.NAMESPACE);

    /**
     * 陨石 — the solar-storm meteorite. A tracked, non-collidable falling body: the server moves and
     * resolves it, the client draws it as a glowing rock with {@code ThrownItemRenderer}.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MeteorEntity>> METEOR =
            ENTITY_TYPES.register("meteor", () -> EntityType.Builder
                    .<MeteorEntity>of(MeteorEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("meteor"));

    /** 太阳鱼 — a winged sky fish that glides through Mercury's sky (body ~0.9 block tall, wings 1.3 wide). */
    public static final DeferredHolder<EntityType<?>, EntityType<SunfishEntity>> SUNFISH =
            ENTITY_TYPES.register("sunfish", () -> EntityType.Builder
                    .<SunfishEntity>of(SunfishEntity::new, MobCategory.CREATURE)
                    .sized(1.3F, 1.2F)
                    .eyeHeight(0.6F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("sunfish"));

    /** 炽烈太阳鱼 — the armoured, fireproof solar-storm breed of 太阳鱼. */
    public static final DeferredHolder<EntityType<?>, EntityType<BlazingSunfishEntity>> BLAZING_SUNFISH =
            ENTITY_TYPES.register("blazing_sunfish", () -> EntityType.Builder
                    .<BlazingSunfishEntity>of(BlazingSunfishEntity::new, MobCategory.CREATURE)
                    .sized(1.55F, 1.4F)
                    .eyeHeight(0.7F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("blazing_sunfish"));

    /**
     * 焦壳蜥 — Mercury's only ground monster: a 0.9-block baked-basalt lizard that sunbathes,
     * flees, burrows when hit and breathes one cone of scorching air when cornered.
     *
     * <p>Box 0.7 × 0.34 matches the long, low model (1.3 blocks nose-to-tail, 0.28 tall, 0.45 with
     * the splayed legs): the snout, the splayed feet and the tail tip overhang it on purpose, the
     * same trade-off vanilla's silverfish makes. Eye height 0.2 puts the crosshair on the two
     * glowing eyes.</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<ScorchSkinkEntity>> SCORCH_SKINK =
            ENTITY_TYPES.register("scorch_skink", () -> EntityType.Builder
                    .<ScorchSkinkEntity>of(ScorchSkinkEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 0.34F)
                    .eyeHeight(0.2F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("scorch_skink"));

    /**
     * 伏沙石螂 鈥?the dry seabed's buried ambusher.
     *
     * <p>Box 1.0 x 0.5 against a 0.97 x 0.34 model: the splayed legs and the folded raptorials
     * overhang it on purpose (the same trade-off the Scorch Skink and vanilla's silverfish make).
     * While buried the entity swaps to a 1.0 x 0.18 box in {@code getDimensions(Pose)}, so most
     * arrows fly over the ridge and only a low swing connects.</p>
     */
    public static final DeferredHolder<EntityType<?>, EntityType<SandMantisEntity>> SAND_MANTIS =
            ENTITY_TYPES.register("sand_mantis", () -> EntityType.Builder
                    .<SandMantisEntity>of(SandMantisEntity::new, MobCategory.MONSTER)
                    .sized(1.0F, 0.5F)
                    .eyeHeight(0.3F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("sand_mantis"));

    // ------------------------------------------------------------------ 水星 Boss
    /**
     * 墨丘利：细长金属躯体，1.6 × 3.2，眼睛高度 2.4（设计案 3.1）。
     * MONSTER 而不是 CREATURE —— 他不会自然消失（persistenceRequired），但分类会决定音效组与敌对逻辑。
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MercuriusEntity>> MERCURIUS =
            ENTITY_TYPES.register("mercurius", () -> EntityType.Builder
                    .<MercuriusEntity>of(MercuriusEntity::new, MobCategory.MONSTER)
                    .sized(1.6F, 3.2F)
                    .eyeHeight(2.4F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("mercurius"));

    /** 双蛇分身 / 残影：与真身同尺寸，玩家在战场上分不出来 —— 这正是它的作用。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MercuriusCloneEntity>> MERCURIUS_CLONE =
            ENTITY_TYPES.register("mercurius_clone", () -> EntityType.Builder
                    .<MercuriusCloneEntity>of(MercuriusCloneEntity::new, MobCategory.MONSTER)
                    .sized(1.6F, 3.2F)
                    .eyeHeight(2.4F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("mercurius_clone"));

    /** 雅努斯：4 米高的双面石像，2.2 × 4.0，眼睛高度 3.2（设计案 4.1）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<JanusEntity>> JANUS =
            ENTITY_TYPES.register("janus", () -> EntityType.Builder
                    .<JanusEntity>of(JanusEntity::new, MobCategory.MONSTER)
                    .sized(2.2F, 4.0F)
                    .eyeHeight(3.2F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("janus"));

    /** 灼阳鱼王：放大 1.8 倍的炽烈太阳鱼（2.8 × 2.4），风暴期间的空中遭遇。 */
    public static final DeferredHolder<EntityType<?>, EntityType<BlazingSunfishKingEntity>> BLAZING_SUNFISH_KING =
            ENTITY_TYPES.register("blazing_sunfish_king", () -> EntityType.Builder
                    .<BlazingSunfishKingEntity>of(BlazingSunfishKingEntity::new, MobCategory.CREATURE)
                    .sized(2.8F, 2.4F)
                    .eyeHeight(1.2F)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("blazing_sunfish_king"));

    // ------------------------------------------------------------------ 水星 Boss：投掷物
    /** 墨丘利的信标：落地生成 3×3 迟缓区。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MessengerBeaconEntity>> MESSENGER_BEACON =
            ENTITY_TYPES.register("messenger_beacon", () -> EntityType.Builder
                    .<MessengerBeaconEntity>of(MessengerBeaconEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("messenger_beacon"));

    /** 液氧冷却弹：落点生成液氧霜。 */
    public static final DeferredHolder<EntityType<?>, EntityType<CoolantBombEntity>> LIQUID_OXYGEN_BOMB =
            ENTITY_TYPES.register("liquid_oxygen_bomb", () -> EntityType.Builder
                    .<CoolantBombEntity>of(CoolantBombEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("liquid_oxygen_bomb"));

    private MNAEntityTypes() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
