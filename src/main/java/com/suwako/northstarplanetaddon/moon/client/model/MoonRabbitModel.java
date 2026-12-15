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
 * pink inners, big dark indigo eyes with white glints and a pink nose, a teal saddle patch across
 * the back, round haunches and a flower-shaped puff tail). Every cube comes from the Blockbench
 * project {@code build/scratch/models/moon_rabbit.bbmodel} and the 128x128 box-UV texture sheet is
 * exported from the same project — do not hand-edit the coordinates here without re-exporting, or
 * the texture stops lining up.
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
 * (1.0 block) up and the ear tips 24 px (1.5 blocks) up. The {@code 0.6 x 1.15} hitbox covers body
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

        PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create()
                , PartPose.offset(0F, 17F, 0F));
        PartDefinition body_slope = body.addOrReplaceChild("body_slope", CubeListBuilder.create()
                .texOffs(0, 19).addBox(-4.5F, -3F, -5F, 9F, 7F, 12F, new CubeDeformation(0F))
                , PartPose.offsetAndRotation(0F, 0F, 0F, -0.3142F, 0F, 0F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(43, 0).addBox(-4F, -6F, -5F, 8F, 7F, 8F, new CubeDeformation(0F))
                .texOffs(59, 20).addBox(1F, -1F, -6F, 4F, 3F, 3F, new CubeDeformation(0F))
                .texOffs(74, 20).addBox(-5F, -1F, -6F, 4F, 3F, 3F, new CubeDeformation(0F))
                .texOffs(111, 20).addBox(-1F, -1F, -6F, 2F, 3F, 2F, new CubeDeformation(0F))
                , PartPose.offset(0F, -3F, -3F));
        PartDefinition left_ear = head.addOrReplaceChild("left_ear", CubeListBuilder.create()
                .texOffs(19, 20).addBox(-1.5F, -5F, -1F, 3F, 6F, 2F, new CubeDeformation(0F))
                , PartPose.offsetAndRotation(-2.5F, -6F, -1F, 0F, 0F, 0.1745F));
        PartDefinition left_ear_tip = left_ear.addOrReplaceChild("left_ear_tip", CubeListBuilder.create()
                .texOffs(0, 30).addBox(-1.5F, -3F, -1F, 3F, 3F, 2F, new CubeDeformation(0F))
                , PartPose.offset(0F, -5F, 0F));
        PartDefinition right_ear = head.addOrReplaceChild("right_ear", CubeListBuilder.create()
                .texOffs(30, 20).addBox(-1.5F, -5F, -1F, 3F, 6F, 2F, new CubeDeformation(0F))
                , PartPose.offsetAndRotation(2.5F, -6F, -1F, 0F, 0F, -0.1745F));
        PartDefinition right_ear_tip = right_ear.addOrReplaceChild("right_ear_tip", CubeListBuilder.create()
                .texOffs(11, 30).addBox(-1.5F, -3F, -1F, 3F, 3F, 2F, new CubeDeformation(0F))
                , PartPose.offset(0F, -5F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(40, 30).addBox(-2F, -1F, 2F, 4F, 2F, 2F, new CubeDeformation(0F))
                .texOffs(89, 20).addBox(-1F, -2F, 2.15F, 2F, 4F, 2F, new CubeDeformation(0F))
                .texOffs(98, 20).addBox(-1.3F, -1.3F, 1F, 2F, 2F, 4F, new CubeDeformation(0F))
                , PartPose.offset(0F, 1F, 5F));
        PartDefinition left_front_leg = body.addOrReplaceChild("left_front_leg", CubeListBuilder.create()
                .texOffs(41, 20).addBox(-1F, -2F, -1F, 2F, 6F, 2F, new CubeDeformation(0F))
                , PartPose.offset(-2F, 1F, -4F));
        PartDefinition left_front_paw = left_front_leg.addOrReplaceChild("left_front_paw", CubeListBuilder.create()
                .texOffs(22, 30).addBox(-1F, 0F, -1F, 2F, 2F, 2F, new CubeDeformation(0F))
                , PartPose.offset(0F, 4F, -1F));
        PartDefinition right_front_leg = body.addOrReplaceChild("right_front_leg", CubeListBuilder.create()
                .texOffs(50, 20).addBox(-1F, -2F, -1F, 2F, 6F, 2F, new CubeDeformation(0F))
                , PartPose.offset(2F, 1F, -4F));
        PartDefinition right_front_paw = right_front_leg.addOrReplaceChild("right_front_paw", CubeListBuilder.create()
                .texOffs(31, 30).addBox(-1F, 0F, -1F, 2F, 2F, 2F, new CubeDeformation(0F))
                , PartPose.offset(0F, 4F, -1F));
        PartDefinition left_haunch = body.addOrReplaceChild("left_haunch", CubeListBuilder.create()
                , PartPose.offset(-5F, 3F, 2.5F));
        PartDefinition left_haunch_block = left_haunch.addOrReplaceChild("left_haunch_block", CubeListBuilder.create()
                .texOffs(76, 0).addBox(-1F, -4F, -1.5F, 2F, 6F, 5F, new CubeDeformation(0F))
                , PartPose.offset(0F, 0F, 0F));
        PartDefinition left_hind_foot = left_haunch.addOrReplaceChild("left_hind_foot", CubeListBuilder.create()
                .texOffs(106, 0).addBox(-1F, 0F, -3F, 2F, 2F, 7F, new CubeDeformation(0F))
                , PartPose.offset(0F, 2F, -0.5F));
        PartDefinition right_haunch = body.addOrReplaceChild("right_haunch", CubeListBuilder.create()
                , PartPose.offset(5F, 3F, 2.5F));
        PartDefinition right_haunch_block = right_haunch.addOrReplaceChild("right_haunch_block", CubeListBuilder.create()
                .texOffs(91, 0).addBox(-1F, -4F, -1.5F, 2F, 6F, 5F, new CubeDeformation(0F))
                , PartPose.offset(0F, 0F, 0F));
        PartDefinition right_hind_foot = right_haunch.addOrReplaceChild("right_hind_foot", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-1F, 0F, -3F, 2F, 2F, 7F, new CubeDeformation(0F))
                , PartPose.offset(0F, 2F, -0.5F));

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
