package com.suwako.northstarplanetaddon.venus.event;

import com.suwako.northstarplanetaddon.venus.item.PressureDrillItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 高压钻的 3×3 连锁挖掘（WP-6.2）。
 *
 * <p>为什么走 {@code BlockEvent.BreakEvent} 而不是 {@code Item#useOn}：</p>
 * <ul>
 *   <li>右键是「放置方块 / 与方块交互」的公共语义，工具抢走它会吞掉放置与开箱；</li>
 *   <li>左键挖完中心块再连锁，才和玩家「拿钻头挖一面墙」的直觉一致；</li>
 *   <li>事件里能拿到 {@code player.mayInteract} 与工具匹配判定，不会误挖保护区或错工具方块。</li>
 * </ul>
 *
 * <p>连锁规则：以「玩家视线最接近的轴」确定平面（挖地面 → 水平面；挖墙 → 竖直面），
 * 取 3×3；每个候选方块必须 —— 可破坏（硬度 ≥ 0）、与中心块硬度相差 ≤1、当前工具能正确掉落、
 * 且玩家有权交互。每额外破坏一格扣 1 点耐久。</p>
 */
public final class PressureDrillEvents {

    /** 硬度容差：金块与圆石不该被同一钻头一起带走。 */
    private static final float HARDNESS_TOLERANCE = 1.0F;

    /**
     * 连锁期间的再入守卫。
     *
     * <p>{@code Level#destroyBlock} 在部分版本/补丁里会再次触发 {@code BlockEvent.BreakEvent}；
     * 没有这道闸门，一次挖掘会沿着相邻方块链式扩展到整片地面。</p>
     */
    private static boolean chaining;

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (chaining) {
            return;
        }
        Player player = event.getPlayer();
        if (!(player instanceof ServerPlayer serverPlayer) || player.level().isClientSide) {
            return;
        }
        ItemStack stack = serverPlayer.getMainHandItem();
        if (!(stack.getItem() instanceof PressureDrillItem drill)) {
            return;
        }
        Level level = serverPlayer.level();
        BlockPos origin = event.getPos();
        BlockState originState = level.getBlockState(origin);
        float originHardness = originState.getDestroySpeed(level, origin);
        if (originHardness < 0.0F) {
            return;
        }

        Direction.Axis axis = planeAxis(serverPlayer);
        int broken = 0;
        chaining = true;
        try {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    BlockPos pos = switch (axis) {
                        case Y -> origin.offset(a, 0, b);
                        case X -> origin.offset(0, a, b);
                        case Z -> origin.offset(a, b, 0);
                    };
                    if (pos.equals(origin) || level.isEmptyBlock(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    float hardness = state.getDestroySpeed(level, pos);
                    if (hardness < 0.0F || Math.abs(hardness - originHardness) > HARDNESS_TOLERANCE) {
                        continue;
                    }
                    if (!stack.isCorrectToolForDrops(state)) {
                        continue;
                    }
                    if (!serverPlayer.mayInteract(level, pos)) {
                        continue;
                    }
                    // WP-9（9.1.3）：`Level#destroyBlock(pos, drop, null)` 不走玩家上下文，
                    // 连锁的 8 格全是 0 掉落（时运 / 精准采集 / 方块事件也全部失效）。
                    // 改走玩家自己的游戏模式入口：它会读主手工具、按工具的掉落规则结算并触发方块事件；
                    // 外层 chaining 守卫已经挡住 BreakEvent 重入，不会链式扩散。
                    if (serverPlayer.gameMode.destroyBlock(pos)) {
                        broken++;
                    }
                }
            }
        } finally {
            chaining = false;
        }
        if (broken == 0) {
            return;
        }
        if (!serverPlayer.getAbilities().instabuild) {
            stack.hurtAndBreak(broken, serverPlayer,
                    net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
        serverPlayer.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
    }

    /** 挖掘平面：取与视线最接近的那根轴作为「面的法线」。 */
    private static Direction.Axis planeAxis(Player player) {
        Vec3 look = player.getLookAngle();
        double ax = Math.abs(look.x);
        double ay = Math.abs(look.y);
        double az = Math.abs(look.z);
        if (ay >= ax && ay >= az) {
            return Direction.Axis.Y;
        }
        return ax >= az ? Direction.Axis.X : Direction.Axis.Z;
    }

    private PressureDrillEvents() {
    }
}
