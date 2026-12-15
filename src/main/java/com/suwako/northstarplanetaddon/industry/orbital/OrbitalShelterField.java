package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轨道应急庇护舱的临时庇护场登记表（服务端权威）。
 *
 * <p>庇护舱落地展开期间，把自己的中心、半径与到期 gameTime 登记在这里；
 * 酸雨、沙尘暴、太阳风暴与 Northstar 缺氧窒息等伤害/减益来源查询
 * {@link #protects(Entity, Protection)}，命中时跳过相应伤害与扣氧。</p>
 *
 * <p>登记由庇护舱实体在 {@code tickDeployed} 里刷新（中心随位置、到期随剩余寿命），
 * 实体被移除/到期/区块卸载时注销；即便漏注销，过期条目也会因 {@code gameTime} 过期而失效。</p>
 *
 * <p>本类只在服务端调用；客户端查询直接返回 {@code false}。</p>
 */
public final class OrbitalShelterField {

    /** 可被庇护场挡下的伤害/环境类型。 */
    public enum Protection {
        /** 金星硫酸季风（酸雨腐蚀与酸蚀伤害）。 */
        ACID_RAIN,
        /** 火星沙尘暴（装备磨损）。 */
        SANDSTORM,
        /** 水星太阳风暴（露天灼烧、减速与陨石落地伤害）。 */
        SOLAR_STORM,
        /** 缺氧窒息（Northstar 无氧维度 / 本模块局部真空）。 */
        SUFFOCATION
    }

    /** 一个活动庇护场；level 用同一 ServerLevel 实例比较，避免跨维度误命中。 */
    private record Field(Level level, Vec3 center, double radius, long expiresAtGameTime) {
    }

    private static final Map<UUID, Field> FIELDS = new ConcurrentHashMap<>();

    private OrbitalShelterField() {
    }

    /** 登记或刷新一个庇护场（由庇护舱实体调用）。 */
    public static void register(UUID id, ServerLevel level, Vec3 center, double radius, int remainingTicks) {
        if (id == null || level == null || center == null) {
            return;
        }
        FIELDS.put(id, new Field(level, center, Math.max(0.0D, radius),
                level.getGameTime() + Math.max(1, remainingTicks)));
    }

    /** 注销庇护场（实体到期 / 被移除 / 区块卸载）。 */
    public static void unregister(UUID id) {
        if (id != null) {
            FIELDS.remove(id);
        }
    }

    /** 该实体当前位置是否处于任一活动庇护场内。 */
    public static boolean isProtected(Entity entity) {
        if (entity == null) {
            return false;
        }
        Level level = entity.level();
        if (level == null || level.isClientSide()) {
            return false;
        }
        return isProtected(level, entity.position());
    }

    /** 该坐标是否处于任一活动庇护场内。 */
    public static boolean isProtected(Level level, Vec3 pos) {
        if (level == null || pos == null || FIELDS.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        for (Field field : FIELDS.values()) {
            if (field.level != level) {
                continue;
            }
            if (now > field.expiresAtGameTime) {
                continue;
            }
            if (pos.distanceToSqr(field.center) <= field.radius * field.radius) {
                return true;
            }
        }
        return false;
    }

    /** 该方块坐标是否处于任一活动庇护场内。 */
    public static boolean isProtected(Level level, BlockPos pos) {
        return pos != null && isProtected(level, Vec3.atCenterOf(pos));
    }

    /** 庇护场对某一类伤害/环境是否生效（同时看配置开关与位置）。 */
    public static boolean protects(Entity entity, Protection protection) {
        return isEnabled(protection) && isProtected(entity);
    }

    /** 同上，按坐标查询（用于没有实体引用的环境判定）。 */
    public static boolean protects(Level level, Vec3 pos, Protection protection) {
        return isEnabled(protection) && isProtected(level, pos);
    }

    private static boolean isEnabled(Protection protection) {
        return switch (protection) {
            case ACID_RAIN -> IndustryConfig.orbitalShelterProtectAcidRain();
            case SANDSTORM -> IndustryConfig.orbitalShelterProtectSandstorm();
            case SOLAR_STORM -> IndustryConfig.orbitalShelterProtectSolarStorm();
            case SUFFOCATION -> IndustryConfig.orbitalShelterProtectSuffocation();
        };
    }

    /** 测试 / 调试用：清空全部登记。 */
    public static void clearAll() {
        FIELDS.clear();
    }
}
