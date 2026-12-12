package com.suwako.northstarplanetaddon.fx.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.ModParticles;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** 客户端粒子渲染提供器注册（mod bus，仅客户端）。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TechVfxClientSetup {

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.TECH_GLOW.get(), TechParticle.GlowProvider::new);
        event.registerSpriteSet(ModParticles.TECH_SPARK.get(), TechParticle.SparkProvider::new);
        event.registerSpriteSet(ModParticles.TECH_ARC.get(), TechParticle.ArcProvider::new);
        event.registerSpriteSet(ModParticles.TECH_RING.get(), TechParticle.RingProvider::new);
        event.registerSpriteSet(ModParticles.STAR_MOTE.get(), TechParticle.StarProvider::new);
        event.registerSpriteSet(ModParticles.CRESCENT_MOON.get(), TechParticle.CrescentProvider::new);
        event.registerSpriteSet(ModParticles.CLOCKWORK_GEAR.get(), TechParticle.GearProvider::new);
        event.registerSpriteSet(ModParticles.SNOWFLAKE_CRYSTAL.get(), TechParticle.SnowflakeProvider::new);
        event.registerSpriteSet(ModParticles.FLAME_WISP.get(), TechParticle.FlameProvider::new);
        event.registerSpriteSet(ModParticles.STEAM_PUFF.get(), TechParticle.SteamProvider::new);
        event.registerSpriteSet(ModParticles.CLOUD_PUFF.get(), TechParticle.CloudProvider::new);
        event.registerSpriteSet(ModParticles.ACID_DROPLET.get(), TechParticle.AcidDropletProvider::new);
        event.registerSpriteSet(ModParticles.ACID_BUBBLE.get(), TechParticle.AcidBubbleProvider::new);
    }

    private TechVfxClientSetup() {
    }
}
