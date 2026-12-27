package com.suwako.northstarplanetaddon.venus.event;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.combat.ArmorSetBonus;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;

/**
 * 玩家侧规则：腐蚀累积（12.4 节）、云海掉出岛屿（9.2 节）、四套护甲被动（6.1 节）。
 *
 * <p>套装被动的落地方式（与草案的对应关系写在每个分支里）：</p>
 * <ul>
 *   <li>云行者 4 件：空中二段跳 —— 无自定义按键，改为「下落时按潜行获得一次上推」，3s 冷却；</li>
 *   <li>熔管重甲 4 件：站熔岩不受伤 —— 泡在熔岩里时每 8s 触发一次 3s 抗火；</li>
 *   <li>启明星战甲 2 件：露天/阳光下每 5s 回 1 点护盾（吸收伤害）；</li>
 *   <li>启明星战甲 4 件：每 30s 清 1 层腐蚀，并免疫「失明」（孢子云）。</li>
 * </ul>
 */
public final class PlayerEvents {

    public static final String CORROSION_KEY = "northstar_planet_addon:corrosion";
    private static final String JUMP_COOLDOWN_KEY = "phosphoros.armor.doubleJump";
    private static final String LAVA_COOLDOWN_KEY = "phosphoros.armor.lavaStep";
    private static final ResourceLocation VENUS = ResourceLocation.parse("northstar:venus");

