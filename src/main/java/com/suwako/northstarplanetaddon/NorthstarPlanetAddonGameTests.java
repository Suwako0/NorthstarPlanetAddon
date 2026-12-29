package com.suwako.northstarplanetaddon;

import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
import com.suwako.northstarplanetaddon.moon.registry.NMAEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import com.suwako.northstarplanetaddon.mars.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * 无头验证用的 GameTest：确保这轮重做的装备物品与注册项都在位。
 *
 * <p>只断言服务端可见的东西（物品注册、命名空间、Boss 招式判定），贴图/模型这类纯客户端资源交给
 * {@code check-assets.mjs} 与用户跑 {@code runClient} 看。</p>
 */
@GameTestHolder(NorthstarPlanetAddon.MODID)
public final class NorthstarPlanetAddonGameTests {

    // A flying boss can orbit outside the 7x7 template and stop ticking at a chunk boundary.
    private static Runnable keepFlightAreaTicking(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = new net.minecraft.world.level.ChunkPos(helper.absolutePos(new BlockPos(3, 3, 3)));
        var forced = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int x = center.x - 1; x <= center.x + 1; x++) {
            for (int z = center.z - 1; z <= center.z + 1; z++) {
                if (level.setChunkForced(x, z, true)) forced.add(new net.minecraft.world.level.ChunkPos(x, z));
            }
        }
        return () -> forced.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
    }

    // The test structure and nearby chunks may start ticking on different server ticks.
    // Anchor checks to the boss's own cast, just like the animation controller.
    private static void onCast(GameTestHelper helper, AphroditeEntity queen, int action, Runnable check) {
        if (queen.getAction() == action) {
            helper.assertTrue(helper.getLevel().getGameTime() - queen.actionStart() <= 1, "Missed cast start");
            check.run();
        } else {
            helper.assertTrue(queen.isAlive() && queen.tickCount < 150,
                    "No cast " + action + " at " + queen.tickCount + " " + queen.debugLines());
            // Keep the fixture above the altar until the cast locks its own origin.
            queen.setDeltaMovement(Vec3.ZERO);
            helper.runAfterDelay(1, () -> onCast(helper, queen, action, check));
        }
    }

    @GameTest(template = "dreamsleep_alter", batch = "aphrodite_needle", timeoutTicks = 200)
    public static void aphroditeNeedlesLockBeforeFiring(GameTestHelper helper) {
        var release = keepFlightAreaTicking(helper);
        var queen = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new Vec3(3.5, 8, 3.5));
        var target = helper.spawn(net.minecraft.world.entity.EntityType.COW, new Vec3(12.5, 7, 3.5));
        target.setNoAi(true);
        target.setNoGravity(true);
        queen.setTarget(target);
        onCast(helper, queen, AphroditeEntity.ACTION_NEEDLE, () -> {
            helper.assertTrue(queen.isWindingUp(), "First needle should be aimed");
            Vec3 away = target.position().subtract(queen.position()).multiply(1, 0, 1).normalize();
            target.setPos(target.position().add(away.scale(4)));
            helper.runAfterDelay(14, () -> helper.assertTrue(target.getHealth() == target.getMaxHealth(),
                    "Moving beyond the old endpoint must dodge the first needle"));
            helper.runAfterDelay(24, () -> {
                helper.assertTrue(target.getHealth() == target.getMaxHealth() - 7, "Second needle must re-aim");
                queen.enterRecoveringState();
            });
            helper.runAfterDelay(35, () -> {
                helper.assertTrue(target.isAlive() && target.getHealth() == target.getMaxHealth() - 7,
                        "Third needle must be cancelled by the orbital state change");
                target.discard();
                queen.discard();
                release.run();
                helper.succeed();
            });
        });
    }

    @GameTest(template = "dreamsleep_alter", batch = "aphrodite_duel", timeoutTicks = 850)
    public static void aphroditeSwordCycle(GameTestHelper helper) {
        var release = keepFlightAreaTicking(helper);
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                helper.setBlock(new BlockPos(x, 5, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var queen = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new Vec3(1.5, 6, 3.5));
        var dummy = helper.spawn(net.minecraft.world.entity.EntityType.COW, new Vec3(4.5, 6, 3.5));
        dummy.setNoAi(true);
        dummy.setNoGravity(true);
        dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        dummy.setHealth(500);
        queen.setTarget(dummy);
        queen.setHealth(200);
        queen.forceOrbitalCycleState(AphroditeEntity.OrbitalCycleState.COMBAT, 1200);
        var origin = queen.position();
        var seen = new java.util.HashSet<Integer>();
        helper.onEachTick(() -> {
            int action = queen.getAction();
            long age = helper.getLevel().getGameTime() - queen.actionStart();
            seen.add(action);
            helper.assertTrue(queen.isAlive() && dummy.isAlive(), "Duel lost a participant");
            switch (action) {
                case AphroditeEntity.ACTION_DOUBLE -> {
                    if (age == 14) helper.assertTrue(dummy.getHealth() == 489, "First cut must land once");
                    if (age == 26) helper.assertTrue(dummy.getHealth() == 478, "Second cut must land after the first hit cooldown");
                }
                case AphroditeEntity.ACTION_PLUMES -> {
                    if (age == 23) helper.assertTrue(queen.getY() > origin.y + 7, "Wing ascent failed");
                    if (age == 58) helper.assertTrue(Math.abs(queen.getY() - origin.y) < .2, "Landing failed");
                }
                case AphroditeEntity.ACTION_MIRAGE -> {
                    if (age == 18) {
                        double radius = queen.position().subtract(queen.arenaCenter()).horizontalDistance();
                        helper.assertTrue(Math.abs(radius - 7) < .2 && queen.onGround(),
                                "Mirage must blink to the grounded rim, radius=" + radius + " at " + queen.position());
                    }
                }
                case AphroditeEntity.ACTION_COMETS -> {
                    // The diagonal of the test platform has room for a grounded blink at radius seven.
                    if (age == 84) dummy.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 6, 0))));
                    if (age == 29) {
                        var acid = dummy.getEffect(com.suwako.northstarplanetaddon.venus.registry.ModEffects.CORROSION);
                        helper.assertTrue(acid != null && acid.getAmplifier() == 2 && acid.getDuration() >= 195,
                                "First meteor must apply ten seconds of Corrosion III");
                    }
                }
                case AphroditeEntity.ACTION_PARRY -> {
                    if (age != 6) return;
                    helper.assertTrue(seen.containsAll(java.util.List.of(AphroditeEntity.ACTION_DOUBLE,
                            AphroditeEntity.ACTION_CUT, AphroditeEntity.ACTION_REVERSE, AphroditeEntity.ACTION_PLUMES,
                            AphroditeEntity.ACTION_COMETS, AphroditeEntity.ACTION_MIRAGE)), "Missing sword actions " + seen);
                    dummy.removeAllEffects();
                    dummy.invulnerableTime = 0;
                    float hp = queen.getHealth(), before = dummy.getHealth();
                    queen.hurt(helper.getLevel().damageSources().mobAttack(dummy), 10);
                    helper.assertTrue(queen.getHealth() == hp - 1 && dummy.getHealth() == before - 9,
                            "Parry must split 10 into 1 and 9, got " + (hp - queen.getHealth()) + "/" + (before - dummy.getHealth()));
                    var rod = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity.create(
                            helper.getLevel(), queen.position(), null);
                    helper.assertTrue(queen.onOrbitalPiercerInterrupt(rod) && !queen.parrying()
                            && queen.getAction() == AphroditeEntity.ACTION_STAGGER, "Rod must interrupt parry");
                    queen.invulnerableTime = 0;
                    queen.hurt(helper.getLevel().damageSources().explosion(rod, dummy), 30);
                    helper.assertTrue(queen.getHealth() == hp - 31 && dummy.getHealth() == before - 9,
                            "Piercer impact must deal full damage without a reflection");
                    queen.discard();
                    dummy.discard();
                    release.run();
                    helper.succeed();
                }
            }
        });
    }

    @GameTest(template = "dreamsleep_alter", batch = "aphrodite_eclipse", timeoutTicks = 250)
    public static void aphroditeTwinEclipse(GameTestHelper helper) {
        var release = keepFlightAreaTicking(helper);
        var queen = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new Vec3(3.5, 7, 3.5));
        var inside = helper.spawn(net.minecraft.world.entity.EntityType.COW, new Vec3(-4.5, 7, 3.5));
        var outside = helper.spawn(net.minecraft.world.entity.EntityType.COW, new Vec3(14.5, 7, 3.5));
        for (var dummy : java.util.List.of(inside, outside)) {
            dummy.setNoAi(true);
            dummy.setNoGravity(true);
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
            dummy.setHealth(100);
        }
        queen.setTarget(inside);
        queen.setHealth(500);
        helper.runAfterDelay(10, () -> helper.assertTrue(queen.getAction() == AphroditeEntity.ACTION_PHASE,
                "Crossing the P2 threshold must start transition"));
        onCast(helper, queen, AphroditeEntity.ACTION_ECLIPSE, () -> {
            Vec3 center = queen.arenaCenter().add(0, 3, 0);
            inside.setPos(center.add(4, 0, 0));
            outside.setPos(center.add(12, 0, 0));
            helper.runAfterDelay(33, () -> helper.assertTrue(inside.getHealth() == 100 && outside.getHealth() == 100,
                    "Both targets must be safe until the warning finishes"));
            helper.runAfterDelay(38, () -> helper.assertTrue(inside.getHealth() == 100 && outside.getHealth() == 86,
                    "First strike must hit the outer ring once"));
            helper.runAfterDelay(72, () -> {
                helper.assertTrue(inside.getHealth() == 86 && outside.getHealth() == 86,
                        "Second strike must hit only the center");
                queen.enterRecoveringState();
                helper.assertTrue(queen.getAction() == AphroditeEntity.ACTION_NONE, "Recovery must stop the cast");
                queen.discard();
                inside.discard();
                outside.discard();
                release.run();
                helper.succeed();
            });
        });
    }

    @GameTest(template = "dreamsleep_alter", batch = "janus_rise")
    public static void janusAltarSequence(GameTestHelper helper) {
        var janus = helper.spawn(com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.JANUS.get(),
                new BlockPos(3, 3, 3));
        janus.awakenAtAltar();
        helper.assertFalse(janus.isSkillReady("burst"), "Skills must wait for the spear strike");
        helper.runAfterDelay(33, () -> {
            helper.assertTrue(janus.actionDuration() == 42, "Altar pose interrupted");
            helper.assertFalse(janus.isSkillReady("field"), "Field interrupted entrance");
        });
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(janus.isSkillReady("burst"), "Entrance did not release the skill lock");
            janus.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "dreamsleep_alter", batch = "nephele_shed", timeoutTicks = 120)
    public static void nepheleShedsArmorInPairs(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var horn = com.suwako.northstarplanetaddon.venus.registry.ModItems.WHALE_BONE_HORN.get();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(horn));
        var pos = helper.absolutePos(new BlockPos(3, 3, 3));
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        var context = new net.minecraft.world.item.context.UseOnContext(player, hand, hit);
        helper.assertTrue(horn.useOn(context).consumesAction(), "Horn summon failed");
        var whales = helper.getLevel().getEntitiesOfClass(
                com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(8));
        helper.assertTrue(whales.size() == 1, "Horn must summon one whale");
        var whale = whales.getFirst();
        helper.assertTrue(whale.actionDuration() == 46, "Whale did not wake");
        helper.runAfterDelay(48, () -> whale.setHealth(whale.getMaxHealth() * 0.5F));
        helper.runAfterDelay(55, () -> helper.assertTrue(whale.getPlateMask() == 0, "Early fracture"));
        helper.runAfterDelay(71, () -> {
            helper.assertTrue(whale.getPlateMask() == 3, "First pair still visible");
            whale.setHealth(whale.getMaxHealth() * 0.2F);
        });
        helper.runAfterDelay(95, () -> {
            helper.assertTrue(whale.getPlateMask() == 15, "Rear pair still visible");
            whale.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "dreamsleep_alter", timeoutTicks = 110, batch = "moon_arrival")
    public static void moonDeerArrival(GameTestHelper helper) {
        var level = helper.getLevel();
        // GameTest puts the template one block above its structure block.
        var altar = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.assertTrue(level.getBlockState(altar).is(
                com.suwako.northstarplanetaddon.moon.registry.NMABlocks.DREAMSLEEP_ALTAR.get()), "Missing altar");
        // GameTest surrounds its 7x3x7 template with barriers. Open only that artificial shell.
        for (BlockPos pos : BlockPos.betweenClosed(altar.offset(-6, 0, -6), altar.offset(6, 8, 6))) {
            if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.BARRIER)) {
                level.removeBlock(pos, false);
            }
        }
        // A GameTest has no real player providing a simulation radius outside the 7x7 structure.
        var forced = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int z = 0; z <= 48; z += 16) {
            for (int x = -16; x <= 16; x += 16) {
                var chunk = new net.minecraft.world.level.ChunkPos(altar.offset(x, 0, z));
                if (level.setChunkForced(chunk.x, chunk.z, true)) forced.add(chunk);
            }
        }
        helper.runAfterDelay(6, () -> checkArrival(helper, altar));
        helper.runAfterDelay(90, () -> {
            for (var chunk : forced) level.setChunkForced(chunk.x, chunk.z, false);
            helper.succeed();
        });
    }

    @GameTest(template = "dreamsleep_alter")
    public static void moonDeerMeleeRecovers(GameTestHelper helper) {
        var deer = helper.spawn(NMAEntityTypes.MOON_DEER.get(), new BlockPos(3, 2, 3));
        deer.setNoAi(true);
        deer.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(deer.swinging, "Melee swing never started");
        helper.runAfterDelay(12, () -> {
            helper.assertFalse(deer.swinging, "Swing still blocks locomotion after antler_cut");
            deer.discard();
            helper.succeed();
        });
    }

    private static void checkArrival(GameTestHelper helper, BlockPos altar) {
        var level = helper.getLevel();
        var landing = Vec3.atBottomCenterOf(altar.above());
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(landing.add(0, 0, -3));
        var deer = NMAEntityTypes.MOON_DEER.get().create(level);
        helper.assertTrue(deer != null, "Moon deer creation");
        deer.setPos(landing);
        deer.beginArrival(player);
        helper.assertTrue(deer.distanceToSqr(landing) > 13 * 13, "Altar must allow a running entrance");
        helper.assertTrue(level.addFreshEntity(deer), "Moon deer spawn");
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(deer.getCombatAnimation() == NMACombatAnimation.ENTRANCE, "Entrance interrupted");
            helper.assertFalse(deer.hurt(deer.damageSources().generic(), 4), "Entrance protection missing");
        });
        helper.runAfterDelay(40, () -> level.destroyBlock(altar, false));
        helper.runAfterDelay(MoonDeerEntity.RUN_TICKS + 3, () -> {
            helper.assertTrue(deer.distanceToSqr(landing) < 0.3, "Missed altar: " + deer.position());
        });
        helper.runAfterDelay(MoonDeerEntity.RUN_TICKS + MoonDeerEntity.LAND_TICKS + 3, () -> {
            helper.assertTrue(deer.getCombatAnimation() == NMACombatAnimation.IDLE, "Entrance did not finish");
            helper.assertTrue(deer.hurt(deer.damageSources().generic(), 4), "Entrance protection stuck");
            deer.discard();
        });
    }

    /** 模板名不带命名空间，@GameTestHolder 会自动加前缀。 */
    @GameTest(template = "dreamsleep_alter")
    public static void equipmentItemsRegistered(GameTestHelper helper) {
        Item[] weapons = {
                ModItems.MOLTEN_CORE_SWORD.get(),
                ModItems.STARCORE_CANNON.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.ACIDIC_SPEAR.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.PRESSURE_HAMMER.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.THUNDER_CROSSBOW.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.PRESSURE_DRILL.get(),
        };
        for (Item weapon : weapons) {
            helper.assertTrue(!new ItemStack(weapon).isEmpty(), "武器/器械必须存在： " + weapon);
        }

        Item[] armor = {
                ModItems.MOLTEN_CORE_HELMET.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.TUNGSTEN_HELMET.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.CLOUD_WALKER_CHESTPLATE.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.TUBE_HEAVY_LEGGINGS.get(),
                com.suwako.northstarplanetaddon.venus.registry.ModItems.PHOSPHOROS_BOOTS.get(),
        };
        for (Item piece : armor) {
            helper.assertTrue(!new ItemStack(piece).isEmpty(), "盔甲必须存在： " + piece);
        }

        // 三叉戟式投掷体：注册名与物品都要在，否则掷矛会掉进虚空
        var spearType = com.suwako.northstarplanetaddon.venus.registry.ModEntities.THROWN_ACID_SPEAR.get();
        helper.assertTrue(spearType != null, "投掷体实体类型必须注册");
        helper.assertTrue(
                spearType.builtInRegistryHolder().key().location().getPath().equals("acidic_spear"),
                "投掷体注册名应为 acidic_spear");

        helper.succeed();
    }

    /**
     * 赫菲斯托斯巨像的招式 / 手臂判定回归测试。
     *
     * <p>三件必须在服务端成立的事：</p>
     * <ol>
     *   <li>判定箱覆盖双拳 —— 旧版 {@code sized(6, 9)} 比肩宽（9.25 格）还窄，玩家照着拳头打会打空；</li>
     *   <li>熔岩拳的伤害落在<b>拳头</b>的位置（旧实现是拿躯干盒子往前顶 2.5 格再外扩，拳头根本不在判定里）；</li>
     *   <li>招式状态机真的推进：{@code getAction()} 进入对应动画，护甲板碎掉时插播 {@code plate_break}。</li>
     * </ol>
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 200)
    public static void hephaestusMoveSet(GameTestHelper helper) {
        var boss = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.HEPHAESTUS.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(6.4D, 3.0D, 9.5D));
        // yaw 0 = 面朝 +Z；模型自身右侧是 -X，所以右拳落在 boss.x - 4.1 格
        boss.setYRot(0.0F);
        boss.setYHeadRot(0.0F);
        zombie.setPos(boss.getX() - 4.1D, boss.getY(), boss.getZ() + 1.0D);
        boss.setTarget(zombie);

        helper.assertTrue(boss.getBbWidth() >= 3.8F && boss.getBbWidth() <= 4.6F,
                "巨像碰撞箱应收敛至 4.2 格防卡地形，实际宽度=" + boss.getBbWidth());
        double fistOffset = Math.abs(boss.fistCenter(false).x - boss.getX());
        helper.assertTrue(fistOffset > 3.0D,
                "拳心应在躯干盒子之外（旧 6 格盒子的半宽是 3），实际偏移=" + fistOffset);

        boss.debugTriggerMove(0);
        helper.assertTrue(boss.getAction() == com.suwako.northstarplanetaddon.venus.entity.boss
                        .HephaestusEntity.ACTION_PUNCH,
                "熔岩拳应立即进入 action 动画，实际=" + boss.getAction());

        helper.runAfterDelay(12L, () -> {
            helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(),
                    "熔岩拳的伤害必须落在拳头判定箱里，僵尸血量=" + zombie.getHealth());
            // 金星 Boss 重做后已彻底废除旧护甲板，切换至轨道四态循环（规格书 §0 & §3.2）
            helper.assertTrue(boss.usesOrbitalCycle(), "赫菲斯托斯必须启用轨道四态循环");
            helper.assertFalse(boss.usesArmorPlates(), "赫菲斯托斯护甲板体系必须已废除");
            helper.assertTrue(boss.getPlateCount() == 0,
                    "赫菲斯托斯护甲板数必须为 0，实际=" + boss.getPlateCount());
            helper.succeed();
        });
    }

    /**
     * 巨像必须「直驱逼近」：11 格宽的身体在 {@code PathFinder} 里几乎处处无路，
     * 旧实现用 {@code getNavigation().moveTo()} 的结果是原地不动 —— 于是既不走路也不出拳，
     * 玩家看到的就是「Boss 没有动作」。
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 200)
    public static void hephaestusWalksTowardTarget(GameTestHelper helper) {
        var boss = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.HEPHAESTUS.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 6.5D));
        var bait = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 17.5D));
        boss.setYRot(0.0F);
        boss.setYHeadRot(0.0F);
        boss.setTarget(bait);

        boss.debugTickAi();
        helper.assertTrue(boss.debugForwardInput() > 0.05F,
                "目标在远处时巨像必须给出前进输入（直驱），实际 zza=" + boss.debugForwardInput());
        // 隔离检查：绕开所有移动管线直接 move，判断是「环境卡住」还是「代码没驱动」
        double z0 = boss.getZ();
        boss.move(net.minecraft.world.entity.MoverType.SELF,
                new net.minecraft.world.phys.Vec3(0.0D, 0.0D, 0.5D));
        helper.assertTrue(boss.getZ() > z0 + 0.05D,
                "直接 move 必须能推动巨像（否则是 Arena 把它卡住了）z: " + z0 + " -> " + boss.getZ()
                        + " | " + boss.debugMoveInfo());
        double before = boss.distanceTo(bait);
        helper.runAfterDelay(25L, () -> {
            double after = boss.distanceTo(bait);
            helper.assertTrue(boss.debugTravelDriveTicks() > 0,
                    "直驱 travel 一次都没生效：travelTicks=" + boss.debugTravelDriveTicks());
            helper.assertTrue(after < before - 0.5D,
                    "巨像必须真的靠近目标，前后距离 " + String.format(java.util.Locale.ROOT, "%.2f -> %.2f", before, after)
                            + " | " + boss.debugMoveInfo());
            helper.succeed();
        });
    }

    /**
     * 用 GeckoLib 自己的 Gson 适配器解析动画文件。
     *
     * <p>{@code GeoModel#getAnimation} 是从静态缓存 {@code GeckoLibCache.getBakedAnimations()} 里取的，
     * 缓存由客户端的资源重载监听器填充；只要解析抛异常或键对不上，控制器就永远拿到 {@code null}，
     * 表现就是「模型有、但一动不动」。这个测试把「生成的问题」和「代码的问题」分开：
     * 解析通过 → 资源没问题，问题在客户端缓存/接线；解析失败 → 生成器写错了格式。</p>
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 100)
    public static void hephaestusAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/hephaestus.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            // 与 GeckoLib FileLoader#loadAnimationsFile 完全一致：先取 root["animations"]，再交给适配器
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null,
                    "GeckoLib 解析动画返回 null");
            helper.assertTrue(baked.animations().size() >= 12,
                    "GeckoLib 解析出的动画段数=" + baked.animations().size() + " keys=" + baked.animations().keySet());
            for (String name : new String[]{"idle", "idle_p2", "idle_p3", "walk", "lava_punch", "backhand",
                    "slag_throw", "quake_stomp", "steam_vent", "overload_burst", "plate_break", "death"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析动画失败：" + t);
        }
    }

    /**
     * 水星 Boss 不使用护甲板体系（设计案：全身命中判定一致，只有破防才是输出窗口）。
     *
     * <p>守三件事：</p>
     * <ol>
     *   <li>{@code usesArmorPlates() == false} 且板数为 0 —— 伤害管线才会走「无板 = 全额」分支，
     *       否则会掉进金星那套「无板只剩 5% 刮痧」；</li>
     *   <li>墨丘利撞锚钉仍然是「硬直 + 破防」这套入口，破防倍率照旧 ×1.5；</li>
     *   <li>雅努斯破防期护甲归零（它没有护甲板，原版护甲就是唯一常驻减伤）。</li>
     * </ol>
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 120)
    public static void mercuryBossesHaveNoArmorPlates(GameTestHelper helper) {
        var mercurius = helper.spawn(
                com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.MERCURIUS.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        var janus = helper.spawn(
                com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.JANUS.get(),
                new net.minecraft.world.phys.Vec3(14.5D, 3.0D, 8.5D));

        for (var boss : new com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity[]{mercurius, janus}) {
            helper.assertTrue(!boss.usesArmorPlates(), boss.getType() + " 不应使用护甲板体系");
            helper.assertFalse(boss.usesOrbitalCycle(), boss.getType() + " 水星 Boss 不应进入金星轨道四态循环");
            helper.assertTrue(boss.getPlateCount() == 0, boss.getType() + " 护甲板数应为 0，实际=" + boss.getPlateCount());
            helper.assertTrue(!boss.hasLivingPlate(), boss.getType() + " 不应有存活护甲板");
            helper.assertTrue(boss.getTotalPlateHp() == 0.0F, boss.getType() + " 护甲板总血量应为 0");
        }

        // 墨丘利：撞锚钉 = 硬直 2 秒 + 破防 2 秒（入口没被移除）
        mercurius.onDashImpact(true);
        helper.assertTrue(mercurius.getExposedTicks() > 0, "撞锚钉必须进入破防");
        helper.assertTrue(mercurius.isStunned(), "撞锚钉必须硬直");

        // 雅努斯：破防期护甲归零（护甲档位在 aiStep 里每 20 tick 校准）
        janus.expose(200);
        helper.runAfterDelay(25L, () -> {
            var armor = janus.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
            helper.assertTrue(armor != null && armor.getBaseValue() <= 1.0E-4D,
                    "雅努斯破防期护甲必须归零，实际=" + (armor == null ? "null" : armor.getBaseValue()));
            helper.succeed();
        });
    }

    /*
     * 注：原本想在这里用 helper.makeMockServerPlayerInLevel() 验证「巨像会主动锁定附近的玩家」，
     * 但这套整合里的 Create 会在添加假玩家时发送 create:sync_edge_group 自定义包，无连接直接抛异常，
     * 与测试目标无关。锁定逻辑（getEntitiesOfClass(Player.class, 48 格) + setTarget）改由人工在游戏内确认。
     */

    /**
     * 回归：处决类伤害必须能杀死 Boss。
     *
     * <p>{@code /kill}、{@code bosskill} 一类的指令走 {@code LivingEntity#kill()} =
     * {@code hurt(genericKill, Float.MAX_VALUE)}。{@code genericKill} 没有实体来源，曾被打包成
     * {@code ENVIRONMENT} 在 {@code BossDamagePipeline} 第 2 步整条丢弃（事件 setCanceled），
     * 于是「指令显示成功、Boss 一点血都不掉」。这里直接调 kill() 守住这条路径。</p>
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 100)
    public static void executeDamageKillsBoss(GameTestHelper helper) {
        var janus = helper.spawn(
                com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.JANUS.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        var mercurius = helper.spawn(
                com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.MERCURIUS.get(),
                new net.minecraft.world.phys.Vec3(14.5D, 3.0D, 8.5D));

        helper.runAfterDelay(2L, () -> {
            janus.kill();
            mercurius.kill();
            helper.assertTrue(janus.isDeadOrDying() || janus.isRemoved(),
                    "LivingEntity#kill() 必须能处决雅努斯（/kill、bosskill 走的就是这条路径）");
            helper.assertTrue(mercurius.isDeadOrDying() || mercurius.isRemoved(),
                    "LivingEntity#kill() 必须能处决墨丘利");
            helper.succeed();
        });
    }

    /**
     * 火箭装卸平台 ↔ 自动航线控制器：相邻放置自动绑定、只绑一个、拆掉后解除。
     *
     * <p>防的是这几条需求回归：</p>
     * <ol>
     *   <li>平台放在控制器相邻方块 → 控制器自动绑定（不需要任何右键/界面操作）；</li>
     *   <li>一个控制器只绑一个平台（第二台相邻平台不会顶掉第一台）；</li>
     *   <li>平台被拆 → 绑定解除，控制器回到原始流程。</li>
     * </ol>
     *
     * <p>不在这里测物品搬运：那需要一艘组装好的 Northstar 火箭（与 Create contraption 实体），
     * 无头环境里不稳定；搬运逻辑由 {@code RocketLoadingService} 的逐格实现覆盖，
     * 游戏内用真实火箭验收。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void loadingPlatformBindsToController(GameTestHelper helper) {
        var controllerPos = new net.minecraft.core.BlockPos(3, 1, 3);
        var platformPos = new net.minecraft.core.BlockPos(4, 1, 3);

        helper.setBlock(controllerPos, com.suwako.northstarplanetaddon.industry.registry.ModBlocks.SHUTTLE_CONTROLLER.get());
        helper.setBlock(platformPos, com.suwako.northstarplanetaddon.industry.registry.ModBlocks.ROCKET_LOADING_PLATFORM.get());

        helper.runAfterDelay(3L, () -> {
            var level = helper.getLevel();
            var controller = (com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity)
                    helper.getBlockEntity(controllerPos);
            var platform = (com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity)
                    helper.getBlockEntity(platformPos);
            var route = controller.route(
                    com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData.get(level.getServer()));

            helper.assertTrue(route.hasLoadingPlatform(),
                    "相邻放置的装卸平台必须被控制器自动绑定");
            helper.assertTrue(route.loadingPlatformPos().pos().equals(helper.absolutePos(platformPos)),
                    "绑定的平台坐标必须就是相邻那一台，实际=" + route.loadingPlatformPos().pos());
            // 平台 UI 的「被绑定」由登记表决定；平台自身的 tick 也会把 controllerPos 缓存起来。
            var registry = com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry
                    .get(level.getServer());
            var absolutePlatform = helper.absolutePos(platformPos);
            var absoluteController = helper.absolutePos(controllerPos);
            var platformGlobal = net.minecraft.core.GlobalPos.of(level.dimension(), absolutePlatform);

            helper.assertTrue(registry.isBound(platformGlobal),
                    "登记表里平台必须处于「被绑定」状态，platformAbs=" + absolutePlatform);
            var boundController = registry.controllerOf(platformGlobal);
            helper.assertTrue(boundController != null && boundController.pos().equals(absoluteController),
                    "登记表里平台的控制器必须就是这台控制器，实际=" + boundController);

            // 平台方块实体必须真的在跑：手动 tick 一次，不能抛异常，并且会把自己缓存为已绑定。
            platform.serverTick();
            helper.assertTrue(platform.bound() && platform.controllerPos() != null
                            && platform.controllerPos().pos().equals(absoluteController),
                    "平台 tick 后必须缓存控制器坐标；platformAbs=" + absolutePlatform
                            + " controllerAbs=" + absoluteController
                            + " platform.controllerPos=" + platform.controllerPos());

            // 拆掉平台：控制器必须解除绑定（回到原始逻辑）。
            helper.setBlock(platformPos, net.minecraft.world.level.block.Blocks.AIR);
            helper.runAfterDelay(3L, () -> {
                helper.assertTrue(!route.hasLoadingPlatform(),
                        "平台被拆后控制器必须解除绑定");
                helper.succeed();
            });
        });
    }

    /**
     * 火箭装卸平台的配方与掉落表必须真的被数据包加载。
     *
     * <p>防的是"JSON 写错但没人发现"：配方解析失败只会在日志里留一行 ERROR，
     * 游戏里表现为 JEI/配方书里根本没有这台机器；掉落表缺失则表现为拆掉机器什么都不掉。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void loadingPlatformRecipeAndLootTable(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "rocket_loading_platform");

        var holder = server.getRecipeManager().byKey(id).orElse(null);
        helper.assertTrue(holder != null, "装卸平台配方必须被加载：" + id);
        helper.assertTrue(holder.value() instanceof net.minecraft.world.item.crafting.ShapedRecipe,
                "装卸平台配方必须是有序合成，实际=" + holder.value().getClass().getSimpleName());

        var shaped = (net.minecraft.world.item.crafting.ShapedRecipe) holder.value();
        var result = shaped.getResultItem(server.registryAccess());
        helper.assertTrue(result.is(com.suwako.northstarplanetaddon.industry.registry.ModItems
                        .ROCKET_LOADING_PLATFORM.get()),
                "配方产物必须就是装卸平台，实际=" + result);

        var lootId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "blocks/rocket_loading_platform");
        var lootTable = server.reloadableRegistries().getLootTable(
                net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.LOOT_TABLE, lootId));
        helper.assertTrue(lootTable != net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                "装卸平台掉落表必须存在（否则拆掉机器什么都不掉）：" + lootId);

        helper.succeed();
    }

    /**
     * 回归：装卸平台必须在「发射前检查」阶段也能装卸。
     *
     * <p>实测事故：平台早先只在 {@code REFUELING / WAITING_FOR_DEPARTURE} 工作。控制器如果在
     * 平台绑定<b>之前</b>就走到 {@code PREFLIGHT_CHECK}（很常见：先拆平台、或先跑一轮再加平台），
     * 平台就拒绝启动 → 状态机「等装卸完成」永远等不到 → 整条航线锁死在「发射前检查」、
     * 错误栏还显示「无」，玩家完全看不出原因。</p>
     *
     * <p>这条测试把「平台允许哪些阶段」钉死：地面阶段全允许，飞行/关闭不允许。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void loadingPlatformAcceptsPreflightPhase(GameTestHelper helper) {
        java.util.function.Predicate<com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState> phase =
                com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity::isLoadablePhase;

        var mustAllow = new com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState[]{
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.PREFLIGHT_CHECK,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.WAITING_FOR_DEPARTURE,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.REFUELING,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.DOCKED,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.WAITING_FOR_DOCK,
        };
        for (var state : mustAllow) {
            helper.assertTrue(phase.test(state),
                    "装卸平台必须能在 " + state + " 阶段工作，否则「等装卸完成」会永久等待");
        }

        var mustForbid = new com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState[]{
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.LAUNCH_REQUESTED,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.IN_FLIGHT,
                com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState.DISABLED,
        };
        for (var state : mustForbid) {
            helper.assertTrue(!phase.test(state),
                    "装卸平台不该在 " + state + " 阶段工作");
        }

        helper.succeed();
    }

    /**
     * Ponder 结构文件（.nbt）必须能被原版 StructureTemplate 解析，且所有方块 id 都能在注册表里解析。
     *
     * <p>Ponder 场景只在客户端加载，无头环境里没法直接跑；但结构文件是两端通用的原版格式，
     * 这里用真实的方块注册表在服务端读一遍。{@code StructureTemplate} 遇到不存在的方块会静默
     * 退化成 air，所以断言「调色板里不允许出现 minecraft:air」就能抓到拼错的 / 被移除的方块 id。</p>
     *
     * <p>三个场景的尺寸与关键方块必须与 {@code ShuttlePonderScenes} 的坐标一致；改结构时
     * 用 {@code tools/ponder/PonderSchematicGen.java} 重新生成，再跑这条测试。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void ponderSchematicsLoad(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var blockLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);

        record Expectation(String path, int x, int y, int z, int minBlocks, String requiredBlock) {
        }
        Expectation[] expectations = {
                new Expectation("shuttle_intro", 13, 8, 13, 200,
                        "northstar_planet_addon:shuttle_controller"),
                new Expectation("shuttle_refuel", 11, 8, 11, 150,
                        "northstar_planet_addon:refueling_dock"),
                new Expectation("shuttle_loading", 11, 8, 11, 150,
                        "northstar_planet_addon:rocket_loading_platform"),
                new Expectation("shuttle_dock", 11, 8, 11, 150,
                        "northstar_planet_addon:refueling_dock"),
                new Expectation("shuttle_platform", 11, 8, 11, 150,
                        "northstar_planet_addon:rocket_loading_platform"),
                new Expectation("vacuum_pump", 13, 6, 13, 250,
                        "northstar_planet_addon:vacuum_pump"),
                new Expectation("titanium_centrifuge", 11, 8, 11, 100,
                        "northstar_planet_addon:titanium_centrifuge"),
                new Expectation("pure_miner", 11, 8, 11, 100,
                        "northstar_planet_addon:pure_miner"),
        };

        for (Expectation expectation : expectations) {
            String resourcePath = "/assets/" + NorthstarPlanetAddon.MODID
                    + "/ponder/" + expectation.path() + ".nbt";
            try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(resourcePath)) {
                helper.assertTrue(in != null, "Ponder 结构文件必须存在：" + resourcePath);

                var tag = net.minecraft.nbt.NbtIo.readCompressed(
                        in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                var template = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
                template.load(blockLookup, tag);
                helper.assertTrue(
                        template.getSize().equals(new net.minecraft.core.Vec3i(
                                expectation.x(), expectation.y(), expectation.z())),
                        "Ponder 结构尺寸不对：" + expectation.path() + " 实际=" + template.getSize());

                var saved = template.save(new net.minecraft.nbt.CompoundTag());
                var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
                helper.assertTrue(palette.size() >= 4,
                        "Ponder 结构调色板过少：" + expectation.path() + " size=" + palette.size());

                boolean requiredFound = false;
                for (int i = 0; i < palette.size(); i++) {
                    String name = palette.getCompound(i).getString("Name");
                    helper.assertTrue(!name.equals("minecraft:air"),
                            "Ponder 结构里有无法解析的方块（id 拼错或方块被移除）："
                                    + expectation.path() + " palette=" + name);
                    if (name.equals(expectation.requiredBlock())) {
                        requiredFound = true;
                    }
                }
                helper.assertTrue(requiredFound,
                        "Ponder 结构缺少关键方块：" + expectation.requiredBlock() + " in " + expectation.path());
                helper.assertTrue(
                        saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND).size() >= expectation.minBlocks(),
                        "Ponder 结构方块数量异常：" + expectation.path());
            } catch (java.io.IOException exception) {
                throw new RuntimeException("读取 Ponder 结构失败：" + resourcePath, exception);
            }
        }

        helper.succeed();
    }

    /**
     * 月眠神殿结构（{@code data/northstar_planet_addon/structure/moon_sleep_temple.nbt}）必须能被
     * 原版 {@code StructureTemplate} 解析，且调色板里每个方块 id 都能在真实注册表里解析。
     *
     * <p>{@code StructureTemplate} 遇到解析不了的方块 id 会静默退化成 air，所以断言「调色板里
     * 不允许出现 minecraft:air」就能抓到拼错或被移除的方块 id。结构由
     * {@code tools/moonsleep/gen.mjs} 生成——改结构后重跑生成器再跑这条测试。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void moonSleepTempleStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var blockLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        String resourcePath = "/data/" + NorthstarPlanetAddon.MODID
                + "/structure/moon_sleep_temple.nbt";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(resourcePath)) {
            helper.assertTrue(in != null, "月眠神殿结构文件必须存在：" + resourcePath);

            var tag = net.minecraft.nbt.NbtIo.readCompressed(
                    in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var template = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
            template.load(blockLookup, tag);
            helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(101, 70, 79)),
                    "月眠神殿尺寸不对：实际=" + template.getSize());

            var saved = template.save(new net.minecraft.nbt.CompoundTag());
            var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
            helper.assertTrue(palette.size() >= 100, "月眠神殿调色板过少：size=" + palette.size());

            var required = java.util.Set.of(
                    "northstar_planet_addon:moon_spirit_altar",
                    "northstar_planet_addon:hot_spring",
                    "northstar_planet_addon:dreamsleep_grass",
                    "northstar_planet_addon:moon_bloom",
                    "northstar:moon_stone_bricks",
                    "northstar:lunar_sapphire_block",
                    "northstar:glowstone_lantern",
                    "minecraft:prismarine_bricks",
                    "minecraft:dark_prismarine",
                    "minecraft:oxidized_cut_copper",
                    "minecraft:warped_stairs",
                    "minecraft:smooth_quartz",
                    "minecraft:sea_lantern",
                    "minecraft:pearlescent_froglight",
                    "minecraft:ochre_froglight",
                    "minecraft:cherry_leaves",
                    "minecraft:chest");
            var found = new java.util.HashSet<String>();
            var chestStates = new java.util.HashSet<Integer>();
            for (int i = 0; i < palette.size(); i++) {
                var name = palette.getCompound(i).getString("Name");
                helper.assertTrue(!name.equals("minecraft:air"),
                        "月眠神殿里有无法解析的方块（id 拼错或方块被移除）：palette=" + name);
                found.add(name);
                if (name.equals("minecraft:chest")) {
                    chestStates.add(i);
                }
            }
            for (var name : required) {
                helper.assertTrue(found.contains(name), "月眠神殿缺少关键方块：" + name);
            }
            var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
            helper.assertTrue(blocks.size() >= 35000,
                    "月眠神殿方块数量异常：" + blocks.size());
            int lootChests = 0;
            for (int i = 0; i < blocks.size(); i++) {
                var entry = blocks.getCompound(i);
                if (chestStates.contains(entry.getInt("state"))) {
                    var nbt = entry.getCompound("nbt");
                    helper.assertTrue(
                            "northstar_planet_addon:chests/moon_sleep_temple".equals(nbt.getString("LootTable")),
                            "月眠神殿箱子缺少战利品表：" + entry);
                    helper.assertTrue(!nbt.contains("Items"),
                            "月眠神殿箱子残留已打开的 Items 列表：" + entry);
                    lootChests++;
                }
            }
            helper.assertTrue(lootChests == 7, "月眠神殿战利品箱子数量不对：实际=" + lootChests);
        } catch (java.io.IOException exception) {
            throw new RuntimeException("读取月眠神殿结构失败：" + resourcePath, exception);
        }

        helper.succeed();
    }

    /**
     * 月眠祭坛结构（{@code data/northstar_planet_addon/structure/dreamsleep_alter.nbt}）的旧 modid 回归。
     *
     * <p>这个文件是从早期 {@code northstar_moon_addon} 时期带过来的，调色板里一直写着
     * {@code northstar_moon_addon:*}。{@code StructureTemplate} 认不出这些 id 时会<b>静默</b>退化成
     * air —— 玩家看到的是「祭坛结构放下后只剩一片空地」，日志里一行错都没有。所以这里用真实方块
     * 注册表读一遍并钉死三件事：</p>
     * <ol>
     *   <li>调色板里<b>不允许</b>出现 {@code minecraft:air}（出现即代表某个 id 解析失败）；</li>
     *   <li>必须含 {@code northstar_planet_addon:dreamsleep_altar}（祭坛本体真的在结构里）；</li>
     *   <li>不允许残留 {@code northstar_moon_addon:} 前缀的方块 id。</li>
     * </ol>
     *
     * <p>迁移脚本：{@code tools/moonsleep/fix_old_modid.mjs}（同时把隐式的 air 条目从调色板摘掉）。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void dreamsleepAlterStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var blockLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        String resourcePath = "/data/" + NorthstarPlanetAddon.MODID
                + "/structure/dreamsleep_alter.nbt";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(resourcePath)) {
            helper.assertTrue(in != null, "月眠祭坛结构文件必须存在：" + resourcePath);

            var tag = net.minecraft.nbt.NbtIo.readCompressed(
                    in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var template = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
            template.load(blockLookup, tag);
            helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(7, 3, 7)),
                    "月眠祭坛尺寸不对：实际=" + template.getSize());

            var saved = template.save(new net.minecraft.nbt.CompoundTag());
            var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
            helper.assertTrue(palette.size() >= 4, "月眠祭坛调色板过少：size=" + palette.size());

            boolean altarFound = false;
            for (int i = 0; i < palette.size(); i++) {
                String name = palette.getCompound(i).getString("Name");
                helper.assertTrue(!name.equals("minecraft:air"),
                        "月眠祭坛里有无法解析的方块（旧 modid 或方块被移除）：palette=" + name);
                helper.assertFalse(name.startsWith("northstar_moon_addon:"),
                        "月眠祭坛调色板残留旧 modid：palette=" + name);
                if (name.equals("northstar_planet_addon:dreamsleep_altar")) {
                    altarFound = true;
                }
            }
            helper.assertTrue(altarFound, "月眠祭坛结构必须包含 northstar_planet_addon:dreamsleep_altar");

            var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
            helper.assertTrue(blocks.size() >= 30, "月眠祭坛方块数量异常：" + blocks.size());
        } catch (java.io.IOException exception) {
            throw new RuntimeException("读取月眠祭坛结构失败：" + resourcePath, exception);
        }

        helper.succeed();
    }

    /**
     * 水星双 Boss 场地结构（WP-4.3）必须能被原版 {@code StructureTemplate} 解析。
     *
     * <p>两个结构是玩家<b>唯一</b>的 Boss 召唤入口（祭坛就在结构里），而
     * {@code StructureTemplate} 遇到解析不了的方块 id 会静默退化成 air —— 结构照放，日志一行错都没有，
     * 玩家看到的是一片空地加一座孤零零的祭坛（甚至祭坛也没了）。所以这里对两个 .nbt 各钉三件事：</p>
     * <ol>
     *   <li>调色板里不允许出现 {@code minecraft:air}（出现即代表某个 id 拼错或方块被移除）；</li>
     *   <li>必须含对应的祭坛方块（{@code mercurius_altar} / {@code janus_altar}），否则玩家无法召唤；</li>
     *   <li>尺寸与方块数与生成器一致（{@code tools/mercury/gen.mjs}）。</li>
     * </ol>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void mercuryBossArenasStructureLoad(GameTestHelper helper) {
        // 竞技场：91×42×75（机械动力 + 北极星 + 本模组精修版），必须有 mercurius_altar 与三大模组核心方块
        verifyMercuryStructure(helper, "mercury_messenger_arena",
                new net.minecraft.core.Vec3i(91, 42, 75), "northstar_planet_addon:mercurius_altar", 30000);
        verifyMessengerArenaPalette(helper);
        // 双面神殿：73×56×77（机械动力 + 北极星 + 本模组四层神殿精修版），必须有 janus_altar 与三大模组核心方块
        verifyMercuryStructure(helper, "mercury_janus_temple",
                new net.minecraft.core.Vec3i(73, 56, 77), "northstar_planet_addon:janus_altar", 30000);
        verifyJanusTemplePalette(helper);
        helper.succeed();
    }

    /** 校验双面神殿包含 Create / Northstar / 附属模组核心建筑方块且已注册世界生成结构。 */
    private static void verifyJanusTemplePalette(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "mercury_janus_temple");
        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id), "双面神殿 Jigsaw 世界生成结构未注册：" + id);

        var template = server.getStructureManager().get(id).orElseThrow();
        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        for (int i = 0; i < palette.size(); i++) {
            String name = palette.getCompound(i).getString("Name");
            if (name.startsWith("create:")) hasCreate = true;
            if (name.startsWith("northstar:")) hasNorthstar = true;
            if (name.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(name);
        }
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "双面神殿必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "northstar_planet_addon:janus_altar",
                "northstar_planet_addon:janus_temple_brick",
                "create:waxed_copper_tiles",
                "create:waxed_oxidized_copper_tiles",
                "create:cut_ochrum_bricks",
                "create:brass_block",
                "create:metal_girder",
                "create:flywheel",
                "northstar:polished_mercury_stone",
                "northstar:tungsten_plating",
                "northstar:martian_steel_blue_lamp"}) {
            helper.assertTrue(found.contains(req), "双面神殿缺少关键方块：" + req);
        }
    }

    /** 校验晨昏线竞技场包含 Create / Northstar / 附属模组核心建筑方块且已注册世界生成结构。 */
    private static void verifyMessengerArenaPalette(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "mercury_messenger_arena");
        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id), "晨昏线竞技场 Jigsaw 世界生成结构未注册：" + id);

        var template = server.getStructureManager().get(id).orElseThrow();
        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        for (int i = 0; i < palette.size(); i++) {
            String name = palette.getCompound(i).getString("Name");
            if (name.startsWith("create:")) hasCreate = true;
            if (name.startsWith("northstar:")) hasNorthstar = true;
            if (name.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(name);
        }
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "晨昏线竞技场必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "northstar_planet_addon:mercurius_altar",
                "northstar_planet_addon:messenger_arena_tile",
                "create:waxed_copper_tiles",
                "create:waxed_oxidized_copper_tiles",
                "create:copper_scaffolding",
                "create:cut_deepslate_bricks",
                "create:flywheel",
                "northstar:polished_mercury_stone",
                "northstar:tungsten_plating",
                "northstar:glowstone_lamp"}) {
            helper.assertTrue(found.contains(req), "晨昏线竞技场缺少关键方块：" + req);
        }
    }

    /**
     * 用游戏自己的 {@code StructureTemplateManager} 读结构。
     *
     * <p>这条路径与 jigsaw 的 {@code single_pool_element} 完全一致（{@code data/<ns>/structure/<location>.nbt}），
     * 所以「模板存在 + 尺寸对 + 调色板没有退化成 air + 祭坛在」四件事一起证明了世界生成接线是通的。</p>
     */
    private static void verifyMercuryStructure(GameTestHelper helper, String name,
                                               net.minecraft.core.Vec3i expectedSize,
                                               String requiredBlock, int minBlocks) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, name);
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "水星 Boss 场地结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/" + name + ".nbt");
        helper.assertTrue(template.getSize().equals(expectedSize),
                name + " 尺寸不对：期望=" + expectedSize + " 实际=" + template.getSize());

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean requiredFound = false;
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            helper.assertTrue(!paletteName.equals("minecraft:air"),
                    name + " 里有无法解析的方块（id 拼错或方块被移除）：palette=" + paletteName);
            if (paletteName.equals(requiredBlock)) {
                requiredFound = true;
            }
        }
        helper.assertTrue(requiredFound, name + " 必须包含召唤祭坛：" + requiredBlock);

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= minBlocks,
                name + " 方块数量异常：" + blocks.size() + "（生成器 tools/mercury/gen.mjs）");
    }

    /**
     * 酸泵站工业科技结构（{@code data/northstar_planet_addon/structure/acid_pump_station.nbt}）加载回归测试。
     *
     * <p>校验 63×49×49 尺寸、调色板无退化 air（所有 Create / Northstar / 附属方块均能被注册表解析）、
     * 含三大模组方块与黄/黑混凝土警戒条纹，且 5 个战利品箱全部绑定 {@code chests/acid_pump_station}。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void acidPumpStationStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "acid_pump_station");
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "酸泵站结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/acid_pump_station.nbt");
        helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(63, 49, 49)),
                "酸泵站尺寸不对：期望=63x49x49 实际=" + template.getSize());

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        boolean hasYellow = false;
        boolean hasBlack = false;
        java.util.Set<Integer> chestStates = new java.util.HashSet<>();
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            helper.assertTrue(!paletteName.equals("minecraft:air"),
                    "酸泵站结构里有无法解析的方块（id 拼错或属性非法）：palette=" + paletteName);
            if (paletteName.startsWith("create:")) hasCreate = true;
            if (paletteName.startsWith("northstar:")) hasNorthstar = true;
            if (paletteName.startsWith("northstar_planet_addon:")) hasAddon = true;
            if (paletteName.equals("minecraft:yellow_concrete")) hasYellow = true;
            if (paletteName.equals("minecraft:black_concrete")) hasBlack = true;
            if (paletteName.equals("minecraft:chest")) chestStates.add(i);
        }
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "酸泵站必须同时包含 Create、Northstar 与附属模组方块");
        helper.assertTrue(hasYellow && hasBlack,
                "酸泵站必须包含黄色混凝土与黑色混凝土警戒条纹");

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= 10000, "酸泵站方块数量异常：" + blocks.size());
        int lootChests = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var entry = blocks.getCompound(i);
            if (chestStates.contains(entry.getInt("state"))) {
                var nbt = entry.getCompound("nbt");
                helper.assertTrue(
                        "northstar_planet_addon:chests/acid_pump_station".equals(nbt.getString("LootTable")),
                        "酸泵站箱子缺少战利品表：" + entry);
                helper.assertTrue(!nbt.contains("Items"),
                        "酸泵站箱子残留已打开的 Items 列表：" + entry);
                lootChests++;
            }
        }
        helper.assertTrue(lootChests == 5, "酸泵站战利品箱子数量不对：实际=" + lootChests);
        helper.succeed();
    }

    /**
     * 高压观测塔结构（{@code data/northstar_planet_addon/structure/observation_tower.nbt}）加载回归测试。
     *
     * <p>校验 51×62×51 尺寸、调色板无退化 air（所有 Create / Northstar / 附属方块与属性均能被真实注册表解析）、
     * 同时包含三大模组特色方块、Jigsaw 结构注册成功，且 4 个战利品箱分别绑定
     * 3× {@code chests/observation_tower} 与 1× {@code chests/observation_tower_calibrator}。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void observationTowerStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "observation_tower");
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "高压观测塔结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/observation_tower.nbt");
        helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(51, 62, 51)),
                "高压观测塔尺寸不对：期望=51x62x51 实际=" + template.getSize());

        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id),
                "高压观测塔 Jigsaw 世界生成结构未注册：" + id);

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        var chestStates = new java.util.HashSet<Integer>();
        int airPaletteState = -1;
        int airPaletteCount = 0;
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            if (paletteName.equals("minecraft:air")) {
                airPaletteState = i;
                airPaletteCount++;
            }
            if (paletteName.startsWith("create:")) hasCreate = true;
            if (paletteName.startsWith("northstar:")) hasNorthstar = true;
            if (paletteName.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(paletteName);
            if (paletteName.equals("minecraft:chest")) chestStates.add(i);
        }
        helper.assertTrue(airPaletteCount == 1,
                "高压观测塔应仅包含 1 项用于清空原始地形的 minecraft:air 调色板条目，实际=" + airPaletteCount);
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "高压观测塔必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "create:waxed_oxidized_copper_tiles",
                "create:waxed_copper_tiles",
                "create:cut_deepslate_bricks",
                "northstar:telescope",
                "northstar:glowstone_lantern",
                "northstar_planet_addon:dry_ice",
                "northstar_planet_addon:sulfur_crystal_block"}) {
            helper.assertTrue(found.contains(req), "高压观测塔缺少关键方块：" + req);
        }

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= 14000, "高压观测塔方块数量异常：" + blocks.size());
        int normalChests = 0;
        int calibratorChests = 0;
        int bossCenterAir = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var entry = blocks.getCompound(i);
            int st = entry.getInt("state");
            if (st == airPaletteState) {
                var pos = entry.getList("pos", net.minecraft.nbt.Tag.TAG_INT);
                int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
                if (x == 25 && z == 10 && y >= 13 && y <= 24) {
                    bossCenterAir++;
                }
            }
            if (chestStates.contains(st)) {
                var nbt = entry.getCompound("nbt");
                String table = nbt.getString("LootTable");
                helper.assertTrue(!nbt.contains("Items"),
                        "高压观测塔箱子残留已打开的 Items 列表：" + entry);
                if ("northstar_planet_addon:chests/observation_tower".equals(table)) {
                    normalChests++;
                } else if ("northstar_planet_addon:chests/observation_tower_calibrator".equals(table)) {
                    calibratorChests++;
                } else {
                    helper.assertTrue(false, "高压观测塔箱子战利品表异常：" + table);
                }
            }
        }
        helper.assertTrue(normalChests == 3 && calibratorChests == 1,
                "高压观测塔战利品箱数量不对：normal=" + normalChests + " calibrator=" + calibratorChests);
        helper.assertTrue(bossCenterAir == 12,
                "高压观测塔 Boss 中心（25, 13..24, 10）必须显式写入空气以清除原地表方块，实际=" + bossCenterAir);
        helper.succeed();
    }

    /**
     * 真菌苗圃机械温室结构（{@code data/northstar_planet_addon/structure/fungal_nursery.nbt}）加载回归测试。
     *
     * <p>校验 60×48×46 尺寸、Jigsaw 结构注册、调色板无退化 air（全部 Create / Northstar / 附属方块与属性均能被真实注册表解析）、
     * 同时包含三大模组特色方块，且 4 只战利品箱全部绑定 {@code chests/fungal_nursery}。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void fungalNurseryStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "fungal_nursery");
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "真菌苗圃结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/fungal_nursery.nbt");
        helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(60, 48, 46)),
                "真菌苗圃尺寸不对：期望=60x48x46 实际=" + template.getSize());

        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id),
                "真菌苗圃 Jigsaw 世界生成结构未注册：" + id);

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        var chestStates = new java.util.HashSet<Integer>();
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            helper.assertTrue(!paletteName.equals("minecraft:air"),
                    "真菌苗圃结构里有无法解析的方块（id 拼错或属性非法）：palette=" + paletteName);
            if (paletteName.startsWith("create:")) hasCreate = true;
            if (paletteName.startsWith("northstar:")) hasNorthstar = true;
            if (paletteName.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(paletteName);
            if (paletteName.equals("minecraft:chest")) chestStates.add(i);
        }
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "真菌苗圃必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "create:large_water_wheel",
                "create:warped_window",
                "create:cherry_window",
                "create:rose_quartz_lamp",
                "create:cut_deepslate_bricks",
                "northstar:coiler_planks",
                "northstar:glowstone_lantern",
                "northstar:bloom_fungus",
                "northstar_planet_addon:giant_fungus_crop",
                "northstar_planet_addon:hot_spring",
                "northstar_planet_addon:moondust_firefly_jar",
                "northstar_planet_addon:titanium_centrifuge"}) {
            helper.assertTrue(found.contains(req), "真菌苗圃缺少关键方块：" + req);
        }

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= 14000, "真菌苗圃方块数量异常：" + blocks.size());
        int lootChests = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var entry = blocks.getCompound(i);
            if (chestStates.contains(entry.getInt("state"))) {
                var nbt = entry.getCompound("nbt");
                helper.assertTrue(
                        "northstar_planet_addon:chests/fungal_nursery".equals(nbt.getString("LootTable")),
                        "真菌苗圃箱子缺少战利品表：" + entry);
                helper.assertTrue(!nbt.contains("Items"),
                        "真菌苗圃箱子残留已打开的 Items 列表：" + entry);
                lootChests++;
            }
        }
        helper.assertTrue(lootChests == 4, "真菌苗圃战利品箱子数量不对：实际=" + lootChests);
        helper.succeed();
    }

    /**
     * 坠毁飞艇蒸汽朋克机械残骸结构（{@code data/northstar_planet_addon/structure/crashed_airship.nbt}）加载回归测试。
     *
     * <p>校验 108×70×55 尺寸、Jigsaw 结构注册、调色板无退化 air（全部 Create / Northstar / 附属方块与属性均能被真实注册表解析）、
     * 同时包含三大模组特色方块，且 4 只战利品箱分别绑定 3× {@code chests/crashed_airship} 与 1× {@code chests/crashed_airship_core}。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void crashedAirshipStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "crashed_airship");
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "坠毁飞艇结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/crashed_airship.nbt");
        helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(108, 70, 55)),
                "坠毁飞艇尺寸不对：期望=108x70x55 实际=" + template.getSize());

        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id),
                "坠毁飞艇 Jigsaw 世界生成结构未注册：" + id);

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        var chestStates = new java.util.HashSet<Integer>();
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            helper.assertTrue(!paletteName.equals("minecraft:air"),
                    "坠毁飞艇结构里有无法解析的方块（id 拼错或属性非法）：palette=" + paletteName);
            if (paletteName.startsWith("create:")) hasCreate = true;
            if (paletteName.startsWith("northstar:")) hasNorthstar = true;
            if (paletteName.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(paletteName);
            if (paletteName.equals("minecraft:chest")) chestStates.add(i);
        }
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "坠毁飞艇必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "create:cut_limestone",
                "create:sail_frame",
                "create:waxed_copper_tiles",
                "create:waxed_oxidized_copper_tiles",
                "create:large_water_wheel",
                "create:steam_engine",
                "northstar:tungsten_plating",
                "northstar:rocket_controls",
                "northstar:glowstone_lantern",
                "northstar_planet_addon:cloud_stone",
                "northstar_planet_addon:tungsten_heater_plate",
                "northstar_planet_addon:shuttle_controller",
                "northstar_planet_addon:sulfur_crystal_block"}) {
            helper.assertTrue(found.contains(req), "坠毁飞艇缺少关键方块：" + req);
        }

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= 18000, "坠毁飞艇方块数量异常：" + blocks.size());
        int normalChests = 0;
        int coreChests = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var entry = blocks.getCompound(i);
            if (chestStates.contains(entry.getInt("state"))) {
                var nbt = entry.getCompound("nbt");
                String table = nbt.getString("LootTable");
                helper.assertTrue(!nbt.contains("Items"),
                        "坠毁飞艇箱子残留已打开的 Items 列表：" + entry);
                if ("northstar_planet_addon:chests/crashed_airship".equals(table)) {
                    normalChests++;
                } else if ("northstar_planet_addon:chests/crashed_airship_core".equals(table)) {
                    coreChests++;
                } else {
                    helper.assertTrue(false, "坠毁飞艇箱子战利品表异常：" + table);
                }
            }
        }
        helper.assertTrue(normalChests == 3 && coreChests == 1,
                "坠毁飞艇战利品箱数量不对：normal=" + normalChests + " core=" + coreChests);
        helper.succeed();
    }

    /**
     * 熔管城市阿佛洛狄忒 Boss 竞技场要塞结构（{@code data/northstar_planet_addon/structure/lava_tube_city.nbt}）加载回归测试。
     *
     * <p>校验 68×60×68 尺寸、Jigsaw 结构注册、调色板无退化 air（全部 Create / Northstar / 附属方块与属性均能被真实注册表解析）、
     * 完整覆盖阿佛洛狄忒紫绿硫金主题方块，且 12 只战利品箱分别绑定 8× {@code chests/lava_tube_city} 与 4× {@code chests/lava_tube_city_boss}。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void lavaTubeCityStructureLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "lava_tube_city");
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null,
                "熔管城市结构必须存在：data/" + NorthstarPlanetAddon.MODID + "/structure/lava_tube_city.nbt");
        helper.assertTrue(template.getSize().equals(new net.minecraft.core.Vec3i(68, 60, 68)),
                "熔管城市尺寸不对：期望=68x60x68 实际=" + template.getSize());

        var structureReg = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        helper.assertTrue(structureReg.containsKey(id),
                "熔管城市 Jigsaw 世界生成结构未注册：" + id);

        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        boolean hasCreate = false;
        boolean hasNorthstar = false;
        boolean hasAddon = false;
        var found = new java.util.HashSet<String>();
        var chestStates = new java.util.HashSet<Integer>();
        int airPaletteState = -1;
        int airPaletteCount = 0;
        for (int i = 0; i < palette.size(); i++) {
            String paletteName = palette.getCompound(i).getString("Name");
            if (paletteName.equals("minecraft:air")) {
                airPaletteState = i;
                airPaletteCount++;
            }
            if (paletteName.startsWith("create:")) hasCreate = true;
            if (paletteName.startsWith("northstar:")) hasNorthstar = true;
            if (paletteName.startsWith("northstar_planet_addon:")) hasAddon = true;
            found.add(paletteName);
            if (paletteName.equals("minecraft:chest")) chestStates.add(i);
        }
        helper.assertTrue(airPaletteCount == 1,
                "熔管城市应仅包含 1 项用于清空原始地形的 minecraft:air 调色板条目，实际=" + airPaletteCount);
        helper.assertTrue(hasCreate && hasNorthstar && hasAddon,
                "熔管城市必须同时包含 Create、Northstar 与附属模组方块");
        for (String req : new String[]{
                "create:shadow_steel_casing",
                "create:waxed_oxidized_copper_tiles",
                "create:veridium_pillar",
                "create:polished_cut_veridium",
                "create:experience_block",
                "create:brass_block",
                "create:brass_scaffolding",
                "create:cut_deepslate_bricks",
                "create:fluid_pipe",
                "create:gantry_shaft",
                "create:rope_pulley",
                "northstar:sulfuric_acid",
                "northstar:monolithite",
                "northstar:lunar_sapphire_block",
                "northstar:wilter_planks",
                "northstar:insulated_vent",
                "northstar:tungsten_plating",
                "northstar:glowstone_lantern",
                "northstar_planet_addon:sulfur_crystal_block",
                "northstar_planet_addon:star_core",
                "northstar_planet_addon:moon_soil",
                "northstar_planet_addon:titanium_centrifuge",
                "northstar_planet_addon:vacuum_pump"}) {
            helper.assertTrue(found.contains(req), "熔管城市缺少关键阿佛洛狄忒主题方块：" + req);
        }

        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(blocks.size() >= 30000, "熔管城市方块数量异常：" + blocks.size());
        int normalChests = 0;
        int bossChests = 0;
        int bossCenterAir = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var entry = blocks.getCompound(i);
            int st = entry.getInt("state");
            if (st == airPaletteState) {
                var pos = entry.getList("pos", net.minecraft.nbt.Tag.TAG_INT);
                int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
                if (x == 40 && z == 40 && y >= 8 && y <= 19) {
                    bossCenterAir++;
                }
            }
            if (chestStates.contains(st)) {
                var nbt = entry.getCompound("nbt");
                String table = nbt.getString("LootTable");
                helper.assertTrue(!nbt.contains("Items"),
                        "熔管城市箱子残留已打开的 Items 列表：" + entry);
                if ("northstar_planet_addon:chests/lava_tube_city".equals(table)) {
                    normalChests++;
                } else if ("northstar_planet_addon:chests/lava_tube_city_boss".equals(table)) {
                    bossChests++;
                } else {
                    helper.assertTrue(false, "熔管城市箱子战利品表异常：" + table);
                }
            }
        }
        helper.assertTrue(normalChests == 8 && bossChests == 4,
                "熔管城市战利品箱数量不对：normal=" + normalChests + " boss=" + bossChests);
        helper.assertTrue(bossCenterAir == 12,
                "熔管城市 Boss 中心（40, 8..19, 40）必须显式写入空气以清除原地表方块，实际=" + bossCenterAir);
        helper.succeed();
    }

    // ================================================================== WP-8.3 新增回归测试

    /**
     * Northstar 无人发射所需的三个反射句柄必须全部解析成功。
     *
     * <p>{@code NorthstarRocketAdapter} 的静态块解析 {@code RocketContraptionEntity} 的
     * {@code countdown} / {@code launchingPlayer} 字段与 {@code mountPassengers()} 方法。
     * 只要 Northstar 换了字段名（或整个类被混淆 / 版本不匹配），三个句柄会静默变成 {@code null}
     * —— 日志里只有一行 WARN，游戏里的表现是「自动航线永远卡在发射请求，火箭一动不动」。
     * 这条测试把 WARN 变成红灯。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void northstarRocketReflectionAvailable(GameTestHelper helper) {
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter
                        .launchSupportAvailable(),
                "Northstar 无人发射依赖 RocketContraptionEntity 的 countdown / launchingPlayer / "
                        + "mountPassengers 反射；解析失败时自动往返会永远卡在发射请求（Northstar 版本可能不兼容 0.6.5）");
        helper.succeed();
    }

    /**
     * 火箭自带的氧气罐不能算作「可加油容量」。
     *
     * <p>实测事故：火箭里除了燃料罐还有一只装满 {@code northstar:oxygen} 的氧气罐。旧实现把
     * 「罐里装着别的液体」当成「整罐空着」，于是加注接口每一 tick 都以为火箭还差一整罐油、
     * 尝试转移却 0 进展，{@code satisfied} 永远为 false —— 自动加油看起来「在动」但永远加不满，
     * 航线因此永远离不开始发站。修法是：罐里已有别的液体时该罐贡献 0 可用容量。</p>
     *
     * <p>这里直接构造一个「两格罐」的流体能力（一格空燃料罐 + 一格装满「氧气」的罐），
     * 不需要真的组装一艘火箭 —— Create 的 {@code MountedFluidStorageWrapper} 本身就是
     * {@code CombinedTankWrapper}，用同样的包装器就能覆盖同一条逐罐遍历的代码路径。
     * {@code Fluids.WATER} / {@code Fluids.LAVA} 只是两种互相不兼容的液体，
     * 行为与「燃料 vs 氧气」完全等价。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void fuelAdapterSkipsOxygenTank(GameTestHelper helper) {
        var fuel = net.minecraft.world.level.material.Fluids.WATER;
        var foreign = net.minecraft.world.level.material.Fluids.LAVA;

        // 燃料罐：空，容量 1000。氧气罐：满（1000/1000），容量 1000 —— 旧实现会多算这 1000。
        var fuelTank = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
        var oxygenTank = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
        oxygenTank.fill(new net.neoforged.neoforge.fluids.FluidStack(foreign, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(oxygenTank.getFluidAmount() == 1000, "氧气罐必须先装满，实际="
                + oxygenTank.getFluidAmount());

        var twoTanks = new com.simibubi.create.foundation.fluid.CombinedTankWrapper(fuelTank, oxygenTank);

        int free = com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter
                .freeCapacityFor(twoTanks, fuel);
        helper.assertTrue(free == 1000,
                "装满其它液体的罐（氧气罐）必须贡献 0 可用容量；旧实现会算成 2000，实际=" + free);

        // 反向对照：氧气罐自己作为目标燃料时，空燃料罐仍然贡献容量 —— 说明被排除的是「不兼容内容」，
        // 不是「罐本身被永久忽略」。
        int freeForForeign = com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter
                .freeCapacityFor(twoTanks, foreign);
        helper.assertTrue(freeForForeign == 1000,
                "氧气罐自己目标燃料时只应剩下空燃料罐的 1000，实际=" + freeForForeign);

        // 部分占用：燃料罐里已有 400，剩余应为 600（不是 1000）。
        var partlyUsed = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
        partlyUsed.fill(new net.neoforged.neoforge.fluids.FluidStack(fuel, 400),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        int freePartial = com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter
                .freeCapacityFor(partlyUsed, fuel);
        helper.assertTrue(freePartial == 600, "部分占用的罐只剩 600 可用容量，实际=" + freePartial);

        // 没有流体能力 / 没有目标燃料：一律 0（调用方据此报 FUEL_BUFFER_EMPTY 而不是除零）。
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter
                        .freeCapacityFor((net.neoforged.neoforge.fluids.capability.IFluidHandler) null, fuel) == 0,
                "没有流体能力时必须返回 0");
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter
                        .freeCapacityFor(twoTanks, null) == 0,
                "没有目标燃料时必须返回 0");

        helper.succeed();
    }

    /**
     * 真空装置的转速门槛 + 真空传感器的判定与<b>红石方向</b>。
     *
     * <p>守四件事（每一条都对应一次真实事故）：</p>
     * <ol>
     *   <li>转速低于 32 RPM 容量为 0（不工作）；32 起步，256 封顶 125 格；</li>
     *   <li>只有被真空装置<b>登记过的格子</b>才算真空 —— 露天空气格必须判成「非真空」，
     *       否则传感器贴在空地里也会亮；</li>
     *   <li>真空里 {@code NorthstarOxygen.hasOxygen} 为 false，这正是火把 / 火盆等
     *       {@code SealReactiveBlock} 在该格熄灭的判据（NorthstarOxygen 的 Mixin 让局部真空
     *       等同于无氧）；</li>
     *   <li>红石方向：{@code getSignal} 向四方输出 15，而 {@code getDirectSignal} <b>只</b>朝
     *       贴合面（{@code FACING.getOpposite()}）输出 —— 旧实现方向写反，贴在墙上的红石线取不到电。</li>
     * </ol>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void vacuumPumpAndSensorRedstone(GameTestHelper helper) {
        // ---- 1. 转速门槛（需求 3.1.1）
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity
                        .capacityForSpeed(16.0F) == 0,
                "低于 32 RPM 必须不工作（容量 0）");
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity
                        .capacityForSpeed(32.0F) == 8,
                "32 RPM 对应 8 格容量");
        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity
                        .capacityForSpeed(512.0F) == 125,
                "256 RPM 以上封顶 125 格");

        var level = helper.getLevel();
        var sensorRel = new net.minecraft.core.BlockPos(3, 2, 3);
        // 传感器贴在北面的墙上：FACING = 贴合面 = NORTH，探头朝 SOUTH（FACING.getOpposite()）。
        helper.setBlock(sensorRel.north(), net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(sensorRel, com.suwako.northstarplanetaddon.industry.registry.ModBlocks
                .VACUUM_SENSOR.get().defaultBlockState()
                .setValue(com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock.FACING,
                        net.minecraft.core.Direction.NORTH));

        var sensorAbs = helper.absolutePos(sensorRel);
        var probeAbs = sensorAbs.south();
        var pumpAbs = sensorAbs.relative(net.minecraft.core.Direction.EAST);

        // ---- 2. 未登记时：露天空气格不是真空，传感器不亮
        com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex.withdraw(level, pumpAbs);
        var sensor = (com.suwako.northstarplanetaddon.industry.blockentity.VacuumSensorBlockEntity)
                helper.getBlockEntity(sensorRel);
        sensor.serverTick();
        helper.assertFalse(
                level.getBlockState(sensorAbs).getValue(
                        com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock.POWERED),
                "没有任何装置登记的露天格子不能判成真空（传感器必须保持不亮）");
        helper.assertFalse(
                com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi.isVacuum(level, probeAbs),
                "露天空气格必须判成非真空");

        // ---- 3. 登记探头格 → 真空成立、红石翻转、无氧判据成立
        var cells = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        cells.add(probeAbs.asLong());
        com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex.publish(level, pumpAbs, cells);
        sensor.requestImmediateCheck();
        sensor.serverTick();

        helper.assertTrue(
                com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi.isVacuum(level, probeAbs),
                "被真空装置登记过的空气格必须判成真空，probe=" + probeAbs);
        var poweredState = level.getBlockState(sensorAbs);
        helper.assertTrue(
                poweredState.getValue(
                        com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock.POWERED),
                "探头格进入真空后传感器必须写回 POWERED=true");
        helper.assertFalse(
                com.lightning.northstar.world.oxygen.NorthstarOxygen.hasOxygen(level, probeAbs),
                "局部真空里必须无氧（火把/火盆等 SealReactiveBlock 就是靠这条熄灭的）");
        // 探头所在那一格之外的邻格不应被算进这份真空。
        helper.assertFalse(
                com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi.isVacuum(
                        level, probeAbs.relative(net.minecraft.core.Direction.UP)),
                "只有登记过的格子是真空，探头正上方必须不是");

        // ---- 4. 红石方向：四向 15，直通信号只给贴合面
        var sensorBlock = (com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock)
                poweredState.getBlock();
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            helper.assertTrue(
                    sensorBlock.getSignal(poweredState, level, sensorAbs, direction) == 15,
                    "通电的传感器必须向四方输出 15 级信号，方向=" + direction);
        }
        helper.assertTrue(
                sensorBlock.getDirectSignal(poweredState, level, sensorAbs,
                        net.minecraft.core.Direction.SOUTH) == 15,
                "贴合面（北侧的墙 → 方向 SOUTH）必须拿到 15 级直通信号（旧实现方向写反）");
        helper.assertTrue(
                sensorBlock.getDirectSignal(poweredState, level, sensorAbs,
                        net.minecraft.core.Direction.NORTH) == 0,
                "背面不能给直通信号");

        // ---- 5. 撤销真空 → 红石回到 0
        com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex.withdraw(level, pumpAbs);
        sensor.requestImmediateCheck();
        sensor.serverTick();
        helper.assertFalse(
                level.getBlockState(sensorAbs).getValue(
                        com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock.POWERED),
                "真空撤销后传感器必须重新熄灭（否则红石线会一直亮着）");

        // ---- 6. 真实 VacuumScan：叠泵容量在「先被扫到非吸气面」时也不能丢（WP-9 / 9.1.5）
        assertStackedPumpCapacity(helper);
        helper.succeed();
    }

    /**
     * {@link com.suwako.northstarplanetaddon.industry.vacuum.VacuumScan} 的叠泵容量回归（WP-9 / 9.1.5）。
     *
     * <p>构造一间 3×1×3 的密闭房间，中间立一格「叠放真空泵」（完整实心块），它四面临腔体、
     * 只有北面是吸气口。BFS 从东南角出发，一定先撞到非吸气面 ——
     * 旧实现会把这一格写进 {@code visited}，等真正走到吸气口时再也不会被问一次，容量就丢了，
     * 于是「两台泵合抽一个房间」里的第二台永远不起作用。</p>
     */
    private static void assertStackedPumpCapacity(GameTestHelper helper) {
        var level = helper.getLevel();
        var air = net.minecraft.world.level.block.Blocks.AIR;
        var stone = net.minecraft.world.level.block.Blocks.STONE;

        // 外壳：地板 y=1、天花板 y=3、四壁 y=2；腔体 3×3 在 y=2。
        for (int x = 1; x <= 5; x++) {
            for (int z = 5; z <= 9; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 1, z), stone);
                helper.setBlock(new net.minecraft.core.BlockPos(x, 3, z), stone);
            }
        }
        for (int x = 1; x <= 5; x++) {
            helper.setBlock(new net.minecraft.core.BlockPos(x, 2, 5), stone);
            helper.setBlock(new net.minecraft.core.BlockPos(x, 2, 9), stone);
        }
        for (int z = 6; z <= 8; z++) {
            helper.setBlock(new net.minecraft.core.BlockPos(1, 2, z), stone);
            helper.setBlock(new net.minecraft.core.BlockPos(5, 2, z), stone);
            for (int x = 2; x <= 4; x++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 2, z), air);
            }
        }

        // 房间中央立一台「泵」：四面临腔体，吸气口朝北（腔体格 (3,2,6) 那一侧）。
        var pumpRel = new net.minecraft.core.BlockPos(3, 2, 7);
        helper.setBlock(pumpRel, net.minecraft.world.level.block.Blocks.COPPER_BLOCK);
        var pumpAbs = helper.absolutePos(pumpRel);
        var intakeCavityAbs = pumpAbs.north();

        var startAbs = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 8));
        var scanned = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        var result = com.suwako.northstarplanetaddon.industry.vacuum.VacuumScan.scanInto(
                level, startAbs, 4, scanned, (wallAsLong, fromCavityAsLong) -> {
                    // 与 VacuumPumpBlockEntity#stackingCapacityAt 同一条规则：
                    // 只有「吸气口正对着本腔体」时才贡献容量，朝外放的那一面给 0。
                    if (wallAsLong != pumpAbs.asLong()) {
                        return 0;
                    }
                    return fromCavityAsLong == intakeCavityAbs.asLong() ? 50 : 0;
                });

        helper.assertTrue(result.sealed(), "3×3 石盒必须是密闭空间（sealed=true），实际 size=" + result.size());
        helper.assertTrue(result.size() == 8,
                "腔体是 3×3 减掉中央那台泵 = 8 格，实际=" + result.size());
        helper.assertTrue(result.extraCapacity() == 50,
                "叠泵容量必须计入 50 格（先扫到非吸气面也不能丢），实际=" + result.extraCapacity());
        helper.assertFalse(result.tooLarge(),
                "8 格 ≤ 基础 4 + 叠加 50，不能被判成空间超限（旧实现叠加丢失 → 8 > 4 → tooLarge）");
    }

    /**
     * 拆掉火箭装卸平台不能吞掉它 9 格缓存里的物品。
     *
     * <p>{@code RocketLoadingPlatformBlock#onRemove} 在方块实体还在的时候把缓存 {@code dropContents}
     * 出来。这条路径靠的是「{@code onRemove} 里 {@code getBlockEntity(pos)} 仍然返回旧方块实体」——
     * 一旦有人把 {@code dropContents} 挪到别的地方（或改成在 BE 的 {@code setRemoved} 里做），
     * 玩家搬走一平台工具再拆机器就会全部消失，而且日志里一行错都没有。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void loadingPlatformDropsCacheOnBreak(GameTestHelper helper) {
        var platformRel = new net.minecraft.core.BlockPos(3, 1, 3);
        helper.setBlock(platformRel, com.suwako.northstarplanetaddon.industry.registry.ModBlocks
                .ROCKET_LOADING_PLATFORM.get());

        var platform = (com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity)
                helper.getBlockEntity(platformRel);
        platform.cache().setStackInSlot(0, new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.DIAMOND, 5));
        platform.cache().setStackInSlot(4, new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.IRON_INGOT, 7));
        helper.assertFalse(platform.cacheEmpty(), "缓存里放了两格物品，不应该是空的");

        helper.setBlock(platformRel, net.minecraft.world.level.block.Blocks.AIR);

        helper.runAfterDelay(2L, () -> {
            helper.assertItemEntityPresent(net.minecraft.world.item.Items.DIAMOND, platformRel, 3.0D);
            helper.assertItemEntityPresent(net.minecraft.world.item.Items.IRON_INGOT, platformRel, 3.0D);
            helper.succeed();
        });
    }

    /**
     * 钛离心机的输出罐被抽走一部分后，剩余量必须能存盘并在读档后恢复。
     *
     * <p>{@code FluidTank} 默认只在内部改量时回调；方块实体的存档/同步是拉取式的，
     * 所以 {@link com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity}
     * 里覆写了 {@code onContentsChanged()} 去 {@code setChanged()}。一旦这条回调丢了，
     * 玩家用管道抽走月华萃取液后重启服务器，罐里的液体会「回滚」成抽之前的样子（复制液体）。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void centrifugeFluidDrainPersists(GameTestHelper helper) {
        var rel = new net.minecraft.core.BlockPos(3, 1, 3);
        helper.setBlock(rel, com.suwako.northstarplanetaddon.industry.registry.ModBlocks
                .TITANIUM_CENTRIFUGE.get());

        var centrifuge = (com.suwako.northstarplanetaddon.industry.blockentity
                .TitaniumCentrifugeBlockEntity) helper.getBlockEntity(rel);
        var lunarExtract = com.suwako.northstarplanetaddon.industry.registry.ModFluids.LUNAR_EXTRACT.get();

        int filled = centrifuge.outputTank().fill(
                new net.neoforged.neoforge.fluids.FluidStack(lunarExtract, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled == 1000, "输出罐至少要装得下 1000 mB，实际=" + filled);

        // WP-9（9.2.4）：抽液必须真的把所在区块标脏。
        // 只断言「罐里剩 600」是抓不到这条的 —— 存档/同步是拉取式的，没有 setChanged()
        // 一样能在内存里读到 600，只有重启才会回滚成抽之前的样子（等于复制液体）。
        var chunk = helper.getLevel().getChunkAt(helper.absolutePos(rel));
        chunk.setUnsaved(false);
        helper.assertFalse(chunk.isUnsaved(), "前置：区块必须先被显式标成干净");

        // 管道从能力侧抽走 400 mB（只出不进的那条接口）。
        var drained = centrifuge.fluidHandler().drain(400,
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(drained.getAmount() == 400, "抽液应成功 400 mB，实际=" + drained.getAmount());
        helper.assertTrue(centrifuge.outputTank().getFluidAmount() == 600,
                "抽走后罐内应剩 600 mB，实际=" + centrifuge.outputTank().getFluidAmount());
        helper.assertTrue(chunk.isUnsaved(),
                "抽液后必须把区块标脏（FluidTank#onContentsChanged → setChanged），否则重启会回滚");

        // 存盘 → 新实例读回。
        var registries = helper.getLevel().registryAccess();
        var saved = centrifuge.saveWithFullMetadata(registries);
        var reloaded = new com.suwako.northstarplanetaddon.industry.blockentity
                .TitaniumCentrifugeBlockEntity(helper.absolutePos(rel), helper.getBlockState(rel));
        reloaded.loadWithComponents(saved, registries);

        helper.assertTrue(reloaded.outputTank().getFluidAmount() == 600,
                "读档后罐内必须还是 600 mB（否则重启会复制/回滚液体），实际="
                        + reloaded.outputTank().getFluidAmount());
        helper.assertTrue(reloaded.outputTank().getFluid().is(lunarExtract),
                "读档后罐内的流体种类必须还是月华萃取液，实际=" + reloaded.outputTank().getFluid());
        helper.succeed();
    }

    /**
     * {@link com.suwako.northstarplanetaddon.moon.item.MoonPearlItem} 的占位守卫必须按
     * 「旋转后的真实世界包围盒」扫（WP-9 / 9.1.4）。
     *
     * <p>旧实现用 {@code template.getSize(rotation)} 当尺寸、从 {@code templateOrigin} 正向累加，
     * 而 90/270 度旋转会把包围盒映射到<b>负</b> X/Z 方向：扫描区域整体错位，
     * 正被祭坛压掉的末地传送门 / 箱子可能落在扫描范围之外被静默删除。</p>
     *
     * <p>这里对四个旋转各算一次 {@code getBoundingBox}，断言它①尺寸与旋转口径一致、
     * ②包住旋转后的远端角（只有真正用包围盒才成立）。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void moonPearlRotationBoundingBox(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                "northstar_planet_addon", "dreamsleep_alter");
        var template = level.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null, "必须能加载月眠祭坛结构模板 " + id);

        var size = template.getSize();
        var origin = helper.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2));
        for (net.minecraft.world.level.block.Rotation rotation
                : net.minecraft.world.level.block.Rotation.values()) {
            var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                    .setRotation(rotation)
                    .setKnownShape(true);
            var box = template.getBoundingBox(settings, origin);

            boolean quarterTurn = rotation == net.minecraft.world.level.block.Rotation.CLOCKWISE_90
                    || rotation == net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
            int expectedX = quarterTurn ? size.getZ() : size.getX();
            int expectedZ = quarterTurn ? size.getX() : size.getZ();
            helper.assertTrue(box.maxX() - box.minX() + 1 == expectedX,
                    "旋转 " + rotation + " 的 X 跨度应为 " + expectedX
                            + "，实际=" + (box.maxX() - box.minX() + 1));
            helper.assertTrue(box.maxZ() - box.minZ() + 1 == expectedZ,
                    "旋转 " + rotation + " 的 Z 跨度应为 " + expectedZ
                            + "，实际=" + (box.maxZ() - box.minZ() + 1));
            helper.assertTrue(box.maxY() - box.minY() + 1 == size.getY(),
                    "旋转 " + rotation + " 不应改变 Y 跨度，实际=" + (box.maxY() - box.minY() + 1));

            // 旋转后的远端角必须落在盒子里：用「从 origin 正向累加」的旧算法会漏掉它。
            var farCorner = origin.offset(net.minecraft.world.level.levelgen.structure.templatesystem
                    .StructureTemplate.calculateRelativePosition(settings,
                            new net.minecraft.core.BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1)));
            helper.assertTrue(box.isInside(farCorner),
                    "旋转 " + rotation + " 的包围盒必须包住远端角 " + farCorner + "（盒=" + box + "）");
            helper.assertTrue(box.isInside(origin),
                    "旋转 " + rotation + " 的包围盒必须包住放置原点 " + origin);
        }
        helper.succeed();
    }

    /**
     * 云海落点安全保底：无岛区域必须能造出 9×9 云石着陆台，有岛区域必须直接命中已有岛面。
     *
     * <p>云海维度是「空中撒岛」的生成方式（高度 180–300），岛与岛之间是纯空气。任何把玩家丢进
     * 云海的路径（首次抵达、下潜被弹回、升空返航、坠落纠正）都必须先保证脚下有东西，
     * 否则一次传送就是一次掉虚空。这条测试钉死 {@code VenusSafeLanding} 的两条分支：</p>
     * <ol>
     *   <li>{@code buildPlatform}：9×9 云石台面 + 上下各一格加厚、四边铁栏（南北各留一个缺口通道）、
     *       四角硫晶标记灯、上方 4 格清空，返回中央站立点（脚下是实体方块、头顶 2 格无碰撞）；</li>
     *   <li>{@code findExisting} / {@code findOrCreate}：台面造好之后必须被当成「已有岛面」直接命中，
     *       而不是再叠一层台子。</li>
     * </ol>
     *
     * <p>说明：这里不跑那份 48 格方环搜索的「找不到任何岛」分支 —— 它会 {@code getHeight} 一整片
     * 未加载区块（无头测试维度里等于现场生成几十个区块）。两个分支的差别只是「造不造台」，
     * 造台本身在下面已经逐格断言。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void venusCloudLandingPadSafety(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(net.minecraft.core.BlockPos.ZERO);
        int cx = origin.getX();
        int cz = origin.getZ();

        // ---- 1. 在空域里强制造台（y 固定在 VenusSafeLanding.FALLBACK_Y）
        var stand = com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding
                .buildPlatform(level, cx, cz);
        int padY = com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding.FALLBACK_Y;
        helper.assertTrue(stand.getY() == padY + 1,
                "着陆台中央站立点必须在台面上一格（台面 y=" + padY + "），实际=" + stand.getY());

        var cloudStone = com.suwako.northstarplanetaddon.venus.registry.ModBlocks.CLOUD_STONE.get();
        var fence = net.minecraft.world.level.block.Blocks.IRON_BARS;
        var lamp = com.suwako.northstarplanetaddon.venus.registry.ModBlocks.SULFUR_CRYSTAL_BLOCK.get();
        int radius = 4;

        int padCells = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                var surface = new net.minecraft.core.BlockPos(cx + dx, padY, cz + dz);
                helper.assertTrue(level.getBlockState(surface).is(cloudStone),
                        "9×9 台面缺格：" + surface);
                helper.assertTrue(level.getBlockState(surface.below()).is(cloudStone),
                        "台面下方必须再加厚一格（否则看起来像一层薄冰）：" + surface.below());
                padCells++;

                boolean edge = Math.abs(dx) == radius || Math.abs(dz) == radius;
                boolean gate = (dx == 0 && dz == radius) || (dx == 0 && dz == -radius);
                boolean corner = Math.abs(dx) == radius && Math.abs(dz) == radius;
                var above = surface.above();
                if (edge && !gate) {
                    helper.assertTrue(level.getBlockState(above).is(fence),
                            "台面四边必须围铁栏（缺口除外）：" + above);
                } else {
                    helper.assertTrue(level.getBlockState(above).isAir(),
                            "台面内侧与两个通道缺口必须是空气：" + above);
                }
                // 头顶 4 格清空（第 1 格是围栏、第 2 格四角是标记灯，单独断言）
                for (int dy = 1; dy <= 4; dy++) {
                    if ((edge && !gate && dy == 1) || (corner && dy == 2)) {
                        continue;
                    }
                    helper.assertTrue(level.getBlockState(surface.above(dy)).isAir(),
                            "台面上方 4 格必须清空（别把落地的玩家塞进结构里）：" + surface.above(dy));
                }
            }
        }
        helper.assertTrue(padCells == 81, "台面必须是 9×9 = 81 格，实际=" + padCells);

        // 四角标记灯
        for (int[] corner : new int[][]{{-radius, -radius}, {radius, -radius},
                {-radius, radius}, {radius, radius}}) {
            var cornerPos = new net.minecraft.core.BlockPos(cx + corner[0], padY + 2, cz + corner[1]);
            helper.assertTrue(level.getBlockState(cornerPos).is(lamp),
                    "四角必须有硫晶标记灯（夜里能看见落点）：" + cornerPos);
        }

        // 站立点本身：脚下实体、头顶 2 格无碰撞
        helper.assertFalse(level.getBlockState(stand.below())
                        .getCollisionShape(level, stand.below()).isEmpty(),
                "站立点脚下必须是实体方块");
        helper.assertTrue(level.getBlockState(stand).getCollisionShape(level, stand).isEmpty(),
                "站立点本身必须无碰撞");
        helper.assertTrue(level.getBlockState(stand.above()).getCollisionShape(level, stand.above()).isEmpty(),
                "站立点头顶第一格必须无碰撞（矮个子半砖会把玩家卡住）");

        // ---- 2. 台子造好之后必须被「已有岛面」直接命中，而不是再叠一层
        var found = com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding
                .findExisting(level, stand);
        helper.assertTrue(found != null, "刚造好的台面必须能被 findExisting 命中");
        helper.assertTrue(found.equals(stand),
                "命中的站立点必须就是台面中央，实际=" + found + " 期望=" + stand);

        var viaFindOrCreate = com.suwako.northstarplanetaddon.venus.world.VenusSafeLanding
                .findOrCreate(level, stand);
        helper.assertTrue(viaFindOrCreate.equals(stand),
                "findOrCreate 在已有岛面时必须直接返回它，实际=" + viaFindOrCreate);
        helper.succeed();
    }

    /**
     * 焦壳蜥：注册项、属性与「被攻击就钻沙」这条核心行为。
     *
     * <p>行为只断言服务端可见的状态机：{@code hurt()} 之后必须立刻进入 DIGGING，否则这只生物
     * 在游戏里就退化成一只不会逃的普通小怪，整个「风暴是怪物的退潮」的设计也就不成立了。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void scorchSkinkRegisteredAndBurrowsWhenHurt(GameTestHelper helper) {
        var type = com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes.SCORCH_SKINK.get();
        helper.assertTrue(type != null, "焦壳蜥实体类型必须注册");
        helper.assertTrue(type.builtInRegistryHolder().key().location().getPath().equals("scorch_skink"),
                "实体注册名应为 scorch_skink");

        var plate = com.suwako.northstarplanetaddon.mercury.registry.MNAItems.SCORCH_SHELL_PLATE.get();
        helper.assertTrue(!new ItemStack(plate).isEmpty(), "焦壳片物品必须注册");
        var egg = com.suwako.northstarplanetaddon.mercury.registry.MNAItems.SCORCH_SKINK_SPAWN_EGG.get();
        helper.assertTrue(!new ItemStack(egg).isEmpty(), "焦壳蜥刷怪蛋必须注册");

        var skink = helper.spawn(type, new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        helper.assertTrue(Math.abs(skink.getMaxHealth() - 14.0F) < 1.0E-3F,
                "生命上限应为 14，实际=" + skink.getMaxHealth());
        helper.assertTrue(skink.getArmorValue() == 4, "护甲应为 4，实际=" + skink.getArmorValue());

        skink.hurt(skink.damageSources().generic(), 1.0F);
        helper.assertTrue(skink.burrowState() == com.suwako.northstarplanetaddon.mercury.entity.ScorchSkinkEntity.STATE_DIGGING,
                "被攻击后必须立刻开始钻沙，实际状态=" + skink.burrowState());
        helper.succeed();
    }

    /**
     * 焦壳蜥的 7 段动画必须能被 GeckoLib 自己解析出来。
     *
     * <p>同 {@code hephaestusAnimationsParse}：解析通过说明资源格式没问题；解析失败就是生成器写错了，
     * 游戏里会表现为「模型在、但一动不动」。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void scorchSkinkAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/scorch_skink.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            for (String name : new String[]{"idle", "walk", "bask", "attack", "burrow", "emerge", "death"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析焦壳蜥动画失败：" + t);
        }
    }

    /**
     * 火星恶魔蛾：重做模型后仍然是「能生成、能 tick、翅展大于判定盒」的一只飞行怪。
     *
     * <p>模型换成 29 骨骼 / 97 立方体、翼展 4.6 格之后，判定盒没变，所以准星余量必须补上，
     * 否则玩家照着翅膀打会一直打空。这里断言的就是这条以及原有的环境免疫。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 120)
    public static void demonMothSpawnsAndTicks(GameTestHelper helper) {
        var type = com.suwako.northstarplanetaddon.mars.registry.ModEntities.DEMON_MOTH.get();
        helper.assertTrue(type != null, "恶魔蛾实体类型必须注册");
        helper.assertTrue(type.builtInRegistryHolder().key().location().getPath().equals("demon_moth"),
                "实体注册名应为 demon_moth");

        // dreamsleep_alter 尺寸为 7×3×7，生成点留在结构 X/Z 范围内，避免落入邻格测试的清场框被误删。
        var moth = helper.spawn(type, new net.minecraft.world.phys.Vec3(3.5D, 4.0D, 3.5D));
        helper.assertTrue(moth != null, "恶魔蛾必须能生成");
        double spawnY = moth.getY();
        // 走一次真实的生成流程：幻翼的盘旋锚点、体型档位、以及「抬到巡航高度」都在这里面。
        // 贴着地面刷出来会被幻翼的锚点逻辑永久钉在低空 —— 这就是玩家看到的「只贴着地面」。
        moth.finalizeSpawn(helper.getLevel(),
                helper.getLevel().getCurrentDifficultyAt(moth.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.SPAWN_EGG, null);
        helper.assertTrue(moth.getPhantomSize() == 3,
                "体型档位应为 3，实际=" + moth.getPhantomSize());
        helper.assertTrue(moth.getY() > spawnY + 12.0D,
                "生成后应被抬到巡航高度（原位置 +18），实际 Y=" + moth.getY());
        helper.assertTrue(moth.getPickRadius() >= 2.0F,
                "准星余量应覆盖翼展，实际=" + moth.getPickRadius());
        helper.assertTrue(moth.isInvulnerableTo(moth.damageSources().inFire()), "火焰伤害应被免疫");

        double startX = moth.getX();
        double startZ = moth.getZ();
        boolean[] flew = {false};
        for (int t = 10; t <= 50; t += 10) {
            helper.runAfterDelay(t, () -> {
                if (moth.isMoving()) {
                    flew[0] = true;
                }
            });
        }

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(moth.isAlive(), "恶魔蛾应能存活 60 tick");
            helper.assertTrue(moth.getBoundingBox().getXsize() > 1.5D,
                    "体型档位 3 的判定箱应大于 1.5 格，实际=" + moth.getBoundingBox().getXsize());
            helper.assertTrue(moth.getY() > spawnY + 6.0D,
                    "60 tick 后仍应在空中巡航（不该掉回地面），实际 Y=" + moth.getY());
            double moved = Math.hypot(moth.getX() - startX, moth.getZ() - startZ);
            helper.assertTrue(moved > 0.5D, "60 tick 内应真的飞出一段距离，实际水平位移=" + moved);
            helper.assertTrue(flew[0],
                    "巡航时同步字段 isMoving 应至少有一个采样点=true（否则客户端只会播悬停、翅膀不扇）");
            moth.discard();
            helper.succeed();
        });
    }

    /**
     * 恶魔蛾的 3 段动画必须能被 GeckoLib 自己解析出来。
     *
     * <p>两段翅、两段腿、腹节与触角都在动画里，任何一段名字对不上都会在游戏里表现为
     * 「模型在、但半边身子不动」。这里按名字逐个取通道，取不到就是导出器写错了。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void demonMothAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/demon_moth.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            for (String name : new String[]{"idle", "fly", "attack"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析恶魔蛾动画失败：" + t);
        }
    }

    /**
     * 冰壳尺蠖：数值、准星余量、以及「雪下比地表矮一头」的判定盒。
     *
     * <p>它整只怪的核心是「雪下 0.22 格、地表 0.55 格」这一个切换：判定盒不跟着缩，玩家就会在
     * 雪脊上方半格打空气；不跟着长，钻出来之后又打不到壳。这里把两个尺寸都钉住。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void iceGrubStatsAndDimensions(GameTestHelper helper) {
        var type = com.suwako.northstarplanetaddon.mars.registry.ModEntities.ICE_GRUB.get();
        helper.assertTrue(type != null, "冰壳尺蠖实体类型必须注册");
        helper.assertTrue(type.builtInRegistryHolder().key().location().getPath().equals("ice_grub"),
                "实体注册名应为 ice_grub");

        var grub = helper.spawn(type, new net.minecraft.world.phys.Vec3(9.5D, 2.0D, 8.5D));
        helper.assertTrue(grub != null, "冰壳尺蠖必须能生成");
        helper.assertTrue(Math.abs(grub.getMaxHealth() - 20.0F) < 1.0E-3F,
                "生命上限应为 20，实际=" + grub.getMaxHealth());
        helper.assertTrue(grub.getPickRadius() > 0.3F, "准星余量应覆盖体长，实际=" + grub.getPickRadius());
        helper.assertTrue(!grub.causeFallDamage(20.0F, 1.0F, grub.damageSources().fall()),
                "摔落伤害应被免疫（causeFallDamage 应返回 false）");
        helper.assertTrue(grub.getBoundingBox().getYsize() > 0.4D,
                "地表判定盒应约 0.55 格，实际=" + grub.getBoundingBox().getYsize());

        grub.discard();
        helper.succeed();
    }

    /**
     * 冰壳尺蠖的 6 段动画必须能被 GeckoLib 自己解析出来。
     *
     * <p>同 {@code scorchSkinkAnimationsParse}：解析通过说明资源格式没问题；解析失败就是导出器写错了，
     * 游戏里会表现为「模型在、但一动不动」。{@code buried} 那条还额外断言了 root 的位移通道 ——
     * 雪下的整个效果就是靠这条 -5.6 px 的 position 键撑起来的，丢了它模型会站在雪面上。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void iceGrubAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/ice_grub.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            for (String name : new String[]{"idle", "crawl", "buried", "erupt", "bite", "dive"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            // 雪下的整个效果靠 root 的一条 position 键，丢了它模型会站在雪面上。
            var buriedRoot = root.getAsJsonObject("animations").getAsJsonObject("buried")
                    .getAsJsonObject("bones").getAsJsonObject("root");
            helper.assertTrue(buriedRoot != null && buriedRoot.has("position"),
                    "buried 动画缺少 root 位移通道（雪下效果靠它）");
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析冰壳尺蠖动画失败：" + t);
        }
    }

    /**
     * 云帆鳐：GeckoLib 必须能解析新导出的 5 段动画，且骨骼名与 geo 对得上。
     *
     * <p>模型/贴图/动画是分别在 Blockbench 里导出的；只做 JSON 语法检查不够——
     * GeckoLib 的 {@link software.bernie.geckolib.loading.object.BakedAnimations} 解析器
     * 对 bone/channel/时间码的格式很挑，这里用与运行时相同的适配器读一遍，
     * 并确认 5 个动作名都在。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void cloudRayAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/cloud_ray.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            for (String name : new String[]{"idle", "glide", "startle", "hurt", "death"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析云帆鳐动画失败：" + t);
        }
    }

    /**
     * 云帆鳐：2.0×0.6 判定箱、能自行爬升、受击/惊飞会进 startle 动作。
     *
     * <p>这不是渲染测试；它只证明服务端的行为循环不会把一只刚生成的鳐卡在原地或直接摔死。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 220)
    public static void cloudRayFliesAndStartles(GameTestHelper helper) {
        var ray = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.CLOUD_RAY.get(),
                new net.minecraft.world.phys.Vec3(5.5D, 20.0D, 5.5D));
        helper.assertTrue(ray.getBbWidth() == 2.0F, "云帆鳐判定箱宽度应为 2.0，实际 " + ray.getBbWidth());
        helper.assertTrue(ray.getBbHeight() == 0.6F, "云帆鳐判定箱高度应为 0.6，实际 " + ray.getBbHeight());
        double startY = ray.getY();
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(ray.isAlive(), "云帆鳐在生成 4 秒后死亡");
            helper.assertTrue(ray.getY() > startY + 0.3D,
                    "云帆鳐没有向上爬升（startY=" + startY + ", now=" + ray.getY() + "）");
            ray.startleFrom(null);
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(
                        ray.getAction() == com.suwako.northstarplanetaddon.venus.entity.CloudRayEntity.ACTION_STARTLE,
                        "惊飞没有切到 startle 动作，当前 action=" + ray.getAction());
                helper.succeed();
            });
        });
    }

    /**
     * 孢子行者（重制模型 + 生成条件 + 行为）的服务端回归。
     *
     * <p>模型与客户端资源没法在无头环境里看，但下面这些必须成立：</p>
     * <ol>
     *   <li>判定箱与 31 模型单位高的新模型对齐（旧版 0.6×1.95 只包住躯干中轴，垂肩苔藓与手臂全在判定外）；</li>
     *   <li>数值仍是设计草案第 5 章 #2 的 20 HP / 6 伤害 / 2 护甲；</li>
     *   <li>掉落表指向 {@code entities/spore_walker}（战利品已从 {@code dropCustomDeathLoot} 搬到数据包）；</li>
     *   <li>非自然来源（刷怪蛋 / 指令 / 召唤）一律放行 —— 否则 {@code /summon} 在别的维度静默失败。</li>
     * </ol>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void sporeWalkerProfile(GameTestHelper helper) {
        var walker = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.SPORE_WALKER.get(),
                new net.minecraft.world.phys.Vec3(2.5D, 1.5D, 2.5D));
        helper.assertTrue(Math.abs(walker.getBbWidth() - 0.9F) < 1.0E-4D,
                "孢子行者判定箱宽应与新模型一致（0.9），实际 " + walker.getBbWidth());
        helper.assertTrue(Math.abs(walker.getBbHeight() - 1.95F) < 1.0E-4D,
                "孢子行者判定箱高应为 1.95，实际 " + walker.getBbHeight());
        helper.assertTrue(walker.getMaxHealth() == 20.0F,
                "孢子行者生命上限应为 20，实际 " + walker.getMaxHealth());
        helper.assertTrue(Math.abs(walker.getAttributeValue(
                        net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) - 6.0D) < 1.0E-4D,
                "孢子行者爪击伤害应为 6");
        helper.assertTrue(walker.getLootTable().location().getPath().equals("entities/spore_walker"),
                "掉落表应指向 entities/spore_walker，实际 " + walker.getLootTable().location());
        helper.assertTrue(com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity.checkSpawnRules(
                        com.suwako.northstarplanetaddon.venus.registry.ModEntities.SPORE_WALKER.get(),
                        helper.getLevel(), net.minecraft.world.entity.MobSpawnType.SPAWN_EGG,
                        walker.blockPosition(), walker.getRandom()),
                "刷怪蛋 / 指令等非自然生成必须放行");
        helper.succeed();
    }

    /**
     * 菌伞蛾：判定箱 / 属性 / 悬停 / 生成条件 四件事一次守住。
     *
     * <p>它从「继承原版蜜蜂」改成本类自绘飞行之后，最容易回归的是三件事：
     * 判定箱又被写回蜜蜂的 0.7×0.6、活着的时候又吃到重力（掉到地上爬）、
     * 以及生成条件里的「非自然来源放行」被顺手删掉（{@code /summon} 静默失败）。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 80)
    public static void mushroomMothProfile(GameTestHelper helper) {
        var moth = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.MUSHROOM_MOTH.get(),
                new net.minecraft.world.phys.Vec3(2.5D, 2.0D, 2.5D));
        helper.assertTrue(Math.abs(moth.getBbWidth() - 0.72F) < 1.0E-4D,
                "菌伞蛾判定箱宽应与模型一致（0.72），实际 " + moth.getBbWidth());
        helper.assertTrue(Math.abs(moth.getBbHeight() - 0.7F) < 1.0E-4D,
                "菌伞蛾判定箱高应与模型一致（0.7），实际 " + moth.getBbHeight());
        helper.assertTrue(moth.getMaxHealth() == 8.0F,
                "菌伞蛾生命上限应为 8，实际 " + moth.getMaxHealth());
        helper.assertTrue(Math.abs(moth.getAttributeValue(
                        net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) < 1.0E-4D,
                "菌伞蛾是无伤生物，攻击伤害必须为 0");
        helper.assertTrue(moth.isNoGravity(), "活着时必须无重力（悬停生物，掉了就是 bug）");
        helper.assertTrue(!moth.canAttackType(net.minecraft.world.entity.EntityType.PLAYER),
                "菌伞蛾永远不还手（canAttackType 必须恒 false）");
        helper.assertTrue(com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity.checkSpawnRules(
                        com.suwako.northstarplanetaddon.venus.registry.ModEntities.MUSHROOM_MOTH.get(),
                        helper.getLevel(), net.minecraft.world.entity.MobSpawnType.SPAWN_EGG,
                        moth.blockPosition(), moth.getRandom()),
                "刷怪蛋 / 指令等非自然生成必须放行，否则 /summon 在别的维度会静默失败");

        // 悬停 20 tick 不掉高度：这一段专门抓「忘了 isNoGravity 或者被路径导航拽下去」
        double y0 = moth.getY();
        helper.runAfterDelay(20L, () -> {
            helper.assertTrue(moth.isAlive(), "菌伞蛾在测试场地里不该死");
            helper.assertTrue(moth.getY() > y0 - 0.9D,
                    "菌伞蛾悬停时不该下坠（起始 y=" + y0 + "，20 tick 后 y=" + moth.getY() + "）");
            helper.succeed();
        });
    }

    /**
     * 菌伞蛾的动画文件必须能被 GeckoLib 的适配器解析出四段。
     *
     * <p>同 {@link #hephaestusAnimationsParse}：解析失败说明生成器写错了格式；
     * 解析通过但游戏里不动，才是客户端缓存/接线的问题（见 {@code GeckoSelfLoad}）。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 100)
    public static void mushroomMothAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/mushroom_moth.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            helper.assertTrue(baked.animations().size() == 4,
                    "菌伞蛾应解析出 4 段动画（idle/fly/perch/hurt），实际 "
                            + baked.animations().size() + " keys=" + baked.animations().keySet());
            for (String name : new String[]{"idle", "fly", "perch", "hurt"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            // 翅膀骨骼必须真的有关键帧：动画名对不上时控制器会静默播上一段，模型看起来永远不动。
            // 直接查 JSON 的骨骼键，不碰 GeckoLib 的内部类型。
            var flyBones = root.getAsJsonObject("animations").getAsJsonObject("fly").getAsJsonObject("bones");
            for (String wing : new String[]{"wing_upper_right", "wing_upper_left",
                    "wing_lower_right", "wing_lower_left"}) {
                helper.assertTrue(flyBones != null && flyBones.has(wing),
                        "fly 动画里没有 " + wing + " 骨骼通道，翅膀不会扇");
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析动画失败：" + t);
        }
    }

    /**
     * 熔管蠕虫：重制模型后仍然是「能生成、能 tick、火免疫、扁平贴地」的一只伏击怪。
     *
     * <p>它整只怪重做过一轮（旧的复用原版蠹虫渲染器 + 0.4×0.3 判定箱 + 不免疫火），
     * 这里把最容易被改回去的四条钉住：注册名、火免疫、扁平判定箱、初始状态是「贴地」。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 80)
    public static void lavaWormSpawnsAndTicks(GameTestHelper helper) {
        var type = com.suwako.northstarplanetaddon.venus.registry.ModEntities.LAVA_WORM.get();
        helper.assertTrue(type != null, "熔管蠕虫实体类型必须注册");
        helper.assertTrue(type.builtInRegistryHolder().key().location().getPath().equals("lava_worm"),
                "实体注册名应为 lava_worm");

        var worm = helper.spawn(type, new net.minecraft.world.phys.Vec3(10.5D, 2.0D, 8.5D));
        helper.assertTrue(worm != null, "熔管蠕虫必须能生成");
        helper.assertTrue(worm.fireImmune(), "熔管蠕虫必须火免疫（旧版名字带熔岩却不免疫，是实装遗漏）");
        helper.assertTrue(Math.abs(worm.getMaxHealth() - 40.0F) < 1.0E-3F,
                "生命上限应为 40，实际=" + worm.getMaxHealth());
        helper.assertTrue(worm.getBoundingBox().getXsize() >= 0.95D,
                "判定箱宽应约 1.0 格（模型 1.12 格长），实际=" + worm.getBoundingBox().getXsize());
        helper.assertTrue(worm.getBoundingBox().getYsize() <= 0.5D,
                "判定箱高应约 0.42 格（扁平贴地），实际=" + worm.getBoundingBox().getYsize());
        helper.assertTrue(worm.getWormState() == com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity.STATE_SURFACE,
                "初始状态应为贴地 SURFACE，实际=" + worm.getWormState());

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(worm.isAlive(), "熔管蠕虫应能存活 40 tick");
            worm.discard();
            helper.succeed();
        });
    }

    /**
     * 熔管蠕虫的 geo / animation 必须能被 GeckoLib 自己解析出来，且 9 节骨链与 7 段动画齐全。
     *
     * <p>骨链少一节 → 尾巴不动；动画名对不上 → 控制器静默播上一段，游戏里表现为「模型在、但一动不动」。
     * 这里按名字逐个查，不碰 GeckoLib 的内部类型。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void lavaWormAnimationsParse(GameTestHelper helper) {
        String animPath = "/assets/northstar_planet_addon/animations/entity/lava_worm.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "动画文件缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析动画返回 null");
            for (String name : new String[]{"idle", "crawl", "dig", "emerge", "attack", "hurt", "death"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到动画名：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "动画没有骨骼通道：" + name);
            }
            // 行进波必须覆盖整条骨链，否则只有前半身会扭。
            var crawlBones = root.getAsJsonObject("animations").getAsJsonObject("crawl").getAsJsonObject("bones");
            for (int i = 1; i <= 9; i++) {
                String bone = "seg0" + i;
                helper.assertTrue(crawlBones != null && crawlBones.has(bone),
                        "crawl 动画里没有 " + bone + " 骨骼通道，体节不会摆动");
            }
            // 破土 + 后仰咬击要动头和两片小颚。
            var emergeBones = root.getAsJsonObject("animations").getAsJsonObject("emerge").getAsJsonObject("bones");
            for (String bone : new String[]{"head", "jaw_right", "jaw_left"}) {
                helper.assertTrue(emergeBones != null && emergeBones.has(bone),
                        "emerge 动画里没有 " + bone + " 骨骼通道");
            }
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "GeckoLib 解析熔管蠕虫动画失败：" + t);
        }
    }

    /** 熔管蠕虫的 geo：9 节骨链 + 头 + 双颚必须在导出文件里，且带发光层贴图。 */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void lavaWormGeoAndGlowmaskPresent(GameTestHelper helper) {
        String geoPath = "/assets/northstar_planet_addon/geo/entity/lava_worm.geo.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(geoPath)) {
            helper.assertTrue(in != null, "geo 文件不在 classpath 上：" + geoPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var geos = root.getAsJsonArray("minecraft:geometry");
            helper.assertTrue(geos != null && geos.size() == 1, "geo 应只有一个 geometry");
            var bones = geos.get(0).getAsJsonObject().getAsJsonArray("bones");
            java.util.Set<String> names = new java.util.HashSet<>();
            for (var bone : bones) {
                names.add(bone.getAsJsonObject().get("name").getAsString());
            }
            for (String expected : new String[]{"root", "seg01", "seg05", "seg09", "head", "jaw_right", "jaw_left"}) {
                helper.assertTrue(names.contains(expected), "geo 缺少骨骼：" + expected);
            }
            // 发光层：AutoGlowingGeoLayer 按 <贴图>_glowmask.png 找文件，丢了就只剩暗色剪影。
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/entity/lava_worm_glowmask.png") != null,
                    "缺少 lava_worm_glowmask.png，体节缝不会发光");
            helper.succeed();
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "读取熔管蠕虫 geo 失败：" + t);
        }
    }

    /** 在井位周围搭出 3×3×3 空心井壁（y=0 基座层 8 格 + y=+1/+2 两层外圈 8 格，中央 2 格井道留空）。 */
    private static void buildSiloCasing(GameTestHelper helper, net.minecraft.core.BlockPos siloRel) {
        for (int dy = 0; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var pos = siloRel.offset(dx, dy, dz);
                    if (dx == 0 && dz == 0) {
                        if (dy > 0) {
                            helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
                        }
                        continue;
                    }
                    helper.setBlock(pos, com.suwako.northstarplanetaddon.industry.registry.ModBlocks.ORBITAL_SILO_WALL.get());
                }
            }
        }
    }

    /**
     * 轨道发射井结构与露天校验（规格书 §1.3 & §5.1）：
     * <ol>
     *   <li>物品能力只接收 {@code #orbital_payloads} 内载荷、拒绝其它物品且外部不可抽出；</li>
     *   <li>孤立的 {@code orbital_silo}（无 3×3×3 空心井壁）报 {@code INCOMPLETE_STRUCTURE} 不发射；</li>
     *   <li>搭好 3×3×3 空心井壁但在 y+3 井口加盖报 {@code SKY_BLOCKED}，不消耗载荷、不入库；</li>
     *   <li>移开井口盖子保持露天且给足 ≥64 RPM 时，40 tick 后成功将载荷存入 {@code OrbitalStockSavedData}。</li>
     * </ol>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 220)
    public static void orbitalSiloRequiresStructureAndSky(GameTestHelper helper) {
        var level = helper.getLevel();
        var stock = com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.get(level.getServer());
        stock.clearAll();

        var motorRel = new net.minecraft.core.BlockPos(3, 1, 3);
        var siloRel = new net.minecraft.core.BlockPos(3, 2, 3);
        var lidRel = new net.minecraft.core.BlockPos(3, 5, 3);

        // 清理上方整列空气（含井壁施工区），保证井口露天可判定
        for (int y = 2; y <= 14; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (y == 2 && (dx != 0 || dz != 0)) {
                        continue;
                    }
                    helper.setBlock(new net.minecraft.core.BlockPos(3 + dx, y, 3 + dz),
                            net.minecraft.world.level.block.Blocks.AIR);
                }
            }
        }

        // 底部放 Create 创造马达朝上对接发射井底面传动轴
        helper.setBlock(motorRel, com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(com.simibubi.create.content.kinetics.motor.CreativeMotorBlock.FACING,
                        net.minecraft.core.Direction.UP));
        helper.setBlock(siloRel, com.suwako.northstarplanetaddon.industry.registry.ModBlocks.ORBITAL_SILO.get());

        var motorBe = (com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)
                helper.getBlockEntity(motorRel);
        var siloBe = (com.suwako.northstarplanetaddon.industry.blockentity.OrbitalSiloBlockEntity)
                helper.getBlockEntity(siloRel);
        var siloAbs = helper.absolutePos(siloRel);

        // 验证动力学接口契约：底面与四侧可接轴、顶面不可接轴、四侧兼容小齿轮啮合
        var siloState = level.getBlockState(siloAbs);
        var siloBlock = (com.suwako.northstarplanetaddon.industry.block.OrbitalSiloBlock) siloState.getBlock();
        helper.assertTrue(siloBlock.hasShaftTowards(level, siloAbs, siloState, net.minecraft.core.Direction.DOWN),
                "轨道发射井底面必须可接传动轴");
        helper.assertTrue(siloBlock.hasShaftTowards(level, siloAbs, siloState, net.minecraft.core.Direction.NORTH),
                "轨道发射井四侧必须可接传动轴");
        helper.assertFalse(siloBlock.hasShaftTowards(level, siloAbs, siloState, net.minecraft.core.Direction.UP),
                "轨道发射井顶面是发射井口，不可接传动轴");
        helper.assertTrue(com.simibubi.create.content.kinetics.simpleRelays.ICogWheel.isSmallCog(siloState),
                "轨道发射井必须支持四侧齿轮啮合");

        // 验证物品能力：拒绝非载荷物品，接收穿甲弹头与照明弹，拒绝外部抽出
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, siloAbs, null);
        helper.assertTrue(cap != null, "轨道发射井必须暴露 ItemHandler 能力");
        var rejected = cap.insertItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND), false);
        helper.assertTrue(rejected.getCount() == 1, "轨道发射井必须拒绝非轨道载荷物品");
        var rod = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_PIERCER_ROD.get());
        var leftover = cap.insertItem(0, rod, false);
        helper.assertTrue(leftover.isEmpty(), "轨道发射井必须接收轨道穿甲弹头");
        helper.assertTrue(cap.extractItem(0, 1, false).isEmpty(), "外部管道不能抽出已入井的载荷");

        // 给足 ≥64 RPM 动力
        motorBe.generatedSpeed.setValue(64);
        motorBe.updateGeneratedRotation();

        helper.runAfterDelay(30L, () -> {
            helper.assertTrue(Math.abs(siloBe.getSpeed()) >= 64.0F,
                    "接入 64 RPM 创造马达后发射井转速应 ≥64，实际=" + siloBe.getSpeed());
            helper.assertFalse(siloBe.structureValid(), "孤立发射井不得判定为 3×3×3 井壁完整");
            helper.assertTrue(siloBe.status()
                            == com.suwako.northstarplanetaddon.industry.orbital.OrbitalSiloStatus.INCOMPLETE_STRUCTURE,
                    "孤立发射井必须报 INCOMPLETE_STRUCTURE，实际=" + siloBe.status());
            helper.assertTrue(siloBe.loadedPayloadCount() == 1,
                    "结构不完整时不得消耗载荷，实际剩余=" + siloBe.loadedPayloadCount());
            helper.assertTrue(stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 0,
                    "结构不完整时不得入库");

            // 搭好 3×3×3 空心井壁，并在 y+3 井口加盖验证 SKY_BLOCKED
            buildSiloCasing(helper, siloRel);
            helper.setBlock(lidRel, net.minecraft.world.level.block.Blocks.STONE);

            helper.runAfterDelay(30L, () -> {
                helper.assertTrue(siloBe.structureValid(), "3×3×3 空心井壁搭好后应判定为结构完整");
                helper.assertTrue(siloBe.status()
                                == com.suwako.northstarplanetaddon.industry.orbital.OrbitalSiloStatus.SKY_BLOCKED,
                        "井口加盖时必须报 SKY_BLOCKED，实际=" + siloBe.status());
                helper.assertTrue(siloBe.loadedPayloadCount() == 1, "井口未露天不得消耗载荷");
                helper.assertTrue(stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 0,
                        "井口未露天不得入库");

                // 移开井口盖子 → 40 tick 后成功发射入库
                helper.setBlock(lidRel, net.minecraft.world.level.block.Blocks.AIR);
                helper.runAfterDelay(50L, () -> {
                    helper.assertTrue(stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 1,
                            "露天且 ≥64 RPM 运行 40 tick 后穿甲弹头库存应为 1，实际="
                                    + stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD)
                                    + " status=" + siloBe.status() + " launchTicks=" + siloBe.launchTicks());
                    helper.assertTrue(siloBe.loadedPayloadCount() == 0,
                            "发射完成后井内载荷应被消耗，实际剩余=" + siloBe.loadedPayloadCount());
                    helper.assertTrue(siloBe.status()
                                    == com.suwako.northstarplanetaddon.industry.orbital.OrbitalSiloStatus.IDLE,
                            "发射完成后空井状态应切回 IDLE，实际=" + siloBe.status());
                    stock.clearAll();
                    helper.succeed();
                });
            });
        });
    }

    /**
     * 轨道照明弹（规格书 §1.7 & §5.1）：送入露天 3×3 发射井入库 → 呼叫部署 +
     * 高空安全净空悬停、范围内敌对生物挂 {@code Glowing}、绝不打断 RECOVERING 态金星 Boss、
     * 实体移除后临时 {@code Blocks.LIGHT} 光源彻底清理无残留。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 220)
    public static void orbitalFlareDeploysInSkyAndMarksHostiles(GameTestHelper helper) {
        var level = helper.getLevel();
        var stock = com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.get(level.getServer());
        stock.clearAll();

        var motorRel = new net.minecraft.core.BlockPos(3, 1, 3);
        var siloRel = new net.minecraft.core.BlockPos(3, 2, 3);
        for (int y = 2; y <= 14; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (y == 2 && (dx != 0 || dz != 0)) {
                        continue;
                    }
                    helper.setBlock(new net.minecraft.core.BlockPos(3 + dx, y, 3 + dz),
                            net.minecraft.world.level.block.Blocks.AIR);
                }
            }
        }
        helper.setBlock(motorRel, com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(com.simibubi.create.content.kinetics.motor.CreativeMotorBlock.FACING,
                        net.minecraft.core.Direction.UP));
        helper.setBlock(siloRel, com.suwako.northstarplanetaddon.industry.registry.ModBlocks.ORBITAL_SILO.get());
        buildSiloCasing(helper, siloRel);

        var motorBe = (com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)
                helper.getBlockEntity(motorRel);
        var siloBe = (com.suwako.northstarplanetaddon.industry.blockentity.OrbitalSiloBlockEntity)
                helper.getBlockEntity(siloRel);
        var siloAbs = helper.absolutePos(siloRel);
        motorBe.generatedSpeed.setValue(64);
        motorBe.updateGeneratedRotation();

        // 送入 1 枚轨道照明弹
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, siloAbs, null);
        helper.assertTrue(cap != null, "轨道发射井必须暴露 ItemHandler 能力");
        var flareStack = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_FLARE_POD.get());
        helper.assertTrue(cap.insertItem(0, flareStack, false).isEmpty(), "轨道发射井必须接收轨道照明弹");
        helper.assertTrue(cap.extractItem(0, 1, false).isEmpty(), "外部管道不能抽出已入井的照明弹");

        // 敌对生物（蜘蛛白天不燃烧）与 RECOVERING 态金星 Boss
        var spider = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.SPIDER,
                new net.minecraft.world.phys.Vec3(7.5D, 4.0D, 7.5D));
        var boss = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 4.0D, 8.5D));
        boss.forceOrbitalCycleState(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING, 480);

        helper.runAfterDelay(70L, () -> {
            helper.assertTrue(stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD) == 1,
                    "发射井必须把照明弹送入燃料仓分槽，实际=" + stock.getCount(
                            com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD)
                            + " status=" + siloBe.status());
            helper.assertTrue(stock.getCount(com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 0,
                    "照明弹不得混入穿甲弹头分槽");
            helper.assertTrue(siloBe.loadedPayloadCount() == 0, "发射完成后井内照明弹应被消耗");

            // 呼叫部署：在目标上方安全净空处生成并扣除库存
            var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(7.5D, 4.0D, 7.5D));
            double expectedDeployY = com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity
                    .computeDeployY(level, targetAbs);
            helper.assertTrue(stock.tryConsume(
                            com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD, 1),
                    "呼叫部署必须扣除 1 枚照明弹库存");
            var flare = com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity.create(level, targetAbs, null);
            level.addFreshEntity(flare);
            helper.assertTrue(Math.abs(flare.getY() - expectedDeployY) < 1.0E-6D,
                    "照明弹必须部署在目标上方的安全净空高度，期望=" + expectedDeployY + " 实际=" + flare.getY());
            helper.assertTrue(flare.getY() >= targetAbs.y + 3.0D - 1.0E-6D,
                    "部署高度不得低于目标 +3 格，实际=" + flare.getY() + " 目标=" + targetAbs.y);

            helper.runAfterDelay(60L, () -> {
                helper.assertTrue(flare.isDeployed(), "照明弹应在 20 tick 下降后进入部署态");
                helper.assertTrue(flare.placedLightCount() > 0, "部署后必须放置临时 Blocks.LIGHT 光源");
                int flareFloorY = net.minecraft.util.Mth.floor(flare.getY());
                boolean hasGroundLight = false;
                for (var lightPos : flare.placedLights()) {
                    if (lightPos.getY() <= flareFloorY - 8
                            && Math.abs(lightPos.getX() - net.minecraft.util.Mth.floor(targetAbs.x)) <= 16
                            && Math.abs(lightPos.getZ() - net.minecraft.util.Mth.floor(targetAbs.z)) <= 16) {
                        hasGroundLight = true;
                        break;
                    }
                }
                helper.assertTrue(hasGroundLight,
                        "照明弹必须在地面附近布置临时光源（真正照明区域），不能只有高空吊灯自身发光：placed="
                                + flare.placedLights());
                helper.assertTrue(spider.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),
                        "范围内敌对生物必须被挂上 Glowing");
                helper.assertTrue(boss.getOrbitalCycleState()
                                == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING,
                        "照明弹绝不打断 Boss 回血，实际=" + boss.getOrbitalCycleState());

                var lights = new java.util.ArrayList<>(flare.placedLights());
                flare.discard();
                helper.runAfterDelay(2L, () -> {
                    for (var lightPos : lights) {
                        helper.assertFalse(level.getBlockState(lightPos).is(net.minecraft.world.level.block.Blocks.LIGHT),
                                "实体移除后临时光源必须彻底还原为空气：" + lightPos);
                    }
                    helper.assertTrue(flare.placedLightCount() == 0, "实体移除后光源记录必须清空");
                    stock.clearAll();
                    helper.succeed();
                });
            });
        });
    }

    /**
     * 轨道穿甲柱实体三态生命周期、30 点冲击伤、地形零破坏与大招碎裂退场回归测试（规格书 §1.6）。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 90)
    public static void orbitalPiercerLifecycleAndImpact(GameTestHelper helper) {
        var level = helper.getLevel();
        var floorRel = new net.minecraft.core.BlockPos(3, 1, 3);
        helper.setBlock(floorRel, net.minecraft.world.level.block.Blocks.STONE);
        var floorAbs = helper.absolutePos(floorRel);

        var targetPos = new net.minecraft.world.phys.Vec3(floorAbs.getX() + 0.5D, floorAbs.getY() + 1.0D, floorAbs.getZ() + 0.5D);
        var piercer = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity.create(level, targetPos, null);
        level.addFreshEntity(piercer);

        // 在 2 格内放一只敌对僵尸验证 30 点冲击伤（僵尸 20 HP 将被击杀）
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(5.0D, 2.0D, 3.5D));

        helper.assertTrue(piercer.getPiercerState() == com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity.STATE_LOCKING,
                "初始状态应为 STATE_LOCKING");
        helper.assertTrue(Math.abs(piercer.getBbWidth() - 2.2F) < 1.0E-4F
                        && Math.abs(piercer.getBbHeight() - 6.0F) < 1.0E-4F,
                "碰撞箱尺寸应为 2.2×6.0，实际=" + piercer.getBbWidth() + "×" + piercer.getBbHeight());
        helper.assertTrue(piercer.isNoGravity() && !piercer.isPushable(), "穿甲柱必须无重力且不可推动");
        helper.assertFalse(piercer.hurt(level.damageSources().generic(), 999.0F), "穿甲柱必须免疫一切常规伤害");

        // 42 tick 时处于 DROPPING 态
        helper.runAfterDelay(42L, () -> {
            helper.assertTrue(piercer.getPiercerState() == com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity.STATE_DROPPING,
                    "42 tick 时应处于 STATE_DROPPING，实际=" + piercer.getPiercerState());

            // 再过 10 tick（累计 52 tick）已落地结算并进入 STATE_ANCHORED
            helper.runAfterDelay(10L, () -> {
                helper.assertTrue(piercer.isAnchored(),
                        "落地后应进入 STATE_ANCHORED，实际=" + piercer.getPiercerState());
                helper.assertTrue(piercer.canBeCollidedWith(), "锚定态穿甲柱必须可碰撞充当实心掩体");
                helper.assertTrue(level.getBlockState(floorAbs).is(net.minecraft.world.level.block.Blocks.STONE),
                        "撞击绝不得破坏任何世界方块");
                helper.assertTrue(zombie.isDeadOrDying() || zombie.getHealth() <= 0.0F,
                        "5 格内敌对实体必须受到 30 点冲击伤，僵尸剩余血量=" + zombie.getHealth());

                // 模拟 Boss 大招爆发后碎裂退场
                piercer.shatterByBossNova();
                helper.assertTrue(piercer.isRemoved(), "shatterByBossNova 后穿甲柱必须移除退场");
                helper.succeed();
            });
        });
    }

    /**
     * 轨道系统配方、核心标签与发射井战利品表加载校验（规格书 §1.4）。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void orbitalSystemRecipesAndLootTable(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipeManager = server.getRecipeManager();

        // 1. 轨道穿甲弹头机械合成配方（严格 count = 1）
        var rodRecipeId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "mechanical_crafting/orbital_piercer_rod");
        var rodHolder = recipeManager.byKey(rodRecipeId).orElse(null);
        helper.assertTrue(rodHolder != null, "轨道穿甲弹头配方必须被加载：" + rodRecipeId);
        var rodResult = rodHolder.value().getResultItem(server.registryAccess());
        helper.assertTrue(rodResult.is(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_PIERCER_ROD.get()),
                "弹头配方产物必须为 orbital_piercer_rod，实际=" + rodResult);
        helper.assertTrue(rodResult.getCount() == 1,
                "弹头配方每次必须严格产出 1 枚，实际=" + rodResult.getCount());

        // 2. 轨道发射井机械合成配方
        var siloRecipeId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "mechanical_crafting/orbital_silo");
        var siloHolder = recipeManager.byKey(siloRecipeId).orElse(null);
        helper.assertTrue(siloHolder != null, "轨道发射井配方必须被加载：" + siloRecipeId);
        var siloResult = siloHolder.value().getResultItem(server.registryAccess());
        helper.assertTrue(siloResult.is(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_SILO.get()),
                "发射井配方产物必须为 orbital_silo，实际=" + siloResult);

        // 2b. 轨道发射井井壁工作台配方（每次 4 块，与发射井本体同挂在钨板获取时间上）
        var wallRecipeId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "crafting/orbital_silo_wall");
        var wallHolder = recipeManager.byKey(wallRecipeId).orElse(null);
        helper.assertTrue(wallHolder != null, "轨道发射井井壁配方必须被加载：" + wallRecipeId);
        var wallResult = wallHolder.value().getResultItem(server.registryAccess());
        helper.assertTrue(wallResult.is(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_SILO_WALL.get()),
                "井壁配方产物必须为 orbital_silo_wall，实际=" + wallResult);
        helper.assertTrue(wallResult.getCount() == 4,
                "井壁配方每次必须产出 4 块，实际=" + wallResult.getCount());

        // 3. 轨道定位信标工作台配方
        var designatorRecipeId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "crafting/orbital_designator");
        var designatorHolder = recipeManager.byKey(designatorRecipeId).orElse(null);
        helper.assertTrue(designatorHolder != null, "轨道定位信标配方必须被加载：" + designatorRecipeId);
        var designatorResult = designatorHolder.value().getResultItem(server.registryAccess());
        helper.assertTrue(designatorResult.is(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_DESIGNATOR.get()),
                "信标配方产物必须为 orbital_designator，实际=" + designatorResult);

        // 4. 轨道照明弹工作台配方（严格 count = 2）
        var flareRecipeId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "crafting/orbital_flare_pod");
        var flareHolder = recipeManager.byKey(flareRecipeId).orElse(null);
        helper.assertTrue(flareHolder != null, "轨道照明弹配方必须被加载：" + flareRecipeId);
        var flareResult = flareHolder.value().getResultItem(server.registryAccess());
        helper.assertTrue(flareResult.is(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_FLARE_POD.get()),
                "照明弹配方产物必须为 orbital_flare_pod，实际=" + flareResult);
        helper.assertTrue(flareResult.getCount() == 2,
                "照明弹配方每次必须产出 2 枚，实际=" + flareResult.getCount());

        // 5. 制导核心标签兼容三星球核心材料
        var coreTag = com.suwako.northstarplanetaddon.industry.registry.ModTags.Items.ORBITAL_ROD_CORES;
        helper.assertTrue(new ItemStack(com.suwako.northstarplanetaddon.mercury.registry.MNAItems.CORONA_SCALE.get()).is(coreTag),
                "orbital_rod_cores 标签必须包含 corona_scale");
        helper.assertTrue(new ItemStack(com.suwako.northstarplanetaddon.mars.registry.ModItems.STAR_CORE_SHARD.get()).is(coreTag),
                "orbital_rod_cores 标签必须包含 star_core_shard");
        helper.assertTrue(new ItemStack(com.suwako.northstarplanetaddon.mercury.registry.MNAItems.SAND_MANTIS_JAW.get()).is(coreTag),
                "orbital_rod_cores 标签必须包含 sand_mantis_jaw");

        // 6. 轨道载荷标签收录穿甲弹头与照明弹
        var payloadTag = com.suwako.northstarplanetaddon.industry.registry.ModTags.Items.ORBITAL_PAYLOADS;
        helper.assertTrue(new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_PIERCER_ROD.get()).is(payloadTag),
                "orbital_payloads 标签必须包含 orbital_piercer_rod");
        helper.assertTrue(new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_FLARE_POD.get()).is(payloadTag),
                "orbital_payloads 标签必须包含 orbital_flare_pod");
        helper.assertTrue(new ItemStack(net.minecraft.world.item.Items.DIAMOND).is(payloadTag) == false,
                "orbital_payloads 标签不应包含普通物品");

        // 7. 发射井井壁建材标签收录原版默认建材
        var casingTag = com.suwako.northstarplanetaddon.industry.registry.ModTags.Blocks.SILO_CASING;
        helper.assertTrue(net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState().is(casingTag),
                "silo_casing 标签必须包含 minecraft:iron_block");
        helper.assertTrue(net.minecraft.world.level.block.Blocks.DEEPSLATE_TILES.defaultBlockState().is(casingTag),
                "silo_casing 标签必须包含 minecraft:deepslate_tiles");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.registry.ModBlocks.ORBITAL_SILO_WALL.get()
                        .defaultBlockState().is(casingTag),
                "silo_casing 标签必须包含本模组的 orbital_silo_wall 井壁方块");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_SILO_WALL.get()
                        != net.minecraft.world.item.Items.AIR,
                "井壁必须注册为独立物品");
        helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                        "/assets/northstar_planet_addon/models/block/orbital_silo_wall.json") != null,
                "缺少井壁方块模型");
        helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                        "/assets/northstar_planet_addon/blockstates/orbital_silo_wall.json") != null,
                "缺少井壁 blockstate");
        helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                        "/assets/northstar_planet_addon/textures/block/orbital_silo_wall_side.png") != null,
                "缺少井壁贴图");

        // 8. 发射井掉落表
        var lootId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "blocks/orbital_silo");
        var lootTable = server.reloadableRegistries().getLootTable(
                net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.LOOT_TABLE, lootId));
        helper.assertTrue(lootTable != net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                "轨道发射井掉落表必须存在：" + lootId);

        // 9. 轨道定位信标：自定义 DataComponent 记录选中载荷 + 穿甲弹头 ⇄ 照明弹循环切换 + 冷却档位
        var designator = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_DESIGNATOR.get());
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem
                        .selectedPayload(designator).equals(
                                com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD),
                "轨道定位信标默认必须选中穿甲弹头");
        var cycled = com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cyclePayload(designator);
        helper.assertTrue(cycled.equals(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD),
                "潜行切弹必须从穿甲弹头切到照明弹，实际=" + cycled);
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem
                        .selectedPayload(designator).equals(
                                com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD),
                "选中的载荷必须保存在自定义 DataComponent 中");
        var cycledBack = com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cyclePayload(designator);
        helper.assertTrue(cycledBack.equals(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_CLUSTER_MISSILE),
                "再次切弹必须按顺序切到集束温压弹，实际=" + cycledBack);
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cooldownFor(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 240,
                "穿甲弹头呼叫冷却必须为 240 tick（12s）");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cooldownFor(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD) == 160,
                "照明弹呼叫冷却必须为 160 tick（8s）");

        // 10. 8 款轨道载荷：标签收录、库存分槽、切弹循环、配方与 geolib 资源齐全
        var extraPayloads = new String[]{
                "orbital_cluster_missile", "orbital_shelter_pod", "orbital_supply_pod",
                "orbital_weather_rod", "orbital_scanner_pod", "orbital_sentry_gun"};
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads.ids().size() == 8,
                "应注册 8 种轨道载荷库存分槽，实际=" + com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads.ids().size());
        for (String name : extraPayloads) {
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    NorthstarPlanetAddon.MODID, name);
            helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads.contains(id),
                    "备用载荷库存分槽缺失：" + id);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
            helper.assertTrue(item != net.minecraft.world.item.Items.AIR, "载荷物品未注册：" + id);
            helper.assertTrue(new ItemStack(item).is(com.suwako.northstarplanetaddon.industry.registry.ModTags.Items.ORBITAL_PAYLOADS),
                    "orbital_payloads 标签必须包含：" + name);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/geo/entity/" + name + ".geo.json") != null,
                    "缺少 geo 模型：" + name);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/entity/" + name + ".png") != null,
                    "缺少实体贴图：" + name);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/models/item/" + name + ".json") != null,
                    "缺少物品模型：" + name);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/item/" + name + ".png") != null,
                    "缺少物品图标：" + name);
        }
        // 信标潜行切弹循环走完 8 种载荷后回到穿甲弹头
        var designator2 = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.ORBITAL_DESIGNATOR.get());
        var seen = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
        for (int i = 0; i < 8; i++) {
            seen.add(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.selectedPayload(designator2));
            com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cyclePayload(designator2);
        }
        helper.assertTrue(seen.size() == 8, "潜行切弹应循环经过全部 8 种载荷，实际经过 " + seen.size() + " 种");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem
                        .selectedPayload(designator2).equals(
                                com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD),
                "切弹循环 8 次后应回到穿甲弹头");
        // 5 条新配方能被数据加载器识别
        for (String recipePath : new String[]{
                "mechanical_crafting/orbital_cluster_missile", "mechanical_crafting/orbital_shelter_pod",
                "crafting/orbital_supply_pod", "crafting/orbital_weather_rod", "crafting/orbital_scanner_pod",
                "mechanical_crafting/orbital_sentry_gun"}) {
            var key = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, recipePath);
            helper.assertTrue(recipeManager.byKey(key).isPresent(), "配方必须被加载：" + key);
        }

        // 11. 扩展接口 OrbitalPayloads：7 款载荷都有实现，冷却从注册表读（穿甲 240 / 照明 160）
        for (net.minecraft.resources.ResourceLocation payloadId
                : com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads.ids()) {
            helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads.get(payloadId) != null,
                    "OrbitalPayloads 缺少载荷实现：" + payloadId);
        }
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cooldownFor(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_PIERCE_ROD) == 240,
                "穿甲弹头冷却应由 OrbitalPayloads 返回 240 tick");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem.cooldownFor(
                        com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData.PAYLOAD_FLARE_POD) == 160,
                "照明弹冷却应由 OrbitalPayloads 返回 160 tick");

        helper.succeed();
    }

    /**
     * 轨道三件套 Blockbench 导出模型 / 动画 / 发光层完整性校验：
     * <ol>
     *   <li>{@code orbital_piercer} GeckoLib geo（10 根骨骼）、animation（dropping / impact / anchored）与发光层贴图齐全；</li>
     *   <li>{@code orbital_piercer_rod} 与 {@code orbital_designator} 3D 物品模型 JSON（elements / display / textures）与贴图齐全。</li>
     * </ol>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 60)
    public static void orbitalModelsAndAnimationsValid(GameTestHelper helper) {
        // 1. 穿甲柱 GeckoLib 动画解析校验
        String animPath = "/assets/northstar_planet_addon/animations/entity/orbital_piercer.animation.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(animPath)) {
            helper.assertTrue(in != null, "轨道穿甲柱动画文件不在 classpath 上：" + animPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(root.has("animations"), "轨道穿甲柱动画缺少 animations 根键");
            var gson = new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(software.bernie.geckolib.loading.object.BakedAnimations.class,
                            new software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter())
                    .create();
            var baked = gson.fromJson(root.getAsJsonObject("animations"),
                    software.bernie.geckolib.loading.object.BakedAnimations.class);
            helper.assertTrue(baked != null && baked.animations() != null, "GeckoLib 解析穿甲柱动画返回 null");
            for (String name : new String[]{"dropping", "impact", "anchored"}) {
                var animation = baked.getAnimation(name);
                helper.assertTrue(animation != null, "GeckoLib 找不到穿甲柱动画：" + name);
                helper.assertTrue(animation.boneAnimations() != null && animation.boneAnimations().length > 0,
                        "穿甲柱动画没有骨骼通道：" + name);
            }
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "解析轨道穿甲柱动画失败：" + t);
        }

        // 2. 穿甲柱 GeckoLib geo 骨骼与贴图 + 发光层校验
        String geoPath = "/assets/northstar_planet_addon/geo/entity/orbital_piercer.geo.json";
        try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(geoPath)) {
            helper.assertTrue(in != null, "穿甲柱 geo 不在 classpath 上：" + geoPath);
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var bones = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            java.util.Set<String> boneNames = new java.util.HashSet<>();
            for (var bone : bones) {
                boneNames.add(bone.getAsJsonObject().get("name").getAsString());
            }
            for (String req : new String[]{"root", "nose_cone", "core_column",
                    "gyro_ring_lower", "gyro_ring_upper", "fin_n", "fin_s", "fin_e", "fin_w", "top_beacon"}) {
                helper.assertTrue(boneNames.contains(req), "穿甲柱 geo 缺少骨骼：" + req);
            }
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/entity/orbital_piercer.png") != null,
                    "缺少 orbital_piercer.png");
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/entity/orbital_piercer_glowmask.png") != null,
                    "缺少 orbital_piercer_glowmask.png");
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable t) {
            helper.assertTrue(false, "读取穿甲柱 geo 失败：" + t);
        }

        // 3. 弹头与信标 3D Java 物品模型与贴图校验
        for (String itemName : new String[]{"orbital_piercer_rod", "orbital_designator"}) {
            String modelPath = "/assets/northstar_planet_addon/models/item/" + itemName + ".json";
            try (var in = NorthstarPlanetAddonGameTests.class.getResourceAsStream(modelPath)) {
                helper.assertTrue(in != null, "3D 物品模型缺失：" + modelPath);
                var root = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                var elements = root.getAsJsonArray("elements");
                helper.assertTrue(elements != null && elements.size() >= 60,
                        itemName + " 3D 模型精细度不足，elements=" + (elements == null ? 0 : elements.size()));
                helper.assertTrue(root.has("display") && root.getAsJsonObject("display").has("gui"),
                        itemName + " 3D 模型缺少 display 持握与 GUI 变换");
                helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                                "/assets/northstar_planet_addon/textures/item/" + itemName + ".png") != null,
                        "缺少物品贴图：" + itemName + ".png");
            } catch (AssertionError e) {
                throw e;
            } catch (Throwable t) {
                helper.assertTrue(false, "读取 3D 物品模型失败：" + modelPath + " -> " + t);
            }
        }

        helper.succeed();
    }

    /**
     * 金星三 Boss 统一轨道四态循环与零护甲板契约验证（规格书 §5.1）。
     *
     * <p>同时验证阿佛洛狄忒（启明星圣骸）的基础属性、飞行无重力、三阶段统一 3.2×5.8 碰撞箱
     * 以及 {@code BossDamagePipeline} 四态伤害倍率（0.30 / 0.20 / 1.50 / 0.50）。</p>
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 80)
    public static void venusBossesUseOrbitalCycleWithoutPlates(GameTestHelper helper) {
        var nephele = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.NEPHELE.get(),
                new net.minecraft.world.phys.Vec3(6.5D, 5.0D, 8.5D));
        var hephaestus = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.HEPHAESTUS.get(),
                new net.minecraft.world.phys.Vec3(12.5D, 3.0D, 8.5D));
        var aphrodite = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 5.0D, 14.5D));

        for (var boss : new com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity[]{
                nephele, hephaestus, aphrodite}) {
            helper.assertTrue(boss.usesOrbitalCycle(), boss.getType() + " 必须启用轨道四态循环");
            helper.assertFalse(boss.usesArmorPlates(), boss.getType() + " 不应使用护甲板体系");
            helper.assertTrue(boss.getPlateCount() == 0,
                    boss.getType() + " 护甲板数必须为 0，实际=" + boss.getPlateCount());
            helper.assertFalse(boss.hasLivingPlate(), boss.getType() + " 不应有存活护甲板");
            helper.assertTrue(boss.getTotalPlateHp() == 0.0F, boss.getType() + " 护甲板总血量必须为 0");
            helper.assertTrue(boss.getOrbitalCycleState()
                            == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.COMBAT,
                    boss.getType() + " 初始状态必须为 COMBAT，实际=" + boss.getOrbitalCycleState());
        }

        // 阿佛洛狄忒重做契约：1000 HP、飞行无重力、三阶段统一 3.2×5.8 碰撞箱（不再 P3 ×2 放大）
        helper.assertTrue(Math.abs(aphrodite.getMaxHealth() - 1000.0F) < 1.0E-3F,
                "阿佛洛狄忒最大生命值应为 1000，实际=" + aphrodite.getMaxHealth());
        helper.assertTrue(aphrodite.isNoGravity(), "阿佛洛狄忒必须为无重力飞行 Boss");
        helper.assertTrue(Math.abs(aphrodite.getBbWidth() - 3.2F) < 1.0E-3F
                        && Math.abs(aphrodite.getBbHeight() - 5.8F) < 1.0E-3F,
                "阿佛洛狄忒碰撞箱应为 3.2×5.8，实际=" + aphrodite.getBbWidth() + "×" + aphrodite.getBbHeight());

        // 切入 P3 血量后碰撞箱保持不变
        aphrodite.setHealth(200.0F);
        aphrodite.refreshDimensions();
        helper.assertTrue(aphrodite.getPhase() == 3, "200 HP 应处于 P3 阶段，实际=" + aphrodite.getPhase());
        helper.assertTrue(Math.abs(aphrodite.getBbWidth() - 3.2F) < 1.0E-3F
                        && Math.abs(aphrodite.getBbHeight() - 5.8F) < 1.0E-3F,
                "P3 阶段不得粗暴放大碰撞箱，实际=" + aphrodite.getBbWidth() + "×" + aphrodite.getBbHeight());

        // 验证 BossDamagePipeline 四态倍率（0.30 / 0.20 / 1.50 / 0.50）
        var attacker = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(8.5D, 3.0D, 14.5D));
        var meleeSource = helper.getLevel().damageSources().mobAttack(attacker);

        aphrodite.forceOrbitalCycleState(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.COMBAT, 200);
        float combatDmg = com.suwako.northstarplanetaddon.venus.combat.BossDamagePipeline.process(aphrodite, meleeSource, 20.0F);
        helper.assertTrue(Math.abs(combatDmg - 6.0F) < 0.05F,
                "COMBAT 态 20 点近战伤害应折算为 6.0（×0.30），实际=" + combatDmg);

        aphrodite.forceOrbitalCycleState(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING, 200);
        float recoverDmg = com.suwako.northstarplanetaddon.venus.combat.BossDamagePipeline.process(aphrodite, meleeSource, 20.0F);
        helper.assertTrue(Math.abs(recoverDmg - 4.0F) < 0.05F,
                "RECOVERING 态 20 点近战伤害应折算为 4.0（×0.20），实际=" + recoverDmg);

        aphrodite.forceOrbitalCycleState(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.VULNERABLE, 160);
        float vulnDmg = com.suwako.northstarplanetaddon.venus.combat.BossDamagePipeline.process(aphrodite, meleeSource, 20.0F);
        helper.assertTrue(Math.abs(vulnDmg - 30.0F) < 0.05F,
                "VULNERABLE 态 20 点近战伤害应折算为 30.0（×1.50），实际=" + vulnDmg);

        aphrodite.forceOrbitalCycleState(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.NOVA_CAST, 60);
        float novaDmg = com.suwako.northstarplanetaddon.venus.combat.BossDamagePipeline.process(aphrodite, meleeSource, 20.0F);
        helper.assertTrue(Math.abs(novaDmg - 10.0F) < 0.05F,
                "NOVA_CAST 态 20 点近战伤害应折算为 10.0（×0.50），实际=" + novaDmg);

        helper.succeed();
    }

    /**
     * 轨道穿甲弹头打断金星 Boss 回血 + 全向大招安全阴影区免伤与柱体碎裂回归测试（规格书 §5.1）。
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 220)
    public static void orbitalPiercerInterruptsBossRecoveryAndBlocksNova(GameTestHelper helper) {
        var level = helper.getLevel();
        var boss = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        boss.enterRecoveringState();
        helper.assertTrue(boss.getOrbitalCycleState()
                        == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING,
                "Boss 应进入 RECOVERING 态");

        // 在 Boss 前方 4.0 格（≤ 5.5 格打断半径）呼叫轨道穿甲柱
        var piercerAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 12.5D));
        var piercer = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity.create(
                level, piercerAbs, null);
        level.addFreshEntity(piercer);

        // 52 tick 后（40 锁定 + 8 坠落 + 4 裕量）：弹头落地锚定并立即打断回血切入 VULNERABLE
        helper.runAfterDelay(52L, () -> {
            helper.assertTrue(piercer.isAnchored(),
                    "52 tick 后穿甲柱应处于 STATE_ANCHORED，实际=" + piercer.getPiercerState());
            helper.assertTrue(boss.getOrbitalCycleState()
                            == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.VULNERABLE,
                    "穿甲柱落地撞击必须打断 RECOVERING 并切入 VULNERABLE，实际=" + boss.getOrbitalCycleState());
            helper.assertTrue(boss.isStunned(), "打断后必须进入前期硬直");
            helper.assertTrue(piercer.getUUID().equals(boss.getBoundPiercerUuid()),
                    "Boss 必须记录打断它的穿甲柱 UUID 作为掩体柱");
            helper.assertTrue(boss.getHealth() <= boss.getMaxHealth() - 29.0F,
                    "穿甲柱 30 点撞击伤必须绕过减伤生效，Boss 剩余血量=" + boss.getHealth());

            // 布置两名测试受试者：一名躲在穿甲柱正后方 3.0 格安全阴影区，一名位于侧方暴露区
            var protectedTarget = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM,
                    new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 15.5D));
            var exposedTarget = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM,
                    new net.minecraft.world.phys.Vec3(15.5D, 3.0D, 8.5D));

            helper.assertTrue(
                    com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.isProtectedByPiercer(
                            boss.position(), protectedTarget.position(), java.util.List.of(piercer)),
                    "柱后 3.0 格正背面必须被判定为受掩体保护");
            helper.assertFalse(
                    com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.isProtectedByPiercer(
                            boss.position(), exposedTarget.position(), java.util.List.of(piercer)),
                    "侧方暴露区不得被判定为受保护");

            // 缩短剩余 VULNERABLE 时长至 4 tick，让状态机自然切入 60 tick NOVA_CAST 并自动结算
            boss.forceOrbitalCycleState(
                    com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.VULNERABLE, 4);

            helper.runAfterDelay(70L, () -> {
                helper.assertTrue(Math.abs(protectedTarget.getHealth() - protectedTarget.getMaxHealth()) < 1.0E-3F,
                        "躲在柱后扇形阴影区的目标必须完全免伤，剩余血量=" + protectedTarget.getHealth()
                                + "/" + protectedTarget.getMaxHealth());
                helper.assertTrue(exposedTarget.getHealth() < exposedTarget.getMaxHealth() - 10.0F,
                        "暴露区目标必须吃到全向大招伤害，剩余血量=" + exposedTarget.getHealth()
                                + "/" + exposedTarget.getMaxHealth());
                helper.assertTrue(piercer.isRemoved(),
                        "NOVA_CAST 结算后参与掩护的穿甲柱必须碎裂退场");
                helper.assertTrue(boss.getOrbitalCycleState()
                                == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.COMBAT,
                        "大招结算完成后 Boss 应切回 COMBAT 态，实际=" + boss.getOrbitalCycleState());

                // 额外验证无弹头硬打 8% MaxHP 兜底打断：窗口减半（80 tick）且无掩体柱绑定
                var nephele = helper.spawn(
                        com.suwako.northstarplanetaddon.venus.registry.ModEntities.NEPHELE.get(),
                        new net.minecraft.world.phys.Vec3(6.5D, 5.0D, 8.5D));
                nephele.enterRecoveringState();
                nephele.recordRecoveryDamage(nephele.getMaxHealth() * 0.09F);
                helper.assertTrue(nephele.getOrbitalCycleState()
                                == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.VULNERABLE,
                        "累计 8%+ 伤害必须触发无弹头兜底打断进入 VULNERABLE");
                helper.assertTrue(nephele.getOrbitalStateTicks() <= 80,
                        "无弹头兜底打断的 VULNERABLE 窗口应减半（≤80 tick），实际=" + nephele.getOrbitalStateTicks());
                helper.assertTrue(nephele.getBoundPiercerUuid() == null,
                        "无弹头兜底打断不应绑定任何掩体柱");

                helper.succeed();
            });
        });
    }

    /**
     * 5 款支援载荷（集束温压弹 / 应急庇护舱 / 补给空投舱 / 气象干预弹 / 声呐勘探柱）：
     * 注册可生成、按型号取到正确 geo 资源、落地后进入部署态并各自生效
     * （补给舱抛物资、声呐柱给远处敌对生物挂 Glowing、气象弹悬停驱散）。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 100)
    public static void orbitalSupportPayloadsDeploy(GameTestHelper helper) {
        var level = helper.getLevel();
        // 靠近测试结构中心落点：保证所在区块始终加载
        var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));
        var kinds = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.values();
        helper.assertTrue(kinds.length == 5, "应内置 5 款支援载荷型号，实际=" + kinds.length);

        // 集束温压弹必须能直接击杀落点上的普通僵尸（默认 24 点伤害，散布 0~4 格覆盖中心）
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));
        zombie.setNoGravity(true);
        var cluster = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                level, com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.CLUSTER_MISSILE,
                targetAbs, null);
        level.addFreshEntity(cluster);
        for (int i = 0; i < 81; i++) {
            cluster.tick();
        }
        helper.assertTrue(cluster.isRemoved() || !cluster.isAlive(),
                "集束温压弹应在 20+60 tick 内完成爆裂退场，state=" + cluster.getDropState()
                        + " ticks=" + cluster.getStateTicks());
        helper.assertTrue(zombie.isDeadOrDying() || zombie.getHealth() <= 0.0F,
                "集束温压弹必须击杀落点上的普通僵尸，僵尸剩余血量=" + zombie.getHealth());

        // 放一只敌对生物（蜘蛛白天不燃烧），随后手动推进其余 4 款支援载荷 100 tick
        var spider = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.SPIDER,
                new net.minecraft.world.phys.Vec3(4.5D, 3.0D, 4.5D));
        spider.setNoGravity(true);

        var spawned = new java.util.ArrayList<com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity>();
        for (var kind : kinds) {
            if (kind == com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.CLUSTER_MISSILE) {
                continue;
            }
            var entity = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                    level, kind, targetAbs, null);
            helper.assertTrue(entity.getKind() == kind, "生成的支援载荷型号必须与请求一致：" + kind);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/geo/entity/" + kind.id + ".geo.json") != null,
                    "缺少 geo：" + kind.id);
            helper.assertTrue(NorthstarPlanetAddonGameTests.class.getResourceAsStream(
                            "/assets/northstar_planet_addon/textures/entity/" + kind.id + ".png") != null,
                    "缺少实体贴图：" + kind.id);
            level.addFreshEntity(entity);
            spawned.add(entity);
        }
        for (var entity : spawned) {
            for (int i = 0; i < 100; i++) {
                entity.tick();
            }
        }
        for (var entity : spawned) {
            helper.assertTrue(entity.isDeployed(),
                    entity.getKind().id + " 应进入部署态，实际 state=" + entity.getDropState()
                            + " ticks=" + entity.getStateTicks());
        }
        helper.assertTrue(spider.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),
                "声呐勘探柱部署后必须给范围内敌对生物挂上 Glowing");
        var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(targetAbs.x - 6, targetAbs.y - 2, targetAbs.z - 6,
                        targetAbs.x + 6, targetAbs.y + 6, targetAbs.z + 6));
        helper.assertTrue(!items.isEmpty(), "补给空投舱落地后必须抛出补给物资");
        helper.succeed();
    }

    /**
     * 轨道气象干预弹：部署后必须把原版雷雨驱散（主世界路径）；
     * 沙尘暴 / 太阳风暴 / 硫酸季风的状态机接入由各自模块与 {@code OrbitalWeatherIntervention} 共用。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void orbitalWeatherRodClearsVanillaRain(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setWeatherParameters(0, 2000, true, false);
        helper.assertTrue(level.getLevelData().isRaining(), "测试前置：测试主世界必须能进入下雨状态");

        var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));
        var rod = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                level, com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.WEATHER_ROD,
                targetAbs, null);
        level.addFreshEntity(rod);
        for (int i = 0; i < 21; i++) {
            rod.tick();
        }
        helper.assertFalse(level.getLevelData().isRaining(), "气象干预弹部署 20 tick 内必须把原版雷雨驱散");
        helper.assertFalse(level.getLevelData().isThundering(), "驱散雷雨时雷电状态也必须清掉");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalWeatherIntervention
                        .clear(level).isEmpty(),
                "天气已经放晴后再次干预应返回空操作（不重复播报）");
        rod.discard();
        helper.succeed();
    }

    /**
     * 轨道声呐勘探柱：遗迹 + 矿脉勘探。
     * 在勘探柱所在区块放 4 块铁矿石，并直接登记一个「月眠神殿」结构锚点；
     * 落成后首次声呐勘探必须同时报出这条铁矿脉与这处遗迹。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void orbitalScannerSurveysRuinsAndOreVeins(GameTestHelper helper) {
        var level = helper.getLevel();
        var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));
        var targetChunk = new net.minecraft.world.level.ChunkPos(
                net.minecraft.util.Mth.floor(targetAbs.x) >> 4,
                net.minecraft.util.Mth.floor(targetAbs.z) >> 4);

        // 测试用铁矿脉：4 块铁矿石放在勘探柱所在区块内
        int oreX = targetChunk.getMinBlockX() + 8;
        int oreZ = targetChunk.getMinBlockZ() + 8;
        int oreY = net.minecraft.util.Mth.floor(targetAbs.y) + 2;
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                level.setBlockAndUpdate(new net.minecraft.core.BlockPos(oreX + dx, oreY, oreZ + dz),
                        net.minecraft.world.level.block.Blocks.IRON_ORE.defaultBlockState());
            }
        }

        // 测试用遗迹：在勘探柱所在区块登记一个有效的 StructureStart（原版结构系统读的就是它）
        var structureId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, "moon_sleep_temple");
        var structureRegistry = level.registryAccess().registryOrThrow(
                net.minecraft.core.registries.Registries.STRUCTURE);
        var structure = structureRegistry.get(structureId);
        helper.assertTrue(structure != null, "测试前置：月眠神殿结构必须已注册");
        var ruinBox = new net.minecraft.world.level.levelgen.structure.BoundingBox(
                targetChunk.getMinBlockX() + 2, 1, targetChunk.getMinBlockZ() + 2,
                targetChunk.getMinBlockX() + 5, 4, targetChunk.getMinBlockZ() + 5);
        var piece = new net.minecraft.world.level.levelgen.structure.StructurePiece(
                net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.JIGSAW, 0, ruinBox) {
            @Override
            protected void addAdditionalSaveData(
                    net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext ctx,
                    net.minecraft.nbt.CompoundTag tag) {
            }

            @Override
            public void postProcess(net.minecraft.world.level.WorldGenLevel worldGenLevel,
                                    net.minecraft.world.level.StructureManager structureManager,
                                    net.minecraft.world.level.chunk.ChunkGenerator chunkGenerator,
                                    net.minecraft.util.RandomSource random,
                                    net.minecraft.world.level.levelgen.structure.BoundingBox boundingBox,
                                    net.minecraft.world.level.ChunkPos chunkPos,
                                    net.minecraft.core.BlockPos pivot) {
            }
        };
        var start = new net.minecraft.world.level.levelgen.structure.StructureStart(
                structure, targetChunk, 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(piece)));
        var chunk = level.getChunk(targetChunk.x, targetChunk.z);
        level.structureManager().setStartForStructure(
                net.minecraft.core.SectionPos.of(targetChunk, level.getMinSection()),
                structure, start, chunk);
        chunk.addReferenceForStructure(structure, targetChunk.toLong());

        var scanner = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                level, com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.SCANNER_POD,
                targetAbs, null);
        level.addFreshEntity(scanner);
        // 16 tick 下落 + 部署后第 1 tick 触发首次勘探
        for (int i = 0; i < 17; i++) {
            scanner.tick();
        }

        var survey = scanner.getLastSurvey();
        helper.assertTrue(survey.veins().stream().anyMatch(
                        vein -> vein.block() == net.minecraft.world.level.block.Blocks.IRON_ORE && vein.count() >= 4),
                "声呐勘探必须报出 4 块铁矿石组成的矿脉，实际=" + survey.veins());
        helper.assertTrue(survey.ruins().stream().anyMatch(ruin -> structureId.equals(ruin.structureId())),
                "声呐勘探必须报出登记的月眠神殿遗迹，实际=" + survey.ruins());
        scanner.discard();
        helper.succeed();
    }

    /**
     * 轨道应急庇护舱的庇护场：展开后场内受保护（酸雨 / 沙尘暴 / 太阳风暴 / 窒息四种保护都按配置生效），
     * 场外不受保护；庇护舱一移除保护立刻失效。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void orbitalShelterFieldProtectsAndClearsOnRemove(GameTestHelper helper) {
        var level = helper.getLevel();
        com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.clearAll();
        var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));
        var pod = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                level, com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.SHELTER_POD,
                targetAbs, null);
        level.addFreshEntity(pod);
        // 18 tick 下落 + 部署后第 1 tick 登记庇护场
        for (int i = 0; i < 19; i++) {
            pod.tick();
        }
        helper.assertTrue(pod.isDeployed(), "庇护舱应已部署");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField
                        .isProtected(level, targetAbs),
                "庇护场内必须受保护");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.protects(
                        level, targetAbs, com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.Protection.ACID_RAIN),
                "庇护场内的酸雨保护应生效");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.protects(
                        level, targetAbs, com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.Protection.SANDSTORM),
                "庇护场内的沙尘暴保护应生效");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.protects(
                        level, targetAbs, com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.Protection.SOLAR_STORM),
                "庇护场内的太阳风暴保护应生效");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.protects(
                        level, targetAbs, com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.Protection.SUFFOCATION),
                "庇护场内的窒息保护应生效");
        double radius = com.suwako.northstarplanetaddon.industry.config.IndustryConfig.orbitalShelterRadius();
        helper.assertTrue(Math.abs(pod.getShelterRadius() - (float) radius) < 1.0E-4F,
                "庇护罩渲染半径必须同步为配置半径，期望=" + radius + " 实际=" + pod.getShelterRadius());
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField
                        .isProtected(level, targetAbs.add(radius + 2.0D, 0.0D, 0.0D)),
                "庇护场外不应受保护");

        // Northstar 的 onBreathe 在庇护场内必须直接放行（视为有氧），不扣氧也不窒息
        // （用需要氧气的猪做测试主体：僵尸在 northstar:doesnt_require_oxygen 标签里，本来就永远不需要氧气）
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG,
                new net.minecraft.world.phys.Vec3(4.5D, 3.0D, 3.5D));
        pig.setNoGravity(true);
        var breatheInside = new net.neoforged.neoforge.event.entity.living.LivingBreatheEvent(pig, false, 0, 0);
        com.lightning.northstar.world.oxygen.NorthstarOxygen.onBreathe(breatheInside);
        helper.assertTrue(breatheInside.canBreathe(),
                "庇护场内的实体必须被 Northstar 视为有氧（onBreathe 放行），protected="
                        + com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.isProtected(pig));

        pod.discard();
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField
                        .isProtected(level, targetAbs),
                "庇护舱移除后保护必须立刻失效");
        var breatheOutside = new net.neoforged.neoforge.event.entity.living.LivingBreatheEvent(pig, false, 0, 0);
        com.lightning.northstar.world.oxygen.NorthstarOxygen.onBreathe(breatheOutside);
        helper.assertFalse(breatheOutside.canBreathe(),
                "庇护舱移除后实体不得再被提供氧气，protected="
                        + com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.isProtected(pig));
        com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.clearAll();
        helper.succeed();
    }

    /**
     * 轨道哨戒机枪：空投落地 → 三脚架展开 → 自动索敌开火 → 弹药消耗 → 寿命/弹尽冒烟回收；
     * 全程不破坏世界方块。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 100)
    public static void orbitalSentryGunDeploysTargetsAndFires(GameTestHelper helper) {
        var level = helper.getLevel();
        // 放在测试结构上方净空（y=6）：确保索敌枪口到目标中心的连线不被结构方块遮挡
        var targetAbs = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5D, 6.0D, 3.5D));
        var belowAbs = new net.minecraft.core.BlockPos(
                net.minecraft.util.Mth.floor(targetAbs.x),
                net.minecraft.util.Mth.floor(targetAbs.y) - 1,
                net.minecraft.util.Mth.floor(targetAbs.z));
        var belowBefore = level.getBlockState(belowAbs);

        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(6.5D, 6.0D, 6.5D));
        zombie.setNoGravity(true);

        var sentry = com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity.create(
                level, targetAbs, null);
        level.addFreshEntity(sentry);
        int initialAmmo = sentry.getAmmo();
        helper.assertTrue(initialAmmo == com.suwako.northstarplanetaddon.industry.config.IndustryConfig.orbitalSentryAmmo(),
                "哨戒机枪初始弹药必须等于配置值，实际=" + initialAmmo);
        helper.assertTrue(initialAmmo == 300, "哨戒机枪默认弹链必须为 300 发，实际=" + initialAmmo);

        // 18 tick 下落 + 16 tick 展开：之后进入 ACTIVE 索敌开火
        for (int i = 0; i < 36; i++) {
            sentry.tick();
        }
        helper.assertTrue(sentry.getSentryState() == com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity.STATE_ACTIVE,
                "哨戒机枪应在下落 + 展开后进入 ACTIVE，实际 state=" + sentry.getSentryState());

        for (int i = 0; i < 60; i++) {
            sentry.tick();
        }
        helper.assertTrue(zombie.isDeadOrDying() || zombie.getHealth() < zombie.getMaxHealth(),
                "哨戒机枪必须命中并伤害范围内的敌对生物，僵尸剩余血量=" + zombie.getHealth()
                        + " ammo=" + sentry.getAmmo() + " state=" + sentry.getSentryState()
                        + " stateTicks=" + sentry.getStateTicks()
                        + " sentryPos=" + sentry.position() + " zombiePos=" + zombie.position()
                        + " dist=" + sentry.position().distanceTo(zombie.position()));
        helper.assertTrue(sentry.getAmmo() < initialAmmo,
                "开火必须消耗弹药，剩余=" + sentry.getAmmo());

        // 推进到寿命结束：实体必须冒烟回收（isRemoved）
        int extra = com.suwako.northstarplanetaddon.industry.config.IndustryConfig.orbitalSentryLifeTicks() + 60;
        for (int i = 0; i < extra; i++) {
            sentry.tick();
        }
        helper.assertTrue(sentry.isRemoved(), "寿命结束或弹尽后哨戒机枪必须回收消失，ammo=" + sentry.getAmmo()
                + " stateTicks=" + sentry.getStateTicks());
        helper.assertTrue(level.getBlockState(belowAbs).equals(belowBefore),
                "哨戒机枪落地与开火绝不得破坏/改变任何世界方块");
        helper.succeed();
    }

    /**
     * 哨戒机枪子弹对金星 Boss 走弹道管道正常掉血，但不得计入 RECOVERING 态的「无弹头硬打 8%」累计，
     * 也不得打断 Boss 回血状态。
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 80)
    public static void orbitalSentryGunDoesNotProgressRecoveryThreshold(GameTestHelper helper) {
        var level = helper.getLevel();
        var boss = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        boss.enterRecoveringState();
        helper.assertTrue(boss.getOrbitalCycleState()
                        == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING,
                "测试前置：Boss 应处于 RECOVERING 态");

        var sentry = com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity.create(
                level, helper.absoluteVec(new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 6.5D)), null);
        float healthBefore = boss.getHealth();
        for (int i = 0; i < 5; i++) {
            boss.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources
                    .orbitalSentryBullet(level, sentry, null), 3.0F);
        }
        helper.assertTrue(boss.getHealth() < healthBefore,
                "哨戒机枪子弹必须沿弹道管道对 Boss 造成伤害，剩余血量=" + boss.getHealth());
        helper.assertTrue(Math.abs(boss.getRecoveryDamageAccumulated()) < 1.0E-4F,
                "哨戒机枪子弹不得计入 RECOVERING 硬打断累计，实际=" + boss.getRecoveryDamageAccumulated());
        helper.assertTrue(boss.getOrbitalCycleState()
                        == com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.OrbitalCycleState.RECOVERING,
                "哨戒机枪不得打断 Boss 回血状态");
        helper.succeed();
    }

    /**
     * 魂灵物品 / 魂灵插槽交互的回归测试。
     *
     * <p>验证三件事：</p>
     * <ol>
     *   <li>七个魂灵都注册成了 {@code SoulItem}；</li>
     *   <li>打开魂灵插槽菜单后，Shift 点击可以把魂灵从背包放进装备，再取回来；非魂灵放不进去；</li>
     *   <li>装备的 tooltip 在镶嵌后能读到魂灵名称，取走后恢复为空 —— 这验证「不管装备在哪都看得到插槽信息」。</li>
     * </ol>
     *
     * <p>魂灵的 BOSS 掉落 / 配方暂未接入（后续再加），因此这里不再断言掉落表内容。</p>
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void soulItemsAndSlotInteraction(GameTestHelper helper) {
        Item[] souls = {
                com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.MESSENGER_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DUALITY_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.MOLTEN_CORE_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.CLOUD_WHALE_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.FORGE_HEART_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.SULFUR_FLAME_SOUL.get()
        };
        for (Item soul : souls) {
            helper.assertTrue(soul instanceof com.suwako.northstarplanetaddon.industry.item.SoulItem,
                    "魂灵必须注册为 SoulItem：" + soul);
        }

        Item[] dimSouls = {
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SLEEPING_MOON_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_MESSENGER_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_DUALITY_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_MOLTEN_CORE_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_CLOUD_WHALE_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_FORGE_HEART_SOUL.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SULFUR_FLAME_SOUL.get()
        };
        for (int i = 0; i < dimSouls.length; i++) {
            helper.assertTrue(dimSouls[i] instanceof com.suwako.northstarplanetaddon.industry.item.DimSoulItem,
                    "黯淡魂灵必须注册为 DimSoulItem：" + dimSouls[i]);
            var dimItem = (com.suwako.northstarplanetaddon.industry.item.DimSoulItem) dimSouls[i];
            helper.assertTrue(dimItem.awakenedSoul() == souls[i],
                    "黯淡魂灵对应的觉醒魂灵不匹配：" + dimSouls[i]);
        }

        // 魂灵插槽菜单：插入 / 取出 / 非魂灵拒绝 / tooltip
        // 用不入服的 mock 玩家：makeMockServerPlayerInLevel 会触发其它模组的登录同步包，
        // 在无头 GameTest 服务器里没有客户端接收，会直接抛异常。
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        var armorItem = com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get();
        player.getInventory().setItem(0, new ItemStack(armorItem));
        var menu = new com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu(1, player.getInventory(), 0);
        helper.assertTrue(menu.stillValid(player), "装备还在背包里时魂灵插槽菜单必须有效");

        var soulSlot = menu.getSlot(com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu.SLOT_SOUL);
        var moonSoul = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get());
        helper.assertTrue(soulSlot.mayPlace(moonSoul), "魂灵应能放进魂灵插槽");
        helper.assertFalse(soulSlot.mayPlace(new ItemStack(armorItem)), "非魂灵物品不能放进魂灵插槽");
        helper.assertFalse(soulSlot.mayPlace(new ItemStack(
                        com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SLEEPING_MOON_SOUL.get())),
                "黯淡的魂灵尚未觉醒，不能直接放进魂灵插槽");

        var slotTooltipEmpty = new ItemStack(armorItem).getTooltipLines(
                net.minecraft.world.item.Item.TooltipContext.EMPTY, player, net.minecraft.world.item.TooltipFlag.NORMAL);
        helper.assertFalse(slotTooltipEmpty.stream().anyMatch(line -> line.getString().contains(
                        moonSoul.getHoverName().getString())),
                "空魂灵插槽的装备不应显示魂灵名称");

        // 把一个魂灵放在快捷栏第 2 格（背包下标 1 → 菜单槽位 29），Shift 点击放进插槽
        player.getInventory().setItem(1, moonSoul.copy());
        menu.quickMoveStack(player, com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu.PLAYER_INV_START + 27 + 1);
        var stored = com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.soulOf(
                player.getInventory().getItem(0));
        helper.assertTrue(stored.is(
                        com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get()),
                "Shift 点击后装备的魂灵插槽里应存入眠月魂灵，实际=" + stored);
        helper.assertFalse(player.getInventory().getItem(1).is(
                        com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get()),
                "放进插槽后快捷栏里的魂灵应被移走");

        // tooltip：镶嵌后必须能在物品详情里读到魂灵名称
        var slotTooltipFilled = player.getInventory().getItem(0).getTooltipLines(
                net.minecraft.world.item.Item.TooltipContext.EMPTY, player, net.minecraft.world.item.TooltipFlag.NORMAL);
        helper.assertTrue(slotTooltipFilled.stream().anyMatch(line -> line.getString().contains(
                        moonSoul.getHoverName().getString())),
                "镶嵌魂灵后的装备 tooltip 必须显示魂灵名称");

        // Shift 点击魂灵槽把魂灵取回背包
        menu.quickMoveStack(player, com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu.SLOT_SOUL);
        var cleared = com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.soulOf(
                player.getInventory().getItem(0));
        helper.assertTrue(cleared.isEmpty(), "取回魂灵后装备上的魂灵组件应被清空");
        helper.assertTrue(player.getInventory().contains(stack -> stack.is(
                        com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get())),
                "取回的魂灵应回到玩家背包");

        // 装备被换成别的物品后菜单必须失效（不能继续对着旧装备镶嵌）
        player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.STONE));
        helper.assertFalse(menu.stillValid(player), "装备被换走 / 不是宇宙合金时菜单必须失效");
        helper.succeed();
    }

    /**
     * 眠月魂灵：只有穿戴着带眠月魂灵的宇宙合金装备时，玩家造成伤害才会召来月之雨；
     * 同一玩家 10 秒（200 tick）内至多触发一次，月之雨只结算一次 7 点伤害。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 80)
    public static void sleepingMoonSoulWornMoonRain(GameTestHelper helper) {
        var level = helper.getLevel();
        var sleepingMoon = com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get();
        var moltenCore = com.suwako.northstarplanetaddon.industry.registry.ModItems.MOLTEN_CORE_SOUL.get();
        com.suwako.northstarplanetaddon.industry.soul.SleepingMoonSoulEffect.resetCooldowns();

        // 目标 1：会被月之雨打中的铁傀儡（100 血，非亡灵，不受日光影响）
        var golem = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM,
                new net.minecraft.world.phys.Vec3(8.5D, 3.0D, 7.5D));
        // 目标 2：放在远处，给「没有穿着魂灵装备的玩家」当假目标
        var golemFar = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM,
                new net.minecraft.world.phys.Vec3(4.5D, 3.0D, 12.5D));

        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var sleepingHelmet = new ItemStack(
                com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(sleepingHelmet, new ItemStack(sleepingMoon));
        // 只放在背包里不算
        owner.getInventory().setItem(0, sleepingHelmet.copy());
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.wearsSoul(owner, sleepingMoon),
                "魂灵装备放在背包里不应生效");
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, sleepingHelmet.copy());
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.wearsSoul(owner, sleepingMoon),
                "穿戴着带眠月魂灵的宇宙合金头盔时必须生效");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.wearsSoul(owner, moltenCore),
                "别的魂灵不应被当成眠月魂灵");

        // 连续造成两次伤害：10 秒冷却内只应触发一次月之雨
        for (int i = 0; i < 2; i++) {
            var source = level.damageSources().playerAttack(owner);
            var container = new net.neoforged.neoforge.common.damagesource.DamageContainer(source, 5.0F);
            com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onLivingDamagePost(
                    new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(golem, container));
        }

        // 没穿魂灵装备的玩家造成伤害：不应触发（假目标保持满血）
        var barePlayer = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        barePlayer.getInventory().setItem(0, sleepingHelmet.copy());
        var bareSource = level.damageSources().playerAttack(barePlayer);
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onLivingDamagePost(
                new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(golemFar,
                        new net.neoforged.neoforge.common.damagesource.DamageContainer(bareSource, 5.0F)));

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(golem.isAlive(), "月之雨只应结算一次 7 点伤害，100 血铁傀儡不应死亡");
            helper.assertTrue(Math.abs(golem.getHealth() - 93.0F) < 0.01F,
                    "月之雨应只结算一次 7 点伤害（100→93），实际血量=" + golem.getHealth());
            helper.assertTrue(Math.abs(golemFar.getHealth() - 100.0F) < 0.01F,
                    "没有实际穿着眠月魂灵装备时不应触发月之雨，实际血量=" + golemFar.getHealth());
            helper.succeed();
        });
    }

    /**
     * 熔核魂灵：友方恶魔蛾最多同时 2 只、标识为主人友方、只攻击敌对目标、寿命 12 秒（240 tick）。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void moltenCoreSoulSummonsAllyMoths(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        // mock 玩家默认在 (0,0,0)：挪到测试现场
        owner.setPos(net.minecraft.world.phys.Vec3.atCenterOf(
                helper.absolutePos(new net.minecraft.core.BlockPos(8, 3, 8))));
        var moltenCore = com.suwako.northstarplanetaddon.industry.registry.ModItems.MOLTEN_CORE_SOUL.get();
        var sleepingMoon = com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get();

        // 魂灵必须在对应部位上：胸甲带熔核，头盔带眠月
        var chest = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(chest,
                new ItemStack(moltenCore));
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest.copy());
        var helmet = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(helmet, new ItemStack(sleepingMoon));
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet.copy());
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.hasSoul(
                owner.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST), moltenCore),
                "胸甲的熔核魂灵必须被识别");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.hasSoul(
                owner.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD), moltenCore),
                "头盔上是眠月魂灵，不应被当作熔核魂灵");

        // 敌对目标：僵尸（用于验证友方恶魔蛾的 canAttack 判定）
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE,
                new net.minecraft.world.phys.Vec3(3.5D, 3.0D, 3.5D));

        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.MoltenCoreSoulEffect
                .trySummonAllyMoth(level, owner), "第 1 只友方恶魔蛾应召唤成功");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.MoltenCoreSoulEffect
                .trySummonAllyMoth(level, owner), "第 2 只友方恶魔蛾应召唤成功");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.soul.MoltenCoreSoulEffect
                .trySummonAllyMoth(level, owner), "已有 2 只时不应再召唤第 3 只");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.MoltenCoreSoulEffect
                        .countAllyMoths(level.getServer(), owner.getUUID()) == 2,
                "同一主人的友方恶魔蛾存活数量必须为 2");

        var moths = level.getEntities(com.suwako.northstarplanetaddon.mars.registry.ModEntities.DEMON_MOTH.get(),
                moth -> owner.getUUID().equals(moth.getAllyOwnerUuid()));
        helper.assertTrue(moths.size() == 2, "应能在世界里找到 2 只友方恶魔蛾，实际=" + moths.size());
        for (var moth : moths) {
            helper.assertTrue(moth.isAllySummoned(), "恶魔蛾必须标记为友方个体");
            helper.assertTrue(moth.isSummoned(), "友方恶魔蛾同样不掉落、不给经验");
            helper.assertTrue(moth.getAllyLifeTicks()
                            == com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity.ALLY_LIFETIME_TICKS,
                    "寿命应从 240 tick（12 秒）开始倒数，实际=" + moth.getAllyLifeTicks());
            helper.assertFalse(moth.canAttack(owner), "友方恶魔蛾不应把主人当攻击目标");
            helper.assertTrue(moth.canAttack(zombie),
                    "友方恶魔蛾应把敌对生物（僵尸）视为可攻击目标");
            helper.assertFalse(moth.canAttack(owner, net.minecraft.world.entity.ai.targeting.TargetingConditions.DEFAULT),
                    "原版幻翼的「扑玩家」索敌对友方恶魔蛾必须失效");
        }
        var firstMoth = moths.get(0);
        helper.assertTrue(firstMoth.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),
                "友方恶魔蛾必须带发光效果，方便与野生 / 阿瑞斯召唤物区分");
        float healthBefore = firstMoth.getHealth();
        helper.assertFalse(firstMoth.hurt(level.damageSources().playerAttack(owner), 7.0F),
                "友方恶魔蛾不应对玩家来源的伤害生效");
        helper.assertTrue(Math.abs(firstMoth.getHealth() - healthBefore) < 1.0E-4F,
                "玩家来源的伤害结算后友方恶魔蛾血量不应变化");
        helper.assertTrue(firstMoth.hurt(level.damageSources().mobAttack(zombie), 2.0F),
                "非玩家来源（其它生物）的伤害应正常生效");
        helper.assertTrue(firstMoth.getHealth() < healthBefore,
                "非玩家来源伤害后友方恶魔蛾应掉血");
        // 手动驱动友方恶魔蛾的 tick：不依赖 GameTest 区块的实体 tick 是否开启（实机里自然每 tick 执行）
        int lifeBeforeTick = firstMoth.getAllyLifeTicks();
        firstMoth.tick();
        helper.assertTrue(firstMoth.getAllyLifeTicks() == lifeBeforeTick - 1,
                "友方恶魔蛾的 12 秒寿命应在服务端逐 tick 倒数，实际=" + firstMoth.getAllyLifeTicks());
        // 没有主人被攻击时，自动索敌最近的敌对生物（僵尸）
        for (int i = 0; i < 3 && firstMoth.getTarget() != zombie; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(firstMoth.getTarget() == zombie,
                "没有主人被攻击时，友方恶魔蛾应正常索敌附近的敌对生物（僵尸），实际=" + firstMoth.getTarget());

        // 模拟 PvP：一个不是敌对生物的其他玩家正在攻击主人（写入主人的 lastHurtByMob）
        var pvpAttacker = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pvpAttacker.setPos(owner.getX() + 1.0D, owner.getY(), owner.getZ() + 1.0D);
        owner.setLastHurtByMob(pvpAttacker);
        for (int i = 0; i < 5; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(firstMoth.getTarget() == pvpAttacker,
                "主人被攻击时应优先转火攻击主人的玩家，而不是远处的敌对生物；实际=" + firstMoth.getTarget());
        helper.assertTrue(firstMoth.canAttack(pvpAttacker),
                "正在攻击主人的玩家必须成为友方恶魔蛾的合法目标");

        // 不只是锁定：目标切换后必须真的俯冲攻击（验证原版幻翼的俯冲状态机已围绕新目标重启）
        float pvpHealthBefore = pvpAttacker.getHealth();
        for (int i = 0; i < 100 && pvpAttacker.getHealth() >= pvpHealthBefore; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(pvpAttacker.getHealth() < pvpHealthBefore,
                "友方恶魔蛾应实际俯冲攻击正在攻击主人的玩家，而不是只把目标记在 getTarget() 上");

        // 该玩家不再攻击主人：优先目标作废，友方恶魔蛾恢复索敌其它敌对目标（它本身始终是友方生物）
        owner.setLastHurtByMob(null);
        for (int i = 0; i < 5; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(firstMoth.getTarget() == zombie,
                "优先目标作废后应恢复索敌其它敌对目标，实际=" + firstMoth.getTarget());

        // 回归实际场景：本模组「雷羽雏鸟」——不是 Enemy、没有 setTarget，靠自定义连锁电击打玩家。
        // 它的电击伤害源必须归因到雏鸟自身，否则玩家 getLastHurtByMob() 为空，友方恶魔蛾永远发现不了它。
        var chick = helper.spawn(com.suwako.northstarplanetaddon.venus.registry.ModEntities.THUNDER_CHICK.get(),
                new net.minecraft.world.phys.Vec3(6.5D, 3.5D, 6.5D));
        helper.assertTrue(owner.hurt(chick.zapDamageSource(), 1.0F),
                "测试前提：雷羽雏鸟的电击应能对主人造成伤害");
        helper.assertTrue(owner.getLastHurtByMob() == chick,
                "雷羽雏鸟的电击伤害必须归因到雏鸟本身，实际=" + owner.getLastHurtByMob());
        for (int i = 0; i < 5; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(firstMoth.getTarget() == chick,
                "雷羽雏鸟攻击主人时，友方恶魔蛾必须优先攻击它（而不是远处的敌对生物），实际="
                        + firstMoth.getTarget());
        helper.assertTrue(firstMoth.canAttack(chick),
                "正在攻击主人的非敌对生物（雷羽雏鸟）必须是友方恶魔蛾的合法攻击目标");

        // 雏鸟不再攻击主人：它不算敌对生物，优先目标作废后恢复索敌普通敌对目标
        owner.setLastHurtByMob(null);
        for (int i = 0; i < 5; i++) {
            firstMoth.tick();
        }
        helper.assertTrue(firstMoth.getTarget() == zombie,
                "雷羽雏鸟不再是优先目标后，友方恶魔蛾应恢复索敌其它敌对目标，实际=" + firstMoth.getTarget());
        helper.succeed();
    }

    /**
     * 地表金星的休眠 Boss 必须写进各自的建筑模板，而不是靠召唤物在任意位置生成。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void venusDormantBossStructures(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        verifyDormantBossTemplate(helper, "observation_tower",
                "northstar_planet_addon:hephaestus",
                new double[]{25.5D, 13.0D, 10.5D});
        verifyDormantBossTemplate(helper, "lava_tube_city",
                "northstar_planet_addon:aphrodite",
                new double[]{40.5D, 8.0D, 40.5D});
        helper.succeed();
    }

    private static void verifyDormantBossTemplate(GameTestHelper helper, String templateName,
                                                  String expectedEntityId, double[] expectedPos) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, templateName);
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null, "结构模板必须存在：" + templateName);
        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var entities = saved.getList("entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(entities.size() == 1,
                templateName + " 必须恰有 1 个休眠 Boss 实体，实际=" + entities.size());
        var entry = entities.getCompound(0);
        var nbt = entry.getCompound("nbt");
        helper.assertTrue(expectedEntityId.equals(nbt.getString("id")),
                templateName + " 的休眠实体 id 不对：" + nbt.getString("id"));
        helper.assertTrue(nbt.getBoolean("Dormant"),
                templateName + " 的 Boss 必须带 Dormant=1b 预置在建筑内");
        helper.assertTrue(nbt.getBoolean("NoAI") && nbt.getBoolean("NoGravity"),
                templateName + " 的休眠 Boss 必须关闭 AI 与重力");
        var created = net.minecraft.world.entity.EntityType.create(nbt, helper.getLevel()).orElse(null);
        helper.assertTrue(created instanceof com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity boss
                        && boss.isDormant() && boss.isNoAi() && boss.isNoGravity(),
                templateName + " 的实体 NBT 必须能读回为「休眠、无 AI、无重力」的 Boss，实际=" + created);
        var pos = entry.getList("pos", net.minecraft.nbt.Tag.TAG_DOUBLE);
        helper.assertTrue(pos.size() == 3
                        && Math.abs(pos.getDouble(0) - expectedPos[0]) < 1.0E-6D
                        && Math.abs(pos.getDouble(1) - expectedPos[1]) < 1.0E-6D
                        && Math.abs(pos.getDouble(2) - expectedPos[2]) < 1.0E-6D,
                templateName + " 的休眠 Boss 坐标必须固定在约定生点：" + pos);
    }

    /**
     * 墨丘利 / 雅努斯的正式建筑模板必须已经把各自的召唤祭坛放在场地中心，
     * 而不是只有空建筑、让玩家再把祭坛搬回来。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void mercuryBossBuildingsIncludeAltars(GameTestHelper helper) {
        verifyAltarInTemplate(helper, "mercury_messenger_arena",
                "northstar_planet_addon:mercurius_altar", 45, 4, 37);
        verifyAltarInTemplate(helper, "mercury_janus_temple",
                "northstar_planet_addon:janus_altar", 36, 28, 36);
        helper.succeed();
    }

    private static void verifyAltarInTemplate(GameTestHelper helper, String templateName,
                                              String altarBlockId, int x, int y, int z) {
        var server = helper.getLevel().getServer();
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                NorthstarPlanetAddon.MODID, templateName);
        var template = server.getStructureManager().get(id).orElse(null);
        helper.assertTrue(template != null, "结构模板必须存在：" + templateName);
        var saved = template.save(new net.minecraft.nbt.CompoundTag());
        var palette = saved.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var blocks = saved.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        int altarState = -1;
        for (int i = 0; i < palette.size(); i++) {
            if (altarBlockId.equals(palette.getCompound(i).getString("Name"))) {
                altarState = i;
                break;
            }
        }
        helper.assertTrue(altarState >= 0, templateName + " 必须包含祭坛方块 " + altarBlockId);
        int count = 0;
        for (int i = 0; i < blocks.size(); i++) {
            var block = blocks.getCompound(i);
            if (block.getInt("state") != altarState) {
                continue;
            }
            count++;
            var pos = block.getList("pos", net.minecraft.nbt.Tag.TAG_INT);
            helper.assertTrue(pos.getInt(0) == x && pos.getInt(1) == y && pos.getInt(2) == z,
                    templateName + " 的祭坛坐标应为 (" + x + "," + y + "," + z + ")，实际=" + pos);
        }
        helper.assertTrue(count == 1, templateName + " 应恰有 1 座召唤祭坛，实际=" + count);
    }

    /**
     * 休眠 Boss 的交互：错误物品不唤醒、休眠时无敌；正确的钥匙右键才唤醒并消耗 1 个。
     * 赫菲斯托斯恢复重力，阿佛洛狄忒唤醒后仍是无重力飞行 Boss。
     */
    @GameTest(template = "hephaestus_arena", timeoutTicks = 80)
    public static void dormantBossWakeInteraction(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();

        var hephaestus = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.HEPHAESTUS.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 8.5D));
        hephaestus.setDormant(true);
        helper.assertTrue(hephaestus.isDormant() && hephaestus.isNoAi() && hephaestus.isNoGravity(),
                "赫菲斯托斯休眠时必须关闭 AI 与重力");
        float hp = hephaestus.getHealth();
        hephaestus.hurt(level.damageSources().playerAttack(player), 10.0F);
        helper.assertTrue(Math.abs(hephaestus.getHealth() - hp) < 1.0E-4F,
                "休眠的赫菲斯托斯不应受到伤害");

        // 错误物品不能唤醒
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.STONE));
        hephaestus.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(hephaestus.isDormant(), "错误物品不得唤醒休眠的赫菲斯托斯");

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(com.suwako.northstarplanetaddon.venus.registry.ModItems.PRESSURE_VALVE.get()));
        var result = hephaestus.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction(), "压力阀右键休眠赫菲斯托斯必须被接受");
        helper.assertFalse(hephaestus.isDormant(), "压力阀右键后赫菲斯托斯必须醒来");
        helper.assertFalse(hephaestus.isNoAi(), "醒来后赫菲斯托斯必须恢复 AI");
        helper.assertFalse(hephaestus.isNoGravity(), "醒来后赫菲斯托斯必须恢复重力");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "生存模式唤醒应消耗 1 个压力阀");

        var aphrodite = helper.spawn(
                com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get(),
                new net.minecraft.world.phys.Vec3(14.5D, 3.2D, 8.5D));
        aphrodite.setDormant(true);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(com.suwako.northstarplanetaddon.venus.registry.ModItems.SULFUR_HEART.get()));
        var result2 = aphrodite.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(result2.consumesAction() && !aphrodite.isDormant(),
                "硫心右键后阿佛洛狄忒必须醒来");
        helper.assertTrue(aphrodite.isNoGravity(), "阿佛洛狄忒醒来后仍应是无重力飞行 Boss");
        helper.assertTrue(aphrodite.getAction() == AphroditeEntity.ACTION_AWAKEN && aphrodite.actionDuration() == 56,
                "硫心唤醒必须触发完整的展翼演出");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(com.suwako.northstarplanetaddon.venus.registry.ModItems.SULFUR_HEART.get()));
        hephaestus.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().is(
                        com.suwako.northstarplanetaddon.venus.registry.ModItems.SULFUR_HEART.get()),
                "已醒来的 Boss 不应再消耗钥匙");
        helper.succeed();
    }

    /**
     * 信使魂灵：单次伤害 ≥3 才展开 70 tick 护罩；护罩期间免疫伤害；20 秒冷却；
     * 只在实际穿着镶嵌信使魂灵的宇宙合金装备时生效。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void messengerSoulShield(GameTestHelper helper) {
        var level = helper.getLevel();
        var messenger = com.suwako.northstarplanetaddon.industry.registry.ModItems.MESSENGER_SOUL.get();
        var shieldEffect = com.suwako.northstarplanetaddon.industry.registry.ModMobEffects.MESSENGER_SHIELD;
        com.suwako.northstarplanetaddon.industry.soul.MessengerSoulEffect.resetCooldowns();
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.MessengerSoulEffect.SHIELD_DURATION_TICKS == 70,
                "信使护罩持续时间必须是 3.5 秒 = 70 tick");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.MessengerSoulEffect.COOLDOWN_TICKS == 400L,
                "信使魂灵冷却必须是 20 秒 = 400 tick");

        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        owner.setPos(net.minecraft.world.phys.Vec3.atCenterOf(
                helper.absolutePos(new net.minecraft.core.BlockPos(8, 3, 8))));
        var chest = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(chest, new ItemStack(messenger));
        // 只放背包不生效
        owner.getInventory().setItem(0, chest.copy());
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.wearsSoul(owner, messenger),
                "信使魂灵装备放在背包里不应生效");
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest.copy());
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.wearsSoul(owner, messenger),
                "穿着带信使魂灵的宇宙合金装备时必须生效");

        // 单次伤害 <3：不触发
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onPlayerDamaged(
                new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(owner,
                        new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().generic(), 2.9F)));
        helper.assertFalse(owner.hasEffect(shieldEffect), "单次伤害 <3 不应展开信使护罩");
        helper.assertTrue(level.getEntities(com.suwako.northstarplanetaddon.industry.registry.ModEntities.MESSENGER_SHIELD.get(),
                e -> owner.getUUID().equals(e.getOwnerUuid())).isEmpty(), "未触发时不应生成护罩实体");

        // 单次伤害 =3：展开 70 tick 护罩
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onPlayerDamaged(
                new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(owner,
                        new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().generic(), 3.0F)));
        var shieldInstance = owner.getEffect(shieldEffect);
        helper.assertTrue(shieldInstance != null, "单次受到 ≥3 点伤害必须展开信使护罩");
        helper.assertTrue(shieldInstance.getDuration() == 70,
                "信使护罩初始持续时间必须为 70 tick，实际=" + shieldInstance.getDuration());
        var shields = level.getEntities(com.suwako.northstarplanetaddon.industry.registry.ModEntities.MESSENGER_SHIELD.get(),
                e -> owner.getUUID().equals(e.getOwnerUuid()));
        helper.assertTrue(shields.size() == 1, "展开护罩时必须生成 1 个 Blockbench 护罩实体，实际=" + shields.size());
        helper.assertTrue(shields.get(0).getLifeTicks() == 70,
                "护罩实体寿命应与效果同步为 70 tick");

        // 护罩期间免疫任何伤害（/kill 的 generic_kill 除外）
        var container = new net.neoforged.neoforge.common.damagesource.DamageContainer(
                level.damageSources().generic(), 10.0F);
        var incoming = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(owner, container);
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onIncomingDamage(incoming);
        helper.assertTrue(incoming.isCanceled(), "信使护罩持续期间必须取消一切受到的伤害");
        var killIncoming = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(owner,
                new net.neoforged.neoforge.common.damagesource.DamageContainer(level.damageSources().genericKill(), 999.0F));
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onIncomingDamage(killIncoming);
        helper.assertFalse(killIncoming.isCanceled(), "/kill（generic_kill）不应被信使护罩挡下");

        // 20 秒冷却：手动清掉效果与护罩实体后再次受到 ≥3 伤害，同一 tick 内不得再次触发
        owner.removeEffect(shieldEffect);
        shields.forEach(net.minecraft.world.entity.Entity::discard);
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onPlayerDamaged(
                new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(owner,
                        new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().generic(), 6.0F)));
        helper.assertFalse(owner.hasEffect(shieldEffect), "20 秒冷却内不得再次展开信使护罩");

        // 没穿信使魂灵装备的玩家（用独立冷却记录）：即使 20 秒冷却已过也不触发
        var bare = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        bare.getInventory().setItem(0, chest.copy());
        com.suwako.northstarplanetaddon.industry.soul.CosmicAlloySoulEvents.onPlayerDamaged(
                new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(bare,
                        new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().generic(), 8.0F)));
        helper.assertFalse(bare.hasEffect(shieldEffect), "未实际穿着信使魂灵装备时不应展开护罩");
        helper.succeed();
    }

    /**
     * 云鲸魂灵：穿着才授予创造飞行；飞行时每格水平位移消耗 0.2 饥饿（奔跑 0.1 的 2 倍）；
     * 卸下后撤销飞行能力；摔落伤害减免 80%。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void cloudWhaleSoulCreativeFlight(GameTestHelper helper) {
        var cloudSoul = com.suwako.northstarplanetaddon.industry.registry.ModItems.CLOUD_WHALE_SOUL.get();
        var chest = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(chest, new ItemStack(cloudSoul));

        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        float originalFlySpeed = owner.getAbilities().getFlyingSpeed();
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.resetTracking();
        // 只放背包不生效
        owner.getInventory().setItem(0, chest.copy());
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertFalse(owner.getAbilities().mayfly, "云鲸魂灵放在背包里不应授予创造飞行");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.hasSoul(owner),
                "云鲸魂灵放在背包里不算穿着");

        // 实际穿上：立即获得创造飞行（mayfly）
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest.copy());
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertTrue(owner.getAbilities().mayfly, "穿着云鲸魂灵必须获得创造飞行（abilities.mayfly）");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.hasSoul(owner),
                "穿着带云鲸魂灵的宇宙合金装备应识别为生效");
        helper.assertTrue(Math.abs(owner.getAbilities().getFlyingSpeed() - originalFlySpeed * 0.5F) < 1.0E-5F,
                "云鲸魂灵应把生存飞行的飞行速度调整为原来的一半，实际=" + owner.getAbilities().getFlyingSpeed());

        // 摔落伤害倍率 ×0.2（减免 80%）
        var fall = new net.neoforged.neoforge.event.entity.living.LivingFallEvent(owner, 12.0F, 1.0F);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onLivingFall(fall);
        helper.assertTrue(Math.abs(fall.getDamageMultiplier() - 0.2F) < 1.0E-4F,
                "云鲸魂灵应把摔落伤害倍率降为 0.2（减免 80%），实际=" + fall.getDamageMultiplier());
        helper.assertTrue(Math.abs(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.FALL_DAMAGE_REDUCTION - 0.8F) < 1.0E-6F,
                "摔落减免常量必须是 80%");

        // 飞行饥饿：1 格水平位移 = 0.2（= 0.1 奔跑 × 2）
        helper.assertTrue(Math.abs(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.FLIGHT_EXHAUSTION_PER_BLOCK
                        - com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.SPRINT_EXHAUSTION_PER_BLOCK * 2.0F) < 1.0E-6F,
                "飞行饥饿消耗必须正好是正常奔跑的 2 倍");
        owner.getAbilities().flying = true;
        owner.setOnGround(false);
        owner.setPos(20.0D, 120.0D, 20.0D);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner); // 记录起点
        float before = owner.getFoodData().getExhaustionLevel();
        owner.setPos(21.0D, 120.5D, 20.0D);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        float delta = owner.getFoodData().getExhaustionLevel() - before;
        helper.assertTrue(Math.abs(delta - 0.2F) < 0.002F,
                "飞行 1 格水平位移应消耗 0.2 饥饿（正常奔跑 0.1 的 2 倍），实际=" + delta);
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.isFlightActive(owner),
                "穿着魂灵且 abilities.flying 时飞行特效判定应为 true");
        var flightEffect = owner.getEffect(com.suwako.northstarplanetaddon.industry.registry.ModMobEffects.CLOUD_WHALE_FLIGHT);
        helper.assertTrue(flightEffect != null && flightEffect.isInfiniteDuration() && flightEffect.isVisible(),
                "飞行时应挂上无限时长的「云鲸御风」状态效果（HUD 图标 + 跨玩家同步）");

        // 非飞行模式：同样的位移不应再收飞行额外饥饿
        owner.getAbilities().flying = false;
        owner.setPos(22.0D, 120.5D, 20.0D);
        before = owner.getFoodData().getExhaustionLevel();
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertTrue(Math.abs(owner.getFoodData().getExhaustionLevel() - before) < 1.0E-5F,
                "未处于飞行模式时不应收取飞行饥饿");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.isFlightActive(owner),
                "非飞行模式时不应显示环绕特效");
        helper.assertFalse(owner.hasEffect(com.suwako.northstarplanetaddon.industry.registry.ModMobEffects.CLOUD_WHALE_FLIGHT),
                "结束飞行后应移除「云鲸御风」状态效果");

        // 无饥饿值：无法维持飞行；暂时收回飞行能力，吃到食物后恢复
        owner.getFoodData().setFoodLevel(0);
        owner.getAbilities().flying = true;
        owner.getAbilities().mayfly = true;
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertFalse(owner.getAbilities().flying, "饥饿值为 0 时必须立即结束飞行模式");
        helper.assertFalse(owner.getAbilities().mayfly, "饥饿值为 0 时应暂时收回云鲸魂灵授予的飞行能力");
        helper.assertTrue(Math.abs(owner.getAbilities().getFlyingSpeed() - originalFlySpeed) < 1.0E-5F,
                "饥饿值为 0 无法飞行时应恢复原飞行速度");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.isFlightActive(owner),
                "饥饿值为 0 时不应显示云鲸环绕特效");
        helper.assertFalse(owner.hasEffect(com.suwako.northstarplanetaddon.industry.registry.ModMobEffects.CLOUD_WHALE_FLIGHT),
                "饥饿值为 0 结束飞行后应移除「云鲸御风」");
        helper.assertFalse(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.canSustainFlight(owner),
                "生存模式饥饿值为 0 时不能维持飞行");
        owner.getFoodData().setFoodLevel(1);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertTrue(owner.getAbilities().mayfly, "吃到食物、饥饿值恢复后应重新获得飞行能力");
        helper.assertTrue(Math.abs(owner.getAbilities().getFlyingSpeed() - originalFlySpeed * 0.5F) < 1.0E-5F,
                "恢复飞行能力后飞行速度应重新减半");
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.canSustainFlight(owner),
                "生存模式饥饿值 >0 时可以维持飞行");

        // 卸下魂灵：撤销我们授予的 mayfly，并结束飞行；也不再减免摔落伤害
        owner.getAbilities().flying = true;
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onPlayerTick(owner);
        helper.assertFalse(owner.getAbilities().mayfly, "卸下云鲸魂灵后应撤销本模组授予的创造飞行");
        helper.assertFalse(owner.getAbilities().flying, "卸下云鲸魂灵时应结束当前飞行");
        helper.assertTrue(Math.abs(owner.getAbilities().getFlyingSpeed() - originalFlySpeed) < 1.0E-5F,
                "卸下云鲸魂灵后应恢复原飞行速度");
        var fallNoSoul = new net.neoforged.neoforge.event.entity.living.LivingFallEvent(owner, 12.0F, 1.0F);
        com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect.onLivingFall(fallNoSoul);
        helper.assertTrue(Math.abs(fallNoSoul.getDamageMultiplier() - 1.0F) < 1.0E-4F,
                "没穿云鲸魂灵时不应减免摔落伤害");
        helper.succeed();
    }

    /**
     * 双面魂灵：夜间提供饱和 +5 护甲；白天移除；日间攻击召唤雅努斯同款日冕光环，
     * 20 秒冷却，光环每 40 tick 结算一次 6 点伤害。
     */
    @GameTest(template = "dreamsleep_alter", timeoutTicks = 120)
    public static void dualitySoulNightBoonAndDayCorona(GameTestHelper helper) {
        var level = helper.getLevel();
        long originalTime = level.getDayTime();
        var dualitySoul = com.suwako.northstarplanetaddon.industry.registry.ModItems.DUALITY_SOUL.get();
        var chest = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get());
        com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls.setSoul(chest, new ItemStack(dualitySoul));

        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        double baseArmor = owner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.resetCooldowns();

        // ---- 夜间：饱和效果 + 2 点护甲
        level.setDayTime(18000L);
        helper.assertFalse(com.suwako.northstarplanetaddon.mercury.world.SunbathManager.isDaytime(level),
                "测试场景应处于夜间");
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest.copy());
        com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.onPlayerTick(owner);
        helper.assertTrue(owner.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION),
                "夜间穿着双面魂灵应获得原版饱和效果");
        helper.assertTrue(Math.abs(owner.getAttributeValue(
                                net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - (baseArmor + 5.0D)) < 1.0E-4D,
                "夜间穿着双面魂灵应额外获得 5 点护甲");
        // 只放背包未穿装备时不提供效果
        var unarmored = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        unarmored.getInventory().setItem(0, chest.copy());
        com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.onPlayerTick(unarmored);
        helper.assertFalse(unarmored.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION),
                "双面魂灵放在背包里不应提供夜间饱和");
        helper.assertTrue(Math.abs(unarmored.getAttributeValue(
                                net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - baseArmor) < 1.0E-4D,
                "双面魂灵放在背包里不应提供额外护甲");

        // ---- 白天：夜间增益移除
        level.setDayTime(6000L);
        helper.assertTrue(com.suwako.northstarplanetaddon.mercury.world.SunbathManager.isDaytime(level),
                "测试场景应处于日间");
        com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.onPlayerTick(owner);
        helper.assertFalse(owner.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION),
                "天亮后应移除双面魂灵提供的饱和效果");
        helper.assertTrue(Math.abs(owner.getAttributeValue(
                                net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - baseArmor) < 1.0E-4D,
                "天亮后应移除双面魂灵的 5 点额外护甲");

        // ---- 日间攻击：召唤日冕光环，20 秒冷却
        var golem = helper.spawn(net.minecraft.world.entity.EntityType.IRON_GOLEM,
                new net.minecraft.world.phys.Vec3(8.5D, 3.0D, 8.5D));
        golem.setNoAi(true);
        golem.setHealth(golem.getMaxHealth());
        float golemBefore = golem.getHealth();
        helper.assertTrue(com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.CORONA_COOLDOWN_TICKS == 400L,
                "日冕光环冷却必须为 20 秒 = 400 tick");
        boolean first = com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.onPlayerDealtDamage(level, owner, golem);
        boolean second = com.suwako.northstarplanetaddon.industry.soul.DualitySoulEffect.onPlayerDealtDamage(level, owner, golem);
        helper.assertTrue(first, "日间攻击实体应召唤日冕光环");
        helper.assertFalse(second, "20 秒冷却内第二次攻击不应重复召唤日冕光环");

        helper.runAfterDelay(45, () -> {
            level.setDayTime(originalTime);
            helper.assertTrue(golem.isAlive() && golem.getHealth() <= golemBefore - 5.0F,
                    "日冕光环应在 40 tick 时对范围内的目标造成 6 点伤害，实际血量=" + golem.getHealth());
            helper.succeed();
        });
    }

    private NorthstarPlanetAddonGameTests() {
    }

    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void forgeHeartEnchantmentLevels(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var protection = lookup.getOrThrow(Enchantments.PROTECTION);
        var unbreaking = lookup.getOrThrow(Enchantments.UNBREAKING);
        var helmet = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get());
        var soul = new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.FORGE_HEART_SOUL.get());
        helmet.enchant(protection, 4);
        var other = helmet.copy();
        CosmicAlloySouls.setSoul(helmet, soul);
        helper.assertTrue(helmet.getEnchantmentLevel(unbreaking) == 0, "炉心不能凭空增加附魔");
        helmet.enchant(unbreaking, 3);
        for (int i = 0; i < 2; i++) {
            var levels = helmet.getAllEnchantments(lookup);
            helper.assertTrue(helmet.getEnchantmentLevel(protection) == 8 && levels.getLevel(protection) == 8
                    && levels.getLevel(unbreaking) == 6, "炉心应只翻倍一次，且单项与全量查询一致");
        }
        helper.assertTrue(other.getEnchantmentLevel(protection) == 4 && helmet.getTagEnchantments().getLevel(protection) == 4,
                "炉心不能影响其他装备或改写原始附魔");
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
        var source = helper.getLevel().damageSources().generic();
        var context = net.minecraft.world.item.Item.TooltipContext.of(helper.getLevel());
        var flag = net.minecraft.world.item.TooltipFlag.NORMAL;
        var lines = helmet.getTooltipLines(context, player, flag);
        helper.assertTrue(lines.contains(Enchantment.getFullname(protection, 8))
                && lines.contains(Enchantment.getFullname(unbreaking, 6))
                && !lines.contains(Enchantment.getFullname(protection, 4)), "炉心提示应显示保护 VIII、耐久 VI");
        helper.assertTrue(EnchantmentHelper.getDamageProtection(helper.getLevel(), player, source) == 8,
                "穿戴后减伤计算应使用保护 VIII");
        CosmicAlloySouls.removeSoul(helmet);
        helper.assertTrue(helmet.getTooltipLines(context, player, flag).contains(Enchantment.getFullname(protection, 4))
                && EnchantmentHelper.getDamageProtection(helper.getLevel(), player, source) == 4,
                "取下炉心后提示和减伤应恢复为保护 IV");
        helper.assertTrue(helmet.getEnchantmentLevel(protection) == 4 && helmet.getAllEnchantments(lookup).getLevel(unbreaking) == 3,
                "取下炉心后必须恢复原等级");
        CosmicAlloySouls.setSoul(helmet, soul);
        helmet.enchant(unbreaking, 200);
        helper.assertTrue(helmet.getEnchantmentLevel(unbreaking) == 255 && helmet.getAllEnchantments(lookup).getLevel(unbreaking) == 255,
                "超高等级附魔应限制到 255");
        helper.succeed();
    }

    @GameTest(template = "dreamsleep_alter", timeoutTicks = 40)
    public static void venusCloudsLowGravityAndSurfaceStructures(GameTestHelper helper) {
        var level = helper.getLevel();
        var cloudsDim = ((com.lightning.northstar.accessor.NorthstarLevel) level)
                .northstar$getPlanetTracker().getDimensionByLevel(
                com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager.VENUS_CLOUDS_KEY);
        helper.assertTrue(cloudsDim != null, "venus_clouds 必须在 Northstar planet_dimension 注册");
        helper.assertTrue(cloudsDim.gravity() > 0.5F && cloudsDim.gravity() < 4.5F,
                "云海维度应为低重力，实际 gravity=" + cloudsDim.gravity());
        helper.assertTrue(cloudsDim.gravityScale() > 0.05F && cloudsDim.gravityScale() < 0.5F,
                "云海维度重力倍率应低于 0.5，实际 scale=" + cloudsDim.gravityScale());
        helper.assertTrue(com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager.VENUS_SURFACE_KEY
                        .equals(cloudsDim.dimensionBelow()),
                "云海维度下方应连接金星地表 northstar:venus");

        var structures = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        var biomes = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var venusPlains = biomes.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("northstar", "venusian_plains")));
        var cloudArchipelago = biomes.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, "cloud_archipelago")));
        var lavaGalleries = biomes.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, "lava_tube_galleries")));

        for (String id : new String[]{"observation_tower", "lava_tube_city"}) {
            var structure = structures.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    NorthstarPlanetAddon.MODID, id));
            helper.assertTrue(structure != null, "结构必须已加载: " + id);
            helper.assertTrue(structure.biomes().contains(venusPlains),
                    id + " 必须在金星地表群系生成");
            helper.assertFalse(structure.biomes().contains(cloudArchipelago)
                            || structure.biomes().contains(lavaGalleries),
                    id + " 不得在云海维度群系生成");
        }
        helper.succeed();
    }

    @GameTest(template = "dreamsleep_alter", timeoutTicks = 20)
    public static void cosmicAlloyArmorHasHeatAndColdResistance(GameTestHelper helper) {
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get()));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get()));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,
                new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_LEGGINGS.get()));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,
                new ItemStack(com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_BOOTS.get()));
        helper.assertTrue(com.lightning.northstar.world.temperature.NorthstarTemperature.hasHeatProtection(player),
                "宇宙合金套必须具备 Northstar 耐热标签（northstar:heat_resistant）");
        helper.assertTrue(com.lightning.northstar.world.temperature.NorthstarTemperature.hasInsulation(player),
                "宇宙合金套必须具备 Northstar 耐寒标签（northstar:insulating）");
        helper.succeed();
    }

    @GameTest(template = "hephaestus_arena", timeoutTicks = 80)
    public static void orbitalShelterPodCleansesAllNegativeEffects(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absoluteVec(new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 10.5D));
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(center.x + 1.5D, center.y, center.z);
        level.addFreshEntity(player);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.POISON, 200, 1));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 200, 1));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                com.suwako.northstarplanetaddon.venus.registry.ModEffects.CORROSION, 200, 2));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                com.suwako.northstarplanetaddon.mars.registry.ModEffects.CORROSION, 200, 1));
        player.getPersistentData().putInt(
                com.suwako.northstarplanetaddon.venus.event.PlayerEvents.CORROSION_KEY, 60);
        player.setRemainingFireTicks(100);

        var pod = com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.create(
                level,
                com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity.Kind.SHELTER_POD,
                center, null);
        level.addFreshEntity(pod);

        int waitTicks = com.suwako.northstarplanetaddon.industry.config.IndustryConfig.orbitalShelterFallTicks() + 3;
        helper.runAfterDelay(waitTicks, () -> {
            helper.assertFalse(player.hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                    "庇护舱必须驱除中毒效果");
            helper.assertFalse(player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                    "庇护舱必须驱除缓慢效果");
            helper.assertFalse(player.hasEffect(com.suwako.northstarplanetaddon.venus.registry.ModEffects.CORROSION),
                    "庇护舱必须驱除金星酸蚀效果");
            helper.assertFalse(player.hasEffect(com.suwako.northstarplanetaddon.mars.registry.ModEffects.CORROSION),
                    "庇护舱必须驱除火星腐蚀效果");
            helper.assertTrue(player.getPersistentData().getInt(
                            com.suwako.northstarplanetaddon.venus.event.PlayerEvents.CORROSION_KEY) == 0,
                    "庇护舱必须清零金星腐蚀持久累积值");
            helper.assertFalse(player.isOnFire(), "庇护舱必须熄灭玩家着火状态");
            pod.discard();
            com.suwako.northstarplanetaddon.industry.orbital.OrbitalShelterField.clearAll();
            helper.succeed();
        });
    }

    @GameTest(template = "hephaestus_arena", timeoutTicks = 120)
    public static void aresTargetsAndFollowsPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var ares = helper.spawn(com.suwako.northstarplanetaddon.mars.registry.ModEntities.ARES.get(),
                new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 5.5D));
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var playerPos = helper.absoluteVec(new net.minecraft.world.phys.Vec3(10.5D, 3.0D, 16.5D));
        player.setPos(playerPos.x, playerPos.y, playerPos.z);
        level.addFreshEntity(player);
        double before = ares.distanceTo(player);

        helper.runAfterDelay(35L, () -> {
            helper.assertTrue(ares.getTarget() == player,
                    "阿瑞斯必须在领域内主动索敌存活玩家，实际 target=" + ares.getTarget());
            double after = ares.distanceTo(player);
            helper.assertTrue(after < before - 1.0D,
                    "阿瑞斯必须稳定朝玩家移动追击，前后距离=" + before + " -> " + after);
            helper.succeed();
        });
    }

    @GameTest(template = "hephaestus_arena", timeoutTicks = 40)
    public static void dormantVenusBossClearsNaturalTerrain(GameTestHelper helper) {
        var level = helper.getLevel();
        var gravelBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("northstar", "venus_gravel"));
        var stoneBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("northstar", "venus_stone"));
        var structureBlock = com.suwako.northstarplanetaddon.venus.registry.ModBlocks.SULFUR_CRYSTAL_BLOCK.get();

        var center = helper.absolutePos(new net.minecraft.core.BlockPos(10, 3, 10));
        level.setBlock(center, gravelBlock.defaultBlockState(), 2);
        level.setBlock(center.above(), stoneBlock.defaultBlockState(), 2);
        level.setBlock(center.east(2), structureBlock.defaultBlockState(), 2);

        var aphrodite = com.suwako.northstarplanetaddon.venus.registry.ModEntities.APHRODITE.get().create(level);
        helper.assertTrue(aphrodite != null, "阿佛洛狄忒实体必须能创建");
        aphrodite.moveTo(center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D, 0.0F, 0.0F);
        aphrodite.setDormant(true);
        level.addFreshEntity(aphrodite);

        helper.runAfterDelay(3L, () -> {
            helper.assertTrue(level.getBlockState(center).isAir(),
                    "休眠阿佛洛狄忒必须清除覆盖自身的金星砾石");
            helper.assertTrue(level.getBlockState(center.above()).isAir(),
                    "休眠阿佛洛狄忒必须清除覆盖自身的金星石");
            helper.assertTrue(level.getBlockState(center.east(2)).is(structureBlock),
                    "清理自然地形不得破坏结构自身的硫晶块");
            aphrodite.discard();
            helper.succeed();
        });
    }
}
