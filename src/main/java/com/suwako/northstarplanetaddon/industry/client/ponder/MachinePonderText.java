package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * 工业机器（真空装置 / 钛离心机 / 纯净集矿器）Ponder 场景的文本 id。
 *
 * <p>与 {@link ShuttlePonderText} 一样用共享文本：语言键是
 * {@code northstar_planet_addon.ponder.shared.<path>}，中英文写在 lang 文件里。</p>
 */
public final class MachinePonderText {

    // ---------------------------------------------------------------- 真空装置
    public static final ResourceLocation VAC_1 = id("vac_1");
    public static final ResourceLocation VAC_2 = id("vac_2");
    public static final ResourceLocation VAC_3 = id("vac_3");
    public static final ResourceLocation VAC_4 = id("vac_4");
    public static final ResourceLocation VAC_5 = id("vac_5");
    public static final ResourceLocation VAC_6 = id("vac_6");
    public static final ResourceLocation VAC_7 = id("vac_7");
    public static final ResourceLocation VAC_8 = id("vac_8");

    // ---------------------------------------------------------------- 钛离心机
    public static final ResourceLocation CENTRIFUGE_1 = id("centrifuge_1");
    public static final ResourceLocation CENTRIFUGE_2 = id("centrifuge_2");
    public static final ResourceLocation CENTRIFUGE_3 = id("centrifuge_3");
    public static final ResourceLocation CENTRIFUGE_4 = id("centrifuge_4");
    public static final ResourceLocation CENTRIFUGE_5 = id("centrifuge_5");
    public static final ResourceLocation CENTRIFUGE_6 = id("centrifuge_6");
    public static final ResourceLocation CENTRIFUGE_7 = id("centrifuge_7");

    // ---------------------------------------------------------------- 纯净集矿器
    public static final ResourceLocation MINER_1 = id("miner_1");
    public static final ResourceLocation MINER_2 = id("miner_2");
    public static final ResourceLocation MINER_3 = id("miner_3");
    public static final ResourceLocation MINER_4 = id("miner_4");
    public static final ResourceLocation MINER_5 = id("miner_5");
    public static final ResourceLocation MINER_6 = id("miner_6");
    public static final ResourceLocation MINER_7 = id("miner_7");

    public static void registerDefaults(SharedTextRegistrationHelper helper) {
        helper.registerSharedText("vac_1",
                "A Vacuum Pump only works on a sealed space: it scans out from the intake, counting only air; any non-air block — glass or titanium — is a wall. This room is glass so you can see inside.");
        helper.registerSharedText("vac_2",
                "The intake is the FACING side; power comes in from the back. Speed decides both the capacity tier and whether this room can be evacuated.");
        helper.registerSharedText("vac_3",
                "Capacity by speed: ≥32 RPM = 8 blocks, ≥64 = 27, ≥128 = 64, ≥256 = 125; a single pump tops out at 125 blocks.");
        helper.registerSharedText("vac_4",
                "Switching it off stops the vacuum and saves stress; too little speed or no rotation also means no vacuum.");
        helper.registerSharedText("vac_5",
                "The Vacuum Sensor is optional: mount it on a wall with the probe facing the room. While the cell in front is a vacuum it emits redstone 15 towards its support — use it to test sealing before installing the pump.");
        helper.registerSharedText("vac_6",
                "Pumps inside the same sealed space stack their capacity: two 64-block pumps can cover a 128-block room.");
        helper.registerSharedText("vac_7",
                "Break a single glass block and the status becomes \"not sealed\"; patch it and the vacuum comes back. The GUI tells you which one it is.");
        helper.registerSharedText("vac_8",
                "The GUI shows status, space size and capacity. Right-click the pump to open it.");

        helper.registerSharedText("centrifuge_1",
                "The Titanium Centrifuge is a single block: the window is the front, and power enters through the hub on the back.");
        helper.registerSharedText("centrifuge_2",
                "There is no minimum speed; recipe time is fixed, so speed neither speeds it up nor slows it down.");
        helper.registerSharedText("centrifuge_3",
                "The input slot consumes materials by recipe; chutes above, funnels or a mechanical arm can feed it automatically.");
        helper.registerSharedText("centrifuge_4",
                "Fluid products go into the internal 4000 mB output tank and can be pumped out; solid products go into the output slot.");
        helper.registerSharedText("centrifuge_5",
                "Vacuum recipes require the machine to be in vacuum: an airless dimension, or a sealed space covered by a Vacuum Pump. Losing vacuum pauses it and keeps progress.");
        helper.registerSharedText("centrifuge_6",
                "A full output, no rotation or missing vacuum all pause it — without consuming input or losing products.");
        helper.registerSharedText("centrifuge_7",
                "Right-click for status, tank, speed and progress. JEI shows whether a recipe needs vacuum, its time and its input count.");

        helper.registerSharedText("miner_1",
                "The Pure Miner is a single block: it needs a full block below, and power enters on the side clockwise of FACING.");
        helper.registerSharedText("miner_2",
                "It only mines in vacuum: an airless dimension such as the Moon or Mars, or a sealed space covered by a Vacuum Pump. Otherwise its status is \"not in vacuum\".");
        helper.registerSharedText("miner_3",
                "Speed sets the mining interval: ≥16 RPM = 200 ticks, ≥32 = 100, ≥64 = 50, ≥128 = 25, ≥256 = 12.");
        helper.registerSharedText("miner_4",
                "The drill bit sets the pool tier and durability: Iron = low tier (500 uses), Gold = high tier (200), Cosmic Alloy = high tier (2500).");
        helper.registerSharedText("miner_5",
                "The pool depends on the dimension: Overworld, Nether, End, Moon, Mars, Mercury or Venus. JEI lists every pool with its outputs and chances.");
        helper.registerSharedText("miner_6",
                "Products go into 3 cache slots (one ore type per slot); extract them with funnels, pipes or a mechanical arm. A full cache pauses it without wearing the drill.");
        helper.registerSharedText("miner_7",
                "Right-click for status, pool tier, mining interval and progress.");
    }

    private static ResourceLocation id(String path) {
        return IndustryModule.id(path);
    }

    private MachinePonderText() {
    }
}
