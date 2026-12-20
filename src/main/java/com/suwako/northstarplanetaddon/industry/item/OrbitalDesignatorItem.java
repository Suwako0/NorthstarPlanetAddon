package com.suwako.northstarplanetaddon.industry.item;

import com.suwako.northstarplanetaddon.industry.network.OpenOrbitalWheelPayload;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData;
import com.suwako.northstarplanetaddon.industry.registry.ModDataComponents;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * 轨道定位信标（规格书 §1.5）：按当前选中的轨道载荷呼叫空投。
 *
 * <ul>
 *   <li>潜行 + 右键：在已注册的轨道载荷类型间循环切换（枚举报 {@link OrbitalPayloads#ids()}），动作条即时提示
 *       当前选中载荷名称与所有载荷库存余量，不触发冷却、不消耗载荷；</li>
 *   <li>普通右键：射线检测最远 32 格落点，消耗 1 枚选中载荷并交给
 *       {@link OrbitalPayloads#dispatch} 派发（各载荷自己的冷却与行为见 {@code OrbitalPayload}）。</li>
 * </ul>
 *
 * <p>当前选中的载荷 ID 存在自定义 {@code DataComponent}（{@link ModDataComponents#ORBITAL_PAYLOAD}）里，
 * 默认 {@code northstar_planet_addon:orbital_piercer_rod}。</p>
 */
public class OrbitalDesignatorItem extends Item {

    /** 最远锁定距离（格）。 */
    public static final double MAX_RANGE = 32.0D;
    public OrbitalDesignatorItem() {
        super(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.RARE));
    }

    // ------------------------------------------------------------------ 载荷选择（DataComponent）

    /** 当前选中的轨道载荷 ID（未设置或非法时回退到穿甲弹头）。 */
    public static ResourceLocation selectedPayload(ItemStack stack) {
        ResourceLocation id = stack.get(ModDataComponents.ORBITAL_PAYLOAD.get());
        if (id == null || !OrbitalPayloads.contains(id)) {
            return OrbitalStockSavedData.PAYLOAD_PIERCE_ROD;
        }
        return id;
    }

    public static void setSelectedPayload(ItemStack stack, ResourceLocation payloadId) {
        if (payloadId == null || !OrbitalPayloads.contains(payloadId)) {
            stack.remove(ModDataComponents.ORBITAL_PAYLOAD.get());
            return;
        }
        stack.set(ModDataComponents.ORBITAL_PAYLOAD.get(), payloadId);
    }

    /** 切换到下一个已注册载荷。 */
    public static ResourceLocation cyclePayload(ItemStack stack) {
        List<ResourceLocation> ids = OrbitalPayloads.ids();
        int index = ids.indexOf(selectedPayload(stack));
        ResourceLocation next = ids.get((index + 1) % ids.size());
        setSelectedPayload(stack, next);
        return next;
    }

    /** 每种载荷的呼叫冷却（tick）。 */
    public static int cooldownFor(ResourceLocation payloadId) {
        return OrbitalPayloads.cooldownFor(payloadId);
    }

    private static Component payloadName(ResourceLocation payloadId) {
        var item = BuiltInRegistries.ITEM.get(payloadId);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            return Component.literal(payloadId.getPath());
        }
        return Component.translatable(item.getDescriptionId());
    }

    // ------------------------------------------------------------------ 使用

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }

        OrbitalStockSavedData stock = OrbitalStockSavedData.get(serverLevel.getServer());

        // 潜行右键：下发实时轨道库存并打开客户端科技风轮盘选取界面（不触发冷却、不消耗载荷）
        if (player.isShiftKeyDown()) {
            java.util.Map<ResourceLocation, Integer> stockMap = new java.util.LinkedHashMap<>();
            for (ResourceLocation id : OrbitalPayloads.ids()) {
                stockMap.put(id, stock.getCount(id));
            }
            PacketDistributor.sendToPlayer(serverPlayer, new OpenOrbitalWheelPayload(
                    hand, selectedPayload(stack), stockMap, stock.getMaxCapacity()));
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.3F);
            return InteractionResultHolder.success(stack);
        }

        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        ResourceLocation selected = selectedPayload(stack);
        Vec3 target = resolveTargetPosition(serverLevel, player);

        if (!stock.tryConsume(selected, 1)) {
            player.displayClientMessage(
                    Component.translatable("message.northstar_planet_addon.orbital_designator.empty")
                            .withStyle(ChatFormatting.RED),
                    true);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.9F, 0.65F);
            return InteractionResultHolder.fail(stack);
        }

        // 派发到载荷自己的实现（OrbitalPayload#dispatch）；拒绝派发时把库存退还
        if (!OrbitalPayloads.dispatch(selected, serverLevel, target, serverPlayer)) {
            stock.tryDeposit(selected, 1);
            return InteractionResultHolder.fail(stack);
        }
        player.getCooldowns().addCooldown(this, cooldownFor(selected));

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85F, 1.55F);
        return InteractionResultHolder.success(stack);
    }

    /** 处理客户端轮盘确认切弹包（服务端校验手持物品与载荷 ID 合法性）。 */
    public static void handleWheelSelection(ServerPlayer player, InteractionHand hand, ResourceLocation payloadId) {
        if (!OrbitalPayloads.contains(payloadId)) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof OrbitalDesignatorItem)) {
            return;
        }
        setSelectedPayload(stack, payloadId);
        OrbitalStockSavedData stock = OrbitalStockSavedData.get(player.serverLevel().getServer());
        player.displayClientMessage(
                Component.translatable("message.northstar_planet_addon.orbital_designator.channel_prefix")
                        .append(Component.translatable("message.northstar_planet_addon.orbital_designator.channel_selected",
                                payloadName(payloadId), stock.getCount(payloadId)))
                        .withStyle(ChatFormatting.AQUA),
                true);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.6F, 1.45F);
    }

    /** 动作条：{@code [轨道频道] 轨道照明弹 (余弹: 4) | 轨道穿甲弹头: 2}。 */
    private static Component buildChannelMessage(OrbitalStockSavedData stock, ResourceLocation selected) {
        MutableComponent message = Component.translatable("message.northstar_planet_addon.orbital_designator.channel_prefix");
        message.append(Component.translatable("message.northstar_planet_addon.orbital_designator.channel_selected",
                payloadName(selected), stock.getCount(selected)));
        for (ResourceLocation payloadId : OrbitalPayloads.ids()) {
            if (payloadId.equals(selected)) {
                continue;
            }
            message.append(Component.literal(" | "));
            message.append(Component.translatable("message.northstar_planet_addon.orbital_designator.channel_other",
                    payloadName(payloadId), stock.getCount(payloadId)));
        }
        return message.withStyle(ChatFormatting.AQUA);
    }

    /**
     * 计算准星落点：最远 32 格 {@link ClipContext.Block#COLLIDER} 射线检测；
     * 若未命中方块（或命中侧面/底面悬空），则从目标点正下方寻找首个实心方块顶面。
     */
    public static Vec3 resolveTargetPosition(ServerLevel level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(MAX_RANGE));
        BlockHitResult hit = level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

        if (hit.getType() == HitResult.Type.BLOCK) {
            if (hit.getDirection() == Direction.UP) {
                return hit.getLocation();
            }
            Vec3 nudged = hit.getLocation().add(
                    hit.getDirection().getStepX() * 0.35D,
                    hit.getDirection().getStepY() * 0.1D,
                    hit.getDirection().getStepZ() * 0.35D);
            return snapDownToSolidSurface(level, nudged);
        }
        return snapDownToSolidSurface(level, end);
    }

    /** 从起点正下方扫描首个具有碰撞箱的方块表面；若下方直通虚空则退回起点坐标。 */
    private static Vec3 snapDownToSolidSurface(ServerLevel level, Vec3 start) {
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;
        int startY = Math.max(minY, Math.min(maxY, (int) Math.floor(start.y)));
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(
                (int) Math.floor(start.x), startY, (int) Math.floor(start.z));

        for (int y = startY; y >= minY; y--) {
            cursor.setY(y);
            BlockState state = level.getBlockState(cursor);
            VoxelShape shape = state.getCollisionShape(level, cursor);
            if (!shape.isEmpty()) {
                double surfaceY = y + shape.max(Direction.Axis.Y);
                return new Vec3(start.x, surfaceY, start.z);
            }
        }
        return start;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.orbital_designator.selected",
                        payloadName(selectedPayload(stack)))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.orbital_designator.use")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.orbital_designator.sneak")
                .withStyle(ChatFormatting.DARK_AQUA));
    }
}
