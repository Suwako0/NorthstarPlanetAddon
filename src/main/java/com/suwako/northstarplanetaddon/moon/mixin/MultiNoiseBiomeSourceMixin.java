package com.suwako.northstarplanetaddon.moon.mixin;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.suwako.northstarplanetaddon.mercury.world.ExtendableBiomeSource;
import com.suwako.northstarplanetaddon.moon.world.MoonForestBiomeSource;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 让维度注入器读/写已经解码好的 multi-noise 参数表（月球月林 / 水星干涸海床）。
 *
 * <p>与 {@link BiomeSourceMixin} 同理：早期月球与水星各有一份完全相同的 Mixin，现在合并成这一份，
 * 同时实现两个模块的桥接口（方法名前缀不同：{@code nma$} 与 {@code mna$}），行为一致。</p>
 */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin implements MoonForestBiomeSource,
        ExtendableBiomeSource {

    @Shadow @Final @Mutable
    private Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>> parameters;

    @Override
    public List<Pair<Climate.ParameterPoint, Holder<Biome>>> nma$getClimateEntries() {
        return readEntries();
    }

    @Override
    public void nma$setClimateEntries(List<Pair<Climate.ParameterPoint, Holder<Biome>>> entries) {
        writeEntries(entries);
    }

    @Override
    public List<Pair<Climate.ParameterPoint, Holder<Biome>>> mna$getClimateEntries() {
        return readEntries();
    }

    @Override
    public void mna$setClimateEntries(List<Pair<Climate.ParameterPoint, Holder<Biome>>> entries) {
        writeEntries(entries);
    }

    private List<Pair<Climate.ParameterPoint, Holder<Biome>>> readEntries() {
        return this.parameters.map(Climate.ParameterList::values, preset -> preset.value().parameters().values());
    }

    private void writeEntries(List<Pair<Climate.ParameterPoint, Holder<Biome>>> entries) {
        this.parameters = Either.left(new Climate.ParameterList<>(List.copyOf(entries)));
    }
}
