package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.menu.RefuelingDockMenu;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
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

    private ModMenus() {
    }
}
