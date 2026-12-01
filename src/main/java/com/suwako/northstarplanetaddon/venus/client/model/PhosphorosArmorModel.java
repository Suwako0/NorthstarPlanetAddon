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

/** Phosphoros gold suit deco set (91 cubes). */
public class PhosphorosArmorModel extends HumanoidModel<LivingEntity> implements ArmorDecoModel {

    private static final String[] HEAD_PARTS = {
            "head_top",
            "head_back",
            "head_side_r",
            "head_side_l",
            "head_cheek_r",
            "head_cheek_l",
            "head_brow",
            "head_peak",
            "head_crest",
            "head_crest_tip",
            "head_horn1_right",
            "head_horn1_left",
            "head_horn2_right",
            "head_horn2_left",
            "head_horn3_right",
            "head_horn3_left",
            "head_disc",
            "head_disc_top",
            "head_disc_bot",
            "head_disc_side_r",
            "head_disc_side_l",
            "head_halo_1",
            "head_halo_2",
            "head_halo_3",
            "head_halo_4",
            "head_halo_5",
            "head_halo_6",
            "head_halo_7",
            "head_halo_8",
            "head_halo_9",
            "head_halo_10",
            "head_halo_11",
            "head_halo_12",
            "head_halo_13",
            "head_halo_14",
            "head_halo_15",
            "head_halo_16",
            "head_halo_17",
            "head_halo_18",
            "head_halo_19",
            "head_halo_20",
            "head_halo_21",
            "head_halo_22",
            "head_halo_23"
    };
    private static final String[] BODY_PARTS = {
            "belt",
            "belt_gem",
            "apron",
            "apron_gem",
            "fauld_f",
            "fauld_b",
            "fauld_s_r",
            "fauld_s_l",
            "cape",
            "cape_hem",
            "pauldron_a_r",
            "pauldron_a_l",
            "pauldron_b_r",
            "pauldron_b_l",
            "pauldron_ridge_r",
            "pauldron_ridge_l",
            "chest",
            "chest_collar",
            "chest_v_r",
            "chest_v_l",
            "chest_boss",
            "chest_gem",
            "chest_curl_r",
            "chest_curl_l",
            "chest_curl_tip_r",
            "chest_curl_tip_l",
            "chest_ab",
            "chest_rivet_1",
            "chest_rivet_2",
            "chest_rivet_3",
            "chest_rivet_4",
            "chest_flank_r",
            "chest_flank_l"
    };
    private static final String[] ARM_LEFT_PARTS = {
            "arm_r_fore",
            "arm_r_cap",
            "arm_r_trim"
    };
    private static final String[] ARM_RIGHT_PARTS = {
            "arm_l_fore",
            "arm_l_cap",
            "arm_l_trim"
    };
    private static final String[] LEG_LEFT_PARTS = {
            "leg_r_knee",
            "leg_r_gem",
            "leg_r_shin",
            "leg_r_trim"
    };
    private static final String[] LEG_RIGHT_PARTS = {
            "leg_l_knee",
            "leg_l_gem",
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

    public PhosphorosArmorModel(ModelPart root) {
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

        head.addOrReplaceChild("head_top",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -7.4F, -4.2F, 9.2F, 1.0F, 8.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_back",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -6.4F, 3.6F, 8.4F, 6.2F, 1.1F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.0F, -6.4F, -4.2F, 0.8F, 6.2F, 8.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.8F, -6.4F, -4.2F, 0.8F, 6.2F, 8.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_cheek_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.4F, -5.4F, -4.8F, 1.4F, 3.4F, 1.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_cheek_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.8F, -5.4F, -4.8F, 1.4F, 3.4F, 1.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_brow",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -6.4F, -4.9F, 9.2F, 1.2F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_peak",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, -7.2F, -5.2F, 4.8F, 1.0F, 1.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_crest",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, -8.8F, -3.8F, 1.8F, 1.4F, 7.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_crest_tip",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.6F, -9.6F, -3.4F, 1.2F, 0.8F, 5.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn1_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.0F, -8.2F, -1.3F, 1.6F, 1.6F, 2.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn1_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -8.2F, -1.3F, 1.6F, 1.6F, 2.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn2_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.2F, -9.6F, -1.1F, 1.7F, 1.6F, 1.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn2_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.9F, -9.6F, -1.1F, 1.7F, 1.6F, 1.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn3_right",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.5F, -10.6F, -0.9F, 1.4F, 1.4F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_horn3_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.9F, -10.6F, -0.9F, 1.4F, 1.4F, 1.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_disc",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.9F, -6.9F, 4.7F, 3.8F, 3.8F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_disc_top",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.2F, -7.5F, 4.8F, 2.4F, 0.6F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_disc_bot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.2F, -3.1F, 4.8F, 2.4F, 0.6F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_disc_side_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(1.9F, -6.2F, 4.8F, 0.4F, 2.4F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_disc_side_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.3F, -6.2F, 4.8F, 0.4F, 2.4F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_1",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.08F, -6.12F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_2",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.83F, -7.99F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_3",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.11F, -9.73F, 5.05F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_4",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.97F, -11.22F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_5",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.48F, -12.36F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_6",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.74F, -13.08F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_7",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.99F, -13.08F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_8",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.72F, -12.36F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_9",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.22F, -11.22F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_10",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.36F, -9.73F, 5.05F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_11",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.08F, -7.99F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_12",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.32F, -6.12F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_13",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.08F, -4.26F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_14",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.36F, -2.52F, 5.05F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_15",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.22F, -1.03F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_16",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.72F, 0.11F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_17",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.99F, 0.83F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_18",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.12F, 1.07F, 5.05F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_19",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.74F, 0.83F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_20",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.48F, 0.11F, 4.95F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_21",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.97F, -1.03F, 5.0F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_22",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.11F, -2.52F, 5.05F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_halo_23",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.83F, -4.26F, 5.1F, 2.25F, 2.25F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, 9.2F, -2.7F, 9.2F, 1.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("belt_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.8F, 9.5F, -2.85F, 1.6F, 0.8F, 0.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("apron",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.4F, 10.6F, -2.95F, 2.8F, 4.8F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("apron_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.7F, 12.0F, -3.05F, 1.4F, 1.4F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("fauld_f",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.9F, 10.6F, -2.85F, 7.8F, 3.4F, 0.65F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("fauld_b",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.9F, 10.6F, 2.2F, 7.8F, 3.4F, 0.65F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("fauld_s_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.6F, 10.6F, -2.4F, 1.3F, 3.8F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("fauld_s_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.9F, 10.6F, -2.4F, 1.3F, 3.8F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cape",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.1F, 1.1F, 2.6F, 10.2F, 17.3F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("cape_hem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.1F, 18.2F, 2.65F, 10.2F, 0.8F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.5F, 0.6F, -2.7F, 3.9F, 2.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_a_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.4F, 0.6F, -2.7F, 3.9F, 2.4F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.7F, 2.9F, -2.5F, 4.1F, 1.5F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_b_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.8F, 2.9F, -2.5F, 4.1F, 1.5F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_ridge_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.7F, 4.2F, -2.2F, 4.3F, 1.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_ridge_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-9.0F, 4.2F, -2.2F, 4.3F, 1.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, 1.0F, -2.5F, 9.0F, 8.0F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_collar",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, 0.4F, -2.7F, 9.2F, 1.0F, 5.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_v_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(1.3F, 0.8F, -2.75F, 3.1F, 1.8F, 0.65F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_v_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, 0.8F, -2.75F, 3.1F, 1.8F, 0.65F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_boss",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.1F, 2.0F, -2.85F, 4.2F, 3.6F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 2.6F, -3.0F, 2.0F, 2.2F, 0.25F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_curl_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.3F, 1.5F, -2.95F, 1.3F, 1.3F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_curl_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 1.5F, -2.95F, 1.3F, 1.3F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_curl_tip_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.2F, 2.7F, -2.95F, 0.9F, 0.7F, 0.55F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_curl_tip_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.1F, 2.7F, -2.95F, 0.9F, 0.7F, 0.55F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_ab",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, 7.4F, -2.75F, 8.8F, 1.2F, 0.45F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_rivet_1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.2F, 7.7F, -2.9F, 0.6F, 0.6F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_rivet_2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.1F, 7.7F, -2.9F, 0.6F, 0.6F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_rivet_3",
                CubeListBuilder.create().texOffs(0, 0).addBox(1.0F, 7.7F, -2.9F, 0.6F, 0.6F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_rivet_4",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.1F, 7.7F, -2.9F, 0.6F, 0.6F, 0.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_flank_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.3F, 2.6F, -2.2F, 0.5F, 3.8F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_flank_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.8F, 2.6F, -2.2F, 0.5F, 3.8F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 4.2F, -2.3F, 4.0F, 3.6F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_cap",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 3.0F, -2.4F, 3.8F, 1.2F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 7.7F, -2.4F, 4.0F, 0.7F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_fore",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 4.2F, -2.3F, 4.0F, 3.6F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_cap",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, 3.0F, -2.4F, 3.8F, 1.2F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.6F, 7.7F, -2.4F, 4.0F, 0.7F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.7F, 4.4F, -2.5F, 4.4F, 2.4F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.3F, 5.0F, -2.75F, 1.6F, 1.2F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 6.8F, -2.3F, 3.9F, 3.4F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 10.1F, -2.4F, 3.9F, 0.7F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_knee",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.7F, 4.4F, -2.5F, 4.4F, 2.4F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.3F, 5.0F, -2.75F, 1.6F, 1.2F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_shin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 6.8F, -2.3F, 3.9F, 3.4F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 10.1F, -2.4F, 3.9F, 0.7F, 4.8F,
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
