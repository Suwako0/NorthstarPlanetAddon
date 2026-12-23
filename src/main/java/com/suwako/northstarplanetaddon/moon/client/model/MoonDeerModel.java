package com.suwako.northstarplanetaddon.moon.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.EasingType;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.loading.math.MathValue;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

import java.util.List;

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
        if (!deer.isAlive()) return;
        var motion = deer.motionState();
        float partial = state.getPartialTick();
        float weight = motion.weight(partial);
        boolean free = deer.getCombatAnimation() == NMACombatAnimation.IDLE
                && !deer.isStunned() && !deer.isPhaseInvulnerable() && !motion.inMelee();
        if (weight > 0) {
            float run = motion.gallop(partial);
            float phase = motion.phase(partial);
            // The second lerp attenuates the first. Preserve the desired walk/run ratio.
            float running = weight * run;
            boolean legsOnly = !free || deer.isWeakened();
            if (run < 1) blendStride(getAnimation(deer, "walk"), phase, (weight - running) / (1 - running), legsOnly);
            if (run > 0) blendStride(getAnimation(deer, "gallop"), phase, running, legsOnly);
        }

        var head = getAnimationProcessor().getBone("head");
        var neck = getAnimationProcessor().getBone("neck");
        if (head == null || neck == null) return;
        float yaw = motion.yaw(partial);
        neck.setRotY(neck.getRotY() + yaw * 0.45F);
        head.setRotY(head.getRotY() + yaw * 0.55F);
        head.setRotX(head.getRotX() + motion.pitch(partial));
        if (free && deer.hurtTime > 0) {
            float recoil = Mth.sin((deer.hurtTime - partial) * Mth.PI / 10);
            neck.setRotX(neck.getRotX() + 0.045F * recoil);
        }
    }

    // Both gaits use the same distance clock. During a cut or cast the upper body keeps
    // GeckoLib's attack pose while each planted leg can still complete its stride.
    void blendStride(Animation clip, float phase, float weight, boolean legsOnly) {
        if (clip == null) return;
        double tick = phase * clip.length();
        for (var track : clip.boneAnimations()) {
            String name = track.boneName();
            if (!name.startsWith("fore_") && !name.startsWith("hind_")) {
                if (legsOnly) continue;
                switch (name) {
                    case "body", "chest", "rump", "head", "neck", "throat" -> {}
                    default -> { continue; }
                }
            }
            var bone = getAnimationProcessor().getBone(name);
            if (bone == null) continue;
            var rotation = track.rotationKeyFrames();
            bone.setRotX(Mth.lerp(weight, bone.getRotX(), sample(rotation.xKeyframes(), tick)));
            bone.setRotY(Mth.lerp(weight, bone.getRotY(), sample(rotation.yKeyframes(), tick)));
            bone.setRotZ(Mth.lerp(weight, bone.getRotZ(), sample(rotation.zKeyframes(), tick)));
            if (name.equals("body")) {
                var position = track.positionKeyFrames();
                bone.setPosY(Mth.lerp(weight, bone.getPosY(), sample(position.yKeyframes(), tick)));
            }
        }
    }

    // GeckoLib has already converted the rig's constant keyframes to radians and ticks.
    private static float sample(List<Keyframe<MathValue>> frames, double tick) {
        for (var frame : frames) {
            if (tick < frame.length()) {
                return (float) EasingType.lerpWithOverride(new AnimationPoint(frame, tick, frame.length(),
                        frame.startValue().get(), frame.endValue().get()), null);
            }
            tick -= frame.length();
        }
        return frames.isEmpty() ? 0 : (float) frames.getLast().endValue().get();
    }
}
