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

/** Cloud Walker light suit deco set (75 cubes). */
public class CloudWalkerArmorModel extends HumanoidModel<LivingEntity> implements ArmorDecoModel {

    private static final String[] HEAD_PARTS = {
            "head_point",
            "head_peak",
            "head_back",
            "head_trim_t",
            "head_trim_b",
            "head_trim_l",
            "head_trim_r",
            "head_bib",
            "head_scarf1",
            "head_scarf2",
            "head_scarf3",
            "head_topwall",
            "head_side_l",
            "head_side_r",
            "head_backwall",
            "head_brow"
    };
    private static final String[] BODY_PARTS = {
            "chest",
            "chest_trim",
            "chest_gem",
            "pauldron_r",
            "pauldron_l",
            "pauldron_trim_r",
            "pauldron_trim_l",
            "pauldron_gem_r",
            "pauldron_gem_l",
            "sash",
            "sash_knot",
            "sash_tail",
            "skirt_f",
            "skirt_b",
            "skirt_r",
            "skirt_l",
            "bow_l",
            "bow_r",
            "bow_knot",
            "bow_tail1",
            "bow_tail2",
            "wing_r_web1",
            "wing_l_web1",
            "wing_r_web2",
            "wing_l_web2",
            "wing_r_web3",
            "wing_l_web3",
            "wing_r_web4",
            "wing_l_web4",
            "wing_r_web5",
            "wing_l_web5",
            "wing_r_root",
            "wing_l_root",
            "wing_r_rib1",
            "wing_l_rib1",
            "wing_r_rib2",
            "wing_l_rib2",
            "wing_r_rib3",
            "wing_l_rib3",
            "wing_r_rib4",
            "wing_l_rib4",
            "wing_r_rib5",
            "wing_l_rib5",
            "wing_r_claw",
            "wing_l_claw"
    };
    private static final String[] ARM_LEFT_PARTS = {
            "arm_r_bracer",
            "arm_r_trim",
            "arm_r_fin"
    };
    private static final String[] ARM_RIGHT_PARTS = {
            "arm_l_bracer",
            "arm_l_trim",
            "arm_l_fin"
    };
    private static final String[] LEG_LEFT_PARTS = {
            "leg_r_greave",
            "leg_r_trim",
            "leg_r_fin",
            "leg_r_boot"
    };
    private static final String[] LEG_RIGHT_PARTS = {
            "leg_l_greave",
            "leg_l_trim",
            "leg_l_fin",
            "leg_l_boot"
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

    public CloudWalkerArmorModel(ModelPart root) {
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

        head.addOrReplaceChild("head_point",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.8F, -8.4F, -3.2F, 5.6F, 1.8F, 6.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_peak",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -9.3F, -2.1F, 3.0F, 1.1F, 4.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_back",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -5.2F, 4.6F, 8.4F, 4.8F, 0.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_trim_t",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -6.3F, -5.1F, 8.4F, 0.9F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_trim_b",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -2.3F, -5.1F, 8.4F, 0.9F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_trim_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -5.4F, -5.1F, 0.9F, 3.1F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_trim_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(3.3F, -5.4F, -5.1F, 0.9F, 3.1F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_bib",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.1F, -0.6F, -4.9F, 6.2F, 2.2F, 2.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_scarf1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.3F, -2.0F, 4.3F, 2.6F, 3.6F, 1.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_scarf2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.1F, 1.4F, 5.1F, 2.2F, 3.8F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_scarf3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, 5.0F, 5.3F, 1.8F, 3.8F, 0.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_topwall",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -7.0F, -4.6F, 9.2F, 0.8F, 9.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -6.2F, -4.6F, 0.6F, 6.2F, 9.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_side_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.0F, -6.2F, -4.6F, 0.6F, 6.2F, 9.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_backwall",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -6.2F, 4.0F, 8.0F, 6.2F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("head_brow",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -6.2F, -5.1F, 9.2F, 0.6F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.4F, 0.4F, -2.4F, 8.8F, 8.6F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.1F, 0.2F, -2.6F, 8.2F, 1.0F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("chest_gem",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, 2.8F, -2.7F, 1.8F, 2.0F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, 0.6F, -2.6F, 3.5F, 2.6F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.9F, 0.6F, -2.6F, 3.5F, 2.6F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_trim_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, 0.5F, -2.8F, 3.3F, 0.9F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_trim_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-7.7F, 0.5F, -2.8F, 3.3F, 0.9F, 5.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_gem_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.4F, 1.6F, -2.9F, 1.3F, 1.2F, 0.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("pauldron_gem_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.7F, 1.6F, -2.9F, 1.3F, 1.2F, 0.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("sash",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.1F, 8.4F, -2.6F, 6.2F, 2.6F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("sash_knot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.9F, 9.6F, -1.8F, 2.0F, 2.4F, 3.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("sash_tail",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.8F, 12.2F, -2.3F, 1.3F, 4.2F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_f",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 11.4F, -2.85F, 7.0F, 4.2F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_b",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 11.4F, 2.25F, 7.0F, 4.2F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.2F, 11.4F, -2.45F, 1.3F, 4.0F, 4.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("skirt_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 11.4F, -2.45F, 1.3F, 4.0F, 4.9F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bow_l",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.3F, 2.6F, 2.5F, 2.7F, 2.6F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bow_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.6F, 2.6F, 2.5F, 2.7F, 2.6F, 1.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bow_knot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.9F, 3.0F, 2.4F, 1.8F, 1.8F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bow_tail1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.7F, 4.6F, 2.7F, 1.1F, 3.6F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bow_tail2",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.6F, 4.6F, 2.7F, 1.1F, 3.6F, 0.7F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_web1",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.0F, 1.4F, 1.55F, 9.2F, 1.5F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_web1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-15.2F, 1.4F, 1.55F, 9.2F, 1.5F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_web2",
                CubeListBuilder.create().texOffs(0, 0).addBox(6.0F, 2.8F, 1.55F, 9.9F, 1.3F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_web2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-15.9F, 2.8F, 1.55F, 9.9F, 1.3F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_web3",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.9F, 4.0F, 1.55F, 9.3F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_web3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-15.2F, 4.0F, 1.55F, 9.3F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_web4",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.8F, 5.3F, 1.55F, 8.0F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_web4",
                CubeListBuilder.create().texOffs(0, 0).addBox(-13.8F, 5.3F, 1.55F, 8.0F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_web5",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.6F, 6.6F, 1.55F, 6.4F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_web5",
                CubeListBuilder.create().texOffs(0, 0).addBox(-12.0F, 6.6F, 1.55F, 6.4F, 1.4F, 0.5F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_root",
                CubeListBuilder.create().texOffs(0, 0).addBox(4.4F, 1.2F, 1.2F, 1.8F, 2.2F, 1.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_root",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.2F, 1.2F, 1.2F, 1.8F, 2.2F, 1.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_rib1",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.8F, 1.65F, 2.0F, 9.6F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_rib1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-15.4F, 1.65F, 2.0F, 9.6F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_rib2",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.8F, 2.95F, 2.0F, 10.3F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_rib2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-16.1F, 2.95F, 2.0F, 10.3F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_rib3",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.7F, 4.25F, 2.0F, 9.7F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_rib3",
                CubeListBuilder.create().texOffs(0, 0).addBox(-15.4F, 4.25F, 2.0F, 9.7F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_rib4",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.6F, 5.55F, 2.0F, 8.4F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_rib4",
                CubeListBuilder.create().texOffs(0, 0).addBox(-14.0F, 5.55F, 2.0F, 8.4F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_rib5",
                CubeListBuilder.create().texOffs(0, 0).addBox(5.4F, 6.85F, 2.0F, 6.8F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_rib5",
                CubeListBuilder.create().texOffs(0, 0).addBox(-12.2F, 6.85F, 2.0F, 6.8F, 0.45F, 0.35F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_r_claw",
                CubeListBuilder.create().texOffs(0, 0).addBox(15.2F, 1.7F, 1.5F, 1.0F, 1.1F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("wing_l_claw",
                CubeListBuilder.create().texOffs(0, 0).addBox(-16.2F, 1.7F, 1.5F, 1.0F, 1.1F, 0.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_bracer",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 4.4F, -2.2F, 3.8F, 4.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, 7.8F, -2.4F, 3.8F, 1.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("arm_r_fin",
                CubeListBuilder.create().texOffs(0, 0).addBox(2.4F, 3.4F, -1.0F, 1.6F, 2.0F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_bracer",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, 4.4F, -2.2F, 3.8F, 4.0F, 4.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.4F, 7.8F, -2.4F, 3.8F, 1.0F, 4.8F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("arm_l_fin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, 3.4F, -1.0F, 1.6F, 2.0F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_greave",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 5.4F, -2.3F, 4.0F, 5.0F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 9.6F, -2.5F, 4.0F, 1.2F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_fin",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.9F, 3.8F, -2.8F, 1.8F, 2.2F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("leg_r_boot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 10.6F, -2.6F, 3.9F, 1.4F, 5.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_greave",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, 5.4F, -2.3F, 4.0F, 5.0F, 4.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_trim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, 9.6F, -2.5F, 4.0F, 1.2F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_fin",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.7F, 3.8F, -2.8F, 1.8F, 2.2F, 1.3F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("leg_l_boot",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.4F, 10.6F, -2.6F, 3.9F, 1.4F, 5.2F,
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
