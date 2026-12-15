package com.suwako.northstarplanetaddon.industry.event;

import com.lightning.northstar.accessor.NorthstarDamageSources;
import com.lightning.northstar.content.NorthstarTags.NorthstarEntityTags;
import com.lightning.northstar.world.oxygen.NorthstarOxygen;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/**
 * 局部真空内的缺氧伤害（需求 2.1.2 / 2.1.3）。
 *
 * <p>Northstar 自己的 {@code NorthstarOxygen#onBreathe} 只在「维度大气不可呼吸」时造成伤害，
 * 主世界永远早退，所以本模块真空装置抽出的局部真空必须由这里补伤害；太空维度仍然交给
 * Northstar 原生逻辑，避免双倍伤害 —— 因此这里<b>只</b>在局部真空区域内接管。</p>
 *
 * <p>伤害节奏与类型镜像 Northstar：每 10 tick 错峰（{@code gameTime % 10 == id % 10}）造成 1 点伤害，
 * 完整密封套装用 {@code suffocation_no_oxygen}，否则用 {@code suffocation_no_suit}。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID)
public final class VacuumDamageHandler {

    /** Northstar 的缺氧伤害间隔与伤害量。 */
    private static final int DAMAGE_INTERVAL_TICKS = 10;
    private static final float DAMAGE_AMOUNT = 1.0F;
    /** 宇航服扣氧间隔（tick）：Northstar 太空维度里也是每秒 1 点。 */
    private static final int OXYGEN_DRAIN_INTERVAL_TICKS = 20;

    private VacuumDamageHandler() {
    }

    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        LivingEntity entity = event.getEntity();
        Level level = entity.level();
        if (level.isClientSide()) {
            return;
        }
        // 轨道应急庇护舱的庇护场：直接提供可呼吸空气，不扣宇航服氧也不造成窒息伤害
        if (OrbitalShelterField.protects(entity, OrbitalShelterField.Protection.SUFFOCATION)) {
            event.setCanBreathe(true);
            return;
        }
        // 维度本身就没氧气（月球 / 火星 / 水星等）：完全交给 Northstar 原生 onBreathe。
        // 它会自己扣宇航服的氧、自己造成窒息伤害；这里再接管一遍就是**双倍扣氧 / 双倍伤害**。
        // 本模块只在「维度大气可呼吸、但局部被抽出真空」的场合补伤害（主世界研究室等）。
        NorthstarOxygen dimensionOxygen = NorthstarOxygen.getDimension(level);
        if (dimensionOxygen != null && !dimensionOxygen.hasOxygen()) {
            return;
        }
        BlockPos eye = BlockPos.containing(entity.getEyePosition());
        // 只在局部真空内接管；太空维度由 Northstar 原生逻辑处理。
        if (!VacuumApi.isLocalVacuum(level, eye)) {
            return;
        }

        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            event.setCanBreathe(true);
            return;
        }
        if (NorthstarEntityTags.DOESNT_REQUIRE_OXYGEN.matches(entity)) {
            event.setCanBreathe(true);
            return;
        }
        // 宇航服供氧要真正扣氧（每秒 1 点），和 Northstar 在太空维度的行为一致。
        // Northstar 自己的 onBreathe 在「维度大气可呼吸」时会提前返回，主世界的局部真空里
        // 它既不会扣氧也不会造成伤害 —— 这两件事都由这里接管。
        if (VacuumApi.consumeSuitOxygen(entity, level.getGameTime() % OXYGEN_DRAIN_INTERVAL_TICKS == 0)) {
            event.setCanBreathe(true);
            return;
        }
        // 其余氧气来源（Northstar 密封舱 / 可呼吸维度等）。
        if (VacuumApi.hasOxygen(entity)) {
            event.setCanBreathe(true);
            return;
        }

        // 注意：这里刻意不 setCanBreathe(false) —— 与 Northstar 的 onBreathe 完全一致，
        // 只造成窒息伤害，不去接管原版的呼吸/空气判定。
        if (entity.isDeadOrDying()) {
            return;
        }
        if (level.getGameTime() % DAMAGE_INTERVAL_TICKS != entity.getId() % DAMAGE_INTERVAL_TICKS) {
            return;
        }

        boolean sealed = VacuumApi.hasFullSealingSuit(entity);
        NorthstarDamageSources sources = (NorthstarDamageSources) level.damageSources();
        DamageSource source = sealed
                ? sources.northstar$suffocationNoOxygen()
                : sources.northstar$suffocationNoSuit();
        entity.hurt(source, DAMAGE_AMOUNT);
    }
}
