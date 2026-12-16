package com.suwako.northstarplanetaddon.industry.entity;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 信使魂灵的防护罩实体（纯表现 + 跟随，无碰撞、无 AI、无伤害逻辑）。
 *
 * <p>模型 {@code geo/entity/messenger_shield.geo.json} 由 Blockbench 工程
 * {@code messenger_shield.bbmodel} 经 {@code tools/export-geckolib.mjs} 导出：
 * 7 层由下到上收窄的青蓝能量护板拼成立体球形罩（6/8/10/12 块各纬度环），
 * 叠加 7 道金色纬线与赤道宝石、顶底旋转光环与四芒星徽记，共 185 个立方体、5 根骨骼；
 * 动画 {@code spin} 让顶底光环反向旋转、护板轻微呼吸缩放。</p>
 *
 * <p>服务端在信使护罩展开时生成，每 tick 把位置同步到主人脚下并维持生命；
 * 主人死亡 / 失去护罩效果 / 护罩持续时间结束即 {@link #discard()}。
 * 渲染器负责把模型上移到玩家胸口高度（模型本身以 y=0 为护罩中心）。</p>
 */
public class MessengerShieldEntity extends Entity implements GeoEntity {

    public static final int DEFAULT_LIFETIME_TICKS = 70;

    private static final String TAG_OWNER = "OwnerUUID";
    private static final String TAG_LIFE = "ShieldLife";

    private static final ResourceLocation GEO_RESOURCE =
            IndustryModule.id("geo/entity/messenger_shield.geo.json");
    private static final ResourceLocation TEXTURE_RESOURCE =
            IndustryModule.id("textures/entity/messenger_shield.png");
    private static final ResourceLocation ANIMATION_RESOURCE =
            IndustryModule.id("animations/entity/messenger_shield.animation.json");

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID ownerUuid;
    private int lifeTicks = DEFAULT_LIFETIME_TICKS;

    public MessengerShieldEntity(EntityType<? extends MessengerShieldEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 服务端：为玩家创建一个跟随其脚下的护罩实体（尚未加入世界）。 */
    public static MessengerShieldEntity create(ServerLevel level, Player owner, int durationTicks) {
        MessengerShieldEntity shield = new MessengerShieldEntity(ModEntities.MESSENGER_SHIELD.get(), level);
        shield.ownerUuid = owner.getUUID();
        shield.lifeTicks = Math.max(1, durationTicks);
        shield.setPos(owner.getX(), owner.getY(), owner.getZ());
        return shield;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.level().isClientSide) {
            return;
        }
        if (this.ownerUuid == null || --this.lifeTicks <= 0) {
            this.discard();
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            this.discard();
            return;
        }
        Player owner = serverLevel.getPlayerByUUID(this.ownerUuid);
        if (owner == null || !owner.isAlive() || !owner.hasEffect(ModMobEffects.MESSENGER_SHIELD)) {
            this.discard();
            return;
        }
        this.setPos(owner.getX(), owner.getY(), owner.getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 主人 UUID 只在服务端使用（跟踪位置与寿命），无需同步给客户端
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.ownerUuid = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        this.lifeTicks = tag.getInt(TAG_LIFE);
        if (this.lifeTicks <= 0) {
            this.lifeTicks = DEFAULT_LIFETIME_TICKS;
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(TAG_OWNER, this.ownerUuid);
        }
        tag.putInt(TAG_LIFE, this.lifeTicks);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        return distanceSqr < 128.0D * 128.0D;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // 视觉外廓约 2.7×2.85×2.5 格：外扩保证玩家靠近时不被视锥剔除
        return this.getBoundingBox().inflate(2.0D, 2.5D, 2.0D);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "spin", 0, state -> {
            state.getController().setAnimation(RawAnimation.begin().thenLoop("spin"));
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animCache;
    }

    public static ResourceLocation geoResource() {
        return GEO_RESOURCE;
    }

    public static ResourceLocation textureResource() {
        return TEXTURE_RESOURCE;
    }

    public static ResourceLocation animationResource() {
        return ANIMATION_RESOURCE;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public int getLifeTicks() {
        return this.lifeTicks;
    }

    /** 供模型解析动画时自读兜底（GeckoLib 缓存在某些整合包环境扫不到本模组动画，见 GeckoSelfLoad）。 */
    public static Animation resolveAnimation(String name) {
        return GeckoSelfLoad.resolve(ANIMATION_RESOURCE, name);
    }
}
