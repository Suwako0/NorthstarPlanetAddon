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

import java.util.ArrayList;
import java.util.List;

/** Tube Heavy molten suit deco set (52 cubes). */
public class TubeHeavyArmorModel extends HumanoidModel<LivingEntity> implements ArmorDecoModel {

    private static final String[] HEAD_PARTS = {
            "head_helm",
            "head_top",
            "head_brow",
            "head_visor",
            "head_jaw",
            "head_side_r",
            "head_side_l",
            "head_back",
            "head_crest",
            "head_crest_spike",
            "head_plume1",
            "head_plume2",
            "head_plume3",
            "head_band"
    };
    private static final String[] BODY_PARTS = {
            "chest",
            "chest_top",
            "collar_plate",
            "spike_collar_1",
            "spike_collar_2",
            "spike_collar_3",
            "belt",
            "belt_buckle",
            "skirt_f",
            "skirt_b",
            "skirt_s_r",
            "skirt_s_l",
            "tabard",
            "tabard_trim",
            "cape",
            "cape_trim",
            "pauldron_a_r",
            "pauldron_a_l",
            "pauldron_b_r",
            "pauldron_b_l",
            "pauldron_c_r",
            "pauldron_c_l",
            "pauldron_spike_r",
            "pauldron_spike_l"
    };
    private static final String[] ARM_LEFT_PARTS = {
            "arm_r_upper",
            "arm_r_fore",
            "arm_r_trim"
    };
    private static final String[] ARM_RIGHT_PARTS = {
            "arm_l_upper",
            "arm_l_fore",
            "arm_l_trim"
    };
    private static final String[] LEG_LEFT_PARTS = {
            "leg_r_thigh",
            "leg_r_knee",
            "leg_r_shin",
            "leg_r_trim"
    };
    private static final String[] LEG_RIGHT_PARTS = {
            "leg_l_thigh",
            "leg_l_knee",
            "leg_l_shin",
            "leg_l_trim"
    };

    private final List<ModelPart> headParts = new ArrayList<>();
    private final List<ModelPart> bodyParts = new ArrayList<>();
    private final List<ModelPart> armLeftParts = new ArrayList<>();
    private final List<ModelPart> armRightParts = new ArrayList<>();
    private final List<ModelPart> legLeftParts = new ArrayList<>();
    private final List<ModelPart> legRightParts = new ArrayList<>();

    private boolean showHead = true;
    private boolean showBody = true;
    private boolean showArms = true;
    private boolean showLegs = true;

    public TubeHeavyArmorModel(ModelPart root) {
        super(root);
        collect(root.getChild("head"), HEAD_PARTS, this.headParts);
        collect(root.getChild("body"), BODY_PARTS, this.bodyParts);
        collect(root.getChild("left_arm"), ARM_LEFT_PARTS, this.armLeftParts);
        collect(root.getChild("right_arm"), ARM_RIGHT_PARTS, this.armRightParts);
        collect(root.getChild("left_leg"), LEG_LEFT_PARTS, this.legLeftParts);
        collect(root.getChild("right_leg"), LEG_RIGHT_PARTS, this.legRightParts);
    }

    private static void collect(ModelPart bone, String[] names, List<ModelPart> into) {
        for (String name : names) {
            try {
                into.add(bone.getChild(name));
            } catch (RuntimeException ignored) {
                // The part lives on another bone (or was renamed): skip it instead of
                // letting the whole armour render layer fail to bake.
            }
        }
    }

    @Override
    public void setSlot(ArmorItem.Type type) {
        this.showHead = type == ArmorItem.Type.HELMET;
        this.showBody = type == ArmorItem.Type.CHESTPLATE || type == ArmorItem.Type.LEGGINGS || type == ArmorItem.Type.BODY;
        this.showArms = type == ArmorItem.Type.CHESTPLATE;
        this.showLegs = type == ArmorItem.Type.LEGGINGS || type == ArmorItem.Type.BOOTS;
    }

