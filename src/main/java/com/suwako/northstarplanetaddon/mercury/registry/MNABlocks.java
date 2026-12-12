package com.suwako.northstarplanetaddon.mercury.registry;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.block.BossAltarBlock;
import com.suwako.northstarplanetaddon.mercury.block.LiquidOxygenFrostBlock;
import com.suwako.northstarplanetaddon.mercury.block.MercurySandBlock;
import com.suwako.northstarplanetaddon.mercury.block.TungstenHeaterPlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every block added by the mod. */
public final class MNABlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MercuryModule.NAMESPACE);

    /**
     * 水星沙 — the pale, bone-dry sand of Mercury. It forms the bed of the 干涸海床 biome and the
     * scorched floor of a fresh meteorite crater.
     * <p>
     * It is a {@link MercurySandBlock} (a vanilla-style gravity block), so sand poured into a crater
     * or stacked by a player behaves like overworld sand does.
     */
    public static final DeferredBlock<MercurySandBlock> MERCURY_SAND = BLOCKS.register("mercury_sand",
            () -> new MercurySandBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .strength(0.5F)
                    .sound(SoundType.SAND)));

    // ------------------------------------------------------------------ 水星 Boss：战斗道具 / 场地 / 祭坛
    /**
     * 钨锚钉（设计案 2.4）：墨丘利冲刺撞上即刹停 + 硬直 2 秒 + 破防，锚钉碎裂。
     * 全场同时最多 8 枚，上限由物品形态 {@code TungstenAnchorPinItem} 管。
     */
    public static final DeferredBlock<Block> TUNGSTEN_ANCHOR_PIN = BLOCKS.register("tungsten_anchor_pin",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5F)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    /**
     * 钨加热板（设计案 2.4）：点火后 3 格内升到 400 ℃、持续 30 秒，是雅努斯夜面的热源。
     *
     * <p>{@code lightLevel} 13（WP-4.2）：点着时它自己就是火源，没有光照等级的话
     * 「400 ℃ 的钨板在夜面场地里完全看不见」，玩家只能靠粒子猜位置。</p>
     */
    public static final DeferredBlock<TungstenHeaterPlateBlock> TUNGSTEN_HEATER_PLATE =
            BLOCKS.register("tungsten_heater_plate", () -> new TungstenHeaterPlateBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.5F)
                            .sound(SoundType.METAL)
                            .lightLevel(state -> state.getValue(TungstenHeaterPlateBlock.LIT) ? 13 : 0)));

    /** 液氧霜（液氧冷却弹的落点）：冷源方块，20 秒后融化。 */
    public static final DeferredBlock<LiquidOxygenFrostBlock> LIQUID_OXYGEN_FROST =
            BLOCKS.register("liquid_oxygen_frost", () -> new LiquidOxygenFrostBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.ICE)
                            .strength(0.2F)
                            .sound(SoundType.GLASS)
                            .noOcclusion()));

    /** 晨昏线祭坛：墨丘利的召唤点，冷却 5 分钟。 */
    public static final DeferredBlock<BossAltarBlock> MERCURIUS_ALTAR = BLOCKS.register("mercurius_altar",
            () -> new BossAltarBlock(altarProperties(),
                    () -> MNAEntityTypes.MERCURIUS.get(),
                    () -> MNAItems.MESSENGER_BELL.get(),
                    "mercurius_altar"));

    /** 双面神殿中央祭坛：雅努斯的召唤点，冷却 5 分钟。 */
    public static final DeferredBlock<BossAltarBlock> JANUS_ALTAR = BLOCKS.register("janus_altar",
            () -> new BossAltarBlock(altarProperties(),
                    () -> MNAEntityTypes.JANUS.get(),
                    () -> MNAItems.JANUS_KEY.get(),
                    "janus_altar"));

    /**
     * 晨昏线竞技场地砖（不可破坏）。
     *
     * <p>{@code strength(-1, 3600000)} = 与基岩同级：玩家挖不动、爆炸也掀不掉。
     * 设计案要求「围墙不可破坏」，因为墨丘利的硬直窗口就建立在「撞墙」上 ——
     * 能拆墙等于能拆掉这个 Boss 的核心机制。</p>
     */
    public static final DeferredBlock<Block> MESSENGER_ARENA_TILE = BLOCKS.register("messenger_arena_tile",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.DEEPSLATE_BRICKS)));

    /** 双面神殿砖（不可破坏）：上层露天、下层封闭的同一块砖，用同一种材质。 */
    public static final DeferredBlock<Block> JANUS_TEMPLE_BRICK = BLOCKS.register("janus_temple_brick",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PINK)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.DEEPSLATE_BRICKS)));

    /**
     * Boss 祭坛的方块属性：<b>不可破坏</b>（WP-4.3）。
     *
     * <p>祭坛的方块实体里存着 5 分钟的召唤冷却，而它又是 Boss 场地的中心
     * （{@code MercuryBossEntity#setArena}）。可以挖走意味着：</p>
     * <ul>
     *   <li>玩家可以把祭坛搬进自己的基地，把 Boss 引来拆家；</li>
     *   <li>挖掉再放回会重置冷却，等于绕开「5 分钟一次」这条设计约束；</li>
     *   <li>竞技场就失去了唯一的「可召唤点」，而结构是随机生成的 —— 找不回来。</li>
     * </ul>
     * <p>与场地砖同级（{@code strength(-1, 3600000)}）：玩家挖不动、爆炸掀不掉；
     * 管理员仍然可以用 {@code /setblock} 处理。</p>
     */
    private static BlockBehaviour.Properties altarProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.GOLD)
                .strength(-1.0F, 3600000.0F)
                .sound(SoundType.STONE)
                .noOcclusion();
    }

    private MNABlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
