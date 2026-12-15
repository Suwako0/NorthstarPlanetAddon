package com.suwako.northstarplanetaddon.industry.vacuum;

import com.lightning.northstar.content.NorthstarTags.NorthstarEntityTags;
import com.lightning.northstar.content.NorthstarTags.NorthstarItemTags;
import com.lightning.northstar.world.oxygen.NorthstarOxygen;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 通用真空 / 氧气检测接口（需求 2.1.1）。
 *
 * <p><b>冻结契约</b>：所有机器、方块、事件、Mixin 只能通过本类判断真空，
 * 不允许直接读 {@code LocalVacuumIndex} 或 Northstar 的氧气状态。</p>
 *
 * <p>语义：</p>
 * <ul>
 *   <li>{@link #isVacuum}：这个位置是否处于「无氧」状态 —— 本模块真空装置抽出的局部真空，
 *       或者 Northstar 判定该位置无氧（太空维度大气 / 没被氧气供给机密封）。</li>
 *   <li>{@link #isEntityInVacuum}：取实体眼睛位置判定。</li>
 *   <li>{@link #hasOxygen}：实体是否有有效氧气来源（宇航服 / 密封舱 / 可呼吸维度）。</li>
 *   <li>{@link #isLocalVacuum}：只查本模块装置产生的局部真空区域，不看维度大气。</li>
 * </ul>
 *
 * <p>局部真空优先：位置在本模块真空区域内时，即使维度大气可呼吸（主世界）也算无氧。</p>
 */
public final class VacuumApi {

    private VacuumApi() {
    }

    /** 该位置是否处于真空（无氧）。 */
    public static boolean isVacuum(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        if (isLocalVacuum(level, pos)) {
            return true;
        }
        return !NorthstarOxygen.hasOxygen(level, pos);
    }

    /** 实体眼睛所在位置是否处于真空。 */
    public static boolean isEntityInVacuum(Entity entity) {
        if (entity == null) {
            return false;
        }
        Level level = entity.level();
        if (level == null) {
            return false;
        }
        BlockPos eye = BlockPos.containing(entity.getEyePosition());
        if (!level.isLoaded(eye)) {
            return false;
        }
        return isVacuum(level, eye);
    }

    /**
     * 实体当前是否有有效氧气来源。没有真空时不窒息（默认 true 的语义）。
     *
     * <p>满足任一即为 true：</p>
     * <ol>
     *   <li>{@code northstar:doesnt_require_oxygen} 白名单；</li>
     *   <li>创造 / 旁观玩家；</li>
     *   <li>位置不在局部真空里，且 Northstar 认为该位置有氧（维度大气或氧气供给机密封）；</li>
     *   <li>四件护甲都是氧气密封件，且其中一件带可用氧气（<b>只探测不消耗</b>）。</li>
     * </ol>
     */
    public static boolean hasOxygen(Entity entity) {
        if (entity == null) {
            return true;
        }
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return true;
        }
        if (NorthstarEntityTags.DOESNT_REQUIRE_OXYGEN.matches(entity)) {
            return true;
        }
        // 轨道应急庇护舱的庇护场：提供氧气，免疫窒息
        if (OrbitalShelterField.protects(entity, OrbitalShelterField.Protection.SUFFOCATION)) {
            return true;
        }
        Level level = entity.level();
        if (level == null) {
            return true;
        }
        BlockPos eye = BlockPos.containing(entity.getEyePosition());
        // 局部真空优先：局部真空里即使维度大气有氧也算无氧（需求 2.1.3）。
        if (!isLocalVacuum(level, eye) && NorthstarOxygen.hasOxygen(level, eye)) {
            return true;
        }
        return hasSealedSuitWithOxygen(entity);
    }

    /** 只查本模块真空装置产生的局部真空区域（不含维度大气判定）。 */
    public static boolean isLocalVacuum(Level level, BlockPos pos) {
        return LocalVacuumIndex.contains(level, pos);
    }

    /**
     * 四件护甲槽是否都是氧气密封件（{@code OXYGEN_SEALING}）。
     *
     * <p>不含「罐里是否还有氧」的判断 —— 缺氧伤害类型就是按这一条区分的
     * （与 Northstar 的 {@code isFullyCovered} 一致）：穿了完整宇航服但氧气耗尽 →
     * {@code suffocation_no_oxygen}，没穿齐 → {@code suffocation_no_suit}。</p>
     */
    public static boolean hasFullSealingSuit(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        for (ItemStack stack : living.getArmorSlots()) {
            if (!NorthstarItemTags.OXYGEN_SEALING.matches(stack)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 完整氧气密封套装 + 可用氧气：四件护甲槽都是 {@code OXYGEN_SEALING}，
     * 且至少一件是 {@code OXYGEN_SOURCES} 并且罐里还有氧（只探测不消耗）。
     */
    public static boolean hasSealedSuitWithOxygen(Entity entity) {
        return consumeSuitOxygen(entity, false);
    }

    /**
     * 宇航服供氧：找到身上还有氧的 {@code OXYGEN_SOURCES} 护甲，按需消耗。
     *
     * <p>Northstar 原生的 {@code NorthstarOxygen#onBreathe} 在「维度大气可呼吸」时会提前返回，
     * 所以主世界的局部真空里它根本不会去消耗罐里的氧 —— 只探测不消耗就会变成无限氧气。
     * 本模块在局部真空里接管时，必须和太空维度一致地<b>真正扣氧</b>（每秒 1 点）。</p>
     *
     * @param deplete true = 真的扣 1 点；false = 只探测
     * @return 扣完（或探测时）罐里是否还有氧
     */
    public static boolean consumeSuitOxygen(Entity entity, boolean deplete) {
        if (!hasFullSealingSuit(entity) || !(entity instanceof LivingEntity living)) {
            return false;
        }
        Level level = living.level();
        if (level == null) {
            return false;
        }
        for (ItemStack stack : living.getArmorSlots()) {
            if (!NorthstarItemTags.OXYGEN_SOURCES.matches(stack)) {
                continue;
            }
            if (NorthstarOxygen.depleteOxygen(level, stack, false)) {
                // 这一件还有氧：需要消耗时才扣，扣完它这一件就归零。
                return NorthstarOxygen.depleteOxygen(level, stack, deplete);
            }
        }
        return false;
    }

    /**
     * 机器「所处环境」是不是真空。
     *
     * <p>机器本身是实心方块，永远不会被登记进真空区域（区域只包含空气格），所以不能拿自己的坐标去判
     * —— 那是「纯净集矿器 / 钛离心机提示非真空，但同一空间的真空装置工作正常」的根因。
     * 这里判的是「自己或相邻的空气格是否处于真空」。</p>
     */
    public static boolean isVacuumAround(Level level, BlockPos pos) {
        if (isVacuum(level, pos)) {
            return true;
        }
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            BlockPos neighbour = pos.relative(direction);
            if (level.getBlockState(neighbour).isAir() && isVacuum(level, neighbour)) {
                return true;
            }
        }
        return false;
    }
}
