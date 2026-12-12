package com.suwako.northstarplanetaddon.industry.machine;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 工程师护目镜信息（{@code IHaveGoggleInformation}）的排版工具。
 *
 * <p>七台工业方块实体都要往同一份 tooltip 列表里写字，排版规则（先空行、再标题、再缩进正文）
 * 只在这里写一次：</p>
 * <ul>
 *   <li>{@link #header} —— 机器名，加在列表末尾，前面自动补一个空行把上一条隔开；</li>
 *   <li>{@link #line} —— 缩进正文一行，颜色统一灰；</li>
 *   <li>{@link #highlight} —— 需要玩家注意的一行（错误 / 未就绪），统一橙色。</li>
 * </ul>
 *
 * <p><b>为什么不用 {@code CreateLang}</b>：护目镜 tooltip 的正文是我们自己的内容，
 * 全部走本模组的语言键，中英文都齐全；只借用 Create 的接口做注册，不借用它的文案生成器，
 * 少一层跨模组耦合。</p>
 */
public final class GoggleText {

    /** 正文缩进（护目镜面板里的左内边距）。 */
    private static final String INDENT = "    ";

    private GoggleText() {
    }

    /** 标题：机器名。列表非空时先补一个空行。 */
    public static void header(List<Component> tooltip, String blockTranslationKey) {
        if (!tooltip.isEmpty()) {
            tooltip.add(Component.empty());
        }
        tooltip.add(Component.translatable(blockTranslationKey).withStyle(ChatFormatting.WHITE));
    }

    /** 正文一行：{@code 键: 值} 由语言文件里的 {@code %1$s} 占位决定。 */
    public static void line(List<Component> tooltip, String translationKey, Object... args) {
        tooltip.add(Component.literal(INDENT)
                .append(Component.translatable(translationKey, args))
                .withStyle(ChatFormatting.GRAY));
    }

    /** 需要一眼看到的正文（未就绪 / 异常状态）。 */
    public static void highlight(List<Component> tooltip, String translationKey, Object... args) {
        tooltip.add(Component.literal(INDENT)
                .append(Component.translatable(translationKey, args))
                .withStyle(ChatFormatting.GOLD));
    }
}
