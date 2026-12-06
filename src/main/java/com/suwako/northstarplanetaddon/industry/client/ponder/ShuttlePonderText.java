package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * Ponder 场景里所有文本的稳定 id。
 *
 * <p>场景用 {@code .sharedText(id)} 而不是 {@code .text("...")}：文本键不依赖
 * “本场景第几句”这种易碎的顺序，多个场景也能复用同一句；键的格式是
 * {@code northstar_planet_addon.ponder.shared.<path>}。</p>
 *
 * <p>中文 / 英文分别写在 {@code lang/zh_cn.json} 与 {@code lang/en_us.json}。</p>
 */
public final class ShuttlePonderText {

    // ---------------------------------------------------------------- 总览
    public static final ResourceLocation INTRO_1 = id("intro_1");
    public static final ResourceLocation INTRO_2 = id("intro_2");
    public static final ResourceLocation INTRO_3 = id("intro_3");
    public static final ResourceLocation INTRO_4 = id("intro_4");
    public static final ResourceLocation INTRO_5 = id("intro_5");
    public static final ResourceLocation INTRO_6 = id("intro_6");
    public static final ResourceLocation INTRO_7 = id("intro_7");
    public static final ResourceLocation INTRO_8 = id("intro_8");

    // ---------------------------------------------------------------- 加注
    public static final ResourceLocation REFUEL_1 = id("refuel_1");
    public static final ResourceLocation REFUEL_2 = id("refuel_2");
    public static final ResourceLocation REFUEL_3 = id("refuel_3");
    public static final ResourceLocation REFUEL_4 = id("refuel_4");
    public static final ResourceLocation REFUEL_5 = id("refuel_5");

    // ---------------------------------------------------------------- 装卸
    public static final ResourceLocation LOADING_1 = id("loading_1");
    public static final ResourceLocation LOADING_2 = id("loading_2");
    public static final ResourceLocation LOADING_3 = id("loading_3");
    public static final ResourceLocation LOADING_4 = id("loading_4");
    public static final ResourceLocation LOADING_5 = id("loading_5");
    public static final ResourceLocation LOADING_6 = id("loading_6");

    // ---------------------------------------------------------------- 加注接口自己的场景
    public static final ResourceLocation DOCK_1 = id("dock_1");
    public static final ResourceLocation DOCK_2 = id("dock_2");
    public static final ResourceLocation DOCK_3 = id("dock_3");
    public static final ResourceLocation DOCK_4 = id("dock_4");
    public static final ResourceLocation DOCK_5 = id("dock_5");
    public static final ResourceLocation DOCK_6 = id("dock_6");

    // ---------------------------------------------------------------- 装卸平台自己的场景
    public static final ResourceLocation PLATFORM_1 = id("platform_1");
    public static final ResourceLocation PLATFORM_2 = id("platform_2");
    public static final ResourceLocation PLATFORM_3 = id("platform_3");
    public static final ResourceLocation PLATFORM_4 = id("platform_4");
    public static final ResourceLocation PLATFORM_5 = id("platform_5");
    public static final ResourceLocation PLATFORM_6 = id("platform_6");
    public static final ResourceLocation PLATFORM_7 = id("platform_7");

    /** 默认（英文）文本；正常显示时以 lang 文件为准。 */
    public static void registerDefaults(SharedTextRegistrationHelper helper) {
        helper.registerSharedText("intro_1",
                "The Shuttle Controller flies one rocket between two Refueling Docks.");
        helper.registerSharedText("intro_2",
                "Bind two Refueling Docks as endpoints A and B — they can be on different planets.");
        helper.registerSharedText("intro_3",
                "Park the rocket on either endpoint; the controller picks it up automatically.");
        helper.registerSharedText("intro_4",
                "The rocket must fly itself: Rocket Station, Controls, Thrusters and an Auto Lander.");
        helper.registerSharedText("intro_5",
                "Once enabled it launches to the other end, waits for the dwell time, returns, and repeats.");
        helper.registerSharedText("intro_6",
                "It only runs while powered by redstone; cutting the signal pauses it without interrupting a flight.");
        helper.registerSharedText("intro_7",
                "Right-click the controller to open the route editor: pick endpoint A, endpoint B and the rocket core.");
        helper.registerSharedText("intro_8",
                "Place a Loading Platform next to the controller to handle cargo during each stop.");

        helper.registerSharedText("refuel_1",
                "Only the starting endpoint (A) refuels. Pipes feed the dock's internal buffer.");
        helper.registerSharedText("refuel_2",
                "A rocket docked at A is filled until its tanks are full.");
        helper.registerSharedText("refuel_3",
                "The route requires enough fuel for the whole round trip, plus the reserve margin.");
        helper.registerSharedText("refuel_4",
                "Endpoint B is only a landing target — it needs no fuel pipes, and rejects fuel anyway.");
        helper.registerSharedText("refuel_5",
                "The return leg runs on what was loaded at A, so keep the A supply running.");

        helper.registerSharedText("loading_1",
                "Place a Loading Platform against the controller — it binds to the route automatically.");
        helper.registerSharedText("loading_2",
                "Its 9-slot buffer is open on every side: funnels, chutes and pipes can fill or drain it.");
        helper.registerSharedText("loading_3",
                "Unload mode: cargo from the rocket's item vaults is moved into the buffer.");
        helper.registerSharedText("loading_4",
                "Load mode: items from the buffer are loaded into the rocket's vaults.");
        helper.registerSharedText("loading_5",
                "The rocket only starts its dwell countdown once refuelling and loading are both done.");
        helper.registerSharedText("loading_6",
                "Right-click the platform to switch modes, adjust the wait time and watch progress.");

        helper.registerSharedText("dock_1",
                "The Refueling Dock is the landing pad and docking anchor: the rocket lands directly above it.");
        helper.registerSharedText("dock_2",
                "Bind two docks as endpoint A and B in the Shuttle Controller; one dock can only serve one route.");
        helper.registerSharedText("dock_3",
                "Pipes feed its internal buffer; the dock only accepts fuel and never outputs it.");
        helper.registerSharedText("dock_4",
                "A rocket docked above is refuelled from the buffer until its tanks are full.");
        helper.registerSharedText("dock_5",
                "Bound as the far endpoint B it only marks the landing site — it rejects fuel.");
        helper.registerSharedText("dock_6",
                "Right-click the dock to set an alias, inspect the buffer and endpoint, or unbind it.");

        helper.registerSharedText("platform_1",
                "Place the Loading Platform against the controller — it binds automatically, one platform per controller.");
        helper.registerSharedText("platform_2",
                "Its 9-slot buffer is open on every side: funnels, chutes and pipes can fill or drain it.");
        helper.registerSharedText("platform_3",
                "Unload mode: cargo from the rocket's item vaults is moved into the buffer.");
        helper.registerSharedText("platform_4",
                "Load mode: items from the buffer are loaded into the rocket's vaults.");
        helper.registerSharedText("platform_5",
                "Loading runs at the starting endpoint (A) only, and the route waits for it before launching.");
        helper.registerSharedText("platform_6",
                "Right-click the platform to switch modes, adjust the wait time and watch progress.");
        helper.registerSharedText("platform_7",
                "Breaking the platform unbinds it; the route falls back to the plain refuel-and-launch flow.");
    }

    private static ResourceLocation id(String path) {
        return IndustryModule.id(path);
    }

    private ShuttlePonderText() {
    }
}
