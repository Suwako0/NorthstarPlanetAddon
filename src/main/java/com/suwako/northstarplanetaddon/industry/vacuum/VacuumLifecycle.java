package com.suwako.northstarplanetaddon.industry.vacuum;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 局部真空索引的生命周期清理（{@link LocalVacuumIndex} 不持久化，必须随维度/服务器一起丢）。
 *
 * <p>用 NeoForge 游戏总线的 {@link LevelEvent.Unload} 与 {@link ServerStoppedEvent}，
 * 不引用任何已被移除的事件类名。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID)
public final class VacuumLifecycle {

    private VacuumLifecycle() {
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            LocalVacuumIndex.clearLevel(serverLevel);
            IndustryModule.LOGGER.debug("[industry] 维度卸载：清理局部真空索引 {}", serverLevel.dimension().location());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LocalVacuumIndex.clearAll();
        IndustryModule.LOGGER.info("[industry] 服务器已停止：清理全部局部真空索引");
    }
}
