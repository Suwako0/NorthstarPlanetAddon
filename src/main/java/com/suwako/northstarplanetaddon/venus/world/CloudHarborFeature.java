package com.suwako.northstarplanetaddon.venus.world;

import com.mojang.serialization.Codec;
import com.suwako.northstarplanetaddon.common.ModRefs;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;

/**
 * 云港遗迹（Cloud Harbor Ruins）。
 *
 * <p>依据四层建筑蓝图，全面采用<b>机械动力（Create）</b>、<b>北极星（Northstar）</b>
 * 与<b>本北极星附属模组（Northstar Planet Addon）</b>方块构筑的金星浮空蒸汽机械港口遗迹
 * （外接体量 30×37×22，水平范围严格控制在 origin 周围 [-15, +15] 以内）：</p>
 * <ul>
 *   <li><b>Layer 1 浮空岛基底</b>：云岩 / 金星石 / 金星深层石 / 火山岩 / 焦黑岩多瓣倒锥岩体，
 *       外缘草皮苔藓，下垂金星藤蔓与发光金星藤蔓、悬链重锤；</li>
 *   <li><b>Layer 2 主甲板与悬臂栈桥</b>：安山/黄铜机壳与卡洛里安深木框架甲板、货箱保险库与捆扎纸箱堆、
 *       机械动力金属桁架与安山脚手架斜撑悬臂栈桥、黄/白风帆条纹遮阳棚、带齿轮箱/绳索滑轮/钨块配重的港口起重机；</li>
 *   <li><b>Layer 3 港务木屋与锅炉房</b>：西南港务木屋（安山小砖与金星石砖基座、云杉玻璃窗、辉绿/风化铜瓦尖顶、
 *       北极星天文台桌）；东北深板岩砖与北极星钨板锅炉房（三联工业铁窗扶壁、正面黄铜飞轮/流体储罐/铜管/铜阀/高炉、
 *       一完整一破损双涂蜡铜瓦大烟囱配蒸汽汽笛与冒烟篝火、钨板与金属桁架高架桥）；</li>
 *   <li><b>Layer 4 钟楼塔、氧化铜瓦穹顶与废墟翼楼</b>：切制安山砖/月石砖/辉绿青苔砖 7×7 主塔、
 *       正面 9×9 黄铜/火车机壳/红铜瓦巨型齿轮（中心大齿轮与传动杆贯通塔内二层齿轮机房，嵌入硫晶块与真空传感器）、
 *       红铜砖外挑檐口、涂蜡氧化铜瓦穹顶、铁栏风标与北极星铁齿轮顶饰；</li>
 *   <li><b>玩法保留</b>：主塔一层圣坛保底 1 个弹道校准器宝箱（{@code chests/cloud_harbor_calibrator}），
 *       全岛分布 4 个战利品箱（{@code chests/cloud_harbor}），主甲板按 75% 概率刷新手持压力锤的黄铜执事。</li>
 * </ul>
 */
public class CloudHarborFeature extends Feature<NoneFeatureConfiguration> {

