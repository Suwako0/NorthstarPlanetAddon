package com.suwako.northstarplanetaddon.industry.compat.jei;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import com.suwako.northstarplanetaddon.industry.miner.MinerPools;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * 纯净集矿器产出的 JEI 分类。
 *
 * <p>每个条目 = 一个维度 + 一个钻头档位；左边显示可用的钻头，右边列出该矿池的全部可能产出
 * 与抽取概率。概率直接由 {@link MinerPools} 的权重表算出，和机器实际抽取完全一致。</p>
 */
public final class MinerOutputCategory extends AbstractRecipeCategory<MinerOutputCategory.Entry> {

    public static final RecipeType<Entry> TYPE =
            new RecipeType<>(NorthstarPlanetAddon.id("miner_outputs"), Entry.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 104;
    private static final int COLS = 4;
    /**
     * 行距：槽位本身 18px 高，概率文字画在 {@code outputY + 19}。
     *
     * <p>原来行距 22，第二行槽位（{@code y=40}）会压在上一行的概率文字（{@code y=37..46}）上，
     * 两行字与槽位框互相重叠。改成 28 后行间留出 9px，文字与下一行槽位不再打架。</p>
     */
    private static final int ROW_HEIGHT = 28;

    /** 一条 JEI 展示记录：维度 + 钻头档位 + 该档位的完整权重表。 */
    public record Entry(ResourceLocation dimension, String translationKey, DrillPoolTier tier,
                        List<MinerPools.WeightedEntry> outputs) {
    }

    private final IDrawable background;

    public MinerOutputCategory(IGuiHelper guiHelper) {
        super(TYPE,
                Component.translatable("jei.category.northstar_planet_addon.miner_outputs"),
                guiHelper.createDrawableItemLike(ModItems.PURE_MINER.get()),
                WIDTH, HEIGHT);
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Entry entry, IFocusGroup focusGroup) {
        var drill = builder.addInputSlot(16, 22);
        if (entry.tier() == DrillPoolTier.LOW) {
            drill.addItemStack(new ItemStack(ModItems.IRON_DRILL_BIT.get()));
        } else {
            drill.addItemStack(new ItemStack(ModItems.GOLD_DRILL_BIT.get()));
            drill.addItemStack(new ItemStack(ModItems.COSMIC_ALLOY_DRILL_BIT.get()));
        }

        int total = MinerPools.totalWeight(entry.outputs());
        if (total <= 0) {
            return;
        }
        int index = 0;
        for (MinerPools.WeightedEntry output : entry.outputs()) {
            int x = outputX(index);
            int y = outputY(index);
            int percent = (int) Math.round(output.weight() * 100.0 / total);
            builder.addOutputSlot(x, y)
                    .addItemStack(new ItemStack(output.item()))
                    .addRichTooltipCallback((slotView, tooltip) -> tooltip.add(Component.translatable(
                            "jei.category.northstar_planet_addon.miner_outputs.chance", percent)));
            index++;
        }
    }

    @Override
    public void draw(Entry entry, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        background.draw(graphics, 0, 0);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable(entry.translationKey()), 8, 6, 0x404040);
        graphics.drawString(font, Component.literal("→"), 48, 28, 0x404040);

        int total = MinerPools.totalWeight(entry.outputs());
        if (total > 0) {
            for (int i = 0; i < entry.outputs().size(); i++) {
                int percent = (int) Math.round(entry.outputs().get(i).weight() * 100.0 / total);
                graphics.drawString(font, Component.literal(percent + "%"),
                        outputX(i) + 2, outputY(i) + 19, 0x606060);
            }
        }

        String tierKey = "northstar_planet_addon.industry.gui.pure_miner.tier."
                + entry.tier().name().toLowerCase(Locale.ROOT);
        graphics.drawString(font, Component.translatable(
                        "jei.category.northstar_planet_addon.miner_outputs.tier",
                        Component.translatable(tierKey)),
                8, 76, 0x404040);
        graphics.drawString(font, Component.translatable(
                        "jei.category.northstar_planet_addon.miner_outputs.requirements"),
                8, 88, 0x404040);
    }

    private static int outputX(int index) {
        return 80 + (index % COLS) * 22;
    }

    private static int outputY(int index) {
        return 18 + (index / COLS) * ROW_HEIGHT;
    }
}
