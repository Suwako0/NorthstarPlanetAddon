package com.suwako.northstarplanetaddon.moon.client.model;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.client.animation.NMAAnimationResources;
import com.suwako.northstarplanetaddon.moon.entity.MoonRabbitEntity;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 月兔 / Moon Rabbit model.
 * <p>
 * Rebuilt from the reference turnaround (chibi proportions: oversized skull, long splayed ears with
 * pink inners, big amber eyes ringed in indigo, teal brow marks and a teal saddle patch, round
 * haunches and a puff tail). Every cube comes from the Blockbench project
 * {@code build/scratch/models/moon_rabbit.bbmodel}; do not hand-edit the coordinates here without
 * re-exporting, or the 128x128 texture sheet stops lining up.
 * <p>
 * Skeleton (all children of {@code body} so a body pose carries the whole creature):
 * <pre>
 *   body
 *    +- head -+- left_ear -- left_ear_tip
 *    |        +- right_ear -- right_ear_tip
 *    +- tail
 *    +- left_front_leg -- left_front_paw
 *    +- right_front_leg -- right_front_paw
 *    +- left_haunch ---- left_hind_foot
 *    +- right_haunch --- right_hind_foot
 * </pre>
 * Ground plane is model {@code y = 24} (vanilla convention, y grows downward); the head top is 16 px
 * (1.0 block) up and the ear tips 24.7 px (1.54 blocks) up. The {@code 0.6 x 1.15} hitbox covers body
 * and head, with only the thin ear tips poking out above it — the same ratio vanilla's rabbit has
 * (a 0.5 box over a much taller model).
 */
