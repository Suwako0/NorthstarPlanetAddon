package com.suwako.northstarplanetaddon.moon.registry;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;

/**
 * 月华木的 {@link WoodType} 与 {@link BlockSetType}。
 *
 * <p>这两个类型决定门 / 活板门 / 按钮 / 压力板 / 栅栏门 / 告示牌的音效与材质：
 * <ul>
 *   <li>{@link BlockSetType} —— 门的开合、活板门、按钮与压力板的音效，以及「能否徒手打开」。</li>
 *   <li>{@link WoodType} —— 栅栏门音效、告示牌音效，以及告示牌的<b>贴图与模型层路径</b>。</li>
 * </ul>
 *
 * <p><b>名称必须是能被 {@code ResourceLocation.parse} 解析的字符串。</b>客户端侧两处会直接
 * 对它 parse：
 * <ul>
 *   <li>{@code Sheets.createSignMaterial} → {@code entity/signs/<path>}（悬挂牌为
 *       {@code entity/signs/hanging/<path>}）；</li>
 *   <li>{@code ModelLayers.createSignModelName} → {@code sign/<path>#main}。</li>
 * </ul>
 * 所以写成 {@code 命名空间:路径} 而不是裸的 {@code moonlight}，否则 parse 会抛异常。
 */
public final class NMAWoodTypes {

    /** 命名空间化的名称；同一份字符串也用作船的 {@code Boat.Type} 名称（两者互不冲突）。 */
    public static final String NAME = MoonModule.NAMESPACE + ":moonlight";

    /** 简写构造器：徒手可开、木质音效，木质压力板 / 按钮音效。 */
    public static final BlockSetType MOONLIGHT_SET = BlockSetType.register(new BlockSetType(NAME));

    /** 简写构造器：{@code SoundType.WOOD} + 原版木栅栏门音效。 */
    public static final WoodType MOONLIGHT = WoodType.register(new WoodType(NAME, MOONLIGHT_SET));

    private NMAWoodTypes() {
    }

    /**
     * 触发本类的静态初始化，从而完成上面的注册。
     *
     * <p>必须在任何月华木方块被构造之前调用（{@link MoonModule#init} 的第一行）。
     * 客户端的 {@code Sheets.SIGN_MATERIALS} 是在类加载时从 {@code WoodType.values()} 收集的，
     * 之后只能靠 {@code Sheets.addWoodType} 补登记 —— 两边都要求注册发生在方块构造之前。</p>
     */
    public static void bootstrap() {
        // 调用任意静态方法都会触发类初始化；这里不需要额外逻辑。
    }
}