    private static final ResourceKey<LootTable> CHEST_LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, VenusModule.id("chests/cloud_harbor"));
    private static final ResourceKey<LootTable> CALIBRATOR_LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, VenusModule.id("chests/cloud_harbor_calibrator"));

    // 缓冲坐标系范围：dx in [-16, 16], dy in [-13, 27], dz in [-16, 16]
    private static final int MIN_X = -16;
    private static final int MAX_X = 16;
    private static final int MIN_Y = -13;
    private static final int MAX_Y = 27;
    private static final int MIN_Z = -16;
    private static final int MAX_Z = 16;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState COARSE_DIRT = Blocks.COARSE_DIRT.defaultBlockState();
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState();
    private static final BlockState SPRUCE_PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState SPRUCE_FENCE = Blocks.SPRUCE_FENCE.defaultBlockState();
    private static final BlockState CHAIN_Y = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y);
    private static final BlockState CHAIN_X = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.X);
    private static final BlockState COBWEB = Blocks.COBWEB.defaultBlockState();

    public CloudHarborFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        // 运行期解析全部 Create / Northstar / Addon 方块（绝不在静态初始化期查注册表）
        Palette p = new Palette();
        Canvas canvas = new Canvas();

        // Layer 1: 浮空岛基底
        buildFloatingIslandBase(canvas, p, random);

        // Layer 2: 主甲板、前左石阶、货箱区、悬臂栈桥、黄白风帆遮阳棚与港口起重机
        buildMainDeckAndStairs(canvas, p, random);
        buildCantileveredGantry(canvas, p, random);
        buildStripedAwning(canvas, p);
        buildHarborCrane(canvas, p);

        // Layer 3: 西南港务木屋 & 东北深板岩钨板锅炉房（双铜瓦烟囱）
        buildHarborCabin(canvas, p, random);
        buildBoilerHouse(canvas, p, random);

        // Layer 4: 中央钟楼塔、高架桥、9×9 巨型齿轮、红铜檐口、氧化铜瓦穹顶与东西翼楼/残垣
        buildClockworkTowerAndWings(canvas, p, random);
        buildTowerToBoilerBridge(canvas, p);
        buildGiantClockworkWheel(canvas, p);
        buildRuinedWestBastion(canvas, p, random);

        // 表面藤蔓、金星悬藤、锁链与草丛细节
        applyFinishingDetails(canvas, p, random);

        // 写入世界并做栏杆/石墙/楼梯/管道邻接刷新 + 战利品箱绑定
        canvas.flushToWorld(level, origin, p, random);

        // 守卫（黄铜执事，主甲板开阔处）
        spawnGuard(level, origin, random);

        return true;
    }

    // =========================================================================
    // Layer 1: Floating Island Base
    // =========================================================================

    private void buildFloatingIslandBase(Canvas c, Palette p, RandomSource random) {
        for (int dx = -14; dx <= 13; dx++) {
            for (int dz = -12; dz <= 9; dz++) {
                // 悬臂栈桥下方留空，保持悬挑视觉
                if (dx >= 7 && dz >= 0) {
                    continue;
                }
                double dCenter = Math.hypot((dx + 1.0) / 13.5, (dz + 1.5) / 10.5);
                double dCabin = Math.hypot((dx + 10.0) / 5.8, (dz - 4.5) / 5.5);
                double dBoiler = Math.hypot((dx - 8.0) / 5.8, (dz + 7.5) / 5.2);
                double dFrontStair = Math.hypot((dx + 6.0) / 3.5, (dz - 7.5) / 3.2);

                double env = Math.min(Math.min(dCenter, dCabin), Math.min(dBoiler, dFrontStair));
                if (env > 1.02) {
                    continue;
                }

                double lobeMain = Math.max(0.0, 1.0 - Math.hypot((dx + 2.5) / 10.5, (dz + 1.5) / 8.5));
                double lobeCabin = Math.max(0.0, 1.0 - Math.hypot((dx + 10.0) / 5.2, (dz - 4.0) / 5.0));
                double lobeBoiler = Math.max(0.0, 1.0 - Math.hypot((dx - 7.5) / 5.5, (dz + 7.5) / 4.8));
                double lobeStair = Math.max(0.0, 1.0 - Math.hypot((dx + 6.0) / 3.2, (dz - 7.5) / 3.0));

                double depthFactor = Math.max(
                        Math.max(lobeMain * 10.5, lobeCabin * 6.8),
                        Math.max(lobeBoiler * 7.8, lobeStair * 3.8)
                );

                int hash = Math.abs((dx * 734287 + dz * 912931) ^ (dx * dz * 193));
                int jitter = (hash % 3) - 1;
                int bottomY = Math.max(-11, Math.min(-1, -(int) Math.round(depthFactor) + jitter));

                boolean isGrassRim = env > 0.78 || dx <= -13 || dz <= -11 || dx >= 12;
                int topY = (dx >= -8 && dx <= -5 && dz >= 7 && dz <= 9) ? -2 : 0;

                for (int dy = bottomY; dy <= topY; dy++) {
                    BlockState rock;
                    if (dy == topY && isGrassRim) {
                        rock = random.nextFloat() < 0.22F ? MOSS : GRASS;
                    } else if (dy == topY - 1 && isGrassRim) {
                        rock = random.nextFloat() < 0.30F ? COARSE_DIRT : DIRT;
                    } else if (dy == topY) {
                        rock = p.weatheredHarborBrick(random, 0.28F);
                    } else if (dy <= -6) {
                        // 深层岩锥：金星深层石 + 焦黑岩 + 火山岩 + 云岩
                        float r = random.nextFloat();
                        if (r < 0.35F) {
                            rock = p.venusDeepStone;
                        } else if (r < 0.65F) {
                            rock = p.scorchia;
                        } else if (r < 0.85F) {
                            rock = p.volcanicRock;
                        } else {
                            rock = p.cloudStone;
                        }
                    } else if (dy <= -3) {
                        // 中层岩体：云岩 + 切制安山岩 + 金星石 + 切制凝灰岩
                        float r = random.nextFloat();
                        if (r < 0.35F) {
                            rock = p.cloudStone;
                        } else if (r < 0.62F) {
                            rock = p.cutAndesite;
                        } else if (r < 0.82F) {
                            rock = p.venusStone;
                        } else {
                            rock = p.cutTuff;
                        }
                    } else {
                        // 浅层岩体：云岩 + 切制安山岩 + 金星石 + 青绿辉绿岩斑
                        float r = random.nextFloat();
                        if (r < 0.36F) {
                            rock = p.cloudStone;
                        } else if (r < 0.64F) {
                            rock = p.venusStone;
                        } else if (r < 0.86F) {
                            rock = p.cutAndesite;
                        } else {
                            rock = p.cutVeridiumBricks;
                        }
                    }
                    c.set(dx, dy, dz, rock);
                }
            }
        }

        // 后东侧阶梯苔藓草坡（对齐参考图 6）
        for (int dx = 2; dx <= 5; dx++) {
            for (int dz = -12; dz <= -10; dz++) {
                c.set(dx, 0, dz, random.nextFloat() < 0.25F ? MOSS : GRASS);
                c.set(dx, -1, dz, DIRT);
                c.set(dx, -2, dz, p.cloudStone);
            }
        }
        for (int dx = 11; dx <= 13; dx++) {
            for (int dz = -10; dz <= -5; dz++) {
                if (dx == 13 && (dz == -10 || dz == -5)) {
                    continue;
                }
                c.set(dx, 0, dz, random.nextFloat() < 0.25F ? MOSS : GRASS);
                c.set(dx, -1, dz, DIRT);
                c.set(dx, -2, dz, p.venusStone);
            }
        }
    }

    // =========================================================================
    // Layer 2: Main Deck, Stairs, Cantilevered Gantry, Sail Awning & Crane
    // =========================================================================

    private void buildMainDeckAndStairs(Canvas c, Palette p, RandomSource random) {
        // 1. 主木甲板（dx = -7..+6, dz = -2..+6, floor at dy = 1）
        for (int dx = -7; dx <= 6; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                boolean border = (dx == -7 || dx == 6 || dz == 6);
                c.set(dx, 0, dz, p.weatheredHarborBrick(random, 0.32F));
                if (border) {
                    c.set(dx, 1, dz, p.weatheredHarborBrick(random, 0.28F));
                } else {
                    // 保留暖棕云杉木板主调，并嵌入机械动力安山机壳与北极星卡洛里安深木横梁
                    BlockState deck;
                    if (dx == -6 || dx == 5 || dz == 5) {
                        deck = (Math.floorMod(dx + dz, 3) == 0) ? p.andesiteCasing : SPRUCE_PLANKS;
                    } else if (Math.floorMod(dx * 3 + dz * 5, 11) == 0) {
                        deck = p.calorianPlanks;
                    } else {
                        deck = SPRUCE_PLANKS;
                    }
                    c.set(dx, 1, dz, deck);
                }
                for (int dy = 2; dy <= 6; dy++) {
                    c.set(dx, dy, dz, AIR);
                }
            }
        }

        // 甲板南沿切制安山砖半砖檐口 + 金属桁架/石砖桥墩
        for (int dx = -6; dx <= 6; dx++) {
            c.set(dx, 0, 7, slab(p.andesiteBrickSlab, SlabType.TOP));
        }
        int[] pierXs = {-5, -1, 3, 6};
        for (int px : pierXs) {
            for (int dy = -3; dy <= 0; dy++) {
                c.set(px, dy, 6, (dy <= -2) ? p.girderPole() : p.weatheredHarborBrick(random, 0.35F));
            }
        }
        // 甲板东南角下方暗格货堆（卡洛里安木板托架 + 机械动力纸箱/木桶）
        for (int dx = 1; dx <= 5; dx++) {
            c.set(dx, -2, 5, p.calorianPlanks);
            c.set(dx, -2, 6, p.calorianPlanks);
        }
        c.set(2, -1, 6, p.cardboardBlock);
        c.set(4, -1, 6, p.boundCardboard(Direction.Axis.X));
        c.set(5, -1, 5, barrel(Direction.EAST));

        // 2. 钟楼前方高台石庭院（dx = -8..+4, dz = -5..-3, dy = 2）
        for (int dx = -8; dx <= 4; dx++) {
            for (int dz = -5; dz <= -3; dz++) {
                c.set(dx, 0, dz, p.weatheredHarborBrick(random, 0.30F));
                c.set(dx, 1, dz, p.weatheredHarborBrick(random, 0.28F));
                c.set(dx, 2, dz, p.weatheredHarborBrick(random, 0.22F));
            }
        }
        // 庭院中央嵌入黄铜/红铜导引镶线（从阶梯直通钟楼大门）
        c.set(-4, 2, -4, p.copperTiles);
        c.set(-4, 2, -5, p.brassCasing);
        // 中央宽石阶（安山砖楼梯）
        for (int dx = -6; dx <= -2; dx++) {
            c.set(dx, 2, -2, AIR);
            c.set(dx, 2, -3, stair(p.andesiteBrickStairs, Direction.NORTH, Half.BOTTOM));
        }
        // 锅炉房前方金星石砖与钨板衔接台（dx = +5..+12, dz = -3..0, dy = 1）
        for (int dx = 5; dx <= 12; dx++) {
            for (int dz = -3; dz <= 0; dz++) {
                if (dx >= 7 && dz == 0) {
                    continue;
                }
                c.set(dx, 0, dz, p.weatheredHarborBrick(random, 0.32F));
                c.set(dx, 1, dz, (dx >= 9 && dz <= -2) ? p.tungstenPlating : p.weatheredHarborBrick(random, 0.25F));
            }
        }

        // 3. 前左石阶（港务木屋东侧，安山砖/金星石砖楼梯向下通往左下平台）
        for (int step = 0; step < 3; step++) {
            int sz = 6 + step;
            int sy = 1 - step;
            for (int sx = -7; sx <= -5; sx++) {
                Block stairBlock = (sx == -6) ? p.andesiteBrickStairs : p.venusBrickStairs;
                c.set(sx, sy, sz, stair(stairBlock, Direction.NORTH, Half.BOTTOM));
                for (int below = sy - 1; below >= -3; below--) {
                    c.set(sx, below, sz, p.weatheredHarborBrick(random, 0.35F));
                }
                for (int clear = sy + 1; clear <= sy + 4; clear++) {
                    c.set(sx, clear, sz, AIR);
                }
            }
            c.set(-8, sy, sz, p.weatheredHarborBrick(random, 0.30F));
        }
        // 阶梯底端小石台
        for (int dx = -8; dx <= -4; dx++) {
            for (int dz = 8; dz <= 9; dz++) {
                if (dz == 8 && dx >= -7 && dx <= -5) {
                    continue;
                }
                c.set(dx, -2, dz, p.weatheredHarborBrick(random, 0.38F));
                c.set(dx, -3, dz, p.cloudStone);
            }
        }

        // 4. 主甲板南缘栏杆 + 北极星萤石灯笼柱 + 高灯柱
        for (int dx = -4; dx <= 5; dx++) {
            c.set(dx, 2, 6, (dx % 2 == 0) ? SPRUCE_FENCE : p.brassBars);
        }
        placeCornerLampPost(c, p, -4, 2, 6);
        placeCornerLampPost(c, p, 1, 2, 6);
        placeCornerLampPost(c, p, 6, 2, 6);

        buildTallDeckLamp(c, p, -5, 2, 4, Direction.EAST);
        buildTallDeckLamp(c, p, 4, 2, -1, Direction.WEST);

        // 5. 甲板货物堆（机械动力纸箱、捆扎纸箱、物品保险库、木桶 + 战利品箱）
        c.set(-6, 2, -1, p.itemVault(Direction.Axis.Z));
        c.set(-6, 2, 0, p.itemVault(Direction.Axis.Z));
        c.set(-6, 3, -1, p.boundCardboard(Direction.Axis.X));
        c.set(-5, 2, -1, p.cardboardBlock);

        c.set(-3, 2, 2, barrel(Direction.UP));
        c.set(0, 2, 3, p.boundCardboard(Direction.Axis.Z));

        c.set(3, 2, 5, p.cardboardBlock);
        c.set(4, 2, 5, p.boundCardboard(Direction.Axis.X));
        c.set(4, 3, 5, barrel(Direction.UP));
        c.addChest(2, 2, 5, CHEST_LOOT, Direction.NORTH);

        c.set(4, 2, -2, p.brassCasing);
        c.set(3, 2, -3, barrel(Direction.SOUTH));
    }

    private void buildCantileveredGantry(Canvas c, Palette p, RandomSource random) {
        // 悬臂栈桥：dx = +6..+15, dz = +1..+5, 甲板高度 dy = 1
        for (int dx = 6; dx <= 15; dx++) {
            for (int dz = 1; dz <= 5; dz++) {
                boolean isSideRim = (dz == 1 || dz == 5);
                boolean isTip = (dx == 15);
                if (isSideRim || isTip) {
                    c.set(dx, 1, dz, p.weatheredHarborBrick(random, 0.24F));
                    c.set(dx, 0, dz, slab(p.tungstenSlab, SlabType.TOP));
                } else {
                    BlockState deckWood = (dx % 3 == 0) ? p.calorianPlanks : SPRUCE_PLANKS;
                    c.set(dx, 1, dz, deckWood);
                    c.set(dx, 0, dz, slab(p.calorianSlab, SlabType.TOP));
                }
                for (int dy = 2; dy <= 10; dy++) {
                    c.set(dx, dy, dz, AIR);
                }
            }
        }

        // 栈桥南北两侧机械动力安山栏杆
        for (int dx = 7; dx <= 14; dx++) {
            c.set(dx, 2, 1, p.andesiteBars);
            c.set(dx, 2, 5, p.andesiteBars);
        }
        // 栈桥入口处石柱暖灯
        placeCornerLampPost(c, p, 6, 2, 1);
        placeCornerLampPost(c, p, 6, 2, 5);

        // 栈桥尽头四角石墙灯柱 + 栏杆
        c.set(15, 2, 1, p.andesiteBrickWall);
        c.set(15, 3, 1, p.lanternStanding);
        c.set(15, 2, 5, p.andesiteBrickWall);
        c.set(15, 3, 5, p.lanternStanding);
        c.set(15, 2, 2, p.andesiteBars);
        c.set(15, 2, 4, p.andesiteBars);

        // 悬臂斜撑桁架：卡洛里安深木斜梁 + 机械动力金属桁架 + 安山脚手架立柱
        for (int i = 0; i <= 7; i++) {
            int bx = 6 + i;
            int by = -4 + (i / 2);
            for (int bz : new int[]{2, 4}) {
                c.set(bx, by, bz, p.calorianPlanks);
                c.set(bx + 1, by, bz, stair(p.calorianStairs, Direction.WEST, Half.TOP));
            }
            if (i % 2 == 0) {
                c.set(bx, by, 3, p.girderZ());
            }
        }
        for (int px : new int[]{7, 10, 13}) {
            int startY = (px == 7) ? -3 : (px == 10 ? -2 : -1);
            for (int dy = startY; dy <= 0; dy++) {
                c.set(px, dy, 2, p.andesiteScaffolding);
                c.set(px, dy, 4, p.andesiteScaffolding);
            }
        }
        // 栈桥底端下垂锁链
        placeHangingChain(c, p, 15, 0, 1, 3, false);
        placeHangingChain(c, p, 15, 0, 5, 4, false);
        placeHangingChain(c, p, 12, -1, 5, 3, true);
        placeHangingChain(c, p, 8, -3, 2, 3, true);
    }

    private void buildStripedAwning(Canvas c, Palette p) {
        // 黄白相间机械动力风帆遮阳棚（dx = +7..+11, dz = +1..+5, dy = 2..5）
        int[][] posts = {{7, 1}, {11, 1}, {7, 5}, {11, 5}};
        for (int[] post : posts) {
            for (int dy = 2; dy <= 4; dy++) {
                c.set(post[0], dy, post[1], p.girderPole());
            }
        }
        // 顶棚使用 Create 黄/白风帆（facing=UP 呈平铺条纹帆布棚顶）
        for (int dx = 7; dx <= 11; dx++) {
            BlockState sail = (dx % 2 == 0) ? p.yellowSail(Direction.UP) : p.whiteSail(Direction.UP);
            for (int dz = 2; dz <= 4; dz++) {
                c.set(dx, 5, dz, sail);
            }
            c.set(dx, 4, 1, sail);
            c.set(dx, 4, 5, sail);
        }
        // 棚下悬挂北极星萤石灯笼
        c.set(9, 4, 3, p.lanternHanging);
    }

    private void buildHarborCrane(Canvas c, Palette p) {
        // 机械动力风格港口起重机（中心 dx = +13, dz = +3）
        // 1. 黄铜机壳 + 齿轮箱底座（dy = 2）
        c.set(13, 2, 3, p.gearbox);
        c.set(12, 2, 3, p.brassCasing);
        c.set(14, 2, 3, stair(p.calorianStairs, Direction.WEST, Half.BOTTOM));
        c.set(13, 2, 2, stair(p.calorianStairs, Direction.SOUTH, Half.BOTTOM));
        c.set(13, 2, 4, stair(p.calorianStairs, Direction.NORTH, Half.BOTTOM));
        c.set(12, 2, 2, p.cardboardBlock);

        // 2. 起重机立柱（dy = 3..10）：金属桁架立柱 + 传动轴 + 黄铜栏杆顶针
        for (int dy = 3; dy <= 8; dy++) {
            c.set(13, dy, 3, (dy == 5) ? p.brassCasing : p.girderPole());
        }
        c.set(13, 9, 3, p.girderPole());
        c.set(13, 10, 3, p.brassBars);
        c.set(13, 3, 2, trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.NORTH, Half.BOTTOM, true));
        c.set(13, 3, 4, trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, Half.BOTTOM, true));

        // 3. 水平起重臂（dy = 8, dx = +11..+15）：金属桁架横梁 + 绳索滑轮
        c.set(12, 8, 3, p.girderX());
        c.set(14, 8, 3, p.ropePulley(Direction.Axis.Z));
        c.set(15, 8, 3, p.girderX());
        // 斜撑托臂
        c.set(12, 7, 3, stair(p.calorianStairs, Direction.EAST, Half.TOP));
        c.set(14, 7, 3, stair(p.calorianStairs, Direction.WEST, Half.TOP));

        // 4. 后部配重块（北极星钨块 + 工业铁块）
        c.set(11, 7, 3, p.tungstenBlock);
        c.set(11, 8, 3, p.industrialIron);

        // 5. 顶部拉索（水平铁链 + 臂端钨半砖）
        c.set(14, 9, 3, CHAIN_X);
        c.set(15, 9, 3, slab(p.tungstenSlab, SlabType.BOTTOM));

        // 6. 前部双吊钩：绳索滑轮垂挂绳索与捆扎货箱 + 尖端锁链垂挂萤石灯笼
        c.set(14, 7, 3, p.rope);
        c.set(14, 6, 3, p.rope);
        c.set(14, 5, 3, p.boundCardboard(Direction.Axis.X));
        c.set(14, 4, 3, p.lanternHanging);

        c.set(15, 7, 3, CHAIN_Y);
        c.set(15, 6, 3, CHAIN_Y);
        c.set(15, 5, 3, CHAIN_Y);
        c.set(15, 4, 3, p.lanternHanging);
    }

    // =========================================================================
    // Layer 3: Harbor Cabin & Boiler House
    // =========================================================================

    private void buildHarborCabin(Canvas c, Palette p, RandomSource random) {
        // 西南港务木屋：主体 dx = -13..-8, dz = +1..+7
        for (int dx = -13; dx <= -8; dx++) {
            for (int dz = 1; dz <= 7; dz++) {
                boolean isWall = (dx == -13 || dx == -8 || dz == 1 || dz == 7);
                boolean isCorner = (dx == -13 || dx == -8) && (dz == 1 || dz == 7);

                c.set(dx, 0, dz, p.weatheredHarborBrick(random, 0.35F));
                c.set(dx, 1, dz, isWall ? p.weatheredHarborBrick(random, 0.35F) : SPRUCE_PLANKS);

                if (isWall) {
                    c.set(dx, 2, dz, p.weatheredHarborBrick(random, 0.30F));
                    for (int dy = 3; dy <= 5; dy++) {
                        c.set(dx, dy, dz, isCorner ? p.andesiteCasing : SPRUCE_PLANKS);
                    }
                } else {
                    for (int dy = 2; dy <= 6; dy++) {
                        c.set(dx, dy, dz, AIR);
                    }
                }
            }
        }

        // 南侧山墙双竖窗（呼应参考图 1、2、3）
        c.set(-12, 3, 7, AIR);
        c.set(-12, 4, 7, AIR);
        c.set(-10, 3, 7, AIR);
        c.set(-10, 4, 7, AIR);
        // 西侧外墙机械动力云杉玻璃窗
        c.set(-13, 3, 3, p.spruceWindow);
        c.set(-13, 4, 3, p.spruceWindow);
        c.set(-13, 3, 5, p.spruceWindow);
        c.set(-13, 4, 5, p.spruceWindow);
        // 北侧山墙精致铁窗
        c.set(-11, 3, 1, p.ornateIronWindow);
        c.set(-10, 3, 1, p.ornateIronWindow);
        // 东侧面向主甲板门洞（门内外完全畅通）
        c.set(-8, 2, 4, AIR);
        c.set(-8, 3, 4, AIR);
        c.set(-7, 2, 4, AIR);
        c.set(-7, 3, 4, AIR);
        c.set(-7, 4, 5, p.lanternHanging);
        c.set(-7, 5, 5, p.brassBars);

        // 南北山墙三角形石砖填芯（dy = 6..7）
        for (int gz : new int[]{1, 7}) {
            for (int dx = -12; dx <= -9; dx++) {
                c.set(dx, 6, gz, p.weatheredHarborBrick(random, 0.42F));
            }
            c.set(-11, 7, gz, p.weatheredHarborBrick(random, 0.48F));
            c.set(-10, 7, gz, p.weatheredHarborBrick(random, 0.48F));
        }

        // 人字坡屋顶（南北檐口用卡洛里安深木/云杉阶，主体混铺机械动力辉绿青苔砖阶 + 风化铜瓦阶）
        for (int dz = 0; dz <= 8; dz++) {
            boolean isGableEdge = (dz == 0 || dz == 8);
            for (int step = 0; step <= 3; step++) {
                int y = 5 + step;
                Block leftBlock = pickCabinRoofStair(p, isGableEdge, random);
                Block rightBlock = pickCabinRoofStair(p, isGableEdge, random);
                c.set(-14 + step, y, dz, stair(leftBlock, Direction.EAST, Half.BOTTOM));
                c.set(-7 - step, y, dz, stair(rightBlock, Direction.WEST, Half.BOTTOM));
            }
        }

        // 西北角屋顶小烟囱
        c.set(-13, 6, 2, p.smallAndesiteBricks);
        c.set(-13, 7, 2, p.cutVeridiumBricks);
        c.set(-13, 8, 2, p.andesiteBrickWall);

        // 小屋内部陈设：战利品箱 + 北极星天文台桌 + 机械动力纸箱 + 萤石吊灯
        c.addChest(-12, 2, 2, CHEST_LOOT, Direction.EAST);
        c.set(-12, 2, 5, p.cardboardBlock);
        c.set(-12, 3, 5, barrel(Direction.UP));
        c.set(-11, 2, 6, p.astronomyTable);
        c.set(-10, 6, 4, CHAIN_Y);
        c.set(-10, 5, 4, p.lanternHanging);
    }

    private Block pickCabinRoofStair(Palette p, boolean isGableEdge, RandomSource random) {
        if (isGableEdge) {
            return Blocks.SPRUCE_STAIRS;
        }
        float r = random.nextFloat();
        if (r < 0.45F) {
            return p.veridiumBrickStairs;
        } else if (r < 0.78F) {
            return p.weatheredCopperShingleStairs;
        } else {
            return p.calorianStairs;
        }
    }

    private void buildBoilerHouse(Canvas c, Palette p, RandomSource random) {
        // 东北锅炉房：dx = +5..+12, dz = -11..-4（机械动力切制深板岩砖 + 工业铁 + 北极星钨板/钨柱）
        for (int dx = 5; dx <= 12; dx++) {
            for (int dz = -11; dz <= -4; dz++) {
                boolean isWall = (dx == 5 || dx == 12 || dz == -11 || dz == -4);
                boolean isCorner = (dx == 5 || dx == 12) && (dz == -11 || dz == -4);

                c.set(dx, 0, dz, p.cutDeepslateBricks);
                c.set(dx, 1, dz, isWall ? p.cutDeepslateBricks : p.tungstenPlating);

                if (isWall) {
                    for (int dy = 2; dy <= 7; dy++) {
                        c.set(dx, dy, dz, isCorner ? p.tungstenPillar : p.weatheredBoilerWall(random));
                    }
                } else {
                    for (int dy = 2; dy <= 7; dy++) {
                        c.set(dx, dy, dz, AIR);
                    }
                }
            }
        }

        // 东墙三联拱形扶壁壁龛（机械动力工业铁窗 + 北极星钨格栅）
        for (int dz : new int[]{-10, -8, -6}) {
            for (int dy = 2; dy <= 5; dy++) {
                c.set(12, dy, dz, AIR);
                c.set(11, dy, dz, (dy == 2 || dy == 5) ? p.tungstenGrate : p.industrialIronWindow);
            }
            c.set(12, 6, dz, stair(p.deepslateBrickStairs, Direction.EAST, Half.TOP));
        }
        for (int dz : new int[]{-11, -9, -7, -5}) {
            for (int dy = 1; dy <= 6; dy++) {
                c.set(12, dy, dz, p.weatheredBoilerWall(random));
            }
        }

        // 南侧正面立面（dz = -4）：入口拱门 + 机械动力黄铜飞轮 + 铜机壳/铜阀/铜管
        c.set(10, 2, -4, AIR);
        c.set(10, 3, -4, AIR);
        c.set(10, 4, -4, stair(p.deepslateBrickStairs, Direction.NORTH, Half.TOP));
        c.set(10, 1, -3, p.tungstenPlating);

        // 正面铜飞轮与工业面板（dx = +6..+8, dy = 2..4）
        for (int fx = 6; fx <= 8; fx++) {
            for (int fy = 2; fy <= 4; fy++) {
                boolean isHub = (fx == 7 && fy == 3);
                c.set(fx, fy, -4, isHub ? p.copperCasing : p.copperTiles);
            }
        }
        // 正面凸出的真正机械动力黄铜飞轮（Flywheel）与铜阀手轮！
        c.set(7, 3, -3, p.flywheel(Direction.Axis.Z));
        c.set(9, 3, -3, p.copperValveHandle(Direction.SOUTH));

        // 正面上段铜机壳 + 北极星通风口 + 铜栏杆 + 萤石吊灯
        c.set(6, 5, -4, p.copperCasing);
        c.set(7, 5, -4, p.northstarVent);
        c.set(8, 5, -4, p.copperCasing);
        c.set(9, 5, -4, p.copperTiles);
        c.set(9, 3, -4, p.tungstenGrate);
        c.set(9, 4, -4, p.copperBars);
        c.set(11, 4, -3, p.lanternHanging);
        c.set(11, 5, -3, p.copperBars);

        // 北侧背面立面（dz = -11）：高炉 + 钨格栅 + 机械动力铜流体管
        for (int dx : new int[]{7, 8, 10}) {
            c.set(dx, 2, -11, blastFurnace(Direction.NORTH, true));
            c.set(dx, 3, -11, p.tungstenGrate);
            c.set(dx, 4, -11, p.andesiteBars);
        }
        for (int dy = 2; dy <= 5; dy++) {
            c.set(6, dy, -12, p.fluidPipeVertical());
            c.set(9, dy, -12, p.fluidPipeVertical());
        }
        c.set(9, 5, -11, p.copperCasing);
        c.set(8, 5, -11, p.copperTiles);
        c.set(10, 6, -11, p.copperCasing);

        // 阶梯式切制深板岩砖拱顶（dy = 7..9）
        for (int dz = -11; dz <= -4; dz++) {
            c.set(5, 7, dz, stair(p.deepslateBrickStairs, Direction.EAST, Half.BOTTOM));
            c.set(12, 7, dz, stair(p.deepslateBrickStairs, Direction.WEST, Half.BOTTOM));
            c.set(6, 8, dz, stair(p.deepslateBrickStairs, Direction.EAST, Half.BOTTOM));
            c.set(11, 8, dz, stair(p.deepslateBrickStairs, Direction.WEST, Half.BOTTOM));
            for (int dx = 7; dx <= 10; dx++) {
                c.set(dx, 8, dz, p.weatheredBoilerWall(random));
                c.set(dx, 9, dz, slab(p.deepslateBrickSlab, SlabType.BOTTOM));
            }
        }

        // 锅炉房内部：机械动力连续 3 格高流体储罐蒸汽锅炉 + 蒸汽汽笛 + 高炉 + 战利品箱
        c.set(7, 2, -8, withBool(withBool(p.fluidTank, "bottom", true), "top", false));
        c.set(7, 3, -8, withBool(withBool(p.fluidTank, "bottom", false), "top", false));
        c.set(7, 4, -8, withBool(withBool(p.fluidTank, "bottom", false), "top", true));
        c.set(7, 5, -8, p.steamWhistle);
        c.set(8, 2, -8, blastFurnace(Direction.SOUTH, true));
        c.set(6, 2, -6, p.cardboardBlock);
        c.addChest(6, 2, -9, CHEST_LOOT, Direction.EAST);
        c.set(9, 6, -7, CHAIN_Y);
        c.set(9, 5, -7, p.lanternHanging);

        // 双涂蜡铜瓦大烟囱（一高完整、一矮破损）
        buildCopperChimney(c, p, 7, -9, 9, 20, false, random);
        buildCopperChimney(c, p, 10, -6, 9, 16, true, random);
    }

    private void buildCopperChimney(Canvas c, Palette p, int cx, int cz, int baseY, int topY, boolean broken, RandomSource random) {
        // 底座扩口（铜机壳 + 涂蜡铜瓦半砖）
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                c.set(cx + dx, baseY, cz + dz, p.copperCasing);
                boolean isCorner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                c.set(cx + dx, baseY + 1, cz + dz,
                        isCorner ? slab(p.copperShingleSlab, SlabType.BOTTOM) : p.copperTiles);
            }
        }

        // 烟囱主干（3×3 机械动力涂蜡铜瓦 + 涂蜡铜砖）
        int solidTop = broken ? topY - 2 : topY - 1;
        for (int dy = baseY + 1; dy <= solidTop; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        c.set(cx, dy, cz, AIR);
                        continue;
                    }
                    boolean isCorner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                    c.set(cx + dx, dy, cz + dz, isCorner ? p.copperTiles : p.copperShingles);
                }
            }
        }

        if (!broken) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        c.set(cx, topY - 1, cz, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, Boolean.TRUE));
                        c.set(cx, topY, cz, AIR);
                    } else {
                        c.set(cx + dx, topY, cz + dz, p.copperCasing);
                    }
                }
            }
            c.set(cx, topY + 2, cz, COBWEB);
            c.set(cx + 1, topY + 3, cz, COBWEB);
        } else {
            c.set(cx, solidTop - 1, cz, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, Boolean.TRUE));
            c.set(cx - 1, topY - 1, cz - 1, p.copperShingles);
            c.set(cx - 1, topY, cz - 1, slab(p.copperShingleSlab, SlabType.BOTTOM));
            c.set(cx, topY - 1, cz - 1, stair(p.copperShingleStairs, Direction.WEST, Half.BOTTOM));
            c.set(cx + 1, topY - 1, cz, p.copperTiles);
            c.set(cx + 1, topY - 1, cz + 1, p.copperCasing);
            c.set(cx + 1, topY, cz + 1, stair(p.copperShingleStairs, Direction.SOUTH, Half.BOTTOM));
            c.set(cx - 1, topY - 1, cz + 1, slab(p.copperShingleSlab, SlabType.BOTTOM));
            c.set(cx, topY, cz, COBWEB);
            c.set(cx - 1, topY + 1, cz, COBWEB);
            c.set(cx + 1, topY + 1, cz - 1, COBWEB);
            if (random.nextBoolean()) {
                c.set(cx, topY + 2, cz - 1, COBWEB);
            }
        }
    }

    private void buildTowerToBoilerBridge(Canvas c, Palette p) {
        // 连接钟楼东翼 (dx=+2) 与锅炉房西墙 (dx=+5) 的工业高架桥（钨板半砖 + 金属桁架 + 黄铜栏杆 + 安山脚手架支柱）
        for (int dx = 2; dx <= 5; dx++) {
            c.set(dx, 6, -8, slab(p.tungstenSlab, SlabType.TOP));
            c.set(dx, 6, -7, slab(p.tungstenSlab, SlabType.TOP));
            c.set(dx, 7, -8, p.brassBars);
            c.set(dx, 7, -7, p.brassBars);
        }
        // 桥两端通行门洞
        c.set(2, 7, -8, AIR);
        c.set(2, 8, -8, AIR);
        c.set(5, 7, -8, AIR);
        c.set(5, 8, -8, AIR);
        // 桥下安山脚手架与金属桁架支撑
        for (int dy = 2; dy <= 5; dy++) {
            c.set(3, dy, -7, p.andesiteScaffolding);
            c.set(4, dy, -8, p.girderPole());
        }
        c.set(3, 5, -8, p.lanternHanging);
    }

    // =========================================================================
    // Layer 4: Clockwork Tower, Oxidized Copper Shingle Dome, Wings & Wheel
    // =========================================================================

    private void buildClockworkTowerAndWings(Canvas c, Palette p, RandomSource random) {
        // 1. 中央主塔（7×7：dx = -7..-1, dz = -11..-5, 墙高 dy = 2..15）
        for (int dx = -7; dx <= -1; dx++) {
            for (int dz = -11; dz <= -5; dz++) {
                boolean isWall = (dx == -7 || dx == -1 || dz == -11 || dz == -5);
                boolean isCorner = (dx == -7 || dx == -1) && (dz == -11 || dz == -5);
                c.set(dx, 2, dz, p.weatheredHarborBrick(random, 0.25F));
                for (int dy = 3; dy <= 15; dy++) {
                    if (isWall) {
                        if (isCorner && dy % 4 == 0) {
                            c.set(dx, dy, dz, p.layeredAndesite);
                        } else {
                            float mossChance = dy <= 6 ? 0.34F : (dy <= 10 ? 0.20F : 0.10F);
                            c.set(dx, dy, dz, p.weatheredHarborBrick(random, mossChance));
                        }
                    } else {
                        c.set(dx, dy, dz, AIR);
                    }
                }
            }
        }

        // 主塔正面拱门（dz = -5, dx = -5..-3, dy = 3..5）
        for (int dx = -5; dx <= -3; dx++) {
            c.set(dx, 3, -5, AIR);
            c.set(dx, 4, -5, AIR);
        }
        c.set(-4, 5, -5, AIR);
        c.set(-5, 5, -5, stair(p.andesiteBrickStairs, Direction.WEST, Half.TOP));
        c.set(-3, 5, -5, stair(p.andesiteBrickStairs, Direction.EAST, Half.TOP));

        // 主塔上层四面竖窄铁窗（机械动力精致铁窗 / 安山栏杆）
        for (int wx : new int[]{-6, -2}) {
            for (int dy = 13; dy <= 14; dy++) {
                c.set(wx, dy, -5, p.ornateIronWindow);
                c.set(wx, dy, -11, p.ornateIronWindow);
            }
        }
        for (int wz : new int[]{-10, -6}) {
            for (int dy = 13; dy <= 14; dy++) {
                c.set(-7, dy, wz, p.ornateIronWindow);
                c.set(-1, dy, wz, p.ornateIronWindow);
            }
        }
        // 北面中层错落箭窗
        c.set(-5, 9, -11, p.andesiteBars);
        c.set(-5, 10, -11, p.andesiteBars);
        c.set(-3, 7, -11, p.andesiteBars);
        c.set(-3, 8, -11, p.andesiteBars);

        // 主塔一层圣所（dy = 3..6）：弹道校准器保底宝箱圣坛 + 战利品箱 + 黄铜梯子
        c.set(-4, 3, -9, p.cosmicAlloyBlock);
        c.set(-5, 3, -9, stair(p.tungstenStairs, Direction.EAST, Half.BOTTOM));
        c.set(-3, 3, -9, stair(p.tungstenStairs, Direction.WEST, Half.BOTTOM));
        c.addChest(-4, 4, -9, CALIBRATOR_LOOT, Direction.SOUTH);
        c.addChest(-6, 3, -7, CHEST_LOOT, Direction.EAST);
        c.set(-2, 3, -7, p.cardboardBlock);
        c.set(-2, 3, -8, p.boundCardboard(Direction.Axis.Z));
        c.set(-4, 6, -7, CHAIN_Y);
        c.set(-4, 5, -7, p.lanternHanging);

        // 二层齿轮机房地板（dy = 7）与机械动力黄铜梯子
        for (int dx = -6; dx <= -2; dx++) {
            for (int dz = -10; dz <= -6; dz++) {
                c.set(dx, 7, dz, ((dx + dz) % 3 == 0) ? p.andesiteCasing : SPRUCE_PLANKS);
            }
        }
        c.set(-2, 7, -10, AIR);
        for (int dy = 3; dy <= 12; dy++) {
            c.set(-2, dy, -10, p.brassLadder(Direction.SOUTH));
        }

        // 二层内部传动核心（贯通正面巨型齿轮的机械动力传动轴 + 大齿轮 + 齿轮箱 + 北极星铁大齿轮 + 附属硫晶块与真空传感器）
        c.set(-4, 10, -5, p.shaft(Direction.Axis.Z));
        c.set(-4, 10, -6, p.largeCogwheel(Direction.Axis.Z));
        c.set(-4, 10, -7, p.shaft(Direction.Axis.Z));
        c.set(-4, 10, -8, p.gearbox);
        c.set(-4, 10, -9, p.sulfurCrystal);
        c.set(-5, 10, -8, p.ironLargeCogwheel(Direction.Axis.X));
        c.set(-3, 10, -8, p.cogwheel(Direction.Axis.X));
        c.set(-4, 11, -8, p.tungstenGrate);
        c.set(-4, 9, -8, p.brassCasing);
        c.set(-6, 8, -9, p.vacuumSensor);
        c.set(-5, 8, -6, p.lanternStanding);

        // 2. 红铜外挑檐口（dy = 15..16，机械动力涂蜡红铜砖阶 & 涂蜡铜砖）
        for (int dx = -8; dx <= 0; dx++) {
            for (int dz = -12; dz <= -4; dz++) {
                boolean isOuter = (dx == -8 || dx == 0 || dz == -12 || dz == -4);
                boolean isCorner = (dx == -8 || dx == 0) && (dz == -12 || dz == -4);
                if (isCorner) {
                    continue;
                }
                if (isOuter) {
                    Direction outward = (dz == -12) ? Direction.SOUTH
                            : (dz == -4 ? Direction.NORTH : (dx == -8 ? Direction.EAST : Direction.WEST));
                    c.set(dx, 15, dz, stair(p.copperTileStairs, outward, Half.TOP));
                    boolean merlon = ((dx + dz) & 1) == 0;
                    c.set(dx, 16, dz, merlon ? p.copperTiles : slab(p.copperTileSlab, SlabType.BOTTOM));
                } else {
                    c.set(dx, 16, dz, p.cutAndesiteBricks);
                }
            }
        }

        // 3. 机械动力涂蜡氧化铜瓦圆顶（dy = 17..21）+ 金属桁架与北极星铁齿轮风标（dy = 22..25）
        for (int dy = 17; dy <= 18; dy++) {
            for (int dx = -7; dx <= -1; dx++) {
                for (int dz = -11; dz <= -5; dz++) {
                    if ((dx == -7 || dx == -1) && (dz == -11 || dz == -5)) {
                        continue;
                    }
                    c.set(dx, dy, dz, p.oxidizedDomeBlock(dy, random));
                }
            }
        }
        for (int dx = -6; dx <= -2; dx++) {
            for (int dz = -10; dz <= -6; dz++) {
                if ((dx == -6 || dx == -2) && (dz == -10 || dz == -6)) {
                    c.set(dx, 19, dz, slab(p.oxidizedShingleSlab, SlabType.BOTTOM));
                } else {
                    c.set(dx, 19, dz, p.oxidizedDomeBlock(19, random));
                }
            }
        }
        for (int dx = -5; dx <= -3; dx++) {
            for (int dz = -9; dz <= -7; dz++) {
                boolean isCorner = (dx == -5 || dx == -3) && (dz == -9 || dz == -7);
                c.set(dx, 20, dz, isCorner
                        ? slab(p.oxidizedShingleSlab, SlabType.BOTTOM)
                        : p.oxidizedCopperShingles);
            }
        }
        // 穹顶宝顶与铁风标
        c.set(-4, 21, -8, p.oxidizedCopperTiles);
        c.set(-4, 22, -8, p.ironCogwheel(Direction.Axis.Y));
        c.set(-4, 23, -8, p.andesiteBars);
        c.set(-4, 24, -8, p.andesiteBars);
        c.set(-4, 25, -8, p.andesiteBars);
        c.set(-5, 23, -8, p.andesiteBars);
        c.set(-5, 24, -8, p.andesiteBars);

        // 4. 西翼城楼（红铜砖垛口）
        buildFlankingWing(c, p, -11, -8, -11, -6, 10, random);

        // 5. 东翼城楼（比西翼高 1 格，连接高架桥）
        buildFlankingWing(c, p, 0, 2, -11, -6, 11, random);
        c.set(-1, 8, -8, AIR);
        c.set(-1, 9, -8, AIR);
        c.set(0, 7, -8, p.andesiteCasing);
        c.set(1, 7, -8, p.andesiteCasing);
        c.set(1, 7, -7, p.andesiteCasing);
    }

    private void buildFlankingWing(Canvas c, Palette p, int minX, int maxX, int minZ, int maxZ, int wallTopY, RandomSource random) {
        for (int dx = minX; dx <= maxX; dx++) {
            for (int dz = minZ; dz <= maxZ; dz++) {
                boolean isWall = (dx == minX || dx == maxX || dz == minZ || dz == maxZ);
                c.set(dx, 1, dz, p.weatheredHarborBrick(random, 0.34F));
                c.set(dx, 2, dz, p.weatheredHarborBrick(random, 0.28F));
                for (int dy = 3; dy <= wallTopY; dy++) {
                    if (isWall) {
                        float moss = dy <= 5 ? 0.36F : 0.20F;
                        c.set(dx, dy, dz, p.weatheredHarborBrick(random, moss));
                    } else {
                        c.set(dx, dy, dz, AIR);
                    }
                }
                c.set(dx, wallTopY, dz, p.weatheredHarborBrick(random, 0.25F));
            }
        }
        // 翼楼红铜砖垛口女儿墙
        for (int dx = minX; dx <= maxX; dx++) {
            for (int dz = minZ; dz <= maxZ; dz++) {
                boolean isEdge = (dx == minX || dx == maxX || dz == minZ || dz == maxZ);
                if (!isEdge) {
                    continue;
                }
                c.set(dx, wallTopY + 1, dz, p.copperTiles);
                if (((dx + dz) & 1) == 0) {
                    c.set(dx, wallTopY + 2, dz, p.copperShingles);
                }
            }
        }
        int midX = (minX + maxX) / 2;
        c.set(midX, 6, minZ, p.andesiteBars);
        c.set(midX, 7, minZ, p.andesiteBars);
        c.set(midX, 6, maxZ, p.andesiteBars);
        c.set(midX, 7, maxZ, p.andesiteBars);
    }

    private void buildGiantClockworkWheel(Canvas c, Palette p) {
        // 9×9 巨型机械动力时钟齿轮（贴在主塔南面 dz = -4，圆心 cx = -4, cy = 10）
        // 轮缘使用黄铜机壳 + 红铜瓦齿饰，辐条用火车机壳，中心嵌真正的大齿轮与突出传动轴！
        int cx = -4;
        int cy = 10;
        int wz = -4;

        String[] wheelPattern = {
                "...RRR...",
                ".RC.S.CR.",
                ".R.S.S.R.",
                "R..SSS..R",
                "RSSSHSSSR",
                "R..SSS..R",
                ".R.S.S.R.",
                ".RC.S.CR.",
                "...RRR..."
        };

        for (int row = 0; row < 9; row++) {
            int dy = cy + 4 - row;
            String line = wheelPattern[row];
            for (int col = 0; col < 9; col++) {
                char ch = line.charAt(col);
                if (ch == '.') {
                    continue;
                }
                int dx = cx - 4 + col;
                BlockState state = switch (ch) {
                    case 'R' -> p.brassCasing;
                    case 'C' -> p.copperTiles;
                    case 'S' -> p.railwayCasing;
                    case 'H' -> p.largeCogwheel(Direction.Axis.Z);
                    default -> AIR;
                };
                c.set(dx, dy, wz, state);
            }
        }
        // 四向主轮缘外伸齿块
        c.set(cx, cy + 5, wz, slab(p.copperTileSlab, SlabType.BOTTOM));
        c.set(cx, cy - 5, wz, slab(p.copperTileSlab, SlabType.TOP));
        c.set(cx - 5, cy, wz, p.copperCasing);
        c.set(cx + 5, cy, wz, p.copperCasing);
        // 中心凸出机械动力传动轴
        c.set(cx, cy, wz + 1, p.shaft(Direction.Axis.Z));
    }

    private void buildRuinedWestBastion(Canvas c, Palette p, RandomSource random) {
        // 西翼与港务木屋之间的苔蚀残垣与石阶
        for (int dx = -12; dx <= -9; dx++) {
            for (int dz = -5; dz <= -2; dz++) {
                int maxH = 5 - Math.max(0, dz + 5);
                if (dx == -12) {
                    maxH = Math.max(2, maxH - 1);
                }
                for (int dy = 1; dy <= maxH; dy++) {
                    c.set(dx, dy, dz, p.weatheredHarborBrick(random, 0.48F));
                }
            }
        }
        c.set(-11, 6, -5, p.copperTiles);
        c.set(-10, 6, -5, slab(p.copperTileSlab, SlabType.BOTTOM));
        c.set(-9, 5, -4, stair(p.veridiumBrickStairs, Direction.NORTH, Half.BOTTOM));
        c.set(-9, 4, -3, stair(p.veridiumBrickStairs, Direction.NORTH, Half.BOTTOM));
        c.set(-9, 3, -2, stair(p.veridiumBrickStairs, Direction.NORTH, Half.BOTTOM));
        for (int dx = -11; dx <= -8; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                c.set(dx, 1, dz, p.weatheredHarborBrick(random, 0.38F));
            }
        }
    }

    // =========================================================================
    // Finishing Details: Wall Vines, Northstar Venus Vines, Chains, Grass
    // =========================================================================

    private void applyFinishingDetails(Canvas c, Palette p, RandomSource random) {
        // 1. 贴壁藤蔓垂帘（保留建筑外壁的垂藤轮廓）
        placeVineCurtain(c, -2, 1, 7, 5, Direction.NORTH);
        placeVineCurtain(c, -1, 1, 7, 4, Direction.NORTH);
        placeVineCurtain(c, 2, 1, 7, 4, Direction.NORTH);
        placeVineCurtain(c, -8, 12, -5, 7, Direction.NORTH);
        placeVineCurtain(c, -10, 10, -5, 5, Direction.NORTH);
        placeVineCurtain(c, 2, 11, -5, 6, Direction.NORTH);
        placeVineCurtain(c, -6, 13, -12, 8, Direction.SOUTH);
        placeVineCurtain(c, -2, 11, -12, 7, Direction.SOUTH);
        placeVineCurtain(c, 3, 10, -8, 6, Direction.WEST);
        placeVineCurtain(c, -14, 4, 4, 5, Direction.EAST);
        placeVineCurtain(c, -14, 4, 5, 4, Direction.EAST);

        // 2. 浮空岛底部垂挂铁链与石墙锚锤
        placeHangingChain(c, p, -11, -5, 5, 4, true);
        placeHangingChain(c, p, -7, -6, 7, 5, true);
        placeHangingChain(c, p, -2, -10, 3, 4, false);
        placeHangingChain(c, p, 4, -8, 2, 5, true);
        placeHangingChain(c, p, 8, -7, -6, 4, true);
        placeHangingChain(c, p, -5, -9, -7, 4, true);

        // 3. 北极星金星藤蔓 / 发光金星藤蔓垂挂岩底 + 草皮短草
        for (int dx = -14; dx <= 13; dx++) {
            for (int dz = -12; dz <= 9; dz++) {
                if (c.get(dx, 0, dz) == GRASS && c.isEmpty(dx, 1, dz) && random.nextFloat() < 0.35F) {
                    c.set(dx, 1, dz, SHORT_GRASS);
                }
                for (int dy = -1; dy >= -9; dy--) {
                    if (c.isEmpty(dx, dy, dz) && c.isSolidForSupport(dx, dy + 1, dz)
                            && random.nextFloat() < 0.09F) {
                        int len = 1 + random.nextInt(3);
                        boolean glowing = random.nextFloat() < 0.30F;
                        placeVenusVineHanging(c, p, dx, dy, dz, len, glowing);
                        break;
                    }
                }
            }
        }
    }

    private void placeVenusVineHanging(Canvas c, Palette p, int dx, int startY, int dz, int length, boolean glowing) {
        Block vineBlock = glowing ? p.glowingVenusVinesBlock : p.venusVinesBlock;
        int placed = 0;
        for (int i = 0; i < length; i++) {
            int y = startY - i;
            if (!c.isEmpty(dx, y, dz)) {
                break;
            }
            boolean isTip = (i == length - 1) || !c.isEmpty(dx, y - 1, dz);
            BlockState state = withBool(vineBlock.defaultBlockState(), "is_tip", isTip);
            c.set(dx, y, dz, state);
            placed++;
        }
        if (placed > 0) {
            int bottomY = startY - (placed - 1);
            c.set(dx, bottomY, dz, withBool(vineBlock.defaultBlockState(), "is_tip", true));
        }
    }

    private void placeVineCurtain(Canvas c, int dx, int startY, int dz, int length, Direction attachFace) {
        BlockState vine = Blocks.VINE.defaultBlockState();
        vine = switch (attachFace) {
            case NORTH -> vine.setValue(VineBlock.NORTH, Boolean.TRUE);
            case SOUTH -> vine.setValue(VineBlock.SOUTH, Boolean.TRUE);
            case EAST -> vine.setValue(VineBlock.EAST, Boolean.TRUE);
            case WEST -> vine.setValue(VineBlock.WEST, Boolean.TRUE);
            default -> vine;
        };
        boolean started = false;
        for (int i = 0; i < length; i++) {
            int y = startY - i;
            if (!c.isEmpty(dx, y, dz)) {
                if (started) {
                    break;
                }
                continue;
            }
            boolean hasWallSupport = c.isSolidForSupport(dx + attachFace.getStepX(), y, dz + attachFace.getStepZ());
            if (!started && !hasWallSupport) {
                continue;
            }
            c.set(dx, y, dz, vine);
            started = true;
        }
    }

    private void placeHangingChain(Canvas c, Palette p, int dx, int startY, int dz, int length, boolean withWeight) {
        int anchorY = startY;
        while (anchorY <= 1 && c.isEmpty(dx, anchorY + 1, dz)) {
            anchorY++;
        }
        if (!c.isSolidForSupport(dx, anchorY + 1, dz)) {
            return;
        }
        for (int i = 0; i < length; i++) {
            int y = anchorY - i;
            if (!c.isEmpty(dx, y, dz)) {
                break;
            }
            boolean isEnd = (i == length - 1);
            c.set(dx, y, dz, (isEnd && withWeight) ? p.venusBrickWall : CHAIN_Y);
        }
    }

    // =========================================================================
    // Guard Spawn
    // =========================================================================

    private void spawnGuard(WorldGenLevel level, BlockPos origin, RandomSource random) {
        if (random.nextFloat() < 0.75F) {
            var deacon = ModEntities.BRASS_DEACON.get().create(level.getLevel());
            if (deacon != null) {
                deacon.moveTo(origin.getX() - 0.5D, origin.getY() + 2.0D, origin.getZ() + 1.5D,
                        random.nextFloat() * 360.0F, 0.0F);
                // 走一遍 finalizeSpawn（create() 不会调用它）：结构生成的那一只在那里
                // setPersistenceRequired（遗迹守卫不该被清掉）、记住站岗点、并握上压力锤
                // —— 保障「压力锤震荡波 → Boss 过载」机制路径（WP-6.1）。
                deacon.finalizeSpawn(level.getLevel(),
                        level.getLevel().getCurrentDifficultyAt(deacon.blockPosition()),
                        MobSpawnType.STRUCTURE, null);
                level.addFreshEntity(deacon);
            }
        }
    }

    // =========================================================================
    // Small Architectural & BlockState Helpers
    // =========================================================================

    private void placeCornerLampPost(Canvas c, Palette p, int dx, int dy, int dz) {
        c.set(dx, dy, dz, p.chiseledVenusStone);
        c.set(dx, dy + 1, dz, p.lanternStanding);
    }

    private void buildTallDeckLamp(Canvas c, Palette p, int dx, int baseY, int dz, Direction armDir) {
        c.set(dx, baseY, dz, p.girderPole());
        c.set(dx, baseY + 1, dz, p.brassBars);
        c.set(dx, baseY + 2, dz, p.brassBars);
        c.set(dx + armDir.getStepX(), baseY + 2, dz + armDir.getStepZ(), p.brassBars);
        c.set(dx + armDir.getStepX(), baseY + 1, dz + armDir.getStepZ(), p.lanternHanging);
    }

    private static Block modBlock(String id, Block fallback) {
        Block found = ModRefs.block(id);
        return (found == Blocks.AIR) ? fallback : found;
    }

    private static BlockState withBool(BlockState state, String name, boolean value) {
        Property<?> prop = state.getBlock().getStateDefinition().getProperty(name);
        if (prop instanceof BooleanProperty bp) {
            return state.setValue(bp, value);
        }
        return state;
    }

    private static BlockState withDir(BlockState state, String name, Direction dir) {
        Property<?> prop = state.getBlock().getStateDefinition().getProperty(name);
        if (prop instanceof DirectionProperty dp && dp.getPossibleValues().contains(dir)) {
            return state.setValue(dp, dir);
        }
        return state;
    }

    @SuppressWarnings("unchecked")
    private static BlockState withAxis(BlockState state, String name, Direction.Axis axis) {
        Property<?> prop = state.getBlock().getStateDefinition().getProperty(name);
        if (prop instanceof EnumProperty<?> ep && ep.getValueClass() == Direction.Axis.class) {
            EnumProperty<Direction.Axis> ap = (EnumProperty<Direction.Axis>) ep;
            if (ap.getPossibleValues().contains(axis)) {
                return state.setValue(ap, axis);
            }
        }
        return state;
    }

    private static BlockState stair(Block block, Direction facing, Half half) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(StairBlock.FACING)) {
            state = state.setValue(StairBlock.FACING, facing);
        }
        if (state.hasProperty(StairBlock.HALF)) {
            state = state.setValue(StairBlock.HALF, half);
        }
        return state;
    }

    @SuppressWarnings("unchecked")
    private static BlockState slab(Block block, SlabType type) {
        BlockState state = block.defaultBlockState();
        Property<?> prop = block.getStateDefinition().getProperty("type");
        if (prop instanceof EnumProperty<?> ep && ep.getValueClass() == SlabType.class) {
            return state.setValue((EnumProperty<SlabType>) ep, type);
        }
        return state;
    }

    private static BlockState trapdoor(Block block, Direction facing, Half half, boolean open) {
        return block.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, facing)
                .setValue(TrapDoorBlock.HALF, half)
                .setValue(TrapDoorBlock.OPEN, open);
    }

    private static BlockState barrel(Direction facing) {
        return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing);
    }

    private static BlockState blastFurnace(Direction facing, boolean lit) {
        return Blocks.BLAST_FURNACE.defaultBlockState()
                .setValue(BlastFurnaceBlock.FACING, facing)
                .setValue(BlastFurnaceBlock.LIT, lit);
    }

    // =========================================================================
    // Runtime Modded Palette (Create + Northstar + Northstar Planet Addon)
    // =========================================================================

    private static final class Palette {
        // --- Northstar Planet Addon (本模组) ---
        final BlockState cloudStone = ModBlocks.CLOUD_STONE.get().defaultBlockState();
        final BlockState sulfurCrystal = ModBlocks.SULFUR_CRYSTAL_BLOCK.get().defaultBlockState();
        final BlockState cosmicAlloyBlock = modBlock("northstar_planet_addon:cosmic_alloy_block", Blocks.WAXED_CUT_COPPER).defaultBlockState();
        final BlockState vacuumSensor = modBlock("northstar_planet_addon:vacuum_sensor", Blocks.OBSERVER).defaultBlockState();

        // --- Northstar (北极星模组) ---
        final BlockState venusStone = modBlock("northstar:venus_stone", Blocks.STONE).defaultBlockState();
        final BlockState venusDeepStone = modBlock("northstar:venus_deep_stone", Blocks.DEEPSLATE).defaultBlockState();
        final BlockState volcanicRock = modBlock("northstar:volcanic_rock", Blocks.TUFF).defaultBlockState();
        final BlockState venusStoneBricks = modBlock("northstar:venus_stone_bricks", Blocks.STONE_BRICKS).defaultBlockState();
        final BlockState chiseledVenusStone = modBlock("northstar:chiseled_venus_stone", Blocks.CHISELED_STONE_BRICKS).defaultBlockState();
        final Block venusBrickStairs = modBlock("northstar:venus_stone_brick_stairs", Blocks.STONE_BRICK_STAIRS);
        final BlockState venusBrickWall = modBlock("northstar:venus_stone_brick_wall", Blocks.STONE_BRICK_WALL).defaultBlockState();
        final BlockState moonStoneBricks = modBlock("northstar:moon_stone_bricks", Blocks.CRACKED_STONE_BRICKS).defaultBlockState();

        final BlockState tungstenBlock = modBlock("northstar:tungsten_block", Blocks.POLISHED_DEEPSLATE).defaultBlockState();
        final BlockState tungstenPlating = modBlock("northstar:tungsten_plating", Blocks.DEEPSLATE_TILES).defaultBlockState();
        final BlockState tungstenPillar = modBlock("northstar:tungsten_pillar", Blocks.POLISHED_DEEPSLATE).defaultBlockState();
        final BlockState tungstenGrate = modBlock("northstar:tungsten_grate", Blocks.WAXED_COPPER_GRATE).defaultBlockState();
        final Block tungstenSlab = modBlock("northstar:tungsten_plating_slab", Blocks.DEEPSLATE_BRICK_SLAB);
        final Block tungstenStairs = modBlock("northstar:tungsten_plating_stairs", Blocks.DEEPSLATE_BRICK_STAIRS);

        final BlockState calorianPlanks = modBlock("northstar:calorian_planks", Blocks.DARK_OAK_PLANKS).defaultBlockState();
        final Block calorianStairs = modBlock("northstar:calorian_stairs", Blocks.DARK_OAK_STAIRS);
        final Block calorianSlab = modBlock("northstar:calorian_slab", Blocks.DARK_OAK_SLAB);

        final BlockState astronomyTable = modBlock("northstar:astronomy_table", Blocks.CRAFTING_TABLE).defaultBlockState();
        final BlockState northstarVent = modBlock("northstar:vent", Blocks.WAXED_COPPER_GRATE).defaultBlockState();
        final Block ironCogwheelBlock = modBlock("northstar:iron_cogwheel", Blocks.IRON_BARS);
        final Block ironLargeCogwheelBlock = modBlock("northstar:iron_large_cogwheel", Blocks.WAXED_COPPER_GRATE);
        final Block venusVinesBlock = modBlock("northstar:venus_vines", Blocks.HANGING_ROOTS);
        final Block glowingVenusVinesBlock = modBlock("northstar:glowing_venus_vines", Blocks.HANGING_ROOTS);

        final Block glowstoneLanternBlock = modBlock("northstar:glowstone_lantern", Blocks.LANTERN);
        final BlockState lanternStanding = withBool(glowstoneLanternBlock.defaultBlockState(), "hanging", false);
        final BlockState lanternHanging = withBool(glowstoneLanternBlock.defaultBlockState(), "hanging", true);

        // --- Create (机械动力) ---
        final BlockState cutAndesite = modBlock("create:cut_andesite", Blocks.ANDESITE).defaultBlockState();
        final BlockState cutAndesiteBricks = modBlock("create:cut_andesite_bricks", Blocks.STONE_BRICKS).defaultBlockState();
        final BlockState smallAndesiteBricks = modBlock("create:small_andesite_bricks", Blocks.STONE_BRICKS).defaultBlockState();
        final BlockState layeredAndesite = modBlock("create:layered_andesite", Blocks.CHISELED_STONE_BRICKS).defaultBlockState();
        final Block andesiteBrickStairs = modBlock("create:cut_andesite_brick_stairs", Blocks.STONE_BRICK_STAIRS);
        final Block andesiteBrickSlab = modBlock("create:cut_andesite_brick_slab", Blocks.STONE_BRICK_SLAB);
        final BlockState andesiteBrickWall = modBlock("create:cut_andesite_brick_wall", Blocks.STONE_BRICK_WALL).defaultBlockState();

        final BlockState cutTuff = modBlock("create:cut_tuff", Blocks.TUFF).defaultBlockState();
        final BlockState scorchia = modBlock("create:scorchia", Blocks.COBBLED_DEEPSLATE).defaultBlockState();
        final BlockState cutVeridiumBricks = modBlock("create:cut_veridium_bricks", Blocks.MOSSY_STONE_BRICKS).defaultBlockState();
        final Block veridiumBrickStairs = modBlock("create:cut_veridium_brick_stairs", Blocks.MOSSY_STONE_BRICK_STAIRS);

        final BlockState cutDeepslateBricks = modBlock("create:cut_deepslate_bricks", Blocks.DEEPSLATE_BRICKS).defaultBlockState();
        final BlockState smallDeepslateBricks = modBlock("create:small_deepslate_bricks", Blocks.CRACKED_DEEPSLATE_BRICKS).defaultBlockState();
        final Block deepslateBrickStairs = modBlock("create:cut_deepslate_brick_stairs", Blocks.DEEPSLATE_BRICK_STAIRS);
        final Block deepslateBrickSlab = modBlock("create:cut_deepslate_brick_slab", Blocks.DEEPSLATE_BRICK_SLAB);
        final BlockState industrialIron = modBlock("create:industrial_iron_block", Blocks.POLISHED_DEEPSLATE).defaultBlockState();

        final BlockState andesiteCasing = modBlock("create:andesite_casing", Blocks.STRIPPED_SPRUCE_LOG).defaultBlockState();
        final BlockState brassCasing = modBlock("create:brass_casing", Blocks.SPRUCE_PLANKS).defaultBlockState();
        final BlockState copperCasing = modBlock("create:copper_casing", Blocks.WAXED_COPPER_BLOCK).defaultBlockState();
        final BlockState railwayCasing = modBlock("create:railway_casing", Blocks.DARK_OAK_PLANKS).defaultBlockState();

        final BlockState copperShingles = modBlock("create:waxed_copper_shingles", Blocks.WAXED_CUT_COPPER).defaultBlockState();
        final BlockState copperTiles = modBlock("create:waxed_copper_tiles", Blocks.WAXED_CUT_COPPER).defaultBlockState();
        final Block copperShingleStairs = modBlock("create:waxed_copper_shingle_stairs", Blocks.WAXED_CUT_COPPER_STAIRS);
        final Block copperShingleSlab = modBlock("create:waxed_copper_shingle_slab", Blocks.WAXED_CUT_COPPER_SLAB);
        final Block copperTileStairs = modBlock("create:waxed_copper_tile_stairs", Blocks.WAXED_CUT_COPPER_STAIRS);
        final Block copperTileSlab = modBlock("create:waxed_copper_tile_slab", Blocks.WAXED_CUT_COPPER_SLAB);

        final BlockState weatheredCopperShingles = modBlock("create:waxed_weathered_copper_shingles", Blocks.WAXED_WEATHERED_CUT_COPPER).defaultBlockState();
        final Block weatheredCopperShingleStairs = modBlock("create:waxed_weathered_copper_shingle_stairs", Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS);
        final BlockState oxidizedCopperShingles = modBlock("create:waxed_oxidized_copper_shingles", Blocks.WAXED_OXIDIZED_CUT_COPPER).defaultBlockState();
        final BlockState oxidizedCopperTiles = modBlock("create:waxed_oxidized_copper_tiles", Blocks.WAXED_OXIDIZED_COPPER).defaultBlockState();
        final Block oxidizedShingleSlab = modBlock("create:waxed_oxidized_copper_shingle_slab", Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB);

        final BlockState andesiteBars = modBlock("create:andesite_bars", Blocks.IRON_BARS).defaultBlockState();
        final BlockState copperBars = modBlock("create:copper_bars", Blocks.IRON_BARS).defaultBlockState();
        final BlockState brassBars = modBlock("create:brass_bars", Blocks.IRON_BARS).defaultBlockState();
        final BlockState andesiteScaffolding = modBlock("create:andesite_scaffolding", Blocks.DARK_OAK_LOG).defaultBlockState();

        final BlockState spruceWindow = modBlock("create:spruce_window", Blocks.IRON_BARS).defaultBlockState();
        final BlockState ornateIronWindow = modBlock("create:ornate_iron_window", Blocks.IRON_BARS).defaultBlockState();
        final BlockState industrialIronWindow = modBlock("create:industrial_iron_window", Blocks.IRON_BARS).defaultBlockState();

        final BlockState cardboardBlock = modBlock("create:cardboard_block", Blocks.SPRUCE_PLANKS).defaultBlockState();
        final Block boundCardboardBlock = modBlock("create:bound_cardboard_block", Blocks.CHISELED_STONE_BRICKS);
        final Block itemVaultBlock = modBlock("create:item_vault", Blocks.BARREL);

        final Block metalGirderBlock = modBlock("create:metal_girder", Blocks.DARK_OAK_PLANKS);
        final Block yellowSailBlock = modBlock("create:yellow_sail", Blocks.YELLOW_WOOL);
        final Block whiteSailBlock = modBlock("create:white_sail", Blocks.WHITE_WOOL);
        final Block brassLadderBlock = modBlock("create:brass_ladder", Blocks.LADDER);
        final Block shaftBlock = modBlock("create:shaft", Blocks.SPRUCE_LOG);
        final Block cogwheelBlock = modBlock("create:cogwheel", Blocks.WAXED_COPPER_GRATE);
        final Block largeCogwheelBlock = modBlock("create:large_cogwheel", Blocks.WAXED_CUT_COPPER);
        final BlockState gearbox = modBlock("create:gearbox", Blocks.DARK_OAK_LOG).defaultBlockState();
        final Block flywheelBlock = modBlock("create:flywheel", Blocks.WAXED_CUT_COPPER);
        final BlockState fluidTank = modBlock("create:fluid_tank", Blocks.WAXED_COPPER_BLOCK).defaultBlockState();
        final Block fluidPipeBlock = modBlock("create:fluid_pipe", Blocks.WAXED_CUT_COPPER);
        final Block copperValveBlock = modBlock("create:copper_valve_handle", Blocks.WAXED_CUT_COPPER);
        final BlockState steamWhistle = modBlock("create:steam_whistle", Blocks.WAXED_COPPER_GRATE).defaultBlockState();
        final Block ropePulleyBlock = modBlock("create:rope_pulley", Blocks.DARK_OAK_PLANKS);
        final BlockState rope = modBlock("create:rope", Blocks.CHAIN).defaultBlockState();

        BlockState weatheredHarborBrick(RandomSource random, float mossChance) {
            float r = random.nextFloat();
            if (r < mossChance) {
                return cutVeridiumBricks;
            } else if (r < mossChance + 0.22F) {
                return smallAndesiteBricks;
            } else if (r < mossChance + 0.36F) {
                return moonStoneBricks;
            } else if (r < mossChance + 0.48F) {
                return venusStoneBricks;
            }
            return cutAndesiteBricks;
        }

        BlockState weatheredBoilerWall(RandomSource random) {
            float r = random.nextFloat();
            if (r < 0.22F) {
                return smallDeepslateBricks;
            } else if (r < 0.38F) {
                return industrialIron;
            } else if (r < 0.50F) {
                return tungstenPlating;
            }
            return cutDeepslateBricks;
        }

        BlockState oxidizedDomeBlock(int dy, RandomSource random) {
            if (dy == 17 && random.nextFloat() < 0.30F) {
                return weatheredCopperShingles;
            }
            return random.nextFloat() < 0.35F ? oxidizedCopperTiles : oxidizedCopperShingles;
        }

        BlockState girderPole() {
            BlockState s = metalGirderBlock.defaultBlockState();
            s = withBool(s, "x", false);
            s = withBool(s, "z", false);
            return s;
        }

        BlockState girderX() {
            BlockState s = metalGirderBlock.defaultBlockState();
            s = withBool(s, "x", true);
            s = withBool(s, "z", false);
            return s;
        }

        BlockState girderZ() {
            BlockState s = metalGirderBlock.defaultBlockState();
            s = withBool(s, "x", false);
            s = withBool(s, "z", true);
            return s;
        }

        BlockState yellowSail(Direction facing) {
            return withDir(yellowSailBlock.defaultBlockState(), "facing", facing);
        }

        BlockState whiteSail(Direction facing) {
            return withDir(whiteSailBlock.defaultBlockState(), "facing", facing);
        }

        BlockState brassLadder(Direction facing) {
            return withDir(brassLadderBlock.defaultBlockState(), "facing", facing);
        }

        BlockState boundCardboard(Direction.Axis axis) {
            return withAxis(boundCardboardBlock.defaultBlockState(), "axis", axis);
        }

        BlockState itemVault(Direction.Axis axis) {
            return withAxis(itemVaultBlock.defaultBlockState(), "axis", axis);
        }

        BlockState shaft(Direction.Axis axis) {
            return withAxis(shaftBlock.defaultBlockState(), "axis", axis);
        }

        BlockState cogwheel(Direction.Axis axis) {
            return withAxis(cogwheelBlock.defaultBlockState(), "axis", axis);
        }

        BlockState largeCogwheel(Direction.Axis axis) {
            return withAxis(largeCogwheelBlock.defaultBlockState(), "axis", axis);
        }

        BlockState ironCogwheel(Direction.Axis axis) {
            return withAxis(ironCogwheelBlock.defaultBlockState(), "axis", axis);
        }

        BlockState ironLargeCogwheel(Direction.Axis axis) {
            return withAxis(ironLargeCogwheelBlock.defaultBlockState(), "axis", axis);
        }

        BlockState flywheel(Direction.Axis axis) {
            return withAxis(flywheelBlock.defaultBlockState(), "axis", axis);
        }

        BlockState ropePulley(Direction.Axis axis) {
            return withAxis(ropePulleyBlock.defaultBlockState(), "axis", axis);
        }

        BlockState copperValveHandle(Direction facing) {
            return withDir(copperValveBlock.defaultBlockState(), "facing", facing);
        }

        BlockState fluidPipeVertical() {
            BlockState s = fluidPipeBlock.defaultBlockState();
            s = withBool(s, "up", true);
            s = withBool(s, "down", true);
            s = withBool(s, "north", false);
            s = withBool(s, "south", false);
            s = withBool(s, "east", false);
            s = withBool(s, "west", false);
            return s;
        }
    }

    // =========================================================================
    // In-Memory Structure Canvas (Safe Bounds + Clean Neighbour Shape Pass)
    // =========================================================================

    private record ChestPlacement(int dx, int dy, int dz, ResourceKey<LootTable> loot, Direction facing) {
    }

    private static final class Canvas {
        private static final int SIZE_X = MAX_X - MIN_X + 1;
        private static final int SIZE_Y = MAX_Y - MIN_Y + 1;
        private static final int SIZE_Z = MAX_Z - MIN_Z + 1;

        private final BlockState[][][] grid = new BlockState[SIZE_X][SIZE_Y][SIZE_Z];
        private final List<ChestPlacement> chests = new ArrayList<>();

        boolean inBounds(int dx, int dy, int dz) {
            return dx >= MIN_X && dx <= MAX_X
                    && dy >= MIN_Y && dy <= MAX_Y
                    && dz >= MIN_Z && dz <= MAX_Z;
        }

        void set(int dx, int dy, int dz, BlockState state) {
            if (!inBounds(dx, dy, dz)) {
                return;
            }
            grid[dx - MIN_X][dy - MIN_Y][dz - MIN_Z] = state;
        }

        BlockState get(int dx, int dy, int dz) {
            if (!inBounds(dx, dy, dz)) {
                return null;
            }
            return grid[dx - MIN_X][dy - MIN_Y][dz - MIN_Z];
        }

        boolean isEmpty(int dx, int dy, int dz) {
            BlockState state = get(dx, dy, dz);
            return state == null || state.isAir();
        }

        boolean isSolidForSupport(int dx, int dy, int dz) {
            BlockState state = get(dx, dy, dz);
            if (state == null || state.isAir()) {
                return false;
            }
            Block b = state.getBlock();
            return !(b instanceof VineBlock
                    || b instanceof ChainBlock
                    || b == Blocks.SHORT_GRASS
                    || b == Blocks.HANGING_ROOTS
                    || b == Blocks.COBWEB
                    || b.getStateDefinition().getProperty("is_tip") != null
                    || b.getStateDefinition().getProperty("hanging") != null);
        }

        void addChest(int dx, int dy, int dz, ResourceKey<LootTable> loot, Direction facing) {
            set(dx, dy, dz, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
            chests.add(new ChestPlacement(dx, dy, dz, loot, facing));
        }

        void flushToWorld(WorldGenLevel level, BlockPos origin, Palette p, RandomSource lootRandom) {
            List<BlockPos> shapeUpdatePositions = new ArrayList<>();
            int minBuildY = level.getMinBuildHeight();
            int maxBuildY = level.getMaxBuildHeight();

            // 第一遍：按坐标安全写入所有方块
            for (int ix = 0; ix < SIZE_X; ix++) {
                int dx = ix + MIN_X;
                for (int iy = 0; iy < SIZE_Y; iy++) {
                    int dy = iy + MIN_Y;
                    int worldY = origin.getY() + dy;
                    if (worldY < minBuildY || worldY >= maxBuildY) {
                        continue;
                    }
                    for (int iz = 0; iz < SIZE_Z; iz++) {
                        BlockState state = grid[ix][iy][iz];
                        if (state == null) {
                            continue;
                        }
                        int dz = iz + MIN_Z;
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (!level.ensureCanWrite(pos)) {
                            continue;
                        }
                        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
                        Block b = state.getBlock();
                        if (b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock) {
                            shapeUpdatePositions.add(pos);
                        }
                    }
                }
            }

            // 第二遍：刷新所有栏杆（含 Create 安山/黄铜/铜栏杆）/ 石墙 / 楼梯的邻接连接形态
            for (BlockPos pos : shapeUpdatePositions) {
                BlockState current = level.getBlockState(pos);
                BlockState updated = Block.updateFromNeighbourShapes(current, level, pos);
                if (updated != current) {
                    level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
                }
            }

            // 第三遍：绑定所有战利品箱 LootTable
            for (ChestPlacement chest : chests) {
                BlockPos pos = origin.offset(chest.dx(), chest.dy(), chest.dz());
                if (pos.getY() < minBuildY || pos.getY() >= maxBuildY || !level.ensureCanWrite(pos)) {
                    continue;
                }
                if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
                    container.setLootTable(chest.loot(), lootRandom.nextLong());
                }
            }
        }
    }
}
