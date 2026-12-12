package com.suwako.northstarplanetaddon.venus.event;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.combat.ArmorSetBonus;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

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
    /** 穿云下潜后落在地表的高度。 */
    private static final int SURFACE_ARRIVAL_Y = 250;
    /** 未解锁时，地表在这个高度以上视为「大气层截留」（乘火箭抵达会先落进云海）。 */
    private static final int CLOUD_INTERCEPT_Y = 260;
    /** 地表升到这个高度即视为返航云海。 */
    private static final int VENUS_ASCENT_Y = 310;
    /** 云海升到这个高度即视为「原路撤离」（回轨道或回地表）。 */
    private static final int CLOUD_ASCENT_Y = 300;
    /** 从云海撤到地表时的期望高度（低于截留线，避免立刻又被弹回云海）。 */
    private static final int SURFACE_RETREAT_Y = 200;
    /** 金星轨道维度（Northstar 提供；没有就退回地表）。 */
    private static final ResourceKey<Level> ORBIT_KEY =
            ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    ResourceLocation.fromNamespaceAndPath("northstar", "venus_orbit"));

    /**
     * 金星「先云海、后地表」二层架构的通行判定（WP-6.4）。
     *
     * <ul>
     *   <li><b>首次抵达截留</b>：还没击败涅斐勒的玩家在 {@code northstar:venus} 高于
     *       {@value #CLOUD_INTERCEPT_Y} 时被引导进云海，落到安全岛面；</li>
     *   <li><b>向下穿云</b>：云海掉到 {@code CLOUD_VOID_Y} 以下 —— 已解锁且耐压 ≥100 atm 的
     *       玩家平滑下潜到地表；否则弹回最近的安全云石平台并给一次酸压警报；</li>
     *   <li><b>向上返航</b>：地表升到 {@value #VENUS_ASCENT_Y} 即安全传回云海。</li>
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
        if (player.isSpectator() || player.getAbilities().instabuild) {
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        boolean inClouds = dimension.equals(VenusModule.VENUS_CLOUDS);
        boolean onSurface = dimension.equals(AcidMonsoonManager.VENUS_SURFACE);
        if (!inClouds && !onSurface) {
            return;
        }
        VenusWorldState state = VenusWorldState.get(level);
        boolean unlocked = state.isNepheleDefeated();
        boolean pressureSafe = com.suwako.northstarplanetaddon.venus.combat.ArmorSetBonus.pressureRating(player) >= 100;

        if (inClouds) {
            // 向上返航（WP-6.4 的「原路撤离」）：云海升到高空即可离开，避免前期被困云海。
            // 优先送回轨道维度，没有轨道维度就落回金星地表（那里才是 Northstar 认可的起飞维度）。
            if (player.getY() >= CLOUD_ASCENT_Y) {
                ServerLevel orbit = level.getServer().getLevel(ORBIT_KEY);
                if (orbit != null) {
                    VenusSafeLanding.teleportTo(serverPlayer, orbit, player.getX(), 220.0D, player.getZ(), 200);
                    player.displayClientMessage(Component.translatable(
                                    "message.northstar_planet_addon.cloud_ascent_orbit")
                            .withStyle(ChatFormatting.AQUA), true);
                    return;
                }
                ServerLevel surface = AcidMonsoonManager.surfaceLevel(level.getServer());
                if (surface != null) {
                    double y = VenusSafeLanding.surfaceArrivalY(surface, (int) Math.floor(player.getX()),
                            (int) Math.floor(player.getZ()), SURFACE_RETREAT_Y);
                    VenusSafeLanding.teleportTo(serverPlayer, surface, player.getX(), y, player.getZ(), 400);
                    player.displayClientMessage(Component.translatable(
                                    "message.northstar_planet_addon.cloud_ascent_surface")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return;
            }
            if (player.getY() >= PhosphorosConfig.CLOUD_VOID_Y.get()) {
                return;
            }
            ServerLevel surface = AcidMonsoonManager.surfaceLevel(level.getServer());
            if (unlocked && pressureSafe && surface != null) {
                // 已解锁且备好 100 atm 耐压：平滑下潜到地表
                double x = player.getX();
                double z = player.getZ();
                double y = VenusSafeLanding.surfaceArrivalY(surface, (int) Math.floor(x), (int) Math.floor(z),
                        SURFACE_ARRIVAL_Y);
                VenusSafeLanding.teleportTo(serverPlayer, surface, x, y, z, 600);
                player.displayClientMessage(Component.translatable(
                                "message.northstar_planet_addon.cloud_dive_unlocked")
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

        if (!unlocked && player.getY() >= CLOUD_INTERCEPT_Y) {
            ServerLevel clouds = AcidMonsoonManager.cloudsLevel(level.getServer());
            if (clouds != null) {
                BlockPos landing = VenusSafeLanding.findOrCreate(clouds,
                        new BlockPos((int) Math.floor(player.getX()), VenusSafeLanding.FALLBACK_Y,
                                (int) Math.floor(player.getZ())));
                VenusSafeLanding.teleportTo(serverPlayer, clouds, landing.getX() + 0.5D, landing.getY(),
                        landing.getZ() + 0.5D, 600);
                player.displayClientMessage(Component.translatable(
                                "message.northstar_planet_addon.cloud_intercept")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return;
        }

        if (unlocked && player.getY() >= VENUS_ASCENT_Y) {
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
        return level.canSeeSky(player.blockPosition());
    }

    private PlayerEvents() {
    }
}