    private static final int DOUBLE_JUMP_COOLDOWN = 60;
    private static final int LAVA_STEP_COOLDOWN = 160;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        tickArmorPassives(player);
        // 下潜缓降的落地清除：逐 tick 检查（tickVenusLayers 是 20 tick 一次的降频通道，
        // 放在那里会让 1200 tick 的计数变成 1200 秒）。
        tickDiveSlowFalling(player);
        tickCloudInterceptPopup(player);
        if (player.tickCount % 20 == 0) {
            tickCorrosion(player);
            tickVenusLayers(player);
        }
    }

    // ================================================================== 季风同步
    /**
     * 登录 / 跨维度时补发一次季风状态（WP-6.4）。
     *
     * <p>季风包是「开始 / 结束 / 每秒」广播的，中途加入的玩家在下一次广播前看不到状态；
     * 跨维度回金星同理。</p>
     */
    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            AcidMonsoonManager.syncTo(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(
            net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            AcidMonsoonManager.syncTo(serverPlayer);
        }
    }

    // ================================================================== 护甲被动
    private static void tickArmorPassives(Player player) {
        CompoundTag data = player.getPersistentData();

        // 云行者 4 件：下落中按潜行 → 二段跳（3s 冷却）
        if (ArmorSetBonus.cloudWalker(player) >= 4) {
            int cooldown = data.getInt(JUMP_COOLDOWN_KEY);
            if (cooldown > 0) {
                data.putInt(JUMP_COOLDOWN_KEY, cooldown - 1);
            } else if (player.isShiftKeyDown() && !player.onGround()
                    && player.getDeltaMovement().y < -0.1D) {
                player.setDeltaMovement(player.getDeltaMovement().x, 0.55D, player.getDeltaMovement().z);
                player.hasImpulse = true;
                // 服务端改速度必须补这两句：hurtMarked 才会发包，fallDistance 归零才不摔伤（WP-6.2）
                player.hurtMarked = true;
                player.fallDistance = 0.0F;
                data.putInt(JUMP_COOLDOWN_KEY, DOUBLE_JUMP_COOLDOWN);
                if (player.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(),
                            player.getZ(), 12, 0.3D, 0.1D, 0.3D, 0.02D);
                }
            }
        }

        // 熔管重甲 4 件：泡熔岩时 8s 触发一次 3s 抗火
        if (ArmorSetBonus.tubeHeavy(player) >= 4) {
            int cooldown = data.getInt(LAVA_COOLDOWN_KEY);
            if (cooldown > 0) {
                data.putInt(LAVA_COOLDOWN_KEY, cooldown - 1);
            } else if (player.getInBlockState().is(Blocks.LAVA)) {
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, false, false, true));
                data.putInt(LAVA_COOLDOWN_KEY, LAVA_STEP_COOLDOWN);
            }
        }

        // Curios modules (6.4): acid coating / air bag / filter
        // ACID_COATING 的「−60% 腐蚀累积」不在这里逐 tick 减 1（那是 −20/秒，比文案强 5 倍且与
        // 酸雨强度无关），改成在真正增加腐蚀的地方乘 0.4F，见 tickCorrosion。
        if (com.suwako.northstarplanetaddon.venus.item.ModuleItem.isCarrying(player, com.suwako.northstarplanetaddon.venus.registry.ModItems.AIR_BAG.get())
                && !player.onGround() && player.getDeltaMovement().y < -0.3D) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, false));
        }
        if (com.suwako.northstarplanetaddon.venus.item.ModuleItem.isCarrying(player, com.suwako.northstarplanetaddon.venus.registry.ModItems.FILTER.get())
                && player.hasEffect(MobEffects.BLINDNESS)) {
            player.removeEffect(MobEffects.BLINDNESS);
        }
        // Pressure rating (12.4): venus surface is 100 atm. Suits + module raise it.
        if (player.level().dimension().location().equals(VENUS)
                && com.suwako.northstarplanetaddon.venus.combat.ArmorSetBonus.pressureRating(player) < 100
                && player.tickCount % 400 == 0) {
            player.hurt(player.damageSources().generic(), 1.0F);
        }
        // 启明星 2 件：露天时每 5s 回 1 点护盾（上限 20）
        if (ArmorSetBonus.phosphoros(player) >= 2 && player.tickCount % 100 == 0
                && player.level().canSeeSky(player.blockPosition())
                && player.getAbsorptionAmount() < 20.0F) {
            player.setAbsorptionAmount(Math.min(20.0F, player.getAbsorptionAmount() + 1.0F));
        }

        // 启明星 4 件：每 30s 清 1 层腐蚀 + 免疫失明
        if (ArmorSetBonus.phosphoros(player) >= 4) {
            if (player.hasEffect(MobEffects.BLINDNESS)) {
                player.removeEffect(MobEffects.BLINDNESS);
            }
            if (player.tickCount % 600 == 0) {
                CompoundTag tag = player.getPersistentData();
                tag.putInt(CORROSION_KEY, Math.max(0, tag.getInt(CORROSION_KEY) - 20));
            }
        }
    }

    // ================================================================== 腐蚀
    /** 腐蚀的小数累加器：酸雨每 20 tick 只加 0.8 点（ACID_COATING 生效时），需要保留零头。 */
    private static final String CORROSION_ACCUM_KEY = "northstar_planet_addon:corrosion_accum";

    /** 酸雨：腐蚀 +2/s 并造成 1 点酸蚀伤害（走 {@code #northstar_planet_addon:acid} 标签）。 */
    private static void tickCorrosion(Player player) {
        // WP-9（9.2.3）：创造 / 旁观不参与腐蚀 —— 建图与观战时不该被酸雨扣血、也不该累积腐蚀。
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        int corrosion = data.getInt(CORROSION_KEY);
        boolean exposed = isAcidExposed(player);

        if (exposed) {
            // 酸蚀涂层（ACID_COATING）兑现 tooltip 的「腐蚀累积 −60%」
            boolean coated = com.suwako.northstarplanetaddon.venus.item.ModuleItem.isCarrying(
                    player, com.suwako.northstarplanetaddon.venus.registry.ModItems.ACID_COATING.get());
            float gain = 2.0F * (coated ? 0.4F : 1.0F);
            float accum = data.getFloat(CORROSION_ACCUM_KEY) + gain;
            int whole = (int) accum;
            if (whole > 0) {
                corrosion = Math.min(100, corrosion + whole);
                accum -= whole;
            }
            data.putFloat(CORROSION_ACCUM_KEY, accum);
            player.hurt(ModDamageSources.acid(player.level(), null), coated ? 0.6F : 1.0F);
        } else {
            corrosion = Math.max(0, corrosion - 1);
            data.putFloat(CORROSION_ACCUM_KEY, 0.0F);
        }

        data.putInt(CORROSION_KEY, corrosion);

        if (corrosion > 0) {
            int amplifier = Math.min(4, corrosion / 20);
            player.addEffect(new MobEffectInstance(ModEffects.CORROSION, 60, amplifier, false, false, true));
        }
    }

    // ================================================================== 云海 / 地表二层
    /** 穿云下潜的落点：地表列顶之上这么多格（相对高度，见 {@link VenusSafeLanding#surfaceArrivalY}）。 */
    private static final int SURFACE_DIVE_CLEARANCE = 50;
    /** 下潜缓降时长（tick，= 60 秒）；落地即清除，见 {@link #tickDiveSlowFalling}。 */
    private static final int SURFACE_DIVE_SLOW_FALL_TICKS = 1200;
    /** 从云海撤到地表的落点：只比列顶高 20 格，几秒内就能落地去坐火箭。 */
    private static final int SURFACE_RETREAT_CLEARANCE = 20;
    /** 地表升到这个高度即视为返航云海（乘骑玩家除外）。 */
    private static final int VENUS_ASCENT_Y = 310;
    /** 云海升到这个高度即视为「原路撤离」。 */
    private static final int CLOUD_ASCENT_Y = 300;
    /**
     * 撤离豁免（tick，= 10 秒）。
     *
     * <p>从云海撤离到地表后玩家需要时间登船，这段时间里「大气乱流保护」不再把他送回云海。</p>
     */
    private static final int EVACUATION_EXEMPT_TICKS = 200;

    /** 停泊载具（北极星火箭）所在的维度（{@link ResourceLocation} 字符串）。 */
    private static final String PARKED_DIM_KEY = "northstar_planet_addon:parked_dim";
    /** 停泊载具的坐标（{@link BlockPos#asLong()}）。 */
    private static final String PARKED_POS_KEY = "northstar_planet_addon:parked_pos";
    /** 撤离豁免的到期 {@code gameTime}。 */
    private static final String EVAC_EXEMPT_KEY = "northstar_planet_addon:evac_exempt_until";
    /** 本模组施加的下潜缓降剩余 tick（落地即清除，不留 1200 tick 的漂浮 buff）。 */
    private static final String DIVE_FALL_KEY = "northstar_planet_addon:dive_fall_ticks";
    /** 火箭/大气截留重定向至云海后的延迟大标题弹窗倒计时（避免切维度加载界面吞掉提示）。 */
    private static final String CLOUD_POPUP_TICKS_KEY = "northstar_planet_addon:cloud_intercept_popup_ticks";
    /** 1 = 尚未击败涅斐勒被大气截留；2 = 已解锁但未指定地表着陆坐标。 */
    private static final String CLOUD_POPUP_MODE_KEY = "northstar_planet_addon:cloud_intercept_popup_mode";
    private static final int CLOUD_POPUP_DELAY_TICKS = 25;

    /**
     * 金星「先云海、后地表」二层架构的通行判定（WP-6.4，WP-9 / 9.1.1 返工）。
     *
     * <ul>
     *   <li><b>乘坐载具（含北极星火箭）时一律不参与判定</b>：绝不把玩家从火箭里拽出来、
     *       也绝不把载具单独丢在 430°C 的地表上（旧实现把正在起飞的玩家丢回云海，金星永远离不开）；</li>
     *   <li><b>首次抵达截留</b>：还没击败涅斐勒的玩家徒步站在 {@code northstar:venus} 上就被
     *       「大气乱流保护」送进云海（落到安全岛面），并<b>记下他停泊载具的坐标</b>；</li>
     *   <li><b>向下穿云</b>：云海掉到 {@code CLOUD_VOID_Y} 以下 —— 已解锁且耐压 ≥100 atm 的
     *       玩家平滑下潜到地表（<b>优先落回自己停泊的火箭那一列</b>，这就是「带得回火箭」的兑现）；
     *       否则弹回最近的安全云石平台并给一次酸压警报；</li>
     *   <li><b>云海向上撤离</b>：送到 {@code northstar:venus} 的安全表面落点（<b>不再</b>丢进
     *       {@code northstar:venus_orbit} —— 那里 gravity 0、无地面、−270°C 纯真空，进去就是困死），
     *       并给 10 秒撤离豁免；没有金星地表时才退回重生点；</li>
     *   <li><b>地表向上返航</b>：地表升到 {@value #VENUS_ASCENT_Y} 即安全传回云海。</li>
     * </ul>
     *
     * <p>创造 / 旁观玩家不参与（否则建图时没法自由飞行）。</p>
     */
    private static void tickVenusLayers(Player player) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (player.isSpectator() || player.getAbilities().instabuild || player.isDeadOrDying()) {
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        boolean inClouds = dimension.equals(VenusModule.VENUS_CLOUDS);
        boolean onSurface = dimension.equals(AcidMonsoonManager.VENUS_SURFACE);
        if (!inClouds && !onSurface) {
            return;
        }

        // WP-9（9.1.1 第 1 条）：乘坐任何载具 / 火箭时绝不触发二层传送。
        // 乘骑时只顺手刷新「停泊载具坐标」，解锁后下潜才能落回同一列把火箭带回去。
        if (player.isPassenger()) {
            if (onSurface) {
                rememberParkedVehicle(player, player.getVehicle());
            }
            return;
        }

        VenusWorldState state = VenusWorldState.get(level);
        boolean unlocked = state.isNepheleDefeated();
        boolean pressureSafe = com.suwako.northstarplanetaddon.venus.combat.ArmorSetBonus.pressureRating(player) >= 100;

        if (inClouds) {
            // 云海向上撤离：回金星地表（而不是真空轨道），位置优先取停泊火箭那一列。
            if (player.getY() >= CLOUD_ASCENT_Y) {
                evacuateFromClouds(serverPlayer, level);
                return;
            }
            if (player.getY() >= PhosphorosConfig.CLOUD_VOID_Y.get()) {
                return;
            }
            ServerLevel surface = AcidMonsoonManager.surfaceLevel(level.getServer());
            if (unlocked && pressureSafe && surface != null) {
                // 已解锁且备好 100 atm 耐压：平滑下潜到地表，优先落在停泊火箭那一列。
                BlockPos parked = parkedVehiclePos(player);
                int x = parked != null ? parked.getX() : (int) Math.floor(player.getX());
                int z = parked != null ? parked.getZ() : (int) Math.floor(player.getZ());
                double y = VenusSafeLanding.surfaceArrivalY(surface, x, z, SURFACE_DIVE_CLEARANCE);
                VenusSafeLanding.teleportTo(serverPlayer, surface, x + 0.5D, y, z + 0.5D,
                        SURFACE_DIVE_SLOW_FALL_TICKS);
                markDiveSlowFalling(serverPlayer, SURFACE_DIVE_SLOW_FALL_TICKS);
                player.displayClientMessage(Component.translatable(parked != null
                                ? "message.northstar_planet_addon.cloud_dive_parked"
                                : "message.northstar_planet_addon.cloud_dive_unlocked")
                        .withStyle(ChatFormatting.AQUA), true);
                return;
            }
            // 未解锁 / 没耐压：弹回最近的安全云石岛面（没有就现造一座）
            BlockPos landing = VenusSafeLanding.findOrCreate(level, player.blockPosition());
            VenusSafeLanding.teleportWithin(level, serverPlayer, landing);
            player.hurt(ModDamageSources.acid(level, null),
                    (float) (player.getMaxHealth() * PhosphorosConfig.CLOUD_VOID_DAMAGE_RATIO.get() * 0.5D));
            player.displayClientMessage(Component.translatable(
                            "message.northstar_planet_addon.cloud_dive_blocked")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        // ------------------------------------------------------------ 地表层
        if (!unlocked) {
            // 首次抵达截留：徒步（非乘骑）站在地表就送进云海，落点安全、载具坐标已记下。
            // 旧实现只在 Y≥260 才截留，于是「乘火箭落地 → 走两步」的玩家再也进不了云海，
            // 同时整艘火箭被丢在 430°C 的地表上（WP-9 / 9.1.1 第 2 条）。
            if (hasEvacuationExemption(player)) {
                return;
            }
            ServerLevel clouds = AcidMonsoonManager.cloudsLevel(level.getServer());
            if (clouds != null) {
                BlockPos landing = VenusSafeLanding.findOrCreate(clouds,
                        new BlockPos((int) Math.floor(player.getX()), VenusSafeLanding.FALLBACK_Y,
                                (int) Math.floor(player.getZ())));
                VenusSafeLanding.teleportTo(serverPlayer, clouds, landing.getX() + 0.5D, landing.getY(),
                        landing.getZ() + 0.5D, 600);
                BlockPos parked = parkedVehiclePos(player);
                scheduleCloudInterceptPopup(serverPlayer, true, parked);
            }
            return;
        }

        if (player.getY() >= VENUS_ASCENT_Y) {
            ServerLevel clouds = AcidMonsoonManager.cloudsLevel(level.getServer());
            if (clouds != null) {
                BlockPos landing = VenusSafeLanding.findOrCreate(clouds,
                        new BlockPos((int) Math.floor(player.getX()), VenusSafeLanding.FALLBACK_Y,
                                (int) Math.floor(player.getZ())));
                VenusSafeLanding.teleportTo(serverPlayer, clouds, landing.getX() + 0.5D, landing.getY(),
                        landing.getZ() + 0.5D, 600);
                player.displayClientMessage(Component.translatable(
                                "message.northstar_planet_addon.venus_ascent")
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
    }

    /**
     * 云海向上撤离的落地处理（WP-9 / 9.1.1 第 3 条）。
     *
     * <p>旧实现把玩家传进 {@code northstar:venus_orbit}：Northstar 0.6.5 里那是
     * {@code gravity: 0.0}、没有地面、−270°C 的纯真空维度，徒步玩家进去就再也出不来。
     * 现在改成送回 {@code northstar:venus} 的安全表面落点（那里才能乘北极星火箭离星），
     * 位置优先取玩家自己停泊的火箭那一列，并给 10 秒撤离豁免防止立刻又被截留。</p>
     */
    private static void evacuateFromClouds(net.minecraft.server.level.ServerPlayer player, ServerLevel clouds) {
        ServerLevel surface = AcidMonsoonManager.surfaceLevel(clouds.getServer());
        if (surface != null) {
            BlockPos parked = parkedVehiclePos(player);
            int x = parked != null ? parked.getX() : (int) Math.floor(player.getX());
            int z = parked != null ? parked.getZ() : (int) Math.floor(player.getZ());
            double y = VenusSafeLanding.surfaceArrivalY(surface, x, z, SURFACE_RETREAT_CLEARANCE);
            VenusSafeLanding.teleportTo(player, surface, x + 0.5D, y, z + 0.5D, SURFACE_DIVE_SLOW_FALL_TICKS);
            markDiveSlowFalling(player, SURFACE_DIVE_SLOW_FALL_TICKS);
            grantEvacuationExemption(player);
            player.displayClientMessage(Component.translatable(parked != null
                            ? "message.northstar_planet_addon.cloud_ascent_parked"
                            : "message.northstar_planet_addon.cloud_ascent_surface")
                    .withStyle(ChatFormatting.AQUA), true);
            return;
        }

        // 没装金星地表维度：退回重生点（总比留在真空轨道里强）。
        ServerLevel target = clouds.getServer().getLevel(player.getRespawnDimension());
        BlockPos spawn = player.getRespawnPosition();
        if (target == null || spawn == null) {
            target = clouds.getServer().overworld();
            spawn = target.getSharedSpawnPos();
        }
        VenusSafeLanding.teleportTo(player, target, spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, 200);
        markDiveSlowFalling(player, 200);
        player.displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.cloud_ascent_spawn")
                .withStyle(ChatFormatting.AQUA), true);
    }

    // ------------------------------------------------------------------ 停泊载具 / 缓降 / 豁免

    /** 记下玩家正在乘坐的载具位置（只在金星地表记录，撤离/下潜时用它找回火箭）。 */
    private static void rememberParkedVehicle(Player player, @Nullable Entity vehicle) {
        if (vehicle == null || !player.level().dimension().location()
                .equals(AcidMonsoonManager.VENUS_SURFACE)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.putString(PARKED_DIM_KEY, AcidMonsoonManager.VENUS_SURFACE.toString());
        data.putLong(PARKED_POS_KEY, vehicle.blockPosition().asLong());
    }

    /** 玩家上次停泊在金星地表的载具坐标；没有、或不是金星地表就返回 {@code null}。 */
    @Nullable
    private static BlockPos parkedVehiclePos(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(PARKED_POS_KEY) || !data.contains(PARKED_DIM_KEY)) {
            return null;
        }
        if (!data.getString(PARKED_DIM_KEY).equals(AcidMonsoonManager.VENUS_SURFACE.toString())) {
            return null;
        }
        return BlockPos.of(data.getLong(PARKED_POS_KEY));
    }

    /** 记录本模组施加的下潜缓降，落地即清（见 {@link #tickDiveSlowFalling}）。 */
    private static void markDiveSlowFalling(Player player, int ticks) {
        player.getPersistentData().putInt(DIVE_FALL_KEY, ticks);
    }

    /** 下潜缓降的落地清除：没有这一段，玩家落地后还会顶着 60 秒的缓降 buff 漂着。 */
    private static void tickDiveSlowFalling(Player player) {
        CompoundTag data = player.getPersistentData();
        int ticks = data.getInt(DIVE_FALL_KEY);
        if (ticks <= 0) {
            return;
        }
        if (player.onGround() || ticks <= 1) {
            player.removeEffect(MobEffects.SLOW_FALLING);
            data.remove(DIVE_FALL_KEY);
            return;
        }
        data.putInt(DIVE_FALL_KEY, ticks - 1);
    }

    /**
     * 当火箭（或玩家）前往金星地表却被重定向至云海维度时，立即在聊天栏提示，
     * 并延迟约 1.25 秒在客户端加载完云海维度后弹出醒目的屏幕中央大标题 + 副标题提示。
     */
    public static void scheduleCloudInterceptPopup(net.minecraft.server.level.ServerPlayer player,
                                                   boolean lockedByNephele,
                                                   @Nullable BlockPos parkedSurfacePos) {
        Component chatMsg;
        if (parkedSurfacePos != null) {
            chatMsg = Component.translatable(
                    "message.northstar_planet_addon.cloud_intercept_parked",
                    Component.literal(parkedSurfacePos.toShortString()))
                    .withStyle(ChatFormatting.GOLD);
        } else {
            chatMsg = Component.translatable(lockedByNephele
                            ? "message.northstar_planet_addon.cloud_intercept.chat_locked"
                            : "message.northstar_planet_addon.cloud_intercept.chat_waypoint")
                    .withStyle(ChatFormatting.GOLD);
        }
        player.displayClientMessage(chatMsg, false);

        CompoundTag data = player.getPersistentData();
        data.putInt(CLOUD_POPUP_TICKS_KEY, CLOUD_POPUP_DELAY_TICKS);
        data.putInt(CLOUD_POPUP_MODE_KEY, lockedByNephele ? 1 : 2);
    }

    private static void tickCloudInterceptPopup(Player player) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return;
        }
        CompoundTag data = serverPlayer.getPersistentData();
        int ticks = data.getInt(CLOUD_POPUP_TICKS_KEY);
        if (ticks <= 0) {
            return;
        }
        if (ticks > 1) {
            data.putInt(CLOUD_POPUP_TICKS_KEY, ticks - 1);
            return;
        }
        int mode = data.getInt(CLOUD_POPUP_MODE_KEY);
        data.remove(CLOUD_POPUP_TICKS_KEY);
        data.remove(CLOUD_POPUP_MODE_KEY);

        boolean locked = mode != 2;
        Component title = Component.translatable(locked
                        ? "message.northstar_planet_addon.cloud_intercept.title"
                        : "message.northstar_planet_addon.cloud_intercept.title_waypoint")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component subtitle = Component.translatable(locked
                        ? "message.northstar_planet_addon.cloud_intercept.subtitle_locked"
                        : "message.northstar_planet_addon.cloud_intercept.subtitle_waypoint")
                .withStyle(ChatFormatting.YELLOW);

        if (serverPlayer.connection != null) {
            serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(
                    10, 90, 20));
            serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
            serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(subtitle));
        }
        serverPlayer.displayClientMessage(subtitle, true);
        serverPlayer.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 1.15F);
    }

    /** 撤离豁免：10 秒内不再被「大气乱流保护」送回云海。 */
    private static void grantEvacuationExemption(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        player.getPersistentData().putLong(EVAC_EXEMPT_KEY, level.getGameTime() + EVACUATION_EXEMPT_TICKS);
    }

    private static boolean hasEvacuationExemption(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        return player.getPersistentData().getLong(EVAC_EXEMPT_KEY) > level.getGameTime();
    }

    /**
     * 是否暴露在酸雨中。
     *
     * <p>WP-6.4：金星维度里 {@code level.isRainingAt} <b>恒为 false</b>（DerivedLevelData 代理主世界），
     * 所以这条判定原来从未成立过 —— 腐蚀系统在金星上是死代码。现在改读
     * {@link AcidMonsoonManager}（SavedData 权威）并要求露天。</p>
     */
    private static boolean isAcidExposed(Player player) {
        Level level = player.level();
        if (!AcidMonsoonManager.isAcidRaining(level)) {
            return false;
        }
        // 轨道应急庇护舱的庇护场：挡下酸雨腐蚀与酸蚀伤害
        if (OrbitalShelterField.protects(player, OrbitalShelterField.Protection.ACID_RAIN)) {
            return false;
        }
        return level.canSeeSky(player.blockPosition());
    }

    private PlayerEvents() {
    }
}
