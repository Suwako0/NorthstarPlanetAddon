package com.suwako.northstarplanetaddon.industry.compat.jei;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.client.screen.PureMinerScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.TitaniumCentrifugeScreen;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import com.suwako.northstarplanetaddon.industry.miner.MinerPools;
import com.suwako.northstarplanetaddon.industry.recipe.CentrifugingRecipe;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.industry.registry.ModRecipes;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * 工业模块的 JEI 插件：只注册钛离心机配方页与纯净集矿器产出页。
 *
 * <p><b>软依赖边界</b>：本类及其同包类只由 JEI 通过 {@code @JeiPlugin} 扫描反射加载；
 * 主模组入口 / 注册表 / 机器逻辑不引用这里的任何类，所以 JEI 缺失时这些字节码不会被触碰。
 * 发布 jar 也不打包 JEI，具体可选依赖声明见 {@code META-INF/neoforge.mods.toml}。</p>
 */
@JeiPlugin
@SuppressWarnings("unused")
public final class IndustryJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = NorthstarPlanetAddon.id("jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        var guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new CentrifugingCategory(guiHelper),
                new MinerOutputCategory(guiHelper));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            List<CentrifugingRecipe> recipes = level.getRecipeManager()
                    .getAllRecipesFor(ModRecipes.CENTRIFUGING_TYPE.get())
                    .stream()
                    .map(RecipeHolder::value)
                    .toList();
            registration.addRecipes(CentrifugingCategory.TYPE, recipes);
        }
        registration.addRecipes(MinerOutputCategory.TYPE, minerEntries());
    }

    /**
     * 界面里的「进度条点击区域」。
     *
     * <p>没有这段注册时，玩家在钛离心机 / 纯净集矿器的界面里点进度条箭头，JEI 不知道那里是
     * 「该配方的进度」，按 R 也只能在物品上取配方。区域坐标与两个 Screen 的
     * {@code BAR_X / BAR_Y / BAR_W / BAR_H} 常量一一对应（面板左上角为原点）。</p>
     */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        registration.addRecipeClickArea(TitaniumCentrifugeScreen.class,
                TitaniumCentrifugeScreen.PROGRESS_BAR_X, TitaniumCentrifugeScreen.PROGRESS_BAR_Y,
                TitaniumCentrifugeScreen.PROGRESS_BAR_W, TitaniumCentrifugeScreen.PROGRESS_BAR_H,
                CentrifugingCategory.TYPE);
        registration.addRecipeClickArea(PureMinerScreen.class,
                PureMinerScreen.PROGRESS_BAR_X, PureMinerScreen.PROGRESS_BAR_Y,
                PureMinerScreen.PROGRESS_BAR_W, PureMinerScreen.PROGRESS_BAR_H,
                MinerOutputCategory.TYPE);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        registration.addRecipeCatalysts(CentrifugingCategory.TYPE, ModItems.TITANIUM_CENTRIFUGE.get());
        registration.addRecipeCatalysts(MinerOutputCategory.TYPE,
                ModItems.PURE_MINER.get(),
                ModItems.IRON_DRILL_BIT.get(),
                ModItems.GOLD_DRILL_BIT.get(),
                ModItems.COSMIC_ALLOY_DRILL_BIT.get());
    }

    /** 7 个维度 × 2 档钻头；缺依赖导致矿池为空的条目不进 JEI。 */
    private static List<MinerOutputCategory.Entry> minerEntries() {
        List<MinerOutputCategory.Entry> entries = new ArrayList<>();
        for (MinerPools.PoolListing listing : MinerPools.listings()) {
            addEntry(entries, listing, DrillPoolTier.LOW);
            addEntry(entries, listing, DrillPoolTier.HIGH);
        }
        return entries;
    }

    private static void addEntry(List<MinerOutputCategory.Entry> entries,
                                 MinerPools.PoolListing listing,
                                 DrillPoolTier tier) {
        List<MinerPools.WeightedEntry> outputs =
                tier == DrillPoolTier.LOW ? listing.low() : listing.high();
        if (outputs.isEmpty()) {
            return;
        }
        entries.add(new MinerOutputCategory.Entry(
                listing.dimension(), listing.translationKey(), tier, outputs));
    }
}
