package com.suwako.northstarplanetaddon.industry.registry;

import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.compat.MinerArmInteractionPointType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 机械动力臂交互点类型注册（PLAN §4.5）。
 *
 * <p>目标注册表是 Create 自己的内建注册表：key 取自
 * {@link CreateRegistries#ARM_INTERACTION_POINT_TYPE}（与
 * {@code CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE} 是同一个注册表，
 * 用 {@code ResourceKey} 形式注册可以避开 Create 类的静态初始化时序）。注册名固定为
 * {@code northstar_planet_addon:pure_miner}。</p>
 *
 * <p>该注册表 bake（freeze）时 Create 回调 {@code ArmInteractionPointType::init} 重建
 * {@code SORTED_TYPES}，所以条目必须在 freeze 之前进入注册表；{@link #onCommonSetup}
 * 在失败时把问题打进日志，而不是让动力臂静默失效。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ModArmPoints {

    /** Create 的内建注册表（bake 时回调 {@code ArmInteractionPointType::init}）。 */
    public static final DeferredRegister<ArmInteractionPointType> ARM_INTERACTION_POINT_TYPES =
            DeferredRegister.create(CreateRegistries.ARM_INTERACTION_POINT_TYPE, IndustryModule.NAMESPACE);

    /** 纯净集矿器的动力臂交互点：名 {@code pure_miner}。 */
    public static final DeferredHolder<ArmInteractionPointType, MinerArmInteractionPointType> PURE_MINER =
            ARM_INTERACTION_POINT_TYPES.register("pure_miner", MinerArmInteractionPointType::new);

    private ModArmPoints() {
    }

    /** 由 {@link IndustryModule#init} 调用一次（mod bus）。 */
    public static void register(IEventBus modBus) {
        ARM_INTERACTION_POINT_TYPES.register(modBus);
    }

    /** 注册表 freeze 之后的体检：动力臂静默失效比日志噪音糟糕得多。 */
    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ArmInteractionPointType type = PURE_MINER.get();
            if (CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE.getKey(type) == null) {
                IndustryModule.LOGGER.error(
                        "[industry] 机械动力臂交互点 pure_miner 未进入 Create 注册表，动力臂将无法绑定纯净集矿器");
            }
        });
    }
}
