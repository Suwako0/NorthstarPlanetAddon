package com.suwako.northstarplanetaddon.moon.mixin;

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableSet;
import com.suwako.northstarplanetaddon.mercury.world.RefreshableBiomeSource;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 重建 {@code BiomeSource} 缓存的 {@code possibleBiomes}（月球月林 / 水星干涸海床注入群系之后）。
 *
 * <p>早期月球与水星各有一份<b>完全相同</b>的 Mixin（{@code moon.mixin} 与 {@code mercury.mixin}），
 * 两个配置同时往 {@code BiomeSource} 上挂同一组 shadow 字段/方法 —— 冗余且在两份配置同时启用时
 * 容易出现「谁先注入谁生效」的隐患（WP-8.2）。现在只保留这一份，同时实现两个模块的桥接口：</p>
 * <ul>
 *   <li>{@code nma$refreshPossibleBiomes()} —— 月球 {@code MoonBiomeInjector} 用；</li>
 *   <li>{@code mna$refreshPossibleBiomes()} —— 水星 {@code MercuryBiomeInjector} 用。</li>
 * </ul>
 *
 * <p>两个方法名不同（历史遗留前缀不统一），因此可以同时实现；行为完全一致。</p>
 */
@Mixin(BiomeSource.class)
public abstract class BiomeSourceMixin implements com.suwako.northstarplanetaddon.moon.world.RefreshableBiomeSource,
        RefreshableBiomeSource {

    @Shadow @Final @Mutable
    private Supplier<Set<Holder<Biome>>> possibleBiomes;

    @Shadow
    protected abstract Stream<Holder<Biome>> collectPossibleBiomes();

    @Override
    public void nma$refreshPossibleBiomes() {
        refresh();
    }

    @Override
    public void mna$refreshPossibleBiomes() {
        refresh();
    }

    private void refresh() {
        this.possibleBiomes = Suppliers.memoize(
                () -> this.collectPossibleBiomes().distinct().collect(ImmutableSet.toImmutableSet()));
    }
}
