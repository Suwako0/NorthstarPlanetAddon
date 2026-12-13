package com.suwako.northstarplanetaddon.moon.entity.ai;

import com.suwako.northstarplanetaddon.moon.entity.MoonRabbitEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.EnumSet;

/**
 * 月兔的两种"站定"姿态，做成真正的 Goal 而不是在 {@code tick()} 里直接叫停导航。
 * <p>
 * 旧实现每帧调 {@code getNavigation().stop()}，那是和移动类 Goal 抢方向盘：被打了还在
 * {@code PanicGoal} 里逃命的兔子会被按住，Tempt / Breed 也会被钉在原地。改成 Goal 之后，优先级
 * （Panic 1 &gt; 本 Goal 2）与位标记（MOVE / LOOK）由原版的选择器统一裁决，慌起来永远先跑。
 * <p>
 * 两种姿态：
 * <ul>
 *   <li>player nearby holds a golden carrot → the cute pose ({@link MoonRabbitEntity#beginGoldenCarrotPose()});</li>
 *   <li>a golden carrot was taken/fed → the eating pose, whose ticking and payout live on the entity.</li>
 * </ul>
 */
public final class MoonRabbitPoseGoal extends Goal {

    private final MoonRabbitEntity rabbit;
    private Player posePlayer;

    public MoonRabbitPoseGoal(MoonRabbitEntity rabbit) {
        this.rabbit = rabbit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.rabbit.isEatingGoldenCarrot()) {
            return true;
        }
        if (this.rabbit.isGoldenCarrotCuteActionActive()) {
            return true;
        }
        if (this.rabbit.isGoldenCarrotCooldownActive() || this.rabbit.isInWater() || this.rabbit.getTarget() != null) {
            return false;
        }
        this.posePlayer = this.findCarrotHolder();
        if (this.posePlayer == null) {
            return false;
        }
        this.rabbit.beginGoldenCarrotPose();
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.rabbit.isEatingGoldenCarrot() || this.rabbit.isGoldenCarrotCuteActionActive();
    }

    @Override
    public void start() {
        this.rabbit.getNavigation().stop();
    }

    @Override
    public void stop() {
        this.posePlayer = null;
        this.rabbit.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        // The eating countdown is owned by the entity (it must be persisted); the cute pose counts
        // down here because the goal is what keeps it alive.
        boolean eating = this.rabbit.isEatingGoldenCarrot();
        if (!eating) {
            this.rabbit.tickGoldenCarrotPose();
        }
        this.rabbit.getNavigation().stop();

        if (!eating && this.posePlayer != null && this.posePlayer.isAlive()) {
            this.rabbit.getLookControl().setLookAt(this.posePlayer, 30.0F, 30.0F);
        }
    }

    private Player findCarrotHolder() {
        double radiusSqr = MoonRabbitEntity.GOLDEN_CARROT_RADIUS * MoonRabbitEntity.GOLDEN_CARROT_RADIUS;
        return this.rabbit.level().getEntitiesOfClass(Player.class,
                        this.rabbit.getBoundingBox().inflate(MoonRabbitEntity.GOLDEN_CARROT_RADIUS),
                        player -> player.isAlive()
                                && this.rabbit.distanceToSqr(player) <= radiusSqr
                                && (player.getMainHandItem().is(Items.GOLDEN_CARROT)
                                || player.getOffhandItem().is(Items.GOLDEN_CARROT)))
                .stream()
                .findFirst()
                .orElse(null);
    }
}
