package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 工业线的数据组件（1.21.1 DataComponents）。
 *
 * <ul>
 *   <li>{@link #SOUL}：宇宙合金装备「魂灵插槽」里当前镶嵌的魂灵物品的注册名。
 *       空槽时这个组件<b>不存在</b>，不会存一个空值 —— 这样旧存档里的装备不需要迁移，
 *       没有插槽数据的装备自然就是「空槽」。
 *       <p><b>为什么存注册名而不是 {@code ItemStack}：</b>1.21.1 的数据组件要求值实现
 *       {@code equals/hashCode} 且不可变，而 {@code ItemStack} 两者都不满足（会在设置组件时直接抛异常）。
 *       魂灵本身没有额外的物品组件，所以注册名就是它的完整身份。</p></li>
 * </ul>
 *
 * <p>组件直接挂在装备的 {@link ItemStack} 上，因此装备无论穿在身上、放在背包还是箱子 /
 * 其他容器里，物品详情（tooltip）都能读到插槽信息；也不需要方块实体或额外的存档数据。</p>
 */
public final class ModComponents {

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, IndustryModule.NAMESPACE);

    /** 魂灵插槽内镶嵌的魂灵物品注册名（持久化 + 网络同步）。 */
    public static final DataComponentType<ResourceLocation> SOUL =
            register("soul", ResourceLocation.CODEC, ResourceLocation.STREAM_CODEC);

    /** 与火星 / 金星模块同款的注册辅助：直接返回 {@link DataComponentType} 方便代码引用。 */
    private static <T> DataComponentType<T> register(String name, Codec<T> persistentCodec,
                                                     StreamCodec<? super RegistryFriendlyByteBuf, T> networkCodec) {
        DataComponentType<T> type = DataComponentType.<T>builder()
                .persistent(persistentCodec)
                .networkSynchronized(networkCodec)
                .build();
        DATA_COMPONENTS.register(name, () -> type);
        return type;
    }

    private ModComponents() {
    }
}