    public static LayerDefinition createArmorLayer(CubeDeformation deformation) {
        MeshDefinition mesh = HumanoidModel.createMesh(deformation, 0.0F);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.getChild("head");
        PartDefinition body = root.getChild("body");
        PartDefinition rightArm = root.getChild("right_arm");
        PartDefinition leftArm = root.getChild("left_arm");
        PartDefinition rightLeg = root.getChild("right_leg");
        PartDefinition leftLeg = root.getChild("left_leg");

        head.addOrReplaceChild("head_helm",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -7.0F, -4.6F, 9.2F, 6.8F, 9.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_top",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -8.0F, -4.2F, 8.4F, 1.0F, 8.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_brow",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.75F, -6.2F, -5.1F, 9.5F, 1.0F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_visor",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, -4.4F, -5.0F, 6.8F, 1.2F, 0.45F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_jaw",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, -3.2F, -4.95F, 8.8F, 3.0F, 0.55F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.6F, -5.8F, -1.8F, 0.5F, 4.0F, 3.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.1F, -5.8F, -1.8F, 0.5F, 4.0F, 3.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_back",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -6.4F, 4.6F, 8.4F, 6.2F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_crest",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, -9.2F, -3.2F, 4.0F, 1.2F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_crest_spike",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -10.2F, -1.4F, 2.0F, 1.0F, 1.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -9.8F, 1.0F, 2.0F, 1.2F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, -9.2F, 2.8F, 1.8F, 1.2F, 1.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.8F, -8.2F, 4.2F, 1.6F, 1.2F, 1.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_band",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.7F, -0.8F, -4.7F, 9.4F, 0.8F, 9.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, 0.6F, -2.5F, 9.0F, 8.4F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_top",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -0.2F, -2.3F, 8.4F, 0.8F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("collar_plate",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, 0.8F, -2.8F, 6.0F, 1.8F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("spike_collar_1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.05F, 0.4F, -3.0F, 0.9F, 1.4F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("spike_collar_2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.45F, 0.4F, -3.0F, 0.9F, 1.4F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("spike_collar_3",
                CubeListBuilder.create().texOffs(0, 0).addBox(1.15F, 0.4F, -3.0F, 0.9F, 1.4F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, 9.6F, -2.7F, 9.2F, 1.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt_buckle",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.1F, 9.7F, -2.9F, 2.2F, 1.2F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_f",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 11.0F, -2.9F, 7.2F, 3.8F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_b",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 11.0F, 2.3F, 7.2F, 3.8F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_s_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.2F, 11.0F, -2.5F, 1.4F, 3.6F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_s_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 11.0F, -2.5F, 1.4F, 3.6F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tabard",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.9F, 11.2F, -3.0F, 3.8F, 6.8F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tabard_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.9F, 17.8F, -3.05F, 3.8F, 0.8F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cape",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.9F, 1.2F, 2.6F, 9.8F, 15.2F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cape_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.9F, 16.2F, 2.65F, 9.8F, 1.0F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.5F, 0.8F, -2.7F, 4.4F, 3.0F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.9F, 0.8F, -2.7F, 4.4F, 3.0F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.7F, 3.7F, -2.5F, 3.6F, 1.9F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.3F, 3.7F, -2.5F, 3.6F, 1.9F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_c_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.9F, 5.5F, -2.3F, 2.8F, 1.5F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_c_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.7F, 5.5F, -2.3F, 2.8F, 1.5F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_spike_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.0F, -1.2F, -0.9F, 1.4F, 2.0F, 1.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_spike_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.4F, -1.2F, -0.9F, 1.4F, 2.0F, 1.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_upper",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 0.4F, -2.2F, 3.9F, 3.2F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 4.4F, -2.3F, 4.0F, 3.0F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 7.3F, -2.4F, 4.0F, 0.8F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_upper",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 0.4F, -2.2F, 3.9F, 3.2F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 4.4F, -2.3F, 4.0F, 3.0F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 7.3F, -2.4F, 4.0F, 0.8F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_thigh",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 0.4F, -2.2F, 3.9F, 4.6F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.7F, 5.0F, -2.4F, 4.3F, 2.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 7.0F, -2.2F, 3.9F, 2.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 9.3F, -2.3F, 3.9F, 0.7F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_thigh",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 0.4F, -2.2F, 3.9F, 4.6F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.6F, 5.0F, -2.4F, 4.3F, 2.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 7.0F, -2.2F, 3.9F, 2.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 9.3F, -2.3F, 3.9F, 0.7F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        if (this.showHead) {
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.head, this.headParts);
        }
        if (this.showBody) {
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.body, this.bodyParts);
        }
        if (this.showArms) {
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.leftArm, this.armLeftParts);
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.rightArm, this.armRightParts);
        }
        if (this.showLegs) {
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.leftLeg, this.legLeftParts);
            renderBone(poseStack, buffer, packedLight, packedOverlay, color, this.rightLeg, this.legRightParts);
        }
    }

    private static void renderBone(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                                   int color, ModelPart bone, List<ModelPart> parts) {
        poseStack.pushPose();
        bone.translateAndRotate(poseStack);
        for (ModelPart part : parts) {
            part.render(poseStack, buffer, packedLight, packedOverlay, color);
        }
        poseStack.popPose();
    }
}
