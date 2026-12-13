package com.suwako.northstarplanetaddon.moon.client.model;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.entity.MoonShellCrabAnimation;
import com.suwako.northstarplanetaddon.moon.entity.MoonShellCrabEntity;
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
 * 月壳蟹 / Moon Shell Crab model.
 * <p>
 * Rebuilt from the reference turnaround: a low, very wide crab (22 x 7.75 model px, aspect ≈ 2.8 : 1)
 * carrying a <em>flat round</em> mooncake on its back. The cake is a 12-sided disc — {@code cake_lower}
 * (diameter 10.6 x 1.7 thick) + {@code cake_top} (9.95 x 0.45), a teal band in the shoulder groove and
 * the stamped face on top (raised 12-sided rim, square medallion, eight radial ribs). Total cake
 * thickness is 2.6 px on a 10.6 px diameter (0.25): a disc, not a tiered cake stand. Column checklist
 * from the design doc §5.1.2: teal band on the
 * dome rim, two thin eye stalks with gold tips and dark brow lines, six three-segment legs in three
 * pairs, and two three-segment claws that reach past the body radius.
 * <p>
 * Geometry comes from {@code build/scratch/models/moon_shell_crab.bbmodel}; the 128x256 texture is
 * packed 1 texel per model pixel, so do not hand-edit coordinates without re-exporting.
 * <p>
 * Skeleton — the old model had {@code shell}, {@code shell_top}, {@code head}, both claws and all six
 * legs as <em>siblings</em>, so the idle/walk clips that move {@code shell} left the legs and claws
 * behind. Everything now hangs off {@code shell}:
 * <pre>
 *   shell
 *    +- shell_top            (mooncake dome, teal rim ring)
 *    +- head                 (face plate, eye stalks, eyes, brows, mandibles, antennae)
 *    +- left_claw -- left_claw_fore -- left_claw_pincer -+- left_claw_finger_upper
 *    |                                                  +- left_claw_finger_lower
 *    +- right_claw ... (mirror)
 *    +- left/mid/back_leg(_lower) x left+right
 * </pre>
 * Ground plane is model {@code y = 24}; the stamped cake face reaches 7.75 px (0.48 blocks), the eye
 * stalk tips 8.5 px (0.53) and the claw tips 11.2 px out from the centre.
 */
