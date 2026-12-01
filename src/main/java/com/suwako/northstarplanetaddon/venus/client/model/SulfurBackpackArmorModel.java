package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.render.ArmorDecoModel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;

/**
 * 硫火背负罐（胸甲槽）的 3D 装饰模型。
 *
 * <p>背在玩家背后：双黄铜燃料罐 + 钢制背板 + 越肩背带 + 压力阀 + 输料软管。
 * 基础甲面（原版 {@code <set>_layer_1/2.png}）是 64x32 全透明图，所以玩家身上只会出现这套 3D 件。</p>
 *
 * <p>贴图：{@code textures/models/armor/sulfur_backpack_armor.png}（256x256，盒式 UV）。</p>
 */
public class SulfurBackpackArmorModel extends HumanoidModel<LivingEntity> implements ArmorDecoModel {

    /** 全部挂件名（都是 body 骨的直接子节点）。 */
    private static final String[] PART_NAMES = {
            "frame_plate",
            "frame_top",
            "frame_bot",
            "tank_l",
            "tank_top_l",
            "tank_bot_l",
            "band_hi_l",
            "band_lo_l",
            "cap_l",
            "tank_r",
            "tank_top_r",
            "tank_bot_r",
            "band_hi_r",
            "band_lo_r",
            "cap_r",
            "valve_body",
            "valve_wheel",
            "strap_top_l",
            "strap_front_l",
            "strap_buckle_l",
            "strap_top_r",
            "strap_front_r",
            "strap_buckle_r",
            "hose_1",
            "hose_2",
            "hose_3",
            "hose_4"
    };

    private final java.util.List<ModelPart> parts = new java.util.ArrayList<>();
    private boolean showBody = true;

    public SulfurBackpackArmorModel(ModelPart root) {
        super(root);
        ModelPart body = root.getChild("body");
        for (String name : PART_NAMES) {
            this.parts.add(body.getChild(name));
        }
    }

    @Override
    public void setSlot(ArmorItem.Type type) {
        this.showBody = type == ArmorItem.Type.CHESTPLATE || type == ArmorItem.Type.BODY;
    }

    public static LayerDefinition createArmorLayer(CubeDeformation deformation) {
        MeshDefinition mesh = HumanoidModel.createMesh(deformation, 0.0F);
        PartDefinition body = mesh.getRoot().getChild("body");

        body.addOrReplaceChild("frame_plate",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, 2.4F, 2.0F, 8.8F, 9.2F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("frame_top",
                CubeListBuilder.create().texOffs(110, 36).addBox(-3.6F, 1.8F, 2.1F, 7.2F, 0.6F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("frame_bot",
                CubeListBuilder.create().texOffs(148, 36).addBox(-3.6F, 11.6F, 2.1F, 7.2F, 0.6F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_l",
                CubeListBuilder.create().texOffs(42, 0).addBox(-3.8F, 3.6F, 2.5F, 3.3F, 7.4F, 2.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_top_l",
                CubeListBuilder.create().texOffs(102, 24).addBox(-3.5F, 3.1F, 2.8F, 2.7F, 0.5F, 2.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_bot_l",
                CubeListBuilder.create().texOffs(128, 24).addBox(-3.5F, 11.0F, 2.8F, 2.7F, 0.5F, 2.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("band_hi_l",
                CubeListBuilder.create().texOffs(190, 0).addBox(-3.95F, 4.9F, 2.35F, 3.6F, 0.5F, 3.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("band_lo_l",
                CubeListBuilder.create().texOffs(0, 24).addBox(-3.95F, 9.3F, 2.35F, 3.6F, 0.5F, 3.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cap_l",
                CubeListBuilder.create().texOffs(238, 24).addBox(-3.1F, 2.6F, 3.2F, 1.9F, 0.5F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_r",
                CubeListBuilder.create().texOffs(72, 0).addBox(0.5F, 3.6F, 2.5F, 3.3F, 7.4F, 2.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_top_r",
                CubeListBuilder.create().texOffs(154, 24).addBox(0.8F, 3.1F, 2.8F, 2.7F, 0.5F, 2.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tank_bot_r",
                CubeListBuilder.create().texOffs(180, 24).addBox(0.8F, 11.0F, 2.8F, 2.7F, 0.5F, 2.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("band_hi_r",
                CubeListBuilder.create().texOffs(34, 24).addBox(0.35F, 4.9F, 2.35F, 3.6F, 0.5F, 3.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("band_lo_r",
                CubeListBuilder.create().texOffs(68, 24).addBox(0.35F, 9.3F, 2.35F, 3.6F, 0.5F, 3.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cap_r",
                CubeListBuilder.create().texOffs(0, 36).addBox(1.2F, 2.6F, 3.2F, 1.9F, 0.5F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("valve_body",
                CubeListBuilder.create().texOffs(206, 24).addBox(-0.9F, 2.4F, 3.4F, 1.8F, 1.4F, 1.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("valve_wheel",
                CubeListBuilder.create().texOffs(18, 36).addBox(-1.5F, 2.0F, 3.0F, 3.0F, 0.4F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_top_l",
                CubeListBuilder.create().texOffs(130, 0).addBox(-3.6F, 1.6F, -2.2F, 1.8F, 1.2F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_front_l",
                CubeListBuilder.create().texOffs(102, 0).addBox(-3.6F, 2.8F, -2.2F, 1.8F, 6.2F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_buckle_l",
                CubeListBuilder.create().texOffs(40, 36).addBox(-3.4F, 5.8F, -2.35F, 1.4F, 1.2F, 0.85F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_top_r",
                CubeListBuilder.create().texOffs(160, 0).addBox(1.8F, 1.6F, -2.2F, 1.8F, 1.2F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_front_r",
                CubeListBuilder.create().texOffs(116, 0).addBox(1.8F, 2.8F, -2.2F, 1.8F, 6.2F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("strap_buckle_r",
                CubeListBuilder.create().texOffs(54, 36).addBox(2.0F, 5.8F, -2.35F, 1.4F, 1.2F, 0.85F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hose_1",
                CubeListBuilder.create().texOffs(68, 36).addBox(3.8F, 7.8F, 3.0F, 0.8F, 1.0F, 1.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hose_2",
                CubeListBuilder.create().texOffs(82, 36).addBox(4.2F, 8.6F, 3.0F, 0.8F, 1.0F, 1.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hose_3",
                CubeListBuilder.create().texOffs(224, 24).addBox(4.2F, 9.4F, 3.0F, 0.8F, 1.2F, 1.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hose_4",
                CubeListBuilder.create().texOffs(96, 36).addBox(3.6F, 10.2F, 3.0F, 0.8F, 1.0F, 1.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        if (!this.showBody) {
            return;
        }
        poseStack.pushPose();
        this.body.translateAndRotate(poseStack);
        for (ModelPart part : this.parts) {
            part.render(poseStack, buffer, packedLight, packedOverlay, color);
        }
        poseStack.popPose();
    }
}
