package com.suwako.northstarplanetaddon.industry.mixin;

import com.lightning.northstar.world.oxygen.NorthstarOxygen;
import com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让「局部真空」在 Northstar 眼里等于「无氧」（PLAN §1.4，本模块<b>唯一</b>改动 Northstar 的地方）。
 *
 * <p>为什么必须这么改：Northstar 的 {@code TorchBlockMixin} 等实现 {@code SealReactiveBlock}，
 * 熄灭判定最终会调 {@code NorthstarOxygen.hasOxygen(level, pos)}；而主世界维度级大气恒为可呼吸，
 * 所以局部真空里的火把不会灭。这里把「本模块真空区域内的位置」判成无氧，语义与「真空 = 无氧」一致。</p>
 *
 * <p>只 mixin <b>实例</b>方法：{@code hasOxygen(Level, Vec3/Vec3i)} 这两个 static 方法内部
 * 转调实例方法，覆盖实例方法即可同时覆盖两条路径。</p>
 */
@Mixin(NorthstarOxygen.class)
public abstract class NorthstarOxygenMixin {

    @Shadow
    @Final
    private Level level;

    /**
     * {@code hasOxygen(Vec3i)}：位置在本模块局部真空区域内时直接返回 false。
     */
    @Inject(method = "hasOxygen(Lnet/minecraft/core/Vec3i;)Z", at = @At("HEAD"), cancellable = true)
    private void northstarPlanetAddon$hasOxygenAtPos(Vec3i pos, CallbackInfoReturnable<Boolean> cir) {
        if (pos == null) {
            return;
        }
        if (LocalVacuumIndex.contains(this.level, new BlockPos(pos))) {
            cir.setReturnValue(false);
        }
    }

    /**
     * {@code hasOxygen(Vec3)}：同上，浮点坐标先取整成 BlockPos。
     */
    @Inject(method = "hasOxygen(Lnet/minecraft/world/phys/Vec3;)Z", at = @At("HEAD"), cancellable = true)
    private void northstarPlanetAddon$hasOxygenAtVec(Vec3 pos, CallbackInfoReturnable<Boolean> cir) {
        if (pos == null) {
            return;
        }
        if (LocalVacuumIndex.contains(this.level, BlockPos.containing(pos))) {
            cir.setReturnValue(false);
        }
    }
}
