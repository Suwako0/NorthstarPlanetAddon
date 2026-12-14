package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.menu.PureMinerMenu;
import com.suwako.northstarplanetaddon.industry.menu.RefuelingDockMenu;
import com.suwako.northstarplanetaddon.industry.menu.RocketLoadingPlatformMenu;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
import com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu;
import com.suwako.northstarplanetaddon.industry.menu.TitaniumCentrifugeMenu;
import com.suwako.northstarplanetaddon.industry.menu.VacuumPumpMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线菜单类型。 */
public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, IndustryModule.NAMESPACE);

    public static final DeferredHolder<MenuType<?>, MenuType<RefuelingDockMenu>> REFUELING_DOCK =
            MENUS.register("refueling_dock", () -> IMenuTypeExtension.create(RefuelingDockMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ShuttleControllerMenu>> SHUTTLE_CONTROLLER =
            MENUS.register("shuttle_controller", () -> IMenuTypeExtension.create(ShuttleControllerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RocketLoadingPlatformMenu>> ROCKET_LOADING_PLATFORM =
            MENUS.register("rocket_loading_platform", () -> IMenuTypeExtension.create(RocketLoadingPlatformMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<VacuumPumpMenu>> VACUUM_PUMP =
            MENUS.register("vacuum_pump", () -> IMenuTypeExtension.create(VacuumPumpMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<TitaniumCentrifugeMenu>> TITANIUM_CENTRIFUGE =
            MENUS.register("titanium_centrifuge", () -> IMenuTypeExtension.create(TitaniumCentrifugeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PureMinerMenu>> PURE_MINER =
            MENUS.register("pure_miner", () -> IMenuTypeExtension.create(PureMinerMenu::new));

    /** 宇宙合金装备的魂灵插槽界面。 */
    public static final DeferredHolder<MenuType<?>, MenuType<SoulSlotMenu>> SOUL_SLOT =
            MENUS.register("soul_slot", () -> IMenuTypeExtension.create(SoulSlotMenu::new));

    private ModMenus() {
    }
}
