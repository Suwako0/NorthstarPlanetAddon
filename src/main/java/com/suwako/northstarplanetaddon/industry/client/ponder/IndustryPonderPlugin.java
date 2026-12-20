package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * 工业模块的 Ponder（思索）接入点（只在物理客户端加载）。
 *
 * <p>Ponder 的入口是 {@code PonderIndex.addPlugin(...)}，必须早于 Ponder 的注册阶段；
 * 本模组与 Northstar 一致，在 {@code FMLClientSetupEvent} 里登记
 * （见 {@code IndustryClientSetup#onClientSetup}）。</p>
 *
 * <p>场景绑定在“组件 id”上：这里用控制器<b>物品</b>的注册名
 * {@code northstar_planet_addon:shuttle_controller}，因此玩家拿着控制器按思索键、
 * 或在 Ponder 索引里点它，都会看到下面注册的三个场景。</p>
 */
public final class IndustryPonderPlugin implements PonderPlugin {

    @Override
    public String getModId() {
        return NorthstarPlanetAddon.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        ShuttlePonderScenes.register(helper);
        VacuumPumpPonderScene.register(helper);
        CentrifugePonderScene.register(helper);
        PureMinerPonderScene.register(helper);
        OrbitalPonderScenes.register(helper);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        IndustryPonderTags.register(helper);
    }

    /**
     * 共享文本的默认（英文）内容。
     *
     * <p>正常游戏时 Ponder 通过语言键 {@code <modid>.ponder.shared.<key>} 取文本，
     * 真正显示的是 lang 文件；这里登记默认值是为了 Ponder 的编辑模式与数据生成，
     * 同时避免“未注册的共享文本”警告。</p>
     */
    @Override
    public void registerSharedText(SharedTextRegistrationHelper helper) {
        ShuttlePonderText.registerDefaults(helper);
        MachinePonderText.registerDefaults(helper);
        OrbitalPonderText.registerDefaults(helper);
    }
}