public class MoonShellCrabModel extends HierarchicalModel<MoonShellCrabEntity> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "moon_shell_crab"), "main");

    private final ModelPart root;
    private final ModelPart shell;
    private final ModelPart shellTop;
    private final ModelPart head;
    private final ModelPart leftClaw;
    private final ModelPart leftClawFore;
    private final ModelPart leftClawPincer;
    private final ModelPart leftClawFingerUpper;
    private final ModelPart leftClawFingerLower;
    private final ModelPart rightClaw;
    private final ModelPart rightClawFore;
    private final ModelPart rightClawPincer;
    private final ModelPart rightClawFingerUpper;
    private final ModelPart rightClawFingerLower;
    private final ModelPart leftLegFront;
    private final ModelPart leftLegFrontLower;
    private final ModelPart rightLegFront;
    private final ModelPart rightLegFrontLower;
    private final ModelPart leftLegMid;
    private final ModelPart leftLegMidLower;
    private final ModelPart rightLegMid;
    private final ModelPart rightLegMidLower;
    private final ModelPart leftLegBack;
    private final ModelPart leftLegBackLower;
    private final ModelPart rightLegBack;
    private final ModelPart rightLegBackLower;

    public MoonShellCrabModel(ModelPart root) {
        this.root = root;
        this.shell = root.getChild("shell");
        this.shellTop = this.shell.getChild("shell_top");
        this.head = this.shell.getChild("head");
        this.leftClaw = this.shell.getChild("left_claw");
        this.leftClawFore = this.leftClaw.getChild("left_claw_fore");
        this.leftClawPincer = this.leftClawFore.getChild("left_claw_pincer");
        this.leftClawFingerUpper = this.leftClawPincer.getChild("left_claw_finger_upper");
        this.leftClawFingerLower = this.leftClawPincer.getChild("left_claw_finger_lower");
        this.rightClaw = this.shell.getChild("right_claw");
        this.rightClawFore = this.rightClaw.getChild("right_claw_fore");
        this.rightClawPincer = this.rightClawFore.getChild("right_claw_pincer");
        this.rightClawFingerUpper = this.rightClawPincer.getChild("right_claw_finger_upper");
        this.rightClawFingerLower = this.rightClawPincer.getChild("right_claw_finger_lower");
        this.leftLegFront = this.shell.getChild("left_leg_front");
        this.leftLegFrontLower = this.leftLegFront.getChild("left_leg_front_lower");
        this.rightLegFront = this.shell.getChild("right_leg_front");
        this.rightLegFrontLower = this.rightLegFront.getChild("right_leg_front_lower");
        this.leftLegMid = this.shell.getChild("left_leg_mid");
        this.leftLegMidLower = this.leftLegMid.getChild("left_leg_mid_lower");
        this.rightLegMid = this.shell.getChild("right_leg_mid");
        this.rightLegMidLower = this.rightLegMid.getChild("right_leg_mid_lower");
        this.leftLegBack = this.shell.getChild("left_leg_back");
        this.leftLegBackLower = this.leftLegBack.getChild("left_leg_back_lower");
        this.rightLegBack = this.shell.getChild("right_leg_back");
        this.rightLegBackLower = this.rightLegBack.getChild("right_leg_back_lower");
    }

    /** 128x128 sheet; UVs are packed 1 texel per model pixel. */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition shell = partdefinition.addOrReplaceChild("shell", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, -2.8F, -5.2F, 14.0F, 3.4F, 10.4F, new CubeDeformation(0.0F))
        .texOffs(51, 0).addBox(-7.5F, -0.4F, -5.7F, 15.0F, 1.4F, 11.4F, new CubeDeformation(0.0F))
        .texOffs(81, 44).addBox(-6.2F, 0.1F, -4.4F, 12.4F, 0.9F, 8.8F, new CubeDeformation(0.05F))
        .texOffs(0, 72).addBox(-6.6F, -0.5F, -6.15F, 13.2F, 1.3F, 1.15F, new CubeDeformation(0.0F))
        .texOffs(33, 72).addBox(-6.6F, -0.5F, 5.0F, 13.2F, 1.3F, 1.15F, new CubeDeformation(0.0F))
        .texOffs(0, 16).addBox(6.7F, -2.4F, -4.6F, 0.65F, 2.0F, 9.2F, new CubeDeformation(0.0F))
        .texOffs(23, 16).addBox(-7.35F, -2.4F, -4.6F, 0.65F, 2.0F, 9.2F, new CubeDeformation(0.0F))
        .texOffs(66, 72).addBox(-2.6F, -0.6F, 4.8F, 5.2F, 1.5F, 1.2F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 21.6F, 0.0F));

        PartDefinition shell_top = shell.addOrReplaceChild("shell_top", CubeListBuilder.create().texOffs(11, 66).addBox(-5.313F, -1.9F, -1.424F, 10.626F, 1.7F, 2.848F, new CubeDeformation(0.0F))
        .texOffs(75, 16).addBox(-1.424F, -1.825F, -5.313F, 2.848F, 1.55F, 10.626F, new CubeDeformation(0.0F))
        .texOffs(78, 82).addBox(-4.975F, -2.3F, -1.333F, 9.95F, 0.45F, 2.666F, new CubeDeformation(0.0F))
        .texOffs(27, 44).addBox(-1.333F, -2.225F, -4.975F, 2.666F, 0.3F, 9.95F, new CubeDeformation(0.0F))
        .texOffs(54, 87).addBox(-5.119F, -2.075F, -1.372F, 10.238F, 0.3F, 2.744F, new CubeDeformation(0.0F))
        .texOffs(58, 30).addBox(-1.372F, -2.0F, -5.119F, 2.744F, 0.15F, 10.238F, new CubeDeformation(0.1F))
        .texOffs(88, 92).addBox(-3.5F, -2.75F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offset(0.0F, -2.6F, 0.0F));

        PartDefinition stamp_rib_8_r1 = shell_top.addOrReplaceChild("stamp_rib_8_r1", CubeListBuilder.create().texOffs(98, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.15F)), PartPose.offsetAndRotation(-2.2173F, -2.5F, -0.9184F, 0.0F, 1.1781F, 0.0F));

        PartDefinition stamp_rib_7_r1 = shell_top.addOrReplaceChild("stamp_rib_7_r1", CubeListBuilder.create().texOffs(91, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.9184F, -2.5F, -2.2173F, 0.0F, 0.3927F, 0.0F));

        PartDefinition stamp_rib_6_r1 = shell_top.addOrReplaceChild("stamp_rib_6_r1", CubeListBuilder.create().texOffs(84, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.9184F, -2.5F, -2.2173F, 0.0F, -0.3927F, 0.0F));

        PartDefinition stamp_rib_5_r1 = shell_top.addOrReplaceChild("stamp_rib_5_r1", CubeListBuilder.create().texOffs(77, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.15F)), PartPose.offsetAndRotation(2.2173F, -2.5F, -0.9184F, 0.0F, -1.1781F, 0.0F));

        PartDefinition stamp_rib_4_r1 = shell_top.addOrReplaceChild("stamp_rib_4_r1", CubeListBuilder.create().texOffs(70, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.15F)), PartPose.offsetAndRotation(2.2173F, -2.5F, 0.9184F, 0.0F, -1.9635F, 0.0F));

        PartDefinition stamp_rib_3_r1 = shell_top.addOrReplaceChild("stamp_rib_3_r1", CubeListBuilder.create().texOffs(63, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.9184F, -2.5F, 2.2173F, 0.0F, -2.7489F, 0.0F));

        PartDefinition stamp_rib_2_r1 = shell_top.addOrReplaceChild("stamp_rib_2_r1", CubeListBuilder.create().texOffs(56, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.9184F, -2.5F, 2.2173F, 0.0F, 2.7489F, 0.0F));

        PartDefinition stamp_rib_1_r1 = shell_top.addOrReplaceChild("stamp_rib_1_r1", CubeListBuilder.create().texOffs(49, 97).addBox(-0.31F, -0.21F, -0.725F, 0.62F, 0.42F, 1.45F, new CubeDeformation(0.15F)), PartPose.offsetAndRotation(-2.2173F, -2.5F, 0.9184F, 0.0F, 1.9635F, 0.0F));

        PartDefinition stamp_medallion_r1 = shell_top.addOrReplaceChild("stamp_medallion_r1", CubeListBuilder.create().texOffs(29, 92).addBox(-1.237F, -0.225F, -1.237F, 2.474F, 0.45F, 2.474F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 0.7854F, 0.0F));

        PartDefinition stamp_rim_12_r1 = shell_top.addOrReplaceChild("stamp_rim_12_r1", CubeListBuilder.create().texOffs(42, 97).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F))
        .texOffs(0, 92).addBox(-5.119F, 0.575F, -1.372F, 10.238F, 0.05F, 2.744F, new CubeDeformation(0.1F))
        .texOffs(29, 30).addBox(-1.372F, 0.5F, -5.119F, 2.744F, 0.2F, 10.238F, new CubeDeformation(0.1F))
        .texOffs(27, 87).addBox(-4.975F, 0.35F, -1.333F, 9.95F, 0.2F, 2.666F, new CubeDeformation(0.0F))
        .texOffs(0, 44).addBox(-1.333F, 0.275F, -4.975F, 2.666F, 0.35F, 9.95F, new CubeDeformation(0.0F))
        .texOffs(69, 66).addBox(-5.313F, 0.75F, -1.424F, 10.626F, 1.45F, 2.848F, new CubeDeformation(0.0F))
        .texOffs(46, 16).addBox(-1.424F, 0.675F, -5.313F, 2.848F, 1.6F, 10.626F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, -0.5236F, 0.0F));

        PartDefinition stamp_rim_11_r1 = shell_top.addOrReplaceChild("stamp_rim_11_r1", CubeListBuilder.create().texOffs(35, 97).addBox(-3.5F, -0.225F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, -1.0472F, 0.0F));

        PartDefinition stamp_rim_10_r1 = shell_top.addOrReplaceChild("stamp_rim_10_r1", CubeListBuilder.create().texOffs(28, 97).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, -1.5708F, 0.0F));

        PartDefinition stamp_rim_9_r1 = shell_top.addOrReplaceChild("stamp_rim_9_r1", CubeListBuilder.create().texOffs(21, 97).addBox(-3.5F, -0.225F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, -2.0944F, 0.0F));

        PartDefinition stamp_rim_8_r1 = shell_top.addOrReplaceChild("stamp_rim_8_r1", CubeListBuilder.create().texOffs(14, 97).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, -2.618F, 0.0F));

        PartDefinition stamp_rim_7_r1 = shell_top.addOrReplaceChild("stamp_rim_7_r1", CubeListBuilder.create().texOffs(7, 97).addBox(-3.5F, -0.225F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 3.1416F, 0.0F));

        PartDefinition stamp_rim_6_r1 = shell_top.addOrReplaceChild("stamp_rim_6_r1", CubeListBuilder.create().texOffs(0, 97).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 2.618F, 0.0F));

        PartDefinition stamp_rim_5_r1 = shell_top.addOrReplaceChild("stamp_rim_5_r1", CubeListBuilder.create().texOffs(116, 92).addBox(-3.5F, -0.225F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 2.0944F, 0.0F));

        PartDefinition stamp_rim_4_r1 = shell_top.addOrReplaceChild("stamp_rim_4_r1", CubeListBuilder.create().texOffs(109, 92).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 1.5708F, 0.0F));

        PartDefinition stamp_rim_3_r1 = shell_top.addOrReplaceChild("stamp_rim_3_r1", CubeListBuilder.create().texOffs(102, 92).addBox(-3.5F, -0.225F, -0.947F, 0.55F, 0.45F, 1.894F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 1.0472F, 0.0F));

        PartDefinition stamp_rim_2_r1 = shell_top.addOrReplaceChild("stamp_rim_2_r1", CubeListBuilder.create().texOffs(95, 92).addBox(-3.5F, -0.245F, -0.947F, 0.55F, 0.49F, 1.894F, new CubeDeformation(0.0F))
        .texOffs(87, 30).addBox(-1.372F, 0.55F, -5.119F, 2.744F, 0.1F, 10.238F, new CubeDeformation(0.05F))
        .texOffs(83, 87).addBox(-5.119F, 0.475F, -1.372F, 10.238F, 0.25F, 2.744F, new CubeDeformation(0.1F))
        .texOffs(54, 44).addBox(-1.333F, 0.325F, -4.975F, 2.666F, 0.25F, 9.95F, new CubeDeformation(0.0F))
        .texOffs(0, 87).addBox(-4.975F, 0.25F, -1.333F, 9.95F, 0.4F, 2.666F, new CubeDeformation(0.0F))
        .texOffs(0, 30).addBox(-1.424F, 0.725F, -5.313F, 2.848F, 1.5F, 10.626F, new CubeDeformation(0.0F))
        .texOffs(40, 66).addBox(-5.313F, 0.65F, -1.424F, 10.626F, 1.65F, 2.848F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.525F, 0.0F, 0.0F, 0.5236F, 0.0F));

        PartDefinition head = shell.addOrReplaceChild("head", CubeListBuilder.create().texOffs(83, 72).addBox(-3.6F, -1.8F, -1.5F, 7.2F, 2.0F, 1.5F, new CubeDeformation(0.0F))
        .texOffs(104, 72).addBox(-3.0F, 0.0F, -1.3F, 6.0F, 1.8F, 1.3F, new CubeDeformation(0.05F))
        .texOffs(121, 72).addBox(1.9F, -3.8F, -1.3F, 0.8F, 2.2F, 0.8F, new CubeDeformation(0.0F))
        .texOffs(0, 77).addBox(-2.7F, -3.8F, -1.3F, 0.8F, 2.2F, 0.8F, new CubeDeformation(0.0F))
        .texOffs(105, 97).addBox(1.8F, -4.7F, -1.4F, 1.0F, 0.9F, 1.0F, new CubeDeformation(0.0F))
        .texOffs(110, 97).addBox(-2.8F, -4.7F, -1.4F, 1.0F, 0.9F, 1.0F, new CubeDeformation(0.0F))
        .texOffs(42, 92).addBox(1.7F, -5.3F, -1.45F, 1.2F, 0.6F, 1.1F, new CubeDeformation(0.0F))
        .texOffs(51, 92).addBox(-2.9F, -5.3F, -1.45F, 1.2F, 0.6F, 1.1F, new CubeDeformation(0.0F))
        .texOffs(60, 92).addBox(0.4F, 0.9F, -1.6F, 1.5F, 1.1F, 0.7F, new CubeDeformation(0.0F))
        .texOffs(67, 92).addBox(-1.9F, 0.9F, -1.6F, 1.5F, 1.1F, 0.7F, new CubeDeformation(0.0F))
        .texOffs(74, 92).addBox(2.7F, -1.6F, -2.6F, 0.4F, 0.4F, 1.5F, new CubeDeformation(0.0F))
        .texOffs(81, 92).addBox(-3.1F, -1.6F, -2.6F, 0.4F, 0.4F, 1.5F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -1.4F, -5.4F));

        PartDefinition left_claw = shell.addOrReplaceChild("left_claw", CubeListBuilder.create().texOffs(34, 56).addBox(-0.2F, -1.5F, -2.0F, 2.1F, 2.2F, 3.6F, new CubeDeformation(0.05F))
        .texOffs(90, 56).addBox(1.5F, -1.3F, -1.4F, 1.0F, 1.9F, 2.8F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(6.6F, -0.9F, -1.0F, 0.0F, 0.3491F, 0.0F));

        PartDefinition left_claw_fore = left_claw.addOrReplaceChild("left_claw_fore", CubeListBuilder.create().texOffs(64, 56).addBox(0.0F, -1.3F, -2.6F, 1.5F, 1.9F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(1.9F, 0.0F, 0.0F));

        PartDefinition left_claw_pincer = left_claw_fore.addOrReplaceChild("left_claw_pincer", CubeListBuilder.create().texOffs(0, 56).addBox(-0.5F, -1.7F, -4.2F, 2.0F, 2.8F, 6.0F, new CubeDeformation(0.0F)), PartPose.offset(1.2F, 0.0F, 0.0F));

        PartDefinition left_claw_finger_upper = left_claw_pincer.addOrReplaceChild("left_claw_finger_upper", CubeListBuilder.create().texOffs(99, 56).addBox(-0.65F, -0.4F, -2.6F, 1.3F, 1.0F, 2.6F, new CubeDeformation(0.0F)), PartPose.offset(0.55F, -1.2F, -3.8F));

        PartDefinition left_claw_finger_lower = left_claw_pincer.addOrReplaceChild("left_claw_finger_lower", CubeListBuilder.create().texOffs(5, 77).addBox(-0.65F, -0.6F, -2.6F, 1.3F, 1.0F, 2.6F, new CubeDeformation(0.0F)), PartPose.offset(0.55F, 0.6F, -3.8F));

        PartDefinition right_claw = shell.addOrReplaceChild("right_claw", CubeListBuilder.create().texOffs(49, 56).addBox(-1.9F, -1.5F, -2.0F, 2.1F, 2.2F, 3.6F, new CubeDeformation(0.05F))
        .texOffs(110, 56).addBox(-2.5F, -1.3F, -1.4F, 1.0F, 1.9F, 2.8F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(-6.6F, -0.9F, -1.0F, 0.0F, -0.3491F, 0.0F));

        PartDefinition right_claw_fore = right_claw.addOrReplaceChild("right_claw_fore", CubeListBuilder.create().texOffs(77, 56).addBox(-1.5F, -1.3F, -2.6F, 1.5F, 1.9F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.9F, 0.0F, 0.0F));

        PartDefinition right_claw_pincer = right_claw_fore.addOrReplaceChild("right_claw_pincer", CubeListBuilder.create().texOffs(17, 56).addBox(-1.5F, -1.7F, -4.2F, 2.0F, 2.8F, 6.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.2F, 0.0F, 0.0F));

        PartDefinition right_claw_finger_upper = right_claw_pincer.addOrReplaceChild("right_claw_finger_upper", CubeListBuilder.create().texOffs(0, 66).addBox(-0.65F, -0.4F, -2.6F, 1.3F, 1.0F, 2.6F, new CubeDeformation(0.0F)), PartPose.offset(-0.55F, -1.2F, -3.8F));

        PartDefinition right_claw_finger_lower = right_claw_pincer.addOrReplaceChild("right_claw_finger_lower", CubeListBuilder.create().texOffs(16, 77).addBox(-0.65F, -0.6F, -2.6F, 1.3F, 1.0F, 2.6F, new CubeDeformation(0.0F)), PartPose.offset(-0.55F, 0.6F, -3.8F));

        PartDefinition left_leg_front = shell.addOrReplaceChild("left_leg_front", CubeListBuilder.create().texOffs(27, 77).addBox(-0.4F, -0.4F, -0.9F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.0F)), PartPose.offset(6.6F, -0.6F, -3.4F));

        PartDefinition left_leg_front_lower = left_leg_front.addOrReplaceChild("left_leg_front_lower", CubeListBuilder.create().texOffs(36, 77).addBox(-0.5F, 0.0F, -0.9F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(45, 77).addBox(-0.3F, 0.9F, -1.4F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(1.0F, 1.2F, -0.4F));

        PartDefinition right_leg_front = shell.addOrReplaceChild("right_leg_front", CubeListBuilder.create().texOffs(114, 77).addBox(-1.3F, -0.4F, -0.9F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.0F)), PartPose.offset(-6.6F, -0.6F, -3.4F));

        PartDefinition right_leg_front_lower = right_leg_front.addOrReplaceChild("right_leg_front_lower", CubeListBuilder.create().texOffs(0, 82).addBox(-0.9F, 0.0F, -0.9F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(9, 82).addBox(-1.2F, 0.9F, -1.4F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(-1.0F, 1.2F, -0.4F));

        PartDefinition left_leg_mid = shell.addOrReplaceChild("left_leg_mid", CubeListBuilder.create().texOffs(56, 77).addBox(-0.4F, -0.4F, -0.9F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.0F)), PartPose.offset(6.8F, -0.6F, 0.2F));

        PartDefinition left_leg_mid_lower = left_leg_mid.addOrReplaceChild("left_leg_mid_lower", CubeListBuilder.create().texOffs(65, 77).addBox(-0.5F, 0.0F, -1.3F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(74, 77).addBox(-0.3F, 0.9F, -1.8F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(1.0F, 1.2F, 0.0F));

        PartDefinition right_leg_mid = shell.addOrReplaceChild("right_leg_mid", CubeListBuilder.create().texOffs(20, 82).addBox(-1.3F, -0.4F, -0.9F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.0F)), PartPose.offset(-6.8F, -0.6F, 0.2F));

        PartDefinition right_leg_mid_lower = right_leg_mid.addOrReplaceChild("right_leg_mid_lower", CubeListBuilder.create().texOffs(29, 82).addBox(-0.9F, 0.0F, -1.3F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(38, 82).addBox(-1.2F, 0.9F, -1.8F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(-1.0F, 1.2F, 0.0F));

        PartDefinition left_leg_back = shell.addOrReplaceChild("left_leg_back", CubeListBuilder.create().texOffs(85, 77).addBox(-0.4F, -0.4F, -0.7F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.05F)), PartPose.offset(6.6F, -0.6F, 3.6F));

        PartDefinition left_leg_back_lower = left_leg_back.addOrReplaceChild("left_leg_back_lower", CubeListBuilder.create().texOffs(94, 77).addBox(-0.5F, 0.0F, -0.7F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(103, 77).addBox(-0.3F, 0.9F, -1.0F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(1.0F, 1.2F, 0.4F));

        PartDefinition right_leg_back = shell.addOrReplaceChild("right_leg_back", CubeListBuilder.create().texOffs(49, 82).addBox(-1.3F, -0.4F, -0.7F, 1.7F, 1.8F, 1.7F, new CubeDeformation(0.05F)), PartPose.offset(-6.6F, -0.6F, 3.6F));

        PartDefinition right_leg_back_lower = right_leg_back.addOrReplaceChild("right_leg_back_lower", CubeListBuilder.create().texOffs(58, 82).addBox(-0.9F, 0.0F, -0.7F, 1.4F, 1.5F, 1.4F, new CubeDeformation(0.0F))
        .texOffs(67, 82).addBox(-1.2F, 0.9F, -1.0F, 1.5F, 0.9F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(-1.0F, 1.2F, 0.4F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }
    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(MoonShellCrabEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.root().getAllParts().forEach(ModelPart::resetPose);

        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;

        // Combat clips win over the peaceful behaviour; they also suppress the scuttle cycle so the
        // claw wind-up / release frames stay readable.
        boolean combat = entity.getCombatAnimation() != MoonShellCrabAnimation.IDLE;
        boolean gazing = entity.gazeAnimationState.isStarted();
        if (entity.pinchAnimationState.isStarted()) {
            this.animate(entity.pinchAnimationState, NMAAnimations.MOON_SHELL_CRAB_PINCH, ageInTicks);
        } else if (entity.throwAnimationState.isStarted()) {
            this.animate(entity.throwAnimationState, NMAAnimations.MOON_SHELL_CRAB_THROW, ageInTicks);
        } else if (gazing) {
            this.animate(entity.gazeAnimationState, NMAAnimations.MOON_SHELL_CRAB_GAZE, ageInTicks);
        } else {
            this.animate(entity.idleAnimationState, NMAAnimations.MOON_SHELL_CRAB_IDLE, ageInTicks);
        }
        // 举螯望月 also offsets `shell` / `shell_top` / the claws, and so does the scuttle cycle, so the
        // walk must be suppressed while gazing as well — otherwise the crab rears up and scuttles at
        // the same time and the raised claws sink into the shell.
        if (!combat && !gazing) {
            this.animateWalk(NMAAnimations.MOON_SHELL_CRAB_WALK, limbSwing, limbSwingAmount, 2.0F, 1.5F);
        }
    }

    public ModelPart getShell() {
        return this.shell;
    }

    public ModelPart getShellTop() {
        return this.shellTop;
    }

    public ModelPart getHead() {
        return this.head;
    }

    public ModelPart getLeftClaw() {
        return this.leftClaw;
    }

    public ModelPart getRightClaw() {
        return this.rightClaw;
    }
}
