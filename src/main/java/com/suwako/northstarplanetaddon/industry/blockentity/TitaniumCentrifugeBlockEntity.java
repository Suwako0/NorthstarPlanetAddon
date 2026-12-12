package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.ItemHelper;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.machine.CentrifugeStatus;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.recipe.CentrifugingRecipe;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModRecipes;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 钛离心机方块实体（需求 3.1.3 / 3.3.6）。
 *
 * <p>契约（PLAN §2.2）：</p>
 * <ul>
 *   <li>物品：输入槽 1 格 + 输出槽 1 格；</li>
 *   <li>流体：输出罐（{@code fill} 恒拒绝、{@code drain} 允许），容量来自
 *       {@link IndustryConfig#centrifugeFluidCapacity()}（需求固定 4000，可调）；</li>
 *   <li>转速：{@code Math.abs(getSpeed())}，<b>不设</b>最低转速门槛，也<b>不</b>按转速加速
 *       （需求 3.1.3「加工时间以 tick 为单位」，PLAN §1.3 明确不加转速门槛、需求 §5 禁止自创门槛）。</li>
 * </ul>
 *
 * <p>加工循环（全部服务端，客户端只通过 {@code sendData()} 看到状态）：</p>
 * <ol>
 *   <li>无动力 → {@link CentrifugeStatus#NO_POWER}，进度保留、不推进；</li>
 *   <li>输入槽按配方匹配（缓存 {@code lastRecipe}），且 {@code count >= inputCount}；</li>
 *   <li>真空配方必须 {@code VacuumApi.isVacuum} 成立，否则暂停并保留进度；</li>
 *   <li>流体罐 + 固体输出槽必须都能<b>完整</b>容纳本次产物，否则暂停、不消耗输入、不推进进度
 *       （需求 3.1.3 规则 6/7、4.3「输出缓存不足时不消耗输入、不丢失产物」）；</li>
 *   <li>每 tick {@code progress+1}，到 {@code processingTime} 时扣输入、灌流体、塞固体。</li>
 * </ol>
 */
public class TitaniumCentrifugeBlockEntity extends KineticBlockEntity implements IHaveGoggleInformation {

    /** 冷却液输出罐的初值；真正的容量在第一次服务端 tick 从配置读入（配置可能晚于 BE 构造）。 */
    private static final int DEFAULT_TANK_CAPACITY = 4000;

    /** 输入槽在组合 handler 里的下标（= 槽 0）。 */
    public static final int INPUT_SLOT = 0;

    private final ItemStackHandler inputInv = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sendData();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isValidInput(stack);
        }
    };

    /** 输出槽：外部只能抽，不能进（{@code isItemValid=false} 让漏斗/动力臂/玩家都塞不进来）。 */
    private final ItemStackHandler outputInv = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sendData();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };

    /**
     * 冷却液输出罐。
     *
     * <p>覆写 {@code onContentsChanged()}：{@code FluidTank} 默认只在内部改量时回调，而方块实体的
     * 存档/同步是<b>拉取式</b>的 —— 不在这里 {@code setChanged() + sendData()}，
     * 抽液后（管道抽走月华萃取液）既不会写盘也不会同步给客户端，
     * 表现就是「罐里看着还是满的」和「重启后液体回滚」。</p>
     */
    private final FluidTank outputTank = new FluidTank(DEFAULT_TANK_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            sendData();
        }
    };

    /**
     * 对外能力：槽 0 输入槽（可插、<b>不可被外部抽出</b>），槽 1 输出槽（只可抽）。
     *
     * <p>覆写 {@code extractItem} 挡住漏斗 / 动力臂 / 管道从输入槽把待加工原料抽走；
     * 插入配方原料仍允许，玩家在 GUI 里仍可手动取回输入。产物只从输出槽走。</p>
     */
    private final IItemHandler combinedInv = new CombinedInvWrapper(inputInv, outputInv) {
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == INPUT_SLOT ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }
    };

    private int progress;
    private int processingTime;
    private CentrifugeStatus status = CentrifugeStatus.IDLE;
    private boolean hasRecipe;
    private boolean requiresVacuum;
    private boolean capacityApplied;

    /**
     * 上一次匹配到的配方的<b>注册名</b>。
     *
     * <p>不能缓存 {@code CentrifugingRecipe} 实例：{@code /reload}（以及数据包重载）会整批重建
     * {@code RecipeManager}，旧实例从此脱离管理器，{@code matches()} 仍然能通过、
     * 但它的产物/时间已经和当前数据包不一致了（改了配方却不生效）。
     * 缓存 id、每 tick 按 id 从当前管理器取回，天然兼容重载。</p>
     */
    @Nullable
    private ResourceLocation lastRecipeId;

    /** 对外暴露的流体能力：只出不进（管道可以抽走月华萃取液，灌不进来）。 */
    private final IFluidHandler fluidHandler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return outputTank.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return outputTank.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return outputTank.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return outputTank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return outputTank.drain(maxDrain, action);
        }
    };

    public TitaniumCentrifugeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TITANIUM_CENTRIFUGE.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
    }

    // ------------------------------------------------------------------ tick

    /** IBE 的默认 ticker（SmartBlockEntityTicker）走这里；服务端每 tick 再转发给 {@link #serverTick()}。 */
    @Override
    public void tick() {
        super.tick();
        if (level != null && !level.isClientSide) {
            serverTick();
        }
    }

    /** 服务端每 tick 调用（由 {@link #tick()} 转发）。 */
    public void serverTick() {
        if (level == null || level.isClientSide) {
            return;
        }
        applyConfiguredCapacity();

        ItemStack inputStack = inputInv.getStackInSlot(0);
        CentrifugingRecipe recipe = inputStack.isEmpty() ? null : findRecipe(inputStack);
        boolean hasRecipeNow = recipe != null
                && inputStack.getCount() >= Math.max(1, recipe.inputCount());
        boolean requiresVacuumNow = hasRecipeNow && recipe.requiresVacuum();
        CentrifugeStatus next;

        if (!hasRecipeNow) {
            // 输入空 / 没有配方 / 数量不够：进度归零（不是「缓存不足暂停」那种可保留的暂停）。
            progress = 0;
            if (processingTime != 0) {
                processingTime = 0;
            }
            next = CentrifugeStatus.IDLE;
        } else {
            int time = Math.max(1, recipe.processingTime());
            if (time != processingTime) {
                // 换了配方（不同加工时间）→ 进度重新算。
                processingTime = time;
                progress = Math.min(progress, time - 1);
            }
            if (Math.abs(getSpeed()) <= 0.001F) {
                // 需求 3.1.3 规则 1：没有动力就停，进度保留。
                next = CentrifugeStatus.NO_POWER;
            } else if (requiresVacuumNow && !VacuumApi.isVacuumAround(level, worldPosition)) {
                // 需求 4.3「加工过程中离开真空环境…不得错误完成真空配方」：暂停，进度保留。
                next = CentrifugeStatus.PAUSED_NO_VACUUM;
            } else if (!canFitOutputs(recipe)) {
                // 规则 6/7：装不下就暂停，不消耗输入、不产生部分产物、不推进进度。
                next = CentrifugeStatus.OUTPUT_FULL;
            } else {
                next = requiresVacuumNow ? CentrifugeStatus.RUNNING_VACUUM : CentrifugeStatus.RUNNING;
                progress++;
                if (progress >= processingTime) {
                    produce(recipe);
                    progress = 0;
                }
            }
        }
        updateStatus(next, hasRecipeNow, requiresVacuumNow);
    }

    /** 配置里的罐容量在第一次 tick 才读（{@code ModConfig} 可能晚于 BE 字段初始化）。 */
    private void applyConfiguredCapacity() {
        if (capacityApplied) {
            return;
        }
        capacityApplied = true;
        int capacity = IndustryConfig.centrifugeFluidCapacity();
        if (capacity > 0 && capacity != outputTank.getCapacity()) {
            outputTank.setCapacity(capacity);
        }
    }

    // ------------------------------------------------------------------ 配方

    /**
     * 找输入对应的离心配方。
     *
     * <p>先按上次命中的<b>配方 id</b>从当前 {@code RecipeManager} 取回（兼容 {@code /reload}），
     * 不命中再全量遍历 {@code getAllRecipesFor}（离心配方数量很少，且只在换输入时走这条路）。</p>
     */
    private CentrifugingRecipe findRecipe(ItemStack stack) {
        if (stack.isEmpty() || level == null) {
            return null;
        }
        SingleRecipeInput input = new SingleRecipeInput(stack);
        if (lastRecipeId != null) {
            RecipeHolder<?> cached = level.getRecipeManager().byKey(lastRecipeId).orElse(null);
            if (cached != null && cached.value() instanceof CentrifugingRecipe recipe
                    && recipe.matches(input, level)) {
                return recipe;
            }
        }
        for (RecipeHolder<CentrifugingRecipe> holder
                : level.getRecipeManager().getAllRecipesFor(ModRecipes.CENTRIFUGING_TYPE.get())) {
            CentrifugingRecipe recipe = holder.value();
            if (recipe.matches(input, level)) {
                lastRecipeId = holder.id();
                return recipe;
            }
        }
        lastRecipeId = null;
        return null;
    }

    /**
     * 输入槽只接受「有离心配方」的物品（需求 3.1.3：输入物品后按对应离心配方加工）。
     *
     * <p><b>客户端也要真的查配方</b>（WP-7.1）：客户端有自己的 {@code RecipeManager}
     * （{@code ClientLevel#getRecipeManager} 就是同步下来的那一份），原来在客户端直接
     * {@code return true} 会让 Shift-Click 在客户端先塞进输入槽、再由服务端拒绝，
     * 表现就是物品塞进去又瞬间弹回背包。两边用同一套判定，抖动消失。</p>
     */
    private boolean isValidInput(ItemStack stack) {
        if (stack.isEmpty() || level == null) {
            return false;
        }
        return findRecipe(stack) != null;
    }

    /**
     * 输出缓存预检：<b>本次完整产物</b>必须全塞得下。
     *
     * <p>流体用 {@code fill(SIMULATE)} 看能不能全接纳；固体走 {@link #canFitItemOutput}
     * （不能用 {@code insertItem(SIMULATE)}，见该方法的说明）。任一不满足就整次暂停（不做部分产出）。</p>
     */
    private boolean canFitOutputs(CentrifugingRecipe recipe) {
        FluidStack fluid = recipe.fluidOutput();
        if (!fluid.isEmpty() && outputTank.fill(fluid.copy(), IFluidHandler.FluidAction.SIMULATE) < fluid.getAmount()) {
            return false;
        }
        ItemStack item = recipe.itemOutput();
        if (!canFitItemOutput(item)) {
            return false;
        }
        return true;
    }

    /**
     * 输出槽能否容纳这份固体产物。
     *
     * <p><b>不能</b>用 {@code outputInv.insertItem(...)} 来预检：输出槽的 {@code isItemValid} 恒为
     * false（专为挡住漏斗 / 动力臂 / 玩家的外部插入），而 {@code ItemStackHandler#insertItem}
     * 会先查 {@code isItemValid} 再插入，于是内部预检会永远失败、机器卡死在「输出缓存已满」。
     * 这里按槽位实际内容判断，内部写入走 {@link #insertItemOutput}（{@code setStackInSlot} 绕过该门禁）。</p>
     */
    private boolean canFitItemOutput(ItemStack item) {
        if (item.isEmpty()) {
            return true;
        }
        ItemStack inSlot = outputInv.getStackInSlot(0);
        int limit = Math.min(item.getMaxStackSize(), outputInv.getSlotLimit(0));
        if (inSlot.isEmpty()) {
            return item.getCount() <= limit;
        }
        if (!ItemStack.isSameItemSameComponents(inSlot, item)) {
            return false;
        }
        return inSlot.getCount() + item.getCount() <= limit;
    }

    /** 内部写入输出槽（绕过 {@code isItemValid=false} 的外部插入门禁）。 */
    private void insertItemOutput(ItemStack item) {
        if (item.isEmpty()) {
            return;
        }
        ItemStack inSlot = outputInv.getStackInSlot(0);
        if (inSlot.isEmpty()) {
            outputInv.setStackInSlot(0, item.copy());
            return;
        }
        ItemStack grown = inSlot.copy();
        grown.grow(item.getCount());
        outputInv.setStackInSlot(0, grown);
    }

    /** 完成一次加工：扣输入 → 灌流体 → 塞固体。调用前 {@link #canFitOutputs} 已保证能容纳。 */
    private void produce(CentrifugingRecipe recipe) {
        ItemStack inputStack = inputInv.getStackInSlot(0).copy();
        inputStack.shrink(Math.max(1, recipe.inputCount()));
        inputInv.setStackInSlot(0, inputStack);

        FluidStack fluid = recipe.fluidOutput();
        if (!fluid.isEmpty()) {
            outputTank.fill(fluid.copy(), IFluidHandler.FluidAction.EXECUTE);
        }
        insertItemOutput(recipe.itemOutput());
        setChanged();
        sendData();
    }

    /** 状态 / 配方标记只在真的变化时才 {@code setChanged()+sendData()}（避免每 tick 广播整台机器）。 */
    private void updateStatus(CentrifugeStatus next, boolean hasRecipeNow, boolean requiresVacuumNow) {
        boolean dirty = false;
        if (this.status != next) {
            this.status = next;
            dirty = true;
        }
        if (this.hasRecipe != hasRecipeNow) {
            this.hasRecipe = hasRecipeNow;
            dirty = true;
        }
        if (this.requiresVacuum != requiresVacuumNow) {
            this.requiresVacuum = requiresVacuumNow;
            dirty = true;
        }
        if (dirty) {
            setChanged();
            sendData();
        }
    }

    // ------------------------------------------------------------------ 能力

    /** 物品能力：输入槽可插（只收有配方的物品）、外部不可抽；输出槽只能抽。 */
    public IItemHandler itemHandler() {
        return combinedInv;
    }

    /** 流体能力：{@code fill} 恒 0，{@code drain} 走输出罐。 */
    public IFluidHandler fluidHandler() {
        return fluidHandler;
    }

    public ItemStackHandler inputInv() {
        return inputInv;
    }

    public ItemStackHandler outputInv() {
        return outputInv;
    }

    public FluidTank outputTank() {
        return outputTank;
    }

    public int progress() {
        return progress;
    }

    public int processingTime() {
        return processingTime;
    }

    public CentrifugeStatus status() {
        return status;
    }

    /**
     * 工程师护目镜信息：状态 / 进度 / 输出罐。真空配方在不在真空里工作也能直接看出来，
     * 不用为了「为什么不动」专门开一次界面。
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.titanium_centrifuge");
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.machine.status",
                net.minecraft.network.chat.Component.translatable(status.translationKey()));
        if (processingTime > 0) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.machine.progress",
                    Math.round(Math.min(1.0F, progress / (float) processingTime) * 100.0F));
        }
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.centrifuge.tank",
                outputTank.getFluidAmount(), outputTank.getCapacity());
        if (requiresVacuum) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.centrifuge.vacuum_recipe");
        }
        return true;
    }

    public boolean hasRecipe() {
        return hasRecipe;
    }

    public boolean requiresVacuumRecipe() {
        return requiresVacuum;
    }

    /** 方块被拆 / 被替换：把输入与输出都丢出来，避免内部缓存消失（需求 3.1.3 规则 9）。 */
    @Override
    public void destroy() {
        super.destroy();
        if (level == null || level.isClientSide) {
            return;
        }
        ItemHelper.dropContents(level, worldPosition, inputInv);
        ItemHelper.dropContents(level, worldPosition, outputInv);
    }

    // ------------------------------------------------------------------ 存档 / 同步

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Input", inputInv.serializeNBT(registries));
        tag.put("Output", outputInv.serializeNBT(registries));
        tag.put("Tank", outputTank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Progress", progress);
        tag.putInt("ProcessingTime", processingTime);
        tag.putInt("Status", status.ordinal());
        tag.putBoolean("HasRecipe", hasRecipe);
        tag.putBoolean("RequiresVacuum", requiresVacuum);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.contains("Input")) {
            inputInv.deserializeNBT(registries, tag.getCompound("Input"));
        }
        if (tag.contains("Output")) {
            outputInv.deserializeNBT(registries, tag.getCompound("Output"));
        }
        if (tag.contains("Tank")) {
            outputTank.readFromNBT(registries, tag.getCompound("Tank"));
        }
        if (tag.contains("Progress")) {
            progress = tag.getInt("Progress");
        }
        if (tag.contains("ProcessingTime")) {
            processingTime = tag.getInt("ProcessingTime");
        }
        if (tag.contains("Status")) {
            status = CentrifugeStatus.byOrdinal(tag.getInt("Status"));
        }
        if (tag.contains("HasRecipe")) {
            hasRecipe = tag.getBoolean("HasRecipe");
        }
        if (tag.contains("RequiresVacuum")) {
            requiresVacuum = tag.getBoolean("RequiresVacuum");
        }
    }
}
