package com.suwako.northstarplanetaddon.mercury.block;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Boss 召唤祭坛（水星设计案 3.6 / 4.6 节）。
 *
 * <p>同一个类注册两次：{@code mercurius_altar}（晨昏线祭坛）与 {@code janus_altar}（双面神殿中央祭坛）。
 * 行为一致 —— 拿着对应的钥匙右键 → 召唤 Boss，祭坛进入 5 分钟冷却，冷却中右键会显示剩余秒数。
 * 召唤出的 Boss 落在祭坛正上方，并把祭坛位置登记为「场地中心」（墨丘利的脱困传送 / 脱战重置用）。</p>
 *
 * <p>冷却存在方块实体的 NBT 里（{@link BossAltarBlockEntity}），重启服务器不会白送一次召唤。</p>
 */
public class BossAltarBlock extends BaseEntityBlock {

    /** 召唤冷却：5 分钟（设计案 3.6）。 */
    public static final int COOLDOWN_TICKS = 6000;

    /** 同屏半径内已有 Boss 时拒绝召唤，防止刷怪蛋式堆叠。 */
    private static final double GUARD_RADIUS = 64.0D;

    private final Supplier<net.minecraft.world.entity.EntityType<?>> bossType;
    private final Supplier<Item> keyItem;
    private final String id;

    public BossAltarBlock(BlockBehaviour.Properties properties,
                          Supplier<net.minecraft.world.entity.EntityType<?>> bossType,
                          Supplier<Item> keyItem, String id) {
        super(properties);
        this.bossType = bossType;
        this.keyItem = keyItem;
        this.id = id;
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new BossAltarBlock(properties, this.bossType, this.keyItem, this.id));
    }

    /** 用普通方块模型渲染（不做自定义 BE 渲染器）。 */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!stack.is(this.keyItem.get())) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(
                        "block.northstar_planet_addon." + this.id + ".needs_key"), true);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        BossAltarBlockEntity altar = level.getBlockEntity(pos) instanceof BossAltarBlockEntity found ? found : null;
        long now = server.getGameTime();
        if (altar != null && altar.remaining(now) > 0) {
            long seconds = (altar.remaining(now) + 19L) / 20L;
            player.displayClientMessage(Component.translatable(
                    "block.northstar_planet_addon." + this.id + ".cooldown", seconds), true);
            server.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 0.7F, 0.7F);
            return ItemInteractionResult.FAIL;
        }
        if (!server.getEntitiesOfClass(com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(GUARD_RADIUS)).isEmpty()) {
            player.displayClientMessage(Component.translatable(
                    "block.northstar_planet_addon." + this.id + ".occupied"), true);
            return ItemInteractionResult.FAIL;
        }

        Entity entity = this.bossType.get().create(server);
        if (!(entity instanceof com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity boss)) {
            return ItemInteractionResult.FAIL;
        }
        boss.moveTo(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, player.getYRot() + 180.0F, 0.0F);
        // 祭坛即场地中心：墨丘利的「撞墙 / 卡住 / 脱战」都回到这里
        if (boss instanceof com.suwako.northstarplanetaddon.mercury.boss.MercuryBossEntity mercuryBoss) {
            mercuryBoss.setArena(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0.0D, 1.0D, 0.0D), 32.0D);
        }
        if (boss instanceof com.suwako.northstarplanetaddon.mercury.boss.JanusEntity janus) {
            janus.awakenAtAltar();
        }
        server.addFreshEntity(boss);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (altar != null) {
            altar.setCooldown(now + COOLDOWN_TICKS);
        }
        server.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.3F, 0.6F);
        server.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 1.4D, pos.getZ() + 0.5D,
                60, 1.4D, 1.2D, 1.4D, 0.08D);
        server.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5D, pos.getY() + 1.4D, pos.getZ() + 0.5D,
                40, 1.0D, 1.0D, 1.0D, 0.04D);
        player.displayClientMessage(Component.translatable(
                "block.northstar_planet_addon." + this.id + ".summoned", boss.getDisplayName()), false);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BossAltarBlockEntity(pos, state);
    }
}
