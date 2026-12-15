package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.ItemHelper;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSiloStatus;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 轨道发射井方块实体（1×1×1 核心 + 3×3×3 空心井壁结构校验，规格书 §1.3）。
 *
 * <p>工作前置条件（按优先级检查，供护目镜清晰显示）：</p>
 * <ol>
 *   <li>{@link OrbitalSiloStatus#NO_POWER}：{@code |getSpeed()| < 64.0F}；</li>
 *   <li>{@link OrbitalSiloStatus#INCOMPLETE_STRUCTURE}：3×3×3 井壁不完整或中央 2 格井道被阻挡；</li>
 *   <li>{@link OrbitalSiloStatus#SKY_BLOCKED}：{@code !level.canSeeSky(worldPosition.above(3))}；</li>
 *   <li>{@link OrbitalSiloStatus#STOCK_FULL}：对应载荷的全局轨道库存已达单弹种上限；</li>
 *   <li>{@link OrbitalSiloStatus#IDLE}：内部载荷槽为空；</li>
 *   <li>{@link OrbitalSiloStatus#LAUNCHING}：累计 40 tick（2.0s）后消耗 1 枚载荷并存入主世界 {@link OrbitalStockSavedData}。</li>
 * </ol>
 */
public class OrbitalSiloBlockEntity extends KineticBlockEntity implements IHaveGoggleInformation {

    /** 最低启动转速（RPM）。 */
    public static final float MIN_SPEED = 64.0F;
    /** 单发发射耗时（40 tick = 2.0s）。 */
    public static final int LAUNCH_DURATION_TICKS = 40;
    /** 前 20 tick 原地蓄力微颤，后 20 tick 加速升空。 */
    public static final int LAUNCH_LIFTOFF_TICK = LAUNCH_DURATION_TICKS / 2;
    /** 井壁结构扫描缓存间隔（tick）。 */
    public static final int STRUCTURE_CHECK_INTERVAL_TICKS = 20;

    private static final String TAG_PAYLOAD_INV = "PayloadInv";
    private static final String TAG_LAUNCH_TICKS = "LaunchTicks";
    private static final String TAG_STATUS = "Status";
    private static final String TAG_STRUCTURE = "StructureValid";
    private static final String TAG_SYNC_STOCK = "SyncStock";
    private static final String TAG_SYNC_CAP = "SyncCapacity";

    /** 内部 1 格载荷槽：仅接受标签 {@code #northstar_planet_addon:orbital_payloads} 内的载荷。 */
    private final ItemStackHandler payloadInv = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModTags.Items.ORBITAL_PAYLOADS);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sendData();
        }
    };

    /** 对外物品能力：只进不出（外部管道 / 漏斗不可抽出已入井载荷）。 */
    private final IItemHandler externalInv = new IItemHandler() {
        @Override
        public int getSlots() {
            return payloadInv.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return payloadInv.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) {
                return stack;
            }
            return payloadInv.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return payloadInv.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return payloadInv.isItemValid(slot, stack);
        }
    };

    private OrbitalSiloStatus status = OrbitalSiloStatus.NO_POWER;
    private int launchTicks;
    private boolean structureValid;
    private int structureTimer;
    private final Map<ResourceLocation, Integer> syncedStock = new LinkedHashMap<>();
    private int syncedCapacity = 64;
    private int lastSyncedProgressBucket = -1;

    public OrbitalSiloBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ORBITAL_SILO.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null) {
            return;
        }
        if (level.isClientSide) {
            // 客户端平滑推进发射计数，让 3D 弹体升空动画丝滑无顿挫。
            if (status == OrbitalSiloStatus.LAUNCHING && launchTicks < LAUNCH_DURATION_TICKS) {
                launchTicks++;
            } else if (status != OrbitalSiloStatus.LAUNCHING) {
                launchTicks = 0;
            }
            return;
        }
        serverTick();
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // 原版信标式低开销扫描：每 20 tick 校验一次 3×3×3 空心井壁并缓存结果。
        if (structureTimer % STRUCTURE_CHECK_INTERVAL_TICKS == 0) {
            structureValid = scanStructure(serverLevel);
        }
        structureTimer++;

        MinecraftServer server = serverLevel.getServer();
        OrbitalStockSavedData stock = OrbitalStockSavedData.get(server);
        ItemStack payload = payloadInv.getStackInSlot(0);
        ResourceLocation payloadId = payloadIdOf(payload);
        int maxCapacity = stock.getMaxCapacity();
        int currentStock = payloadId != null ? stock.getCount(payloadId) : 0;

        OrbitalSiloStatus next;
        if (Math.abs(getSpeed()) < MIN_SPEED) {
            launchTicks = 0;
            next = OrbitalSiloStatus.NO_POWER;
        } else if (!structureValid) {
            launchTicks = 0;
            next = OrbitalSiloStatus.INCOMPLETE_STRUCTURE;
        } else if (!serverLevel.canSeeSky(worldPosition.above(3))) {
            launchTicks = 0;
            next = OrbitalSiloStatus.SKY_BLOCKED;
        } else if (payloadId != null && currentStock >= maxCapacity) {
            launchTicks = 0;
            next = OrbitalSiloStatus.STOCK_FULL;
        } else if (payloadId == null) {
            launchTicks = 0;
            next = OrbitalSiloStatus.IDLE;
        } else {
            next = OrbitalSiloStatus.LAUNCHING;
            launchTicks++;
            if (launchTicks <= LAUNCH_LIFTOFF_TICK && launchTicks % 4 == 0) {
                emitPreLaunchParticles(serverLevel);
            }
            if (launchTicks == LAUNCH_LIFTOFF_TICK) {
                emitLiftoffEffects(serverLevel);
            }
            if (launchTicks >= LAUNCH_DURATION_TICKS) {
                if (stock.tryDeposit(payloadId, 1)) {
                    payloadInv.extractItem(0, 1, false);
                    launchTicks = 0;
                    currentStock = stock.getCount(payloadId);
                    if (currentStock >= maxCapacity) {
                        next = OrbitalSiloStatus.STOCK_FULL;
                    } else if (payloadInv.getStackInSlot(0).isEmpty()) {
                        next = OrbitalSiloStatus.IDLE;
                    }
                } else {
                    launchTicks = 0;
                    next = OrbitalSiloStatus.STOCK_FULL;
                }
            }
        }

        syncStateIfChanged(next, stock, maxCapacity);
    }

    /**
     * 3×3×3 空心井壁结构校验（规格书 §1.3）：
     * <ul>
     *   <li>y = 0（基座层）：核心周围 8 格须全部属于 {@code #silo_casing}；</li>
     *   <li>y = +1 与 y = +2：外圈 8 格须属于 {@code #silo_casing}，中央 1×1 井道必须为空气。</li>
     * </ul>
     * 井口露天条件（{@code canSeeSky(pos.above(3))}）单独每 tick 检查，不在这里。
     */
    public boolean scanStructure(ServerLevel serverLevel) {
        BlockPos core = worldPosition;
        for (int dy = 0; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        // 中央：y=0 是核心本体，y=+1/+2 必须是空气井道
                        if (dy > 0 && !serverLevel.getBlockState(core.offset(0, dy, 0)).isAir()) {
                            return false;
                        }
                        continue;
                    }
                    if (!serverLevel.getBlockState(core.offset(dx, dy, dz)).is(ModTags.Blocks.SILO_CASING)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 把物品映射为其轨道载荷注册名；非载荷返回 {@code null}。 */
    @Nullable
    public static ResourceLocation payloadIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return null;
        }
        return OrbitalPayloads.contains(id) ? id : null;
    }

    private void syncStateIfChanged(OrbitalSiloStatus next, OrbitalStockSavedData stock,
                                    int maxCapacity) {
        int progressBucket = next == OrbitalSiloStatus.LAUNCHING ? (launchTicks / 4) : -1;
        boolean dirty = false;
        if (status != next) {
            status = next;
            dirty = true;
        }
        // 同步所有已注册载荷的余量（护目镜与渲染器读这份快照）
        for (ResourceLocation payloadId : OrbitalPayloads.ids()) {
            int count = stock.getCount(payloadId);
            Integer previous = syncedStock.get(payloadId);
            if (previous == null || previous != count) {
                syncedStock.put(payloadId, count);
                dirty = true;
            }
        }
        if (syncedCapacity != maxCapacity) {
            syncedCapacity = maxCapacity;
            dirty = true;
        }
        if (lastSyncedProgressBucket != progressBucket) {
            lastSyncedProgressBucket = progressBucket;
            dirty = true;
        }
        if (dirty) {
            setChanged();
            sendData();
        }
    }

    private void emitPreLaunchParticles(ServerLevel serverLevel) {
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY() + 1.05D;
        double cz = worldPosition.getZ() + 0.5D;
        VfxNetwork.forceParticles(serverLevel, ParticleTypes.SMOKE, cx, cy, cz, 3, 0.16D, 0.05D, 0.16D, 0.03D);
        VfxNetwork.forceParticles(serverLevel, ParticleTypes.FLAME, cx, cy, cz, 2, 0.10D, 0.04D, 0.10D, 0.04D);
    }

    private void emitLiftoffEffects(ServerLevel serverLevel) {
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY() + 1.0D;
        double cz = worldPosition.getZ() + 0.5D;

        // 尾焰柱：从井口直刺云霄
        VfxNetwork.plasmaPillar(serverLevel, cx, cy, cz,
                0.85F, 40.0F, 16, 0xFFF6DC, 0xFF8C3B, 0.25F);

        for (int i = 0; i < 10; i++) {
            double py = cy + i * 2.2D;
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.FLAME,
                    cx, py, cz, 6, 0.18D, 0.45D, 0.18D, 0.08D);
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    cx, py, cz, 5, 0.28D, 0.50D, 0.28D, 0.06D);
        }

        serverLevel.playSound(null, cx, cy, cz,
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.4F, 0.85F);
        serverLevel.playSound(null, cx, cy, cz,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.8F, 0.55F);
    }

    /** 玩家手持载荷物品右键手动装填 1 枚。 */
    public boolean tryInsertOnePayloadFromPlayer(ItemStack heldStack, boolean creative) {
        if (heldStack.isEmpty() || !heldStack.is(ModTags.Items.ORBITAL_PAYLOADS)) {
            return false;
        }
        ItemStack single = heldStack.copyWithCount(1);
        ItemStack remainder = payloadInv.insertItem(0, single, false);
        if (!remainder.isEmpty()) {
            return false;
        }
        if (!creative) {
            heldStack.shrink(1);
        }
        return true;
    }

    // ------------------------------------------------------------------ 能力与访问

    public IItemHandler itemHandler() {
        return externalInv;
    }

    public ItemStackHandler payloadInv() {
        return payloadInv;
    }

    public OrbitalSiloStatus status() {
        return status;
    }

    public int launchTicks() {
        return launchTicks;
    }

    public int launchProgressPercent() {
        return Math.min(100, (launchTicks * 100) / LAUNCH_DURATION_TICKS);
    }

    public int loadedPayloadCount() {
        return payloadInv.getStackInSlot(0).getCount();
    }

    public ItemStack loadedPayload() {
        return payloadInv.getStackInSlot(0);
    }

    @Nullable
    public ResourceLocation loadedPayloadId() {
        return payloadIdOf(payloadInv.getStackInSlot(0));
    }

    public boolean structureValid() {
        return structureValid;
    }

    /** 当前载荷对应的轨道库存（客户端读同步快照）。 */
    public int syncedStock(@Nullable ResourceLocation payloadId) {
        if (payloadId == null) {
            return 0;
        }
        return syncedStock.getOrDefault(payloadId, 0);
    }

    public Map<ResourceLocation, Integer> syncedStockSnapshot() {
        return Map.copyOf(syncedStock);
    }

    public int syncedOrbitalCapacity() {
        return syncedCapacity;
    }

    // ------------------------------------------------------------------ 护目镜提示

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.orbital_silo");

        if (status == OrbitalSiloStatus.LAUNCHING) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.orbital_silo.status_launching",
                    launchProgressPercent());
        } else if (status.isWarning()) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.machine.status",
                    Component.translatable(status.translationKey()));
        } else {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.machine.status",
                    Component.translatable(status.translationKey()));
        }

        for (ResourceLocation payloadId : OrbitalPayloads.ids()) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.orbital_silo.stock",
                    payloadName(payloadId), syncedStock(payloadId), syncedCapacity);
        }
        ResourceLocation loaded = loadedPayloadId();
        if (loaded != null) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.orbital_silo.loaded",
                    payloadName(loaded), loadedPayloadCount());
        }
        return true;
    }

    /** 载荷注册名 → 对应物品的本地化名称。 */
    public static Component payloadName(ResourceLocation payloadId) {
        Item item = BuiltInRegistries.ITEM.get(payloadId);
        if (item == net.minecraft.world.item.Items.AIR) {
            return Component.literal(payloadId.getPath());
        }
        return Component.translatable(item.getDescriptionId());
    }

    // ------------------------------------------------------------------ 存档 / 同步

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put(TAG_PAYLOAD_INV, payloadInv.serializeNBT(registries));
        tag.putInt(TAG_LAUNCH_TICKS, launchTicks);
        tag.putInt(TAG_STATUS, status.ordinal());
        tag.putBoolean(TAG_STRUCTURE, structureValid);
        CompoundTag synced = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : syncedStock.entrySet()) {
            synced.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put(TAG_SYNC_STOCK, synced);
        tag.putInt(TAG_SYNC_CAP, syncedCapacity);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.contains(TAG_PAYLOAD_INV)) {
            payloadInv.deserializeNBT(registries, tag.getCompound(TAG_PAYLOAD_INV));
        }
        if (tag.contains(TAG_LAUNCH_TICKS)) {
            launchTicks = Math.max(0, tag.getInt(TAG_LAUNCH_TICKS));
        }
        if (tag.contains(TAG_STATUS)) {
            status = OrbitalSiloStatus.byOrdinal(tag.getInt(TAG_STATUS));
        }
        if (tag.contains(TAG_STRUCTURE)) {
            structureValid = tag.getBoolean(TAG_STRUCTURE);
        }
        if (tag.contains(TAG_SYNC_STOCK)) {
            CompoundTag synced = tag.getCompound(TAG_SYNC_STOCK);
            syncedStock.clear();
            for (String key : synced.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id != null) {
                    syncedStock.put(id, Math.max(0, synced.getInt(key)));
                }
            }
        }
        if (tag.contains(TAG_SYNC_CAP)) {
            syncedCapacity = Math.max(1, tag.getInt(TAG_SYNC_CAP));
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        if (level == null || level.isClientSide) {
            return;
        }
        ItemHelper.dropContents(level, worldPosition, payloadInv);
    }
}
