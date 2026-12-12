package com.suwako.northstarplanetaddon.fx;

import net.neoforged.bus.api.IEventBus;

/**
 * 公共 Boss 特效模块入口（粒子与同步载荷由 {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon} 统一初始化）。
 */
public final class ModVfx {

    private ModVfx() {
    }

    public static void init(IEventBus modBus) {
        ModParticles.PARTICLE_TYPES.register(modBus);
    }
}
