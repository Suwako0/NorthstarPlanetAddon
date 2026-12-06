package com.suwako.northstarplanetaddon.industry.miner;

import com.suwako.northstarplanetaddon.common.ModRefs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 维度矿池（权重表硬编码，权重与需求 3.1.4 完全一致）。
 *
 * <p>矿池按维度分：月球 / 火星 / 水星 / 金星（含本模组的金星云海）/ 下界 / 末地 / 普通维度。
 * 物品一律用 {@code common.ModRefs.item("northstar:xxx")} 按注册名取，<b>不要</b>编译期绑定
 * Northstar 的类（PLAN §1.1）。取不到的条目（依赖缺失 / 该版本没有这件物品）<b>跳过</b>，
 * 因此总权重只按实际存在的条目计算，抽取概率永远是「该项权重 / 实际总权重」。</p>
 *
 * <p>维度判定顺序（PLAN §1.2）：先按 {@link Level#dimension()} 的 key 精确比对，
 * 其余维度一律归入普通维度池。金星云海 {@code northstar_planet_addon:venus_clouds} 归金星。</p>
 */
public final class MinerPools {

    /** 矿池条目：物品 + 权重。 */
    public record WeightedEntry(Item item, int weight) {
    }

    /**
     * 给 JEI / 界面用的矿池展示数据：维度、翻译键与该维度下两档已解析的权重表。
     *
     * <p>和 {@link #roll} 共用 {@link #specs} / {@link #resolve}，避免展示与真实产出两套表。</p>
     */
    public record PoolListing(String id, ResourceLocation dimension, String translationKey,
                              List<WeightedEntry> low, List<WeightedEntry> high) {
    }

    /** 展示用元信息（维度 key 只用于 JEI 条目归类，不改变采矿时的维度判定）。 */
    private record PoolMeta(Pool pool, String id, ResourceLocation dimension, String translationKey) {
    }

    /** 矿池分类（= 需求 3.1.4 的 7 张维度表）。 */
    private enum Pool {
        NORMAL,
        NETHER,
        END,
        MOON,
        MARS,
        MERCURY,
        VENUS
    }

    /** 硬编码条目（注册名 + 权重）；物品在 {@link #resolve} 里按注册名解析。 */
    private record Spec(String id, int weight) {
    }

    // ================================================================== 维度 key（PLAN §1.2）

    /** 普通维度池在 JEI 里用主世界代表；其它未识别维度也落到这里。 */
    private static final ResourceLocation OVERWORLD_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final ResourceLocation MOON_DIMENSION = ResourceLocation.fromNamespaceAndPath("northstar", "moon");
    private static final ResourceLocation MARS_DIMENSION = ResourceLocation.fromNamespaceAndPath("northstar", "mars");
    private static final ResourceLocation MERCURY_DIMENSION = ResourceLocation.fromNamespaceAndPath("northstar", "mercury");
    private static final ResourceLocation VENUS_DIMENSION = ResourceLocation.fromNamespaceAndPath("northstar", "venus");
    /** 本模组的金星云海：归入金星矿池。 */
    private static final ResourceLocation VENUS_CLOUDS_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("northstar_planet_addon", "venus_clouds");
    private static final ResourceLocation NETHER_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");
    private static final ResourceLocation END_DIMENSION = ResourceLocation.fromNamespaceAndPath("minecraft", "the_end");

    // ================================================================== 权重表（需求 3.1.4）

    /** 普通维度 · 低级：总权重 150。 */
    private static final List<Spec> NORMAL_LOW = List.of(
            new Spec("minecraft:andesite", 40),
            new Spec("minecraft:coal", 35),
            new Spec("minecraft:raw_iron", 25),
            new Spec("minecraft:raw_copper", 20),
            new Spec("create:raw_zinc", 15),
            new Spec("minecraft:redstone", 10),
            new Spec("minecraft:raw_gold", 5));

    /** 普通维度 · 高级：总权重 76。 */
    private static final List<Spec> NORMAL_HIGH = List.of(
            new Spec("minecraft:raw_iron", 20),
            new Spec("minecraft:raw_copper", 15),
            new Spec("create:raw_zinc", 15),
            new Spec("minecraft:redstone", 10),
            new Spec("minecraft:raw_gold", 8),
            new Spec("minecraft:lapis_lazuli", 5),
            new Spec("minecraft:diamond", 3));

    /** 下界 · 低级：总权重 90。 */
    private static final List<Spec> NETHER_LOW = List.of(
            new Spec("minecraft:netherrack", 50),
            new Spec("minecraft:gold_nugget", 25),
            new Spec("minecraft:quartz", 15));

    /** 下界 · 高级：总权重 77。 */
    private static final List<Spec> NETHER_HIGH = List.of(
            new Spec("minecraft:netherrack", 30),
            new Spec("minecraft:glowstone_dust", 20),
            new Spec("minecraft:gold_nugget", 15),
            new Spec("minecraft:quartz", 10),
            new Spec("minecraft:ancient_debris", 2));

    /** 末地 · 低级：总权重 25。 */
    private static final List<Spec> END_LOW = List.of(
            new Spec("minecraft:end_stone", 20),
            new Spec("minecraft:obsidian", 5));

    /** 末地 · 高级：总权重 17。 */
    private static final List<Spec> END_HIGH = List.of(
            new Spec("minecraft:end_stone", 10),
            new Spec("minecraft:obsidian", 5),
            new Spec("minecraft:diamond", 2));

    /** 月球 · 低级：总权重 100。 */
    private static final List<Spec> MOON_LOW = List.of(
            new Spec("northstar:moon_stone", 35),
            new Spec("northstar:moon_sand", 20),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("create:raw_zinc", 8),
            new Spec("northstar:raw_titanium_ore", 7),
            new Spec("minecraft:raw_gold", 5));

    /** 月球 · 高级：总权重 100。 */
    private static final List<Spec> MOON_HIGH = List.of(
            new Spec("northstar:lunar_sapphire_shard", 25),
            new Spec("northstar:raw_titanium_ore", 20),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("create:raw_zinc", 10),
            new Spec("minecraft:raw_gold", 8),
            new Spec("minecraft:redstone", 7),
            new Spec("minecraft:diamond", 5));

    /** 火星 · 低级：总权重 100。 */
    private static final List<Spec> MARS_LOW = List.of(
            new Spec("northstar:mars_stone", 35),
            new Spec("northstar:mars_gravel", 20),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("create:raw_zinc", 8),
            new Spec("minecraft:raw_gold", 7),
            new Spec("northstar:raw_titanium_ore", 5));

    /** 火星 · 高级：总权重 100。 */
    private static final List<Spec> MARS_HIGH = List.of(
            new Spec("northstar:raw_titanium_ore", 30),
            new Spec("minecraft:raw_iron", 20),
            new Spec("minecraft:raw_copper", 15),
            new Spec("create:raw_zinc", 10),
            new Spec("minecraft:raw_gold", 10),
            new Spec("minecraft:redstone", 5),
            new Spec("minecraft:diamond", 5),
            new Spec("northstar:mars_stone", 5));

    /** 水星 · 低级：总权重 100。 */
    private static final List<Spec> MERCURY_LOW = List.of(
            new Spec("northstar:mercury_stone", 35),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("minecraft:raw_gold", 10),
            new Spec("create:raw_zinc", 10),
            new Spec("northstar:raw_tungsten_ore", 10),
            new Spec("minecraft:glowstone_dust", 5),
            new Spec("minecraft:redstone", 5));

    /** 水星 · 高级：总权重 100。 */
    private static final List<Spec> MERCURY_HIGH = List.of(
            new Spec("northstar:raw_tungsten_ore", 30),
            new Spec("minecraft:raw_gold", 15),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("create:raw_zinc", 10),
            new Spec("minecraft:diamond", 8),
            new Spec("minecraft:glowstone_dust", 7),
            new Spec("minecraft:redstone", 5));

    /** 金星 · 低级：总权重 100。 */
    private static final List<Spec> VENUS_LOW = List.of(
            new Spec("northstar:venus_stone", 35),
            new Spec("northstar:venus_gravel", 20),
            new Spec("minecraft:raw_iron", 15),
            new Spec("minecraft:raw_copper", 10),
            new Spec("minecraft:raw_gold", 8),
            new Spec("create:raw_zinc", 7),
            new Spec("northstar:raw_tungsten_ore", 5));

    /** 金星 · 高级：总权重 100。 */
    private static final List<Spec> VENUS_HIGH = List.of(
            new Spec("northstar:raw_tungsten_ore", 25),
            new Spec("northstar:raw_titanium_ore", 15),
            new Spec("minecraft:raw_gold", 15),
            new Spec("minecraft:raw_iron", 10),
            new Spec("minecraft:raw_copper", 10),
            new Spec("create:raw_zinc", 10),
            new Spec("minecraft:diamond", 10),
            new Spec("minecraft:ancient_debris", 5));

    /**
     * 已解析矿池缓存：下标 = {@code pool.ordinal() * 2 + tier.ordinal()}。
     *
     * <p>只在第一次取用时解析注册表（那时注册表早已 freeze），之后复用；
     * 物品注册表在游戏里不会变，所以不需要失效。</p>
     */
    private static final List<WeightedEntry>[] CACHE = new List[Pool.values().length * 2];

    /** JEI 展示顺序：普通 → 下界 → 末地 → 四星球；金星含云海维度。 */
    private static final List<PoolMeta> POOL_METAS = List.of(
            new PoolMeta(Pool.NORMAL, "overworld", OVERWORLD_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.overworld"),
            new PoolMeta(Pool.NETHER, "nether", NETHER_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.nether"),
            new PoolMeta(Pool.END, "end", END_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.end"),
            new PoolMeta(Pool.MOON, "moon", MOON_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.moon"),
            new PoolMeta(Pool.MARS, "mars", MARS_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.mars"),
            new PoolMeta(Pool.MERCURY, "mercury", MERCURY_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.mercury"),
            new PoolMeta(Pool.VENUS, "venus", VENUS_DIMENSION,
                    "jei.category.northstar_planet_addon.pool.venus"));

    private MinerPools() {
    }

    /**
     * 列出所有维度矿池的展示数据（低 / 高两档），供 JEI 生成「纯净集矿器产出」条目。
     *
     * <p>只依赖注册表与硬编码权重表，不引用 JEI 类；JEI 不在时本方法不会被调用。</p>
     */
    public static List<PoolListing> listings() {
        List<PoolListing> result = new ArrayList<>(POOL_METAS.size());
        for (PoolMeta meta : POOL_METAS) {
            result.add(new PoolListing(meta.id(), meta.dimension(), meta.translationKey(),
                    resolve(specs(meta.pool(), DrillPoolTier.LOW)),
                    resolve(specs(meta.pool(), DrillPoolTier.HIGH))));
        }
        return List.copyOf(result);
    }

    /**
     * 取该维度 + 该档位的矿池。
     *
     * @return 只读权重表；未识别维度归入「普通维度」池
     */
    public static List<WeightedEntry> poolFor(Level level, DrillPoolTier tier) {
        Pool pool = poolFor(level);
        int index = pool.ordinal() * 2 + tier.ordinal();
        List<WeightedEntry> cached = CACHE[index];
        if (cached == null) {
            cached = resolve(specs(pool, tier));
            CACHE[index] = cached;
        }
        return cached;
    }

    /**
     * 按权重抽一次。
     *
     * <p>实现：累加总权重 {@code total}，取 {@code random.nextInt(total)} 后逐项落桶，
     * 因此每种矿物的概率精确等于 {@code weight / total}（需求 3.1.4「维度矿池」）。</p>
     *
     * @return 1 份产物；矿池为空（依赖全部缺失）时返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack roll(Level level, DrillPoolTier tier, RandomSource random) {
        List<WeightedEntry> pool = poolFor(level, tier);
        int total = totalWeight(pool);
        if (total <= 0) {
            return ItemStack.EMPTY;
        }
        int pick = random.nextInt(total);
        for (WeightedEntry entry : pool) {
            pick -= entry.weight();
            if (pick < 0) {
                return new ItemStack(entry.item(), 1);
            }
        }
        // 理论上不会到这里（pick < total）。
        return ItemStack.EMPTY;
    }

    /** 矿池总权重（用于概率校验 / 界面 / 调试）。 */
    public static int totalWeight(List<WeightedEntry> pool) {
        int total = 0;
        for (WeightedEntry entry : pool) {
            total += entry.weight();
        }
        return total;
    }

    // ================================================================== 内部

    /** 维度 → 矿池分类（先精确比对 7 个 key，其余归普通维度）。 */
    private static Pool poolFor(Level level) {
        if (level == null) {
            return Pool.NORMAL;
        }
        ResourceLocation dimension = level.dimension().location();
        if (MOON_DIMENSION.equals(dimension)) {
            return Pool.MOON;
        }
        if (MARS_DIMENSION.equals(dimension)) {
            return Pool.MARS;
        }
        if (MERCURY_DIMENSION.equals(dimension)) {
            return Pool.MERCURY;
        }
        if (VENUS_DIMENSION.equals(dimension) || VENUS_CLOUDS_DIMENSION.equals(dimension)) {
            return Pool.VENUS;
        }
        if (NETHER_DIMENSION.equals(dimension)) {
            return Pool.NETHER;
        }
        if (END_DIMENSION.equals(dimension)) {
            return Pool.END;
        }
        return Pool.NORMAL;
    }

    private static List<Spec> specs(Pool pool, DrillPoolTier tier) {
        return switch (pool) {
            case NORMAL -> tier == DrillPoolTier.LOW ? NORMAL_LOW : NORMAL_HIGH;
            case NETHER -> tier == DrillPoolTier.LOW ? NETHER_LOW : NETHER_HIGH;
            case END -> tier == DrillPoolTier.LOW ? END_LOW : END_HIGH;
            case MOON -> tier == DrillPoolTier.LOW ? MOON_LOW : MOON_HIGH;
            case MARS -> tier == DrillPoolTier.LOW ? MARS_LOW : MARS_HIGH;
            case MERCURY -> tier == DrillPoolTier.LOW ? MERCURY_LOW : MERCURY_HIGH;
            case VENUS -> tier == DrillPoolTier.LOW ? VENUS_LOW : VENUS_HIGH;
        };
    }

    /** 注册名 → 物品；取不到（依赖缺失）就跳过该项，绝不崩。 */
    private static List<WeightedEntry> resolve(List<Spec> specs) {
        List<WeightedEntry> entries = new ArrayList<>(specs.size());
        for (Spec spec : specs) {
            Item item = ModRefs.item(spec.id());
            if (item == null || item == Items.AIR) {
                continue;
            }
            entries.add(new WeightedEntry(item, spec.weight()));
        }
        return List.copyOf(entries);
    }
}
