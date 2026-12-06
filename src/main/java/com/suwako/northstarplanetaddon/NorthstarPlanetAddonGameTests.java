package com.suwako.northstarplanetaddon;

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

        helper.assertTrue(boss.getBbWidth() >= 10.5F,
                "巨像判定箱必须覆盖双拳，实际宽度=" + boss.getBbWidth());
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
            boss.damagePlates(1000.0F);
            helper.assertTrue(boss.getAction() == com.suwako.northstarplanetaddon.venus.entity.boss
                            .HephaestusEntity.ACTION_PLATE_BREAK,
                    "护甲板被打碎时应插播 plate_break，实际=" + boss.getAction());
            // 独立破甲：碎掉的板必须写进同步位掩码（客户端据此隐藏 plate_n 骨）
            helper.assertTrue(boss.getPlateMask() != 0,
                    "护甲板碎掉后 DATA_PLATE_MASK 必须置位，实际=" + boss.getPlateMask());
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

    private NorthstarPlanetAddonGameTests() {
    }
}
