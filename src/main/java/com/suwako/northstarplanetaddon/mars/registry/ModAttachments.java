package com.suwako.northstarplanetaddon.mars.registry;

import com.suwako.northstarplanetaddon.mars.MarsModule;

import com.mojang.serialization.Codec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 火星模块用到的 NeoForge 数据附件。 */
public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MarsModule.NAMESPACE);

    /**
     * 「这件无限夜视是不是熔核头盔给我们挂上的」标记（WP-5.3）。
     *
     * <p><b>为什么需要它</b>：头盔的夜视是无限时长（{@code INFINITE_DURATION = -1}），
     * 摘下时只靠「一条无限时长的夜视」根本分不清来源 —— 玩家自己喝的药水、别的模组/指令给的
     * 无限夜视都是同一个效果，旧实现会把它们一起删掉。</p>
     *
     * <p>这里只在**本模组真的调用了 {@code addEffect}** 时置 {@code true}，摘下头盔时也只在这个
     * 标记为 {@code true} 时才移除效果，所以永远不会误删别人的夜视。</p>
     *
     * <p>{@code serialize} 让它进存档：否则「戴着无限夜视头盔下线 → 重新登录」时标记会丢，
     * 之后再摘头盔就删不掉自己挂的那条，变成永久夜视。{@code copyOnDeath} 让死亡重生后标记一致。</p>
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> MOLTEN_CORE_NIGHT_VISION =
            ATTACHMENT_TYPES.register("molten_core_night_vision",
                    () -> AttachmentType.builder(() -> Boolean.FALSE)
                            .serialize(Codec.BOOL)
                            .copyOnDeath()
                            .build());

    private ModAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
