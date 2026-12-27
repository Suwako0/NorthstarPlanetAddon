package com.suwako.northstarplanetaddon.industry.mixin;

import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.lightning.northstar.contraption.rocket.RocketDestination;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.event.PlayerEvents;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 金星二层架构的火箭截留与云海停机坪保底：
 * <ul>
 *   <li>当火箭从非云海维度直接定位金星地表（{@code northstar:venus}）时，
 *       如果尚未击败云鲸涅斐勒，或没有指向金星地表的具体信标坐标（即直接定位行星地表），
 *       则将火箭与乘客一并重定向至云海维度（{@code northstar_planet_addon:venus_clouds}），
 *       并在维度切换完成后向乘客弹出醒目的标题与聊天提示；</li>
 *   <li>任何火箭进入云海维度时，都在其落点正下方保证存在可降落的云石停机坪，避免火箭坠入虚空。</li>
 * </ul>
 */
@Mixin(RocketContraptionEntity.class)
public abstract class RocketContraptionEntityMixin {

    /** 0 = 未重定向；1 = 尚未击败涅斐勒被大气截留；2 = 未指定地表着陆坐标。 */
    @Unique
    private int northstarPlanetAddon$redirectMode;

    @ModifyVariable(method = "changeDimension", at = @At("HEAD"), argsOnly = true)
    private DimensionTransition northstarPlanetAddon$redirectVenusToClouds(DimensionTransition transition) {
        this.northstarPlanetAddon$redirectMode = 0;
        if (transition == null || transition.newLevel() == null) {
            return transition;
        }
        RocketContraptionEntity self = (RocketContraptionEntity) (Object) this;
        ServerLevel targetLevel = transition.newLevel();

        if (targetLevel.dimension().equals(AcidMonsoonManager.VENUS_SURFACE_KEY)
                && !self.level().dimension().equals(AcidMonsoonManager.VENUS_CLOUDS_KEY)) {
            RocketContraption contraption = self.getContraption();
            boolean hasWaypoint = contraption != null
                    && contraption.destination != null
                    && contraption.destination.pos() != null;
            boolean unlocked = VenusWorldState.get(targetLevel).isNepheleDefeated();
            if (!unlocked || !hasWaypoint) {
                ServerLevel clouds = AcidMonsoonManager.cloudsLevel(targetLevel.getServer());
                if (clouds != null) {
                    if (contraption != null) {
                        contraption.destination = new RocketDestination(VenusModule.VENUS_CLOUDS, null, null);
                    }
                    Vec3 pos = transition.pos();
                    int landX = Mth.floor(pos.x);
                    int landZ = Mth.floor(pos.z);
                    VenusSafeLanding.ensureRocketLandingPad(clouds, landX, landZ);
                    double arrivalY = Math.max(pos.y, clouds.getMaxBuildHeight() + 100.0D);
                    Vec3 newPos = new Vec3(pos.x, arrivalY, pos.z);
                    this.northstarPlanetAddon$redirectMode = unlocked ? 2 : 1;
                    return new DimensionTransition(clouds, newPos, transition.speed(),
                            transition.yRot(), transition.xRot(), transition.postDimensionTransition());
                }
            }
        } else if (targetLevel.dimension().equals(AcidMonsoonManager.VENUS_CLOUDS_KEY)) {
            Vec3 pos = transition.pos();
            VenusSafeLanding.ensureRocketLandingPad(targetLevel, Mth.floor(pos.x), Mth.floor(pos.z));
        }

        return transition;
    }

    @Inject(method = "changeDimension", at = @At("RETURN"))
    private void northstarPlanetAddon$notifyCloudRedirect(DimensionTransition transition,
                                                          CallbackInfoReturnable<Entity> cir) {
        int mode = this.northstarPlanetAddon$redirectMode;
        if (mode == 0) {
            return;
        }
        this.northstarPlanetAddon$redirectMode = 0;
        boolean lockedByNephele = (mode == 1);
        Entity arrived = cir.getReturnValue();
        Set<UUID> notified = new HashSet<>();
        if (arrived instanceof RocketContraptionEntity arrivedRocket) {
            for (Entity passenger : arrivedRocket.getPassengers()) {
                if (passenger instanceof ServerPlayer player && notified.add(player.getUUID())) {
                    PlayerEvents.scheduleCloudInterceptPopup(player, lockedByNephele, null);
                }
            }
            Player controller = arrivedRocket.getControllingPlayerInstance();
            if (controller instanceof ServerPlayer player && notified.add(player.getUUID())) {
                PlayerEvents.scheduleCloudInterceptPopup(player, lockedByNephele, null);
            }
        }
    }
}
