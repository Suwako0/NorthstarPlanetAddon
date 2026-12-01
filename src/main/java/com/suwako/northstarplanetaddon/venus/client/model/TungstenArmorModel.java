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

/** Tungsten pressure suit deco set (73 cubes). */
public class TungstenArmorModel extends HumanoidModel<LivingEntity> implements ArmorDecoModel {

    private static final String[] HEAD_PARTS = {
            "head_dome",
            "head_cap",
            "head_back",
            "head_jaw",
            "head_visor_t",
            "head_visor_b",
            "head_visor_l",
            "head_visor_r",
            "head_glass",
            "head_gauge_rim",
            "head_gauge_face",
            "head_horn1_right",
            "head_horn1_left",
            "head_horn2_right",
            "head_horn2_left",
            "head_horn3_right",
            "head_horn3_left",
            "head_port_r",
            "head_port_l",
            "head_plume1",
            "head_plume2",
            "head_plume3",
            "head_plume4",
            "head_fur_1",
            "head_fur_2",
            "head_fur_3",
            "head_fur_4",
            "head_fur_5",
            "head_fur_6",
            "head_fur_7",
            "head_fur_8"
    };
    private static final String[] BODY_PARTS = {
            "chest_main",
            "chest_top",
            "chest_low",
            "chest_plate",
            "harness_l",
            "harness_r",
            "belt",
            "belt_buckle",
            "pauldron_a_r",
            "pauldron_a_l",
            "pauldron_b_r",
            "pauldron_b_l",
            "pauldron_c_r",
            "pauldron_c_l",
            "pauldron_stud_r",
            "pauldron_stud_l",
            "pipe1_r",
            "pipe1_l",
            "pipe2_r",
            "pipe2_l",
            "pipe3_r",
            "pipe3_l",
            "hip_r",
            "hip_l"
    };
    private static final String[] ARM_LEFT_PARTS = {
            "arm_r_upper",
            "arm_r_elbow",
            "arm_r_fore",
            "arm_r_hand"
    };
    private static final String[] ARM_RIGHT_PARTS = {
            "arm_l_upper",
            "arm_l_elbow",
            "arm_l_fore",
            "arm_l_hand"
    };
    private static final String[] LEG_LEFT_PARTS = {
            "leg_r_thigh",
            "leg_r_knee",
            "leg_r_shin",
            "leg_r_boot",
            "leg_r_stud"
    };
    private static final String[] LEG_RIGHT_PARTS = {
            "leg_l_thigh",
            "leg_l_knee",
            "leg_l_shin",
            "leg_l_boot",
            "leg_l_stud"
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

    public TungstenArmorModel(ModelPart root) {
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

        head.addOrReplaceChild("head_dome",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, -6.4F, -4.4F, 8.8F, 6.4F, 8.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_cap",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.7F, -7.4F, -3.7F, 7.4F, 1.0F, 7.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_back",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -5.8F, 4.4F, 8.0F, 4.2F, 0.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_jaw",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -0.4F, -4.2F, 8.0F, 1.0F, 8.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_visor_t",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, -6.2F, -5.0F, 6.8F, 0.6F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_visor_b",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, -2.4F, -5.0F, 6.8F, 0.6F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_visor_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, -5.6F, -5.0F, 0.6F, 3.2F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_visor_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.8F, -5.6F, -5.0F, 0.6F, 3.2F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_glass",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.8F, -5.6F, -4.9F, 5.6F, 3.2F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_gauge_rim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -7.3F, -4.8F, 3.0F, 1.0F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_gauge_face",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.1F, -7.15F, -4.9F, 2.2F, 0.7F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn1_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, -5.7F, -1.7F, 1.5F, 1.2F, 2.1F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn1_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.9F, -5.7F, -1.7F, 1.5F, 1.2F, 2.1F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn2_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.7F, -7.1F, -1.5F, 1.4F, 1.5F, 1.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn2_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.1F, -7.1F, -1.5F, 1.4F, 1.5F, 1.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn3_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.9F, -8.3F, -1.3F, 1.0F, 1.4F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn3_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.9F, -8.3F, -1.3F, 1.0F, 1.4F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_port_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, -4.4F, -2.5F, 0.9F, 1.8F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_port_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.3F, -4.4F, -2.5F, 0.9F, 1.8F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, -8.5F, -1.7F, 1.8F, 1.3F, 1.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, -9.2F, -0.3F, 1.8F, 1.4F, 2.1F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, -8.8F, 1.4F, 1.8F, 1.4F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_plume4",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.7F, -7.9F, 3.0F, 1.4F, 1.3F, 1.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_1",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.45F, -0.6F, -0.75F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_2",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.22F, -0.6F, 2.22F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.75F, -0.6F, 3.45F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_4",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.72F, -0.6F, 2.22F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_5",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.95F, -0.6F, -0.75F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_6",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.72F, -0.6F, -3.72F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_7",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.75F, -0.6F, -4.95F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_fur_8",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.22F, -0.6F, -3.72F, 1.5F, 1.6F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_main",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, 0.8F, -2.6F, 9.2F, 7.8F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_top",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.3F, -0.1F, -2.4F, 8.6F, 0.9F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_low",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, 8.6F, -2.4F, 8.4F, 1.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_plate",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.2F, 3.4F, -2.95F, 4.4F, 2.2F, 0.45F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("harness_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.8F, 6.2F, -2.2F, 1.3F, 1.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("harness_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.5F, 6.2F, -2.2F, 1.3F, 1.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.7F, 9.6F, -2.7F, 9.4F, 1.2F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt_buckle",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.2F, 9.5F, -2.85F, 2.4F, 1.4F, 0.45F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, 0.6F, -2.8F, 4.2F, 2.0F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.6F, 0.6F, -2.8F, 4.2F, 2.0F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.6F, 2.6F, -2.6F, 3.6F, 1.6F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.2F, 2.6F, -2.6F, 3.6F, 1.6F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_c_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.8F, 4.2F, -2.4F, 3.0F, 1.4F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_c_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.8F, 4.2F, -2.4F, 3.0F, 1.4F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_stud_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.0F, 1.5F, -2.95F, 0.8F, 0.8F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_stud_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.8F, 1.5F, -2.95F, 0.8F, 0.8F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe1_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(1.6F, -5.8F, 4.6F, 1.2F, 1.2F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe1_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.8F, -5.8F, 4.6F, 1.2F, 1.2F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe2_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.6F, -4.8F, 4.4F, 1.2F, 2.8F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe2_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.8F, -4.8F, 4.4F, 1.2F, 2.8F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe3_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.2F, -2.2F, 3.8F, 1.2F, 2.8F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pipe3_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, -2.2F, 3.8F, 1.2F, 2.8F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hip_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.2F, 10.4F, -2.7F, 4.4F, 1.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("hip_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, 10.4F, -2.7F, 4.4F, 1.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_upper",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.6F, 0.2F, -2.4F, 4.2F, 4.2F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_elbow",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 4.4F, -2.2F, 3.8F, 1.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.6F, 5.8F, -2.4F, 4.2F, 3.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_hand",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 8.8F, -2.2F, 3.8F, 1.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_upper",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 0.2F, -2.4F, 4.2F, 4.2F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_elbow",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, 4.4F, -2.2F, 3.8F, 1.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 5.8F, -2.4F, 4.2F, 3.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_hand",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, 8.8F, -2.2F, 3.8F, 1.4F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_thigh",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.7F, -0.6F, -2.4F, 4.2F, 6.4F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.9F, 5.8F, -2.6F, 4.6F, 1.8F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 7.6F, -2.2F, 3.8F, 3.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_boot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.7F, 10.6F, -2.8F, 4.2F, 1.4F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_stud",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.1F, 6.4F, -2.75F, 0.7F, 0.7F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_thigh",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, -0.6F, -2.4F, 4.2F, 6.4F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.7F, 5.8F, -2.6F, 4.6F, 1.8F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.3F, 7.6F, -2.2F, 3.8F, 3.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_boot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, 10.6F, -2.8F, 4.2F, 1.4F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_stud",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.8F, 6.4F, -2.75F, 0.7F, 0.7F, 0.2F,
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
