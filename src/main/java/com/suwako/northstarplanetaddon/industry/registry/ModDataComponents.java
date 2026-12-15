package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线自定义数据组件。 */
public final class ModDataComponents {

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(IndustryModule.NAMESPACE);

    /** 轨道定位信标当前选中的轨道载荷注册名（缺省 = 轨道穿甲弹头）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> ORBITAL_PAYLOAD =
            DATA_COMPONENTS.registerComponentType("orbital_payload", builder -> builder
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));

    private ModDataComponents() {
    }
}
