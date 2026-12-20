package com.suwako.northstarplanetaddon.moon.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

public final class MoonDeerModel extends DefaultedEntityGeoModel<MoonDeerEntity> {
    public MoonDeerModel() {
        super(ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "moon_deer"), false);
    }

    @Override
    public Animation getAnimation(MoonDeerEntity deer, String name) {
        return GeckoSelfLoad.resolve(getAnimationResource(deer), name);
    }

    @Override
    public void setCustomAnimations(MoonDeerEntity deer, long id, AnimationState<MoonDeerEntity> state) {
        var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (look == null || !deer.isAlive()) return;
        var head = getAnimationProcessor().getBone("head");
        var neck = getAnimationProcessor().getBone("neck");
        if (head == null || neck == null) return;
        if (deer.getCombatAnimation() == NMACombatAnimation.IDLE && !deer.isStunned()) {
            float yaw = Mth.clamp(look.netHeadYaw(), -48, 48) * Mth.DEG_TO_RAD;
            neck.setRotY(neck.getRotY() + yaw * 0.32F);
            head.setRotY(head.getRotY() + yaw * 0.68F);
            head.setRotX(head.getRotX() + Mth.clamp(look.headPitch(), -30, 30) * Mth.DEG_TO_RAD * 0.62F);
        }
        if (deer.hurtTime > 0) {
            float recoil = (deer.hurtTime - state.getPartialTick()) / 10F;
            head.setRotZ(head.getRotZ() + 0.14F * recoil * Mth.sin(recoil * 9));
            neck.setRotX(neck.getRotX() + 0.18F * recoil);
        }
    }
}
