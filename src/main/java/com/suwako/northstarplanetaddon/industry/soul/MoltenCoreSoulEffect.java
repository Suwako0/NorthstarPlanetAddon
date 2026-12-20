package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity;
import com.suwako.northstarplanetaddon.mars.registry.ModEntities;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * 熔核魂灵：该部位护甲损失耐久时，有 30% 概率召唤一只<b>友方</b>恶魔蛾。
 *
 * <ul>
 *   <li>外观 / 模型 / 动画 / 攻击方式与阿瑞斯的恶魔蛾召唤物同款（同一个实体类）；</li>
 *   <li>友方：以玩家为主人，不攻击玩家与其它友方恶魔蛾，自动索敌附近的敌对生物；</li>
 *   <li>数量：同一主人最多同时存在 2 只（跨维度统计存活个体）；</li>
 *   <li>寿命：单只从召唤出来起最多存在 12 秒（240 tick），到期自然消散。</li>
 * </ul>
 */
public final class MoltenCoreSoulEffect {

    /** 每次护甲部位损失耐久时的触发概率。 */
    public static final float SUMMON_CHANCE = 0.30F;
    /** 同一玩家最多同时存在的友方恶魔蛾数量。 */
    public static final int MAX_ALIVE = 2;
    /** 单只友方恶魔蛾的存在时间：12 秒。 */
    public static final int ALLY_LIFETIME_TICKS = 12 * 20;
    /** 主人与召唤物的索敌半径。 */
    public static final double SEARCH_RADIUS = 24.0D;

    private MoltenCoreSoulEffect() {
    }

    /**
     * 尝试为玩家召唤一只友方恶魔蛾；已有 2 只存活时什么也不做。
     *
     * @return 是否真的召唤出了新的恶魔蛾
     */
    public static boolean trySummonAllyMoth(ServerLevel level, Player owner) {
        if (!owner.isAlive() || owner.level() != level || owner.isSpectator()
                || countAllyMoths(level.getServer(), owner.getUUID()) >= MAX_ALIVE) {
            return false;
        }
        DemonMothEntity moth = ModEntities.DEMON_MOTH.get().create(level);
        if (moth == null) {
            return false;
        }
        double angle = level.random.nextDouble() * Math.PI * 2.0D;
        double radius = 1.5D + level.random.nextDouble() * 1.5D;
        double x = owner.getX() + Math.cos(angle) * radius;
        double z = owner.getZ() + Math.sin(angle) * radius;
        double y = owner.getY() + 1.5D + level.random.nextDouble();
        moth.moveTo(x, y, z, level.random.nextFloat() * 360.0F, 0.0F);
        moth.markAllySummoned(owner);
        moth.setPhantomSize(3);
        if (!level.addFreshEntity(moth)) {
            return false;
        }

        // 与阿瑞斯 summonMoths 同款的召唤特效：光子传送柱 + 双色环
        VfxNetwork.plasmaPillar(level, x, owner.getY() + 0.05D, z,
                0.55F, 7.5F, 12, 0xE6FFFF, 0x38E8FF, 0.0F);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.ring(0x38E8FF, 0xFF7A1A, 0.35F, 1.25F, 10),
                x, y, z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
        return true;
    }

    /** 统计某个玩家名下当前存活的友方恶魔蛾数量（遍历服务器所有维度）。 */
    public static int countAllyMoths(MinecraftServer server, UUID ownerId) {
        int count = 0;
        for (ServerLevel serverLevel : server.getAllLevels()) {
            count += serverLevel.getEntities(ModEntities.DEMON_MOTH.get(),
                    moth -> moth.isAlive() && moth.isAllySummoned() && ownerId.equals(moth.getAllyOwnerUuid())).size();
        }
        return count;
    }
}
