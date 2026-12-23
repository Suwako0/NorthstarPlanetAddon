package com.suwako.northstarplanetaddon;

import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/** Keep one-shot poses on the server's windup clock, even when tracking starts mid-skill. */
public final class BossActionController<T extends LivingEntity & GeoEntity & BossActionController.Timed>
        extends AnimationController<T> {
    public interface Timed {
        long actionStart();
        int actionDuration();
    }

    private float partial;

    public BossActionController(T boss, AnimationStateHandler<T> handler) {
        super(boss, "main", 2, handler);
    }

    @Override
    public void process(GeoModel<T> model, AnimationState<T> state, Map<String, GeoBone> bones,
                        Map<String, BoneSnapshot> snapshots, double tick, boolean crashOnMissingBone) {
        partial = state.getPartialTick();
        super.process(model, state, bones, snapshots, tick, crashOnMissingBone);
    }

    @Override
    protected double adjustTick(double tick) {
        double local = super.adjustTick(tick);
        if (getAnimationState() != State.RUNNING || getCurrentAnimation() == null
                || animatable.isDeadOrDying() || animatable.actionDuration() <= 0) return local;
        var clip = getCurrentAnimation().animation();
        if (clip.loopType() == Animation.LoopType.LOOP) return local;
        double age = animatable.level().getGameTime() - animatable.actionStart() + partial;
        // Keep the last pose until the server clears the action. Nova windup is configurable.
        return clip.length() * Math.clamp(age / animatable.actionDuration(), 0.0, 0.999999);
    }
}
