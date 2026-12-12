package com.suwako.northstarplanetaddon.moon.item;

import com.suwako.northstarplanetaddon.moon.registry.NMABlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;

/**
 * Moon Pearl is an altar key, not a locator: right-click Dreamsleep Grass on Northstar's Moon to
 * consume one pearl and place the Dreamsleep Altar template directly at that location.
 */
public final class MoonPearlItem extends Item {

    private static final ResourceLocation MOON_DIMENSION = ResourceLocation.fromNamespaceAndPath("northstar", "moon");
    private static final ResourceLocation DREAMSLEEP_ALTAR_TEMPLATE =
            ResourceLocation.fromNamespaceAndPath("northstar_planet_addon", "dreamsleep_alter");
    /**
     * The NBT is 7×3×7; although the structure block was saved with offset (0, 1, 0), the actual
     * altar block is at template coordinate (3, 1, 3), the horizontal centre of that saved volume.
     */
    private static final BlockPos DREAMSLEEP_ALTAR_ANCHOR = new BlockPos(3, 1, 3);

    public MoonPearlItem(Properties properties) {
        super(properties);
    }

    /** 用法提示：珠子是「祭坛钥匙」，不是定位器，玩家最容易在这里误解。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.moon_pearl")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.moon_pearl.blocked")
                .withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();

        // Let DreamsleepAltarBlock handle a pearl used on an existing altar first; this method only
        // claims Dreamsleep Grass, so normal item use on every other block is unchanged.
        if (!level.getBlockState(pos).is(NMABlocks.DREAMSLEEP_GRASS.get())) {
            return InteractionResult.PASS;
        }
        if (!level.dimension().location().equals(MOON_DIMENSION)) {
            if (!level.isClientSide() && player != null) {
                player.displayClientMessage(Component.translatable("item.northstar_planet_addon.moon_pearl.moon_only"), true);
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }

        StructureTemplate template = serverLevel.getStructureManager().get(DREAMSLEEP_ALTAR_TEMPLATE).orElse(null);
        if (template == null) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("item.northstar_planet_addon.moon_pearl.no_altar"), true);
            }
            return InteractionResult.FAIL;
        }

        Rotation rotation = Rotation.values()[serverLevel.getRandom().nextInt(Rotation.values().length)];
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setIgnoreEntities(false)
                .setKnownShape(true);
        // Rotation transforms the anchor as well as every other template coordinate. Compensate for
        // that transformed anchor (rather than the raw 3,1,3 coordinate) so every random rotation
        // still puts the altar exactly on the clicked centre block.
        BlockPos rotatedAnchor = StructureTemplate.calculateRelativePosition(settings, DREAMSLEEP_ALTAR_ANCHOR);
        // Raise the entire ritual structure one block above the clicked Dreamsleep Grass.
        BlockPos templateOrigin = pos.subtract(rotatedAnchor).above();

        // The altar is a 7×3×7 ritual platform, so placing it overwrites whatever occupies that box.
        // Bedrock and other indestructible blocks, plus anything holding a block entity (chests,
        // machines, banners…), must never be silently deleted by an item; refuse instead.
        // WP-9（9.1.4）：守卫必须按**旋转后的真实世界包围盒**扫。旧实现拿 `template.getSize(rotation)`
        // 当尺寸从 templateOrigin 正向累加，而 90/270 度旋转是把包围盒映射到负 X/Z 方向上的，
        // 于是扫描区域整体错位 —— 正被祭坛压掉的末地传送门 / 箱子可能在扫描范围之外被静默删除。
        BoundingBox box = template.getBoundingBox(settings, templateOrigin);
        if (!canOverwrite(serverLevel, box)) {
            if (player != null) {
                player.displayClientMessage(Component.translatable(
                        "item.northstar_planet_addon.moon_pearl.blocked").withStyle(ChatFormatting.RED), true);
            }
            serverLevel.playSound(null, pos, SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 0.8F, 0.9F);
            return InteractionResult.FAIL;
        }

        boolean placed = template.placeInWorld(serverLevel, templateOrigin, templateOrigin, settings,
                serverLevel.getRandom(), Block.UPDATE_CLIENTS);
        if (!placed) {
            return InteractionResult.FAIL;
        }

        if (player == null) {
            // Used from a dispenser or command context: there is no player to hand a broken pearl to,
            // so the pearl is simply spent instead of throwing into a helper that cannot exist.
            stack.shrink(1);
        } else if (!player.getAbilities().instabuild) {
            replaceOneWithBrokenPearl(player, context.getHand(), stack);
        }
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player));
        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 0.7F);
        if (player != null) {
            player.swing(context.getHand(), true);
        }
        return InteractionResult.CONSUME;
    }

    /**
     * True when every non-air cell of the box may be replaced by the ritual platform: neither
     * indestructible ({@code destroySpeed < 0}, e.g. bedrock or barrier) nor the host of a block
     * entity (which would destroy its contents together with the block).
     *
     * <p>WP-9（9.1.4）：{@code box} 是 {@link StructureTemplate#getBoundingBox} 算出的<b>旋转后世界包围盒</b>
     * （min 含、max 含），所以 90/270 度旋转也扫得对。</p>
     */
    private static boolean canOverwrite(ServerLevel level, BoundingBox box) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    cursor.set(x, y, z);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    if (state.getDestroySpeed(level, cursor) < 0.0F || state.hasBlockEntity()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Converts exactly the pearl used for altar placement, preserving any remaining pearl stack. */
    private static void replaceOneWithBrokenPearl(Player player, InteractionHand hand, ItemStack pearls) {
        ItemStack brokenPearl = new ItemStack(com.suwako.northstarplanetaddon.moon.registry.NMAItems.BROKEN_MOON_PEARL.get());
        if (pearls.getCount() == 1) {
            player.setItemInHand(hand, brokenPearl);
            return;
        }

        pearls.shrink(1);
        if (!player.addItem(brokenPearl)) {
            player.drop(brokenPearl, false);
        }
    }
}
