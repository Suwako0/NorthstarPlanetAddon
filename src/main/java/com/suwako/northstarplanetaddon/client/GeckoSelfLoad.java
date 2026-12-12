package com.suwako.northstarplanetaddon.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.FileLoader;
import software.bernie.geckolib.loading.object.BakedAnimations;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * GeckoLib 动画「自读兜底」。
 *
 * <p>实测（用户的整合包：Sinytra Connector + 200+ 模组）GeckoLib 的资源重载监听器<b>扫不到本模组的
 * 动画文件</b>：{@code GeckoLibCache.getBakedAnimations()} 里有别的模组的条目，唯独没有
 * {@code northstar_planet_addon:animations/**}。而 {@code GeoModel#getAnimation} 只查这张静态缓存，
 * 查不到<b>直接抛异常并且先打印整个调用栈</b> —— 渲染线程每帧调一次，一晚能刷出 1.3 GB 日志。</p>
 *
 * <h2>为什么不直接 try/catch {@code super.getAnimation}</h2>
 * <p>因为 GeckoLib 在<b>抛出之前</b>就已经 {@code printStackTrace} 了：catch 只能阻止本帧崩，
 * 阻止不了日志。所以这里完全不调用那个会抛的方法，改成<b>直接读缓存表</b>
 * （{@link GeckoLibCache#getBakedAnimations()}），查不到再用 {@link FileLoader} 自读同一份文件。</p>
 *
 * <p>正常情况下第一次就命中缓存，开销只是一次 map 查询；整合包里走自读，且每个文件只读一次。</p>
 *
 * <p><b>缓存必须跟着资源重载失效</b>（WP-8.2）：{@link #LOADED} 里存的是上一个资源包的
 * {@link BakedAnimations}，{@code /reload} 或切换资源包后模型定义/骨骼已经换了，旧对象会让动画
 * 永远停在改之前的形态（而且 {@link #FAILED} 会把一次临时失败永久钉死）。所以本类注册
 * {@link RegisterClientReloadListenersEvent}，在重载结束时清空三张表。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GeckoSelfLoad {

    private static final Map<ResourceLocation, BakedAnimations> LOADED = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> FAILED = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> LOGGED = ConcurrentHashMap.newKeySet();

    private GeckoSelfLoad() {
    }

    /**
     * 注册一次资源重载监听器：重载结束（{@code reload} 的 {@code barrier.wait} 之后）清空自读缓存。
     *
     * <p>只清本类的表，不动 GeckoLib 自己的缓存（那是它自己的监听器负责的）。</p>
     */
    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new CacheClearingListener());
    }

    /** 清空自读缓存（资源重载 / 资源包切换后调用）。 */
    public static void clearCaches() {
        LOADED.clear();
        FAILED.clear();
        LOGGED.clear();
    }

    /**
     * 只做一件事的重载监听器：等全部「准备阶段」结束后，在游戏线程上清空自读缓存。
     *
     * <p>挂在重载链上（而不是自己开线程轮询）才能保证「新资源已生效、旧的 BakedAnimations 一定作废」。</p>
     */
    private static final class CacheClearingListener implements PreparableReloadListener {

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resourceManager,
                                              ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler,
                                              Executor backgroundExecutor, Executor gameExecutor) {
            return barrier.wait(Unit.INSTANCE).thenRunAsync(GeckoSelfLoad::clearCaches, gameExecutor);
        }
    }

    /**
     * 取一段动画：先查 GeckoLib 的烘焙缓存（不调用会抛异常的 API），再退回自读。
     *
     * @return 找不到时返回 {@code null}（调用方的控制器会保持上一个动作，不会崩）
     */
    public static Animation resolve(ResourceLocation animations, String name) {
        BakedAnimations baked = baked(animations);
        if (baked != null) {
            Animation animation = baked.getAnimation(name);
            if (animation != null) {
                return animation;
            }
        }
        BakedAnimations self = load(animations);
        return self == null ? null : self.getAnimation(name);
    }

    /** 只读缓存表，不触发任何异常。 */
    private static BakedAnimations baked(ResourceLocation animations) {
        try {
            return GeckoLibCache.getBakedAnimations().get(animations);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 读取并缓存一份动画文件；失败返回 {@code null}（只记一次错误）。 */
    public static BakedAnimations load(ResourceLocation animations) {
        if (FAILED.contains(animations)) {
            return null;
        }
        BakedAnimations cached = LOADED.get(animations);
        if (cached != null) {
            return cached;
        }
        try {
            BakedAnimations baked = FileLoader.loadAnimationsFile(animations,
                    Minecraft.getInstance().getResourceManager());
            LOADED.put(animations, baked);
            if (LOGGED.add(animations)) {
                NorthstarPlanetAddon.LOGGER.info("[anim] GeckoLib 缓存里没有 {}，已由模型自读（{} 段）",
                        animations, baked.animations().size());
            }
            return baked;
        } catch (Throwable throwable) {
            FAILED.add(animations);
            NorthstarPlanetAddon.LOGGER.error("[anim] 自读动画文件失败 {}：{}", animations, throwable.toString());
            return null;
        }
    }
}