public class MoonRabbitModel extends HierarchicalModel<MoonRabbitEntity> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "moon_rabbit"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart leftEarTip;
    private final ModelPart rightEar;
    private final ModelPart rightEarTip;
    private final ModelPart tail;
    private final ModelPart leftFrontLeg;
    private final ModelPart leftFrontPaw;
    private final ModelPart rightFrontLeg;
    private final ModelPart rightFrontPaw;
    private final ModelPart leftHaunch;
    private final ModelPart leftHindFoot;
    private final ModelPart rightHaunch;
    private final ModelPart rightHindFoot;

    public MoonRabbitModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.leftEar = this.head.getChild("left_ear");
        this.leftEarTip = this.leftEar.getChild("left_ear_tip");
        this.rightEar = this.head.getChild("right_ear");
        this.rightEarTip = this.rightEar.getChild("right_ear_tip");
        this.tail = this.body.getChild("tail");
        this.leftFrontLeg = this.body.getChild("left_front_leg");
        this.leftFrontPaw = this.leftFrontLeg.getChild("left_front_paw");
        this.rightFrontLeg = this.body.getChild("right_front_leg");
        this.rightFrontPaw = this.rightFrontLeg.getChild("right_front_paw");
        this.leftHaunch = this.body.getChild("left_haunch");
        this.leftHindFoot = this.leftHaunch.getChild("left_hind_foot");
        this.rightHaunch = this.body.getChild("right_haunch");
        this.rightHindFoot = this.rightHaunch.getChild("right_hind_foot");
    }

    /** 128x128 sheet: UVs are packed 1 texel per model pixel by the Blockbench project. */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create().texOffs(37, 0).addBox(-3.3F, -1.2F, -9.3F, 6.6F, 6.2F, 6.8F, new CubeDeformation(0.0F))
        .texOffs(49, 19).addBox(-3.45F, -0.2F, -3.1F, 6.9F, 6.0F, 5.4F, new CubeDeformation(0.0F))
        .texOffs(0, 45).addBox(-3.1F, -3.0F, -2.3F, 6.2F, 2.6F, 5.4F, new CubeDeformation(0.0F))
        .texOffs(0, 55).addBox(-1.4F, -3.3F, -1.7F, 2.8F, 0.5F, 5.4F, new CubeDeformation(0.0F))
        .texOffs(0, 19).addBox(-3.6F, -1.4F, 1.5F, 7.2F, 7.4F, 4.4F, new CubeDeformation(0.0F))
        .texOffs(57, 55).addBox(-2.5F, -0.2F, -10.2F, 5.0F, 3.2F, 1.5F, new CubeDeformation(0.0F))
        .texOffs(14, 33).addBox(2.7F, -0.8F, -7.9F, 1.0F, 4.2F, 4.2F, new CubeDeformation(0.0F))
        .texOffs(27, 33).addBox(-3.7F, -0.8F, -7.9F, 1.0F, 4.2F, 4.2F, new CubeDeformation(0.0F))
        .texOffs(84, 63).addBox(-2.7F, 2.8F, -9.6F, 5.4F, 2.0F, 1.05F, new CubeDeformation(0.0F))
        .texOffs(85, 55).addBox(2.4F, -2.8F, 1.3F, 1.5F, 1.4F, 3.0F, new CubeDeformation(0.0F))
        .texOffs(96, 55).addBox(-3.9F, -2.8F, 1.3F, 1.5F, 1.4F, 3.0F, new CubeDeformation(0.0F))
        .texOffs(44, 45).addBox(-1.9F, 4.8F, -6.1F, 3.8F, 2.0F, 6.8F, new CubeDeformation(0.0F))
        .texOffs(62, 63).addBox(1.4F, -2.0F, 3.5F, 1.6F, 1.4F, 2.2F, new CubeDeformation(0.0F))
        .texOffs(73, 63).addBox(-3.0F, -2.0F, 3.5F, 1.6F, 1.4F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 16.0F, 1.5F));

        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.2F, -6.6F, -5.0F, 8.4F, 8.6F, 8.8F, new CubeDeformation(0.0F))
        .texOffs(40, 33).addBox(-3.7F, -7.5F, -4.5F, 7.4F, 1.0F, 7.5F, new CubeDeformation(0.0F))
        .texOffs(76, 19).addBox(4.1F, -4.4F, -4.0F, 0.8F, 3.8F, 6.2F, new CubeDeformation(0.0F))
        .texOffs(93, 19).addBox(-4.9F, -4.4F, -4.0F, 0.8F, 3.8F, 6.2F, new CubeDeformation(0.0F))
        .texOffs(107, 55).addBox(-2.0F, -1.2F, -5.6F, 4.0F, 2.6F, 1.2F, new CubeDeformation(0.0F))
        .texOffs(85, 69).addBox(-1.5F, 0.7F, -5.3F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
        .texOffs(101, 63).addBox(-0.85F, -0.3F, -6.0F, 1.7F, 1.1F, 0.55F, new CubeDeformation(0.0F))
        .texOffs(0, 63).addBox(0.6F, -5.0F, -5.15F, 3.1F, 3.2F, 0.5F, new CubeDeformation(0.0F))
        .texOffs(11, 63).addBox(-3.7F, -5.0F, -5.15F, 3.1F, 3.2F, 0.5F, new CubeDeformation(0.0F))
        .texOffs(22, 63).addBox(3.9F, -3.8F, -4.2F, 0.6F, 2.2F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(29, 63).addBox(-4.5F, -3.8F, -4.2F, 0.6F, 2.2F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(94, 69).addBox(1.1F, -5.8F, -5.2F, 2.5F, 0.7F, 0.5F, new CubeDeformation(0.0F))
        .texOffs(103, 69).addBox(-3.6F, -5.8F, -5.2F, 2.5F, 0.7F, 0.5F, new CubeDeformation(0.0F))
        .texOffs(71, 69).addBox(1.4F, -0.8F, -5.55F, 1.3F, 1.8F, 0.95F, new CubeDeformation(0.0F))
        .texOffs(78, 69).addBox(-2.7F, -0.8F, -5.55F, 1.3F, 1.8F, 0.95F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -0.6F, -7.9F));

        PartDefinition left_ear = head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(27, 19).addBox(-1.55F, -10.0F, -0.8F, 2.9F, 10.6F, 1.6F, new CubeDeformation(0.0F))
        .texOffs(110, 19).addBox(-1.25F, -9.6F, -1.0F, 2.3F, 9.4F, 0.45F, new CubeDeformation(0.0F))
        .texOffs(0, 33).addBox(1.25F, -9.0F, -1.5F, 0.23F, 8.6F, 1.4F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.2F, -6.0F, -0.2F, 0.0F, 0.0F, 0.2618F));

        PartDefinition left_ear_tip = left_ear.addOrReplaceChild("left_ear_tip", CubeListBuilder.create().texOffs(108, 63).addBox(-1.35F, -6.5F, -0.7F, 2.5F, 1.0F, 1.4F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -4.0F, 0.0F));

        PartDefinition right_ear = head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(38, 19).addBox(-1.35F, -10.0F, -0.8F, 2.9F, 10.6F, 1.6F, new CubeDeformation(0.0F))
        .texOffs(119, 19).addBox(-1.05F, -9.6F, -1.0F, 2.3F, 9.4F, 0.45F, new CubeDeformation(0.0F))
        .texOffs(7, 33).addBox(-1.48F, -9.0F, -1.5F, 0.23F, 8.6F, 1.4F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.2F, -6.0F, -0.2F, 0.0F, 0.0F, -0.2618F));

        PartDefinition right_ear_tip = right_ear.addOrReplaceChild("right_ear_tip", CubeListBuilder.create().texOffs(0, 69).addBox(-1.15F, -6.5F, -0.7F, 2.5F, 1.0F, 1.4F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -4.0F, 0.0F));

        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(27, 45).addBox(-2.0F, -2.4F, 1.0F, 4.0F, 4.2F, 4.0F, new CubeDeformation(0.0F))
        .texOffs(72, 55).addBox(-1.2F, -1.6F, 2.8F, 2.4F, 3.0F, 2.8F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 1.2F, 4.5F));

        PartDefinition left_front_leg = body.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(67, 45).addBox(-1.1F, -1.6F, -0.6F, 2.2F, 5.4F, 1.8F, new CubeDeformation(0.05F)), PartPose.offset(2.2F, 2.0F, -6.5F));

        PartDefinition left_front_paw = left_front_leg.addOrReplaceChild("left_front_paw", CubeListBuilder.create().texOffs(36, 63).addBox(-1.3F, 0.1F, -1.4F, 2.6F, 1.4F, 2.4F, new CubeDeformation(0.0F))
        .texOffs(11, 69).addBox(0.4F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F))
        .texOffs(16, 69).addBox(-0.5F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F))
        .texOffs(21, 69).addBox(-1.4F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 4.0F, 0.0F));

        PartDefinition right_front_leg = body.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(78, 45).addBox(-1.1F, -1.6F, -0.6F, 2.2F, 5.4F, 1.8F, new CubeDeformation(0.05F)), PartPose.offset(-2.2F, 2.0F, -6.5F));

        PartDefinition right_front_paw = right_front_leg.addOrReplaceChild("right_front_paw", CubeListBuilder.create().texOffs(49, 63).addBox(-1.3F, 0.1F, -1.4F, 2.6F, 1.4F, 2.4F, new CubeDeformation(0.0F))
        .texOffs(26, 69).addBox(-1.25F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F))
        .texOffs(31, 69).addBox(-0.35F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F))
        .texOffs(36, 69).addBox(0.55F, 0.95F, -1.85F, 0.85F, 1.05F, 0.65F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 4.0F, 0.0F));

        PartDefinition left_haunch = body.addOrReplaceChild("left_haunch", CubeListBuilder.create().texOffs(66, 0).addBox(-2.0F, -1.8F, -2.4F, 4.2F, 6.4F, 6.2F, new CubeDeformation(0.0F))
        .texOffs(73, 33).addBox(-1.7F, -1.2F, 1.0F, 3.7F, 5.4F, 3.3F, new CubeDeformation(0.0F)), PartPose.offset(2.9F, 0.8F, 1.5F));

        PartDefinition left_hind_foot = left_haunch.addOrReplaceChild("left_hind_foot", CubeListBuilder.create().texOffs(89, 45).addBox(-1.5F, -2.2F, -0.4F, 3.4F, 4.8F, 3.0F, new CubeDeformation(0.0F))
        .texOffs(19, 55).addBox(-1.7F, 1.8F, -1.6F, 3.7F, 1.4F, 4.4F, new CubeDeformation(0.0F))
        .texOffs(41, 69).addBox(0.6F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.15F))
        .texOffs(46, 69).addBox(-0.25F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.1F))
        .texOffs(51, 69).addBox(-1.1F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.05F)), PartPose.offset(0.0F, 4.0F, 0.2F));

        PartDefinition right_haunch = body.addOrReplaceChild("right_haunch", CubeListBuilder.create().texOffs(91, 0).addBox(-2.2F, -1.8F, -2.4F, 4.2F, 6.4F, 6.2F, new CubeDeformation(0.0F))
        .texOffs(90, 33).addBox(-2.0F, -1.2F, 1.0F, 3.7F, 5.4F, 3.3F, new CubeDeformation(0.0F)), PartPose.offset(-2.9F, 0.8F, 1.5F));

        PartDefinition right_hind_foot = right_haunch.addOrReplaceChild("right_hind_foot", CubeListBuilder.create().texOffs(104, 45).addBox(-1.9F, -2.2F, -0.4F, 3.4F, 4.8F, 3.0F, new CubeDeformation(0.0F))
        .texOffs(38, 55).addBox(-2.0F, 1.8F, -1.6F, 3.7F, 1.4F, 4.4F, new CubeDeformation(0.0F))
        .texOffs(56, 69).addBox(-1.4F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.15F))
        .texOffs(61, 69).addBox(-0.55F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.1F))
        .texOffs(66, 69).addBox(0.3F, 2.15F, -1.95F, 0.8F, 1.05F, 0.65F, new CubeDeformation(0.05F)), PartPose.offset(0.0F, 4.0F, 0.2F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }
    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(MoonRabbitEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.root().getAllParts().forEach(ModelPart::resetPose);

        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;

        // Pose priority: eating > cute carrot pose > 拜月 gaze > idle. The golden-carrot clips are
        // resource-loaded from entity_animations/moon_rabbit/*.json so a resource pack can replace them.
        boolean eating = entity.isEatingGoldenCarrot();
        boolean cute = entity.isGoldenCarrotCuteActionActive();
        boolean gazing = entity.gazeAnimationState.isStarted();
        AnimationDefinition eatClip = NMAAnimationResources.get(NMAAnimationResources.MOON_RABBIT_GOLDEN_CARROT_EAT);
        AnimationDefinition cuteClip = NMAAnimationResources.get(NMAAnimationResources.MOON_RABBIT_GOLDEN_CARROT);

        if (eating && eatClip != null) {
            this.animate(entity.goldenCarrotEatAnimationState, eatClip, ageInTicks);
        } else if (cute && cuteClip != null) {
            this.animate(entity.goldenCarrotCuteAnimationState, cuteClip, ageInTicks);
        } else if (gazing) {
            this.animate(entity.gazeAnimationState, NMAAnimations.MOON_RABBIT_GAZE, ageInTicks);
        } else {
            this.animate(entity.idleAnimationState, NMAAnimations.MOON_RABBIT_IDLE, ageInTicks);
        }

        // The hop only runs when nothing else is posing the body: HOP and 拜月 both offset `body` and
        // would otherwise add up (the rabbit would sink through the floor mid-gaze).
        if (!eating && !cute && !gazing) {
            this.animateWalk(NMAAnimations.MOON_RABBIT_HOP, limbSwing, limbSwingAmount, 2.5F, 2.0F);
        }
    }

    /** Exposed for render layers and hit-part measurement that need to attach to the rabbit's head. */
    public ModelPart getHead() {
        return this.head;
    }

    public ModelPart getTail() {
        return this.tail;
    }

    public ModelPart getLeftEar() {
        return this.leftEar;
    }

    public ModelPart getRightEar() {
        return this.rightEar;
    }

    public ModelPart getLeftFrontLeg() {
        return this.leftFrontLeg;
    }

    public ModelPart getRightFrontLeg() {
        return this.rightFrontLeg;
    }

    public ModelPart getLeftHaunch() {
        return this.leftHaunch;
    }

    public ModelPart getRightHaunch() {
        return this.rightHaunch;
    }
}
