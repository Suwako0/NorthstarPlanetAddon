package com.suwako.northstarplanetaddon.industry.shuttle.loading;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import com.suwako.northstarplanetaddon.industry.shuttle.data.LoadingPlatformMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.Map;

/**
 * 火箭「物品保险库」装卸服务。
 *
 * <p>数据来源：火箭动态结构的挂载存储 ——
 * {@code rocket.getContraption().getStorage().getAllItemStorages()}。
 * Create 在组装时会把整艘火箭里所有容器搬进 {@code MountedStorageManager}（方块 → 挂载存储，
 * 键是 contraption 内的局部坐标），其中 Create 的「物品保险库」（Item Vault）对应
 * {@code ItemVaultMountedStorage}，它本身就是一个 {@link IItemHandlerModifiable}，
 * 内容随火箭实体 NBT 存档，<b>不需要额外的能力注册</b>。</p>
 *
 * <p>搬运策略（每 tick 一次）：每个保险库最多搬一格（64 件）。一个保险库对应一格缓存，
 * 因此满配时每 tick 能搬 N 格。没有进展就由调用方收尾，不会空转。</p>
 */
public final class RocketLoadingService {

    private RocketLoadingService() {
    }

    // ------------------------------------------------------------------ 查询

    /**
     * 动态结构里当前有多少个「物品保险库」（按方块状态 {@code create:item_vault} 精确统计）。
     */
    public static int vaultCount(RocketContraptionEntity rocket) {
        Contraption contraption = rocket.getContraption();
        int count = 0;
        for (BlockPos localPos : contraption.getStorage().getAllItemStorages().keySet()) {
            StructureBlockInfo info = contraption.getBlocks().get(localPos);
            if (info != null && isVault(info.state())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 收集火箭动态结构里所有物品保险库的挂载存储（局部坐标 → 存储）。
     */
    public static Map<BlockPos, MountedItemStorage> vaultStorages(RocketContraptionEntity rocket) {
        Contraption contraption = rocket.getContraption();
        MountedStorageManager storage = contraption.getStorage();
        Map<BlockPos, MountedItemStorage> all = storage.getAllItemStorages();
        return all;
    }

    /** 该方块状态是否是「物品保险库」。 */
    public static boolean isVault(BlockState state) {
        return state != null && AllBlocks.ITEM_VAULT.has(state);
    }

    // ------------------------------------------------------------------ 搬运

    /**
     * 执行一次搬运（每 tick 调用一次）。
     *
     * <ul>
     *   <li>{@link LoadingPlatformMode#UNLOAD}：每个保险库 → 平台缓存；</li>
     *   <li>{@link LoadingPlatformMode#LOAD}：平台缓存 → 每个保险库。</li>
     * </ul>
     *
     * @return 本次实际搬动的格数（0 表示没有进展）
     */
    public static int transfer(RocketContraptionEntity rocket, ItemStackHandler cache, LoadingPlatformMode mode) {
        Contraption contraption = rocket.getContraption();
        MountedStorageManager storage = contraption.getStorage();
        Map<BlockPos, MountedItemStorage> storages = storage.getAllItemStorages();
        if (storages.isEmpty()) {
            return 0;
        }

        int moved = 0;
        for (Map.Entry<BlockPos, MountedItemStorage> entry : storages.entrySet()) {
            BlockPos localPos = entry.getKey();
            StructureBlockInfo info = contraption.getBlocks().get(localPos);
            if (info == null || !isVault(info.state())) {
                continue;
            }
            MountedItemStorage vault = entry.getValue();
            if (!(vault instanceof IItemHandlerModifiable handler)) {
                continue;
            }
            boolean movedOne = mode == LoadingPlatformMode.UNLOAD
                    ? moveVaultToCache(handler, cache)
                    : moveCacheToVault(cache, handler);
            if (movedOne) {
                moved++;
            }
        }
        // 挂载存储本身就是 contraption 的一部分：火箭实体存档时 Contrapion#writeStorage 会把新内容写进 NBT
        // （与 RefuelingService 直接改 MountedFluidStorageWrapper 的做法一致，不需要额外能力/同步注册）。
        return moved;
    }

    /** 卸货：从保险库里取一格放进缓存。 */
    private static boolean moveVaultToCache(IItemHandlerModifiable vault, ItemStackHandler cache) {
        for (int i = 0; i < vault.getSlots(); i++) {
            ItemStack source = vault.getStackInSlot(i);
            if (source.isEmpty()) {
                continue;
            }
            int inserted = insert(cache, source);
            if (inserted <= 0) {
                continue;
            }
            ItemStack remaining = source.copy();
            remaining.shrink(inserted);
            vault.setStackInSlot(i, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
            return true;
        }
        return false;
    }

    /** 装货：从缓存里取一格填进保险库。 */
    private static boolean moveCacheToVault(ItemStackHandler cache, IItemHandlerModifiable vault) {
        for (int i = 0; i < cache.getSlots(); i++) {
            ItemStack source = cache.getStackInSlot(i);
            if (source.isEmpty()) {
                continue;
            }
            int inserted = insert(vault, source);
            if (inserted <= 0) {
                continue;
            }
            ItemStack remaining = source.copy();
            remaining.shrink(inserted);
            cache.setStackInSlot(i, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
            return true;
        }
        return false;
    }

    /**
     * 把 {@code source} 尽可能塞进 {@code target}（先叠同种，再找空槽）。
     *
     * @return 实际塞进去的数量（0 = 一格都没塞进去）
     */
    private static int insert(IItemHandler target, ItemStack source) {
        if (source.isEmpty()) {
            return 0;
        }
        int remaining = source.getCount();

        // 第一遍：同种物品、还有空间的槽位
        for (int i = 0; i < target.getSlots() && remaining > 0; i++) {
            ItemStack slot = target.getStackInSlot(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, source)) {
                continue;
            }
            int free = Math.min(target.getSlotLimit(i), slot.getMaxStackSize()) - slot.getCount();
            if (free <= 0) {
                continue;
            }
            // 先抽取该槽全部内容，再把「原内容 + 新内容」写回去：MountedItemStorage 与 ItemStackHandler
            // 都实现了 IItemHandlerModifiable，这是唯一不依赖具体实现的堆叠方式。
            int slotCount = slot.getCount();
            ItemStack current = target.extractItem(i, slotCount, false);
            if (current.isEmpty()) {
                continue;
            }
            int insert = Math.min(Math.min(free, current.getMaxStackSize()), remaining);
            ItemStack updated = current.copy();
            updated.grow(insert);
            target.insertItem(i, updated, false);
            remaining -= insert;
        }

        // 第二遍：空槽位
        for (int i = 0; i < target.getSlots() && remaining > 0; i++) {
            if (!target.getStackInSlot(i).isEmpty() || !target.isItemValid(i, source)) {
                continue;
            }
            int limit = Math.min(Math.min(target.getSlotLimit(i), source.getMaxStackSize()), remaining);
            ItemStack batch = source.copy();
            batch.setCount(limit);
            ItemStack leftover = target.insertItem(i, batch, false);
            remaining -= limit - leftover.getCount();
        }

        return source.getCount() - remaining;
    }
}
