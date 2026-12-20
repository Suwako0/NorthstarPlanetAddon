package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

public final class SulfurCloneRenderer extends HumanoidMobRenderer<SulfurCloneEntity, PlayerModel<SulfurCloneEntity>> {
    private final PlayerModel<SulfurCloneEntity> wide, slim;

    public SulfurCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new CastingModel(context.bakeLayer(ModelLayers.PLAYER), false), .5f);
        wide = model;
        slim = new CastingModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    private PlayerSkin skin(SulfurCloneEntity clone) {
        return clone.owner() instanceof AbstractClientPlayer player
                ? player.getSkin() : DefaultPlayerSkin.get(clone.getUUID());
    }

    @Override
    public ResourceLocation getTextureLocation(SulfurCloneEntity clone) {
        return skin(clone).texture();
    }

    @Override
    public void render(SulfurCloneEntity clone, float yaw, float partial, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        model = skin(clone).model() == PlayerSkin.Model.SLIM ? slim : wide;
        model.setAllVisible(true);
        model.rightArmPose = model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        var player = clone.owner();
        if (player != null) {
            model.hat.visible = player.isModelPartShown(PlayerModelPart.HAT);
            model.jacket.visible = player.isModelPartShown(PlayerModelPart.JACKET);
            model.leftPants.visible = player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
            model.rightPants.visible = player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
            model.leftSleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
            model.rightSleeve.visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        }
        // Tint every layer locally, including armor and held items, without touching global shader state.
        super.render(clone, yaw, partial, poses, type -> new SulfurTint(buffers.getBuffer(type)), light);
    }

    private static final class CastingModel extends PlayerModel<SulfurCloneEntity> {
        CastingModel(net.minecraft.client.model.geom.ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(SulfurCloneEntity clone, float walk, float speed, float age, float yaw, float pitch) {
            super.setupAnim(clone, walk, speed, age, yaw, pitch);
            long release = clone.castRelease();
            if (release == 0) return;
            float t = (clone.level().getGameTime() - Math.abs(release)) + (age - clone.tickCount);
            boolean stars = release < 0;
            if (t >= 8) return;
            float raise = Mth.clamp((t + (stars ? 16 : 18)) / 10f, 0f, 1f);
            float weight = raise * Mth.clamp((8 - t) / 6f, 0f, 1f);
            float push = Mth.clamp((t + 3) / 3f, 0f, 1f);
            // Stars gather overhead. Acid gathers at the chest before both arms thrust forward.
            float lift = Mth.lerp(push, stars ? -2.85f : -1.05f, -1.57f + head.xRot * .65f);
            float spread = Mth.lerp(push, stars ? .55f : -.42f, stars ? .12f : .72f);
            rightArm.xRot = Mth.lerp(weight, rightArm.xRot, lift);
            leftArm.xRot = Mth.lerp(weight, leftArm.xRot, lift);
            rightArm.yRot = Mth.lerp(weight, rightArm.yRot, -spread);
            leftArm.yRot = Mth.lerp(weight, leftArm.yRot, spread);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
        }
    }

    private record SulfurTint(VertexConsumer out) implements VertexConsumer {
        public VertexConsumer addVertex(float x, float y, float z) { out.addVertex(x,y,z); return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor(r, g * 226 / 255, b * 82 / 255, a);
            return this;
        }
        public VertexConsumer setUv(float u, float v) { out.setUv(u,v); return this; }
        public VertexConsumer setUv1(int u, int v) { out.setUv1(u,v); return this; }
        public VertexConsumer setUv2(int u, int v) { out.setUv2(u,v); return this; }
        public VertexConsumer setNormal(float x, float y, float z) { out.setNormal(x,y,z); return this; }
    }
}
