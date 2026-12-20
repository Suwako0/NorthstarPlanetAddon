package com.suwako.northstarplanetaddon.industry.blockentity;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.fluid.FluidHelper;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.menu.RefuelingDockMenu;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusPayload;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleRuntime;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleTickHandler;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RefuelingDockRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 火箭加注接口方块实体。
 *
 * <p>职责：</p>
 * <ul>
 *   <li>持有一个可持久化的输入缓存罐（默认 8000 mB），只接受 Northstar 认可的火箭燃料；</li>
 *   <li>通过 NeoForge 流体能力向机械动力管网开放，<b>只允许输入</b>（外部 drain 恒为空）；</li>
 *   <li>区块加载时向 {@link RefuelingDockRegistry} 登记自己，方块被破坏时由方块注销；</li>
 *   <li>低频把状态快照推给正在看界面的玩家。</li>
 * </ul>
 *
 * <p><b>别名与“绑定到航线哪一端”不保存在本方块实体里</b>，而是保存在
 * {@link RefuelingDockRegistry}：控制器界面要在未加载区块的情况下也能列出全部接口、
 * 直接完成绑定。缓存罐内容仍然由方块实体自己保存。</p>
 */
public class RefuelingDockBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    private static final int STATUS_INTERVAL_TICKS = 10;
    /** 注油音效的最小间隔：100 mB/t 时每 tick 都放会变成噪音。 */
    private static final int TRANSFER_SOUND_INTERVAL_TICKS = 14;

    private final FluidTank tank = new FluidTank(8000, NorthstarFuelAdapter::isValidRocketFuel);

    private int tickCounter;
    private int appliedCapacity = -1;
    private long lastTransferSoundTick = Long.MIN_VALUE;

    // ------------------------------------------------------------------ 客户端镜像（WP-9 / 9.1.6）
    //
    // 别名与「绑定到航线哪一端」都存在服务端的 RefuelingDockRegistry 里，客户端拿不到；
    // 罐里的流体原来也从不同步。结果护目镜在客户端永远显示「空 / 未绑定 / 无别名」。
    // 这些字段只由 block-entity 更新标签填充，护目镜只读它们。
    private String goggleAlias = "";
    private ShuttleEndpointSide goggleSide = ShuttleEndpointSide.UNKNOWN;
    private boolean goggleRemoteOnly;
    private int goggleFluidAmount;
    private int goggleCapacity = 8000;
    private String goggleFluidId = "";
    @Nullable
    private CompoundTag lastGoggleSnapshot;

    private final IFluidHandler inputHandler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return tank.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int index) {
            return tank.getFluidInTank(index);
        }

        @Override
        public int getTankCapacity(int index) {
            return tank.getTankCapacity(index);
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return tank.isFluidValid(index, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            // 单边加油：绑定为远端（B 端）的接口只负责定位，不再接受燃料。
            if (isRemoteOnlyDock()) {
                return 0;
            }
            FluidStack normalized = normalize(resource);
            int filled = tank.fill(normalized, action);
            if (action.execute() && filled > 0) {
                markFluidChanged();
            }
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            // 只允许输入：外部管道永远抽不走正在等待转移的燃料。
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    };

    public RefuelingDockBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REFUELING_DOCK.get(), pos, state);
    }

    // ------------------------------------------------------------------ 登记

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            RefuelingDockRegistry.get(serverLevel.getServer())
                    .ensure(GlobalPos.of(level.dimension(), worldPosition));
        }
    }

    /** 本接口在控制器列表里显示的名字；未命名时返回空串。 */
    public String alias() {
        RefuelingDockRegistry.DockRecord record = record();
        return record == null ? "" : record.alias();
    }

    /**
     * 是否是“远端（B 端）接口”。
     * 单边加油规则下，它只承担停靠定位，不接收燃料也不向火箭转移燃料。
     */
    public boolean isRemoteOnlyDock() {
        RefuelingDockRegistry.DockRecord record = record();
        return record != null && record.routeId() != null && record.side() == ShuttleEndpointSide.B;
    }

    @Nullable
    public RefuelingDockRegistry.DockRecord record() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        return RefuelingDockRegistry.get(serverLevel.getServer())
                .get(GlobalPos.of(level.dimension(), worldPosition));
    }

    // ------------------------------------------------------------------ 流体

    /** 对外暴露的流体能力（只输入）。 */
    public IFluidHandler inputHandler() {
        return inputHandler;
    }

    public FluidStack bufferedFluid() {
        return tank.getFluid();
    }

    public int bufferedAmount() {
        return tank.getFluidAmount();
    }

    public int bufferCapacity() {
        return tank.getCapacity();
    }

    /** 仅内部使用：把缓存罐里的燃料转移进火箭。远端（仅定位）接口恒为空。 */
    public FluidStack drainForTransfer(FluidStack resource, IFluidHandler.FluidAction action) {
        if (isRemoteOnlyDock()) {
            return FluidStack.EMPTY;
        }
        return tank.drain(resource, action);
    }

    public void markFluidChanged() {
        setChanged();
        syncGoggleSnapshot();
    }

    /**
     * 工程师护目镜信息：缓存燃料 / 端点归属 / 是否处于「仅定位」状态。
     *
     * <p>加注接口没有动力，护目镜里最需要看的两件事就是<b>罐里还有多少</b>和
     * <b>它是不是只负责定位的 B 端</b>（B 端不接收燃料，看界面之前就能知道）。</p>
     */
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.refueling_dock");
        // WP-9（9.1.6）：只读同步下来的字段 —— 客户端的 tank / registry 都是空的。
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.dock.buffer",
                goggleFluidName(), goggleFluidAmount, goggleCapacity);
        if (!goggleAlias.isEmpty()) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.dock.alias", goggleAlias);
        }
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.dock.endpoint",
                Component.translatable(goggleSide.translationKey()));
        if (goggleRemoteOnly) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.dock.remote_only");
        }
        return true;
    }

    /** 同步下来的流体显示名；空罐时退化成语言文件里的「空」。 */
    private Component goggleFluidName() {
        if (goggleFluidAmount <= 0 || goggleFluidId.isEmpty()) {
            return Component.translatable("gui.northstar_planet_addon.dock.label.empty");
        }
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(goggleFluidId);
        Fluid fluid = id == null ? null
                : net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id);
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) {
            return Component.translatable("gui.northstar_planet_addon.dock.label.empty");
        }
        return new FluidStack(fluid, Math.max(1, goggleFluidAmount)).getHoverName();
    }

    // ------------------------------------------------------------------ 客户端同步（WP-9 / 9.1.6）

    /** 护目镜摘要：别名 / 端点归属 / 是否仅定位 / 储罐流体与容量。 */
    private CompoundTag writeGoggleSnapshot() {
        CompoundTag tag = new CompoundTag();
        RefuelingDockRegistry.DockRecord record = record();
        FluidStack buffered = tank.getFluid();
        tag.putString("GoggleAlias", record == null ? "" : record.alias());
        tag.putString("GoggleSide", (record == null ? ShuttleEndpointSide.UNKNOWN : record.side()).name());
        tag.putBoolean("GoggleRemoteOnly", isRemoteOnlyDock());
        tag.putInt("GoggleFluidAmount", buffered.getAmount());
        tag.putInt("GoggleCapacity", tank.getCapacity());
        tag.putString("GoggleFluid", buffered.isEmpty()
                ? ""
                : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(buffered.getFluid()).toString());
        return tag;
    }

    private void applyGoggleSnapshot(CompoundTag tag) {
        goggleAlias = tag.getString("GoggleAlias");
        goggleSide = readSide(tag.getString("GoggleSide"));
        goggleRemoteOnly = tag.getBoolean("GoggleRemoteOnly");
        goggleFluidAmount = tag.getInt("GoggleFluidAmount");
        goggleCapacity = Math.max(1, tag.getInt("GoggleCapacity"));
        goggleFluidId = tag.getString("GoggleFluid");
    }

    /** 摘要变化时才发包（罐量一变护目镜马上跟上，不必等玩家的界面刷新）。 */
    private void syncGoggleSnapshot() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        CompoundTag snapshot = writeGoggleSnapshot();
        if (snapshot.equals(lastGoggleSnapshot)) {
            return;
        }
        lastGoggleSnapshot = snapshot.copy();
        applyGoggleSnapshot(snapshot);
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    private static ShuttleEndpointSide readSide(String name) {
        for (ShuttleEndpointSide value : ShuttleEndpointSide.values()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return ShuttleEndpointSide.UNKNOWN;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return writeGoggleSnapshot();
    }

    @Override
    public net.minecraft.network.protocol.Packet<
            net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * 真的把燃料打进火箭时放一次“泵液”声。
     *
     * <p>用 Create 的 {@code spout} 音效（液体灌注），音量压低、音调调低一点，听起来像重质燃料在泵送。
     * 做了节流：每 {@value #TRANSFER_SOUND_INTERVAL_TICKS} tick 最多一次，
     * 否则 {@code transferRate=100 mB/t} 会变成每秒 20 连发。</p>
     */
    public void playTransferSound() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        long now = serverLevel.getGameTime();
        if (lastTransferSoundTick != Long.MIN_VALUE
                && now - lastTransferSoundTick < TRANSFER_SOUND_INTERVAL_TICKS) {
            return;
        }
        lastTransferSoundTick = now;
        AllSoundEvents.SPOUTING.playOnServer(serverLevel, worldPosition, 0.4F,
                0.7F + serverLevel.getRandom().nextFloat() * 0.15F);
    }

    /** 统一归一化到 still 流体：Northstar 的燃料缓存以 still 流体为键。 */
    private static FluidStack normalize(FluidStack stack) {
        if (stack.isEmpty()) {
            return FluidStack.EMPTY;
        }
        Fluid still = FluidHelper.convertToStill(stack.getFluid());
        if (still == stack.getFluid()) {
            return stack;
        }
        return new FluidStack(still, stack.getAmount());
    }

    // ------------------------------------------------------------------ tick

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (appliedCapacity != IndustryConfig.bufferCapacity()) {
            appliedCapacity = IndustryConfig.bufferCapacity();
            tank.setCapacity(appliedCapacity);
        }

        if (++tickCounter % STATUS_INTERVAL_TICKS != 0) {
            return;
        }

        // 注册表可能在旧存档里没有本条记录（方块先于登记表写入），这里补一次。
        RefuelingDockRegistry.get(serverLevel.getServer())
                .ensure(GlobalPos.of(level.dimension(), worldPosition));

        sendStatusToViewers();
        // 护目镜读的是客户端方块实体，跟界面快照一起按同一个节拍推。
        syncGoggleSnapshot();
    }

    // ------------------------------------------------------------------ 状态快照

    public void sendStatusToViewers() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() == serverLevel
                    && player.containerMenu instanceof RefuelingDockMenu menu
                    && menu.pos().equals(worldPosition)) {
                sendStatus(player);
            }
        }
    }

    public void sendStatus(ServerPlayer player) {
        ShuttleStatusPayload.sendTo(player, status(player.level() instanceof ServerLevel serverLevel
                ? ShuttleRouteSavedData.get(serverLevel.getServer())
                : null));
    }

    public ShuttleStatusPayload status(@Nullable ShuttleRouteSavedData data) {
        RefuelingDockRegistry.DockRecord record = record();
        ShuttleRouteData route = data == null || record == null ? null : data.byId(record.routeId());
        ShuttleRuntime runtime = route == null ? null : ShuttleTickHandler.runtimeOf(route.routeId());

        boolean rocketPresent = false;
        int rocketStatus = -1;
        if (level instanceof ServerLevel serverLevel) {
            List<RocketContraptionEntity> rockets = NorthstarRocketAdapter.findLandedNear(
                    serverLevel, worldPosition, IndustryConfig.detectionRadius());
            rocketPresent = !rockets.isEmpty();
            if (!rockets.isEmpty()) {
                rocketStatus = rockets.get(0).getStatus().ordinal();
            }
        }

        String dimA = "";
        BlockPos posA = BlockPos.ZERO;
        String dimB = "";
        BlockPos posB = BlockPos.ZERO;
        if (route != null) {
            GlobalPos a = route.endpoint(ShuttleEndpointSide.A);
            if (a != null) {
                dimA = a.dimension().location().toString();
                posA = a.pos();
            }
            GlobalPos b = route.endpoint(ShuttleEndpointSide.B);
            if (b != null) {
                dimB = b.dimension().location().toString();
                posB = b.pos();
            }
        }

        FluidStack buffered = bufferedFluid();
        ShuttleEndpointSide side = record == null ? ShuttleEndpointSide.UNKNOWN : record.side();

        return new ShuttleStatusPayload(worldPosition, ShuttleStatusPayload.KIND_DOCK,
                route != null, route != null && route.enabled(),
                route == null || route.redstonePowered(),
                route != null && route.stopAfterReturn(),
                route == null ? ShuttleState.DISABLED : route.state(),
                route == null ? ShuttleError.NONE : route.error(),
                dimA, posA, dimB, posB,
                route == null ? 0 : route.dwellTicks(),
                route == null ? 0L : route.remainingDwellTicks(),
                route == null ? ShuttleRouteData.DEFAULT_RESERVE_PERCENT : route.reservePercent(),
                runtime == null ? 0 : runtime.currentMb,
                runtime == null ? 0 : runtime.targetMb,
                runtime == null ? 0 : runtime.requiredMb,
                runtime == null || runtime.fuel == null ? "" : runtime.fuel.builtInRegistryHolder().key().location().toString(),
                rocketPresent, record != null && record.routeId() != null, rocketStatus, side.ordinal(),
                buffered.getAmount(), bufferCapacity(),
                buffered.isEmpty() ? "" : buffered.getFluid().builtInRegistryHolder().key().location().toString(),
                record == null ? "" : record.alias(),
                false, ShuttleStatusPayload.NO_LOADING_PLATFORM, BlockPos.ZERO, false, false);
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Capacity", tank.getCapacity());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Capacity", Tag.TAG_INT)) {
            tank.setCapacity(Math.max(1, tag.getInt("Capacity")));
        }
        if (tag.contains("Tank", Tag.TAG_COMPOUND)) {
            tank.readFromNBT(registries, tag.getCompound("Tank"));
        }
        // 只出现在 block-entity 更新标签里的护目镜摘要（见 writeGoggleSnapshot）。
        if (tag.contains("GoggleSide")) {
            applyGoggleSnapshot(tag);
        }
    }
}
