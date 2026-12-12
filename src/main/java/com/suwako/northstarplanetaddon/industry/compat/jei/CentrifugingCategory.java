package com.suwako.northstarplanetaddon.industry.compat.jei;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.recipe.CentrifugingRecipe;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 钛离心机配方的 JEI 分类。
 *
 * <p>展示：输入物品（含每次消耗数量）→ 流体输出 + 固体输出、加工 tick、是否需要真空。
 * 配方数据直接来自 {@code RecipeManager} 的 {@code CentrifugingRecipe}，不复制权重 / 数量。</p>
 */
public final class CentrifugingCategory extends AbstractRecipeCategory<CentrifugingRecipe> {

    public static final RecipeType<CentrifugingRecipe> TYPE =
            new RecipeType<>(NorthstarPlanetAddon.id("centrifuging"), CentrifugingRecipe.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 82;

    private final IDrawable background;
    private final IDrawable arrow;

    public CentrifugingCategory(IGuiHelper guiHelper) {
        super(TYPE,
                Component.translatable("jei.category.northstar_planet_addon.centrifuging"),
                guiHelper.createDrawableItemLike(ModItems.TITANIUM_CENTRIFUGE.get()),
                WIDTH, HEIGHT);
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.arrow = guiHelper.getRecipeArrow();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CentrifugingRecipe recipe, IFocusGroup focusGroup) {
        // 输入数量要直接画在槽位上（JEI 会给 count > 1 的 ItemStack 叠上「xN」角标）：
        // 只写在 tooltip 里的话，玩家在配方页面上看不出这一条配方一次吃几个。
        List<ItemStack> inputStacks = new ArrayList<>();
        int perCraft = Math.max(1, recipe.inputCount());
        for (ItemStack candidate : recipe.input().getItems()) {
            ItemStack displayed = candidate.copy();
            displayed.setCount(perCraft);
            inputStacks.add(displayed);
        }
        builder.addInputSlot(18, 30)
                .addItemStacks(inputStacks)
                .addRichTooltipCallback((slotView, tooltip) -> {
                    if (recipe.inputCount() > 1) {
                        tooltip.add(Component.translatable(
                                "jei.category.northstar_planet_addon.centrifuging.input_count",
                                recipe.inputCount()));
                    }
                });

        FluidStack fluid = recipe.fluidOutput();
        if (!fluid.isEmpty()) {
            builder.addOutputSlot(108, 18)
                    .setFluidRenderer(fluid.getAmount(), false, 16, 16)
                    .addFluidStack(fluid.getFluid(), fluid.getAmount());
        }

        if (!recipe.itemOutput().isEmpty()) {
            builder.addOutputSlot(108, 48).addItemStack(recipe.itemOutput());
        }
    }

    @Override
    public void draw(CentrifugingRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        // JEI 19.19+ 推荐在 draw 里画背景；此处先于槽位绘制，不会盖住输入 / 输出。
        background.draw(graphics, 0, 0);
        arrow.draw(graphics, 56, 30);

        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable(
                        "jei.category.northstar_planet_addon.centrifuging.time", recipe.processingTime()),
                8, 64, 0x404040);
        if (recipe.requiresVacuum()) {
            graphics.drawString(font, Component.translatable(
                            "jei.category.northstar_planet_addon.centrifuging.vacuum"),
                    8, 74, 0xA03030);
        }
    }
}
