# 北极星星球附属（NorthstarPlanetAddon）详细修复方案（编码 AI 执行规格书）

> **用途**：本方案面向执行代码修改的编码 AI，将全模组缺陷拆分为 **8 个可按顺序独立交付、独立编译测试的工作包（WP-1 ~ WP-8）**。每个修复项均给出**精确文件与行号、根因、明确改法、避坑说明与验收方式**。

---

## 0. 给执行 AI 的全局约定与验收命令

1. **环境与技术栈**：Minecraft `1.21.1` / NeoForge `21.1.249` / Java `21` / Create `6.0.10` / Northstar Redux `0.6.5+1.21.1` / GeckoLib `4.9.3`。
2. **禁止破坏既有约定**：
   - 所有 JSON 资源文件必须保存为 **UTF-8（无 BOM）**。
   - 严禁在公共/服务端代码中静态加载 `net.minecraft.client.*` 类；`FMLClientSetupEvent` 中修改渲染层必须包裹 `event.enqueueWork(...)`。
   - 服务端向 `ServerPlayer` 施加击退/拉扯/二段跳速度（`setDeltaMovement` / `push`）后，**必须设置 `player.hurtMarked = true;`** 才会发送速度同步包。
   - 任何 `ModConfig.Type.SERVER` 配置项读取都必须兼容未加载态（`SPEC.isLoaded() ? VALUE.get() : VALUE.getDefault()`）。
3. **每个工作包完成后的统一验证命令**（Windows PowerShell）：
   ```powershell
   .\gradlew.bat compileJava
   .\gradlew.bat runGameTestServer --offline
   ```
   > 若改了结构 NBT、配方、标签、掉落表或方块实体，必须跑通 `runGameTestServer` 确保零加载错误、零退化 `minecraft:air`。

---

## WP-1：数据包、标签、配方、世界生成与 NBT 模板止血（零侵入快速收益）

> **目标**：修掉全部「标签放错命名空间 / 无掉落 / 配方报错 / 旧 modid NBT / 必败世界生成谓词 / BOM 编码」硬伤。

### 1.1 修复 `mineable/pickaxe` 标签错位与 `moon_spirit_altar` 刷赐福漏洞
- **涉及文件**：
  - 删除：[data/northstar_planet_addon/tags/block/mineable/pickaxe.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/tags/block/mineable/pickaxe.json)
  - 修改：[data/minecraft/tags/block/mineable/pickaxe.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json)
  - 修改：[data/northstar_planet_addon/loot_table/blocks/moon_spirit_altar.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/loot_table/blocks/moon_spirit_altar.json)
- **改法**：
  1. 将以下全部方块追加到 `data/minecraft/tags/block/mineable/pickaxe.json` 的 `values` 中（保留原有 5 项）：
     - 工业：`refueling_dock`、`shuttle_controller`、`rocket_loading_platform`
     - 火星：`red_ironstone`、`star_core`、`ares_altar_casing`、`dry_ice`、`mars_ice`
     - 月球：`dreamsleep_altar`、`moon_spirit_altar`
     - 金星：`sulfur_crystal_block`、`cloud_stone`
     - 水星：`tungsten_anchor_pin`、`tungsten_heater_plate`、`mercurius_altar`、`janus_altar`
  2. 删除错误命名空间下的 `data/northstar_planet_addon/tags/block/mineable/pickaxe.json`（注意：不要把作物 `giant_fungus_crop` / `acid_vegetable_crop` / `cloud_algae_crop` 放进镐子标签）。
  3. 在 `loot_table/blocks/moon_spirit_altar.json` 的 `conditions` 中增加 `minecraft:block_state_property` 条件（要求 `block: "northstar_planet_addon:moon_spirit_altar"`, `properties: { "active": "true" }`），防止玩家挖掉已失活石坛重新放置无限刷新赐福。

### 1.2 修复无 TaCZ 时 `#northstar_planet_addon:ballistic` 整条标签失效
- **文件**：[data/northstar_planet_addon/tags/damage_type/ballistic.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/tags/damage_type/ballistic.json#L4-L7)
- **改法**：将 4 条 `tacz:*` 条目全部改为对象写法：
  ```json
  { "id": "tacz:bullet", "required": false },
  { "id": "tacz:bullet_ignore_armor", "required": false },
  { "id": "tacz:bullet_void", "required": false },
  { "id": "tacz:bullet_void_ignore_armor", "required": false }
  ```

### 1.3 补齐北极星气密护甲与星球生物耐候标签
- **文件**：
  - [data/northstar/tags/item/oxygen_sealing.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar/tags/item/oxygen_sealing.json)
  - [data/northstar_planet_addon/tags/item/corrosion_resistant_armor.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/tags/item/corrosion_resistant_armor.json)
  - [data/northstar/tags/entity_type/doesnt_require_oxygen.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar/tags/entity_type/doesnt_require_oxygen.json)
  - [data/northstar/tags/entity_type/can_survive_heat.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar/tags/entity_type/can_survive_heat.json)
  - [data/northstar/tags/entity_type/can_survive_cold.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar/tags/entity_type/can_survive_cold.json)
- **改法**：
  1. `oxygen_sealing.json` 追加火星与金星的全部护甲件及特殊头/胸装备：`sandstorm_goggles`、`molten_core_{helmet,chestplate,leggings,boots}`、`tungsten_{helmet,chestplate,leggings,boots}`、`cloud_walker_{helmet,chestplate,leggings,boots}`、`tube_heavy_{helmet,chestplate,leggings,boots}`、`phosphoros_{helmet,chestplate,leggings,boots}`、`sulfur_backpack`。
  2. `corrosion_resistant_armor.json` 追加 `northstar:martian_steel_space_suit_{helmet,chestplate,leggings,boots}`（如 Northstar 注册名带 `space_suit`，先核对 `libs/northstar-0.6.5+1.21.1.jar` 中实际 item ID）。
  3. 三个 `entity_type` 标签全部补齐：
     - 水星：`mercurius`、`mercurius_clone`、`janus`、`blazing_sunfish_king`（加入无氧、耐热、耐寒三表）
     - 金星：`acid_jelly`、`cloud_ray`、`spore_walker`、`mushroom_moth`、`frost_stalker`、`thunder_chick`、`lava_worm`、`brass_deacon`、`nephele`、`hephaestus`、`aphrodite`（全部加入无氧、耐热；`frost_stalker` / `nephele` 同步加入耐寒）。

### 1.4 修复 `dreamsleep_alter.nbt` 残留旧 modid
- **文件**：
  - [dreamsleep_alter.nbt](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/structure/dreamsleep_alter.nbt)
  - [northstarplanetaddongametests.dreamsleep_alter.nbt](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/structure/northstarplanetaddongametests.dreamsleep_alter.nbt)
- **改法**：写一个一次性 Node 脚本调用 [nbt.mjs](file:///d:/game/mod/NorthstarPlanetAddon/tools/moonsleep/nbt.mjs) 读取这两个 `.nbt`，将 `palette` 中所有以 `northstar_moon_addon:` 开头的方块 `Name` 替换为 `northstar_planet_addon:` 后写回。
- **验收**：在 `NorthstarPlanetAddonGameTests` 新增断言确认 `dreamsleep_alter.nbt` 的 `palette` 中不包含 `minecraft:air` 且包含 `northstar_planet_addon:dreamsleep_altar`。

### 1.5 修复火星草莓种子配方 & 火星地表特征谓词 & 群系陨石坑错配
- **文件**：
  - 修改：[data/northstar_planet_addon/recipe/mars_strawberry_seeds.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/recipe/mars_strawberry_seeds.json#L11) → 输出改为 `"northstar_planet_addon:mars_strawberry_seeds"`；删除重复的 `recipe/mars_strawberry_seeds_from_northstar.json`。
  - 修改：[dry_ice_pile.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/worldgen/placed_feature/dry_ice_pile.json#L16-L20)、`mars_ice_pile.json`、`raw_martian_iron_boulder.json` → 在 `predicate` 内补上 `"offset": [0, -1, 0]`。
  - 修改 3 个火星群系 JSON（`worldgen/biome/mars_{polar_ice_cap,rusty_wasteland,volcanic_highlands}.json`）：
    - `mars_polar_ice_cap`：仅保留 `ice_crater`，并挂入已注册的 `ice_spire`；移除 `lava_crater`。
    - `mars_volcanic_highlands`：仅保留 `lava_crater`，并挂入已注册的 `volcanic_spire`；移除 `ice_crater`。
    - `mars_rusty_wasteland`：移除 `lava_crater` 和 `ice_crater`。

### 1.6 清理 33 个 UTF-8 BOM JSON 与废弃金星硫酸方块残余
- **改法**：
  1. 遍历 `src/main/resources/**/*.json`，去除文件头 `0xEF 0xBB 0xBF`（UTF-8 BOM）。
  2. 删除已移除方块残留的 `data/northstar_planet_addon/loot_table/blocks/sulfuric_acid.json` 和 `assets/northstar_planet_addon/models/block/sulfuric_acid.json`。

---

## WP-2：工业模块（`industry`）与 3D 护甲客户端崩溃/吞物/逻辑修复

> **目标**：消除全部工业崩溃、吞物品、加油死锁、双倍扣氧、红石反转、F3+T 护甲隐身与多航线强加载冲突。

### 2.1 `IndustryConfig` 未加载崩溃防护
- **文件**：[IndustryConfig.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/config/IndustryConfig.java#L164-L251)、[RocketLoadingPlatformBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/RocketLoadingPlatformBlockEntity.java#L118)
- **改法**：
  1. 在 `IndustryConfig` 写辅助方法 `private static <T> T get(ModConfigSpec.ConfigValue<T> v) { return SPEC.isLoaded() ? v.get() : v.getDefault(); }`，让全部 getter 走该方法。
  2. `RocketLoadingPlatformBlockEntity` 构造器中不再直接读 `IndustryConfig.defaultLoadingPlatformWaitSeconds()`，改为用默认值初始化或在 `serverTick()` 首次加载时从配置初始化（参考 `RefuelingDockBlockEntity:221`）。

### 2.2 火箭装卸平台拆毁掉落、吞物修复与卸载窗口优化
- **文件**：
  - [RocketLoadingPlatformBlock.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/block/RocketLoadingPlatformBlock.java#L94-L102)
  - [RocketLoadingService.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/shuttle/loading/RocketLoadingService.java#L162-L183)
  - [RocketLoadingPlatformBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/RocketLoadingPlatformBlockEntity.java#L71,L376-L387)
- **改法**：
  1. `RocketLoadingPlatformBlock.onRemove` 中，当 `!state.is(newState.getBlock())` 时取 `RocketLoadingPlatformBlockEntity` 并调用 `ItemHelper.dropContents(level, pos, be.cache())`（或遍历 9 格 `Containers.dropItemStack`）。
  2. 重写 `RocketLoadingService.insert(IItemHandler target, ItemStack source)`，直接调用 `ItemHandlerHelper.insertItemStacked(target, source.copy(), false)` 并按返回余量计算实际转入数量，彻底删除手动 extract+grow+reinsert 逻辑。
  3. 卸载窗口改用**无进展空闲超时**（例如可配置 `loadingInactivityTicks`，默认 40–60 tick）：只要缓存有流出或火箭有新搬出物品就重置空闲计时器，避免大保险库未卸完就被 60 tick 硬超时切走；同时设一个安全上限（如 600 tick / 30 秒）防管道堵死时永久滞留。

### 2.3 修复火箭携带氧气罐时自动加油死锁
- **文件**：[NorthstarFuelAdapter.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/shuttle/integration/NorthstarFuelAdapter.java#L111-L131)
- **改法**：在 `freeCapacityFor` 遍历储罐循环中增加前置判断：
  ```java
  if (!current.isEmpty() && canonicalFluid(current.getFluid()) != still) {
      continue;
  }
  ```

### 2.4 真空系统四合一修复（双倍扣氧、密封扫描、传感器红石、机器检测）
- **文件**：
  - [VacuumDamageHandler.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/event/VacuumDamageHandler.java#L47-L86)
  - [VacuumScan.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/vacuum/VacuumScan.java#L114-L136)
  - [VacuumPumpBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/VacuumPumpBlockEntity.java#L236-L245)
  - [VacuumSensorBlock.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/block/VacuumSensorBlock.java#L116-L119)
  - [VacuumApi.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/vacuum/VacuumApi.java#L177-L180)、[PureMinerBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/PureMinerBlockEntity.java#L183)、[TitaniumCentrifugeBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/TitaniumCentrifugeBlockEntity.java#L210)
- **改法**：
  1. `VacuumDamageHandler.onBreathe`：先查 `NorthstarOxygen.getDimension(level).hasOxygen()`；若维度本身无氧（月球/火星/水星），直接返回交给 Northstar 原生氧气系统处理，避免双倍扣氧/双倍窒息（如需支持「在太空的密闭供氧室里再抽真空」，可改为检测 `level.northstar$oxygen().getSealer(eye) != null` 或在 `NorthstarOxygenMixin` 统一接管）。
  2. `VacuumScan`：
     - 定义 `isAirtight(Level, BlockPos, BlockState)`（优先复用 Northstar 气密判断，或要求完整实心碰撞箱 `Block.isShapeFullBlock(state.getCollisionShape(...))` 且非 `AIR_PASSABLE`）；非气密块（火把、营火、栅栏、半砖、敞开门等）继续参与 BFS 并写入 `vacuumCells`，使 `enqueueUpdates` 真正熄灭火把/营火。
     - 当 BFS 因 `size > MAX_SEALED_VOLUME` 提前终止且队列未空时，置 `openToWorld = true`（而非 `tooLarge = true`）。
  3. `VacuumPumpBlockEntity.stackingCapacityAt(level, boundaryPos, fromCavityPos)`：增加校验 `other.intakePos().equals(fromCavityPos)`，杜绝朝外放泵白嫖容量。
  4. `VacuumSensorBlock.getDirectSignal` 改为 `state.getValue(FACING).getOpposite() == direction`；覆写 `onRemove` 在 `POWERED == true` 时对 `pos` 和 `pos.relative(facing)` 调用 `updateNeighborsAt`。
  5. `PureMinerBlockEntity` 与 `TitaniumCentrifugeBlockEntity` 改为调用 `VacuumApi.isVacuumAround(level, worldPosition)`，删除过时的 `isVacuumAtMachine`。

### 2.5 钛离心机持久化、配方缓存与 16-bit 溢出修复
- **文件**：[TitaniumCentrifugeBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/TitaniumCentrifugeBlockEntity.java#L95,L121-L156,L252-L255)、[TitaniumCentrifugeMenu.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/menu/TitaniumCentrifugeMenu.java#L131-L132)
- **改法**：
  1. `outputTank` 改为匿名子类覆写 `onContentsChanged()` 调用 `setChanged(); sendData();`。
  2. `lastRecipe` 改为缓存 `ResourceLocation` 或校验 `level.getRecipeManager().byKey(lastRecipeId)`，兼容 `/reload`。
  3. `TitaniumCentrifugeMenu` 的 `DATA_TANK` 与 `DATA_TANK_CAPACITY` 拆分为高低 16 位各占 2 个 `ContainerData` 槽（`v & 0xFFFF` 与 `(v >>> 16) & 0xFFFF`），支持最高 64000 mB。

### 2.6 自动航线控制器：B 端振荡、拆毁清理与引用计数区块加载
- **文件**：
  - [ShuttleStateMachine.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/shuttle/controller/ShuttleStateMachine.java#L453-L464)
  - [ShuttleControllerBlock.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/block/ShuttleControllerBlock.java#L99-L118)
  - [NorthstarRocketAdapter.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/shuttle/integration/NorthstarRocketAdapter.java#L193-L226)
- **改法**：
  1. `tickPreflight` 中遇到燃料不足或 `!runtime.satisfied` 时，先判断 `!isHomeSide(route.currentEndpoint())`，为真则直接 `manualFail(..., ShuttleError.FUEL_INSUFFICIENT_FOR_RETURN, ...)`，不再错误切回 `REFUELING`。
  2. `ShuttleControllerBlock.onRemove`：若非 `inFlightLike()`，调用 `RefuelingDockRegistry.clearBindingsOfRoute(routeId)`、释放该航线的强制加载票据、`ShuttleRouteSavedData.remove(routeId)`、`ShuttleRocketBackup.clear(routeId)`；若正在飞行，给 route 设一个 `pendingCleanupAfterLanding = true` 标记，待安全落地后再自动清理。
  3. 用 NeoForge `TicketController`（在 `RegisterTicketControllersEvent` 注册 `northstar_planet_addon:shuttle`）替换裸 `level.setChunkForced(...)`，按 `ownerPos`（航线控制器坐标）维护每条航线各自的强加载集合；同时修复 `radiusChunks <= 0` → `radiusChunks < 0`，让 `0` 正确加载 1×1 区块。

### 2.7 工业杂项与 3D 护甲修复
- **3D 护甲**（[ArmorDecoClient.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/client/ArmorDecoClient.java#L101-L120)、[ArmorDecoLayer.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/client/ArmorDecoLayer.java)）：
  - 删除 `layersAttached` 静态守卫，确保 `F3+T` 资源重载后重新挂载。
  - 将 `ArmorDecoLayer` 泛型放宽为 `<T extends LivingEntity, M extends HumanoidModel<T>>`，在 `onAddLayers` 中额外挂到 `EntityType.ARMOR_STAND` 及人形生物渲染器；同时传入 `stack.hasFoil()` 渲染附魔光效。
- **宇宙合金闪避**（[AlloyArmorEvents.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/event/AlloyArmorEvents.java#L146-L160)）：排除 `source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)`。
- **64 格菜单距离 Bug**：将 `PureMinerMenu:204`、`TitaniumCentrifugeMenu:192`、`VacuumPumpMenu:136`、`RocketLoadingPlatformMenu:105`、`RefuelingDockMenu:37`、`ShuttleControllerMenu:37`、`ShuttleControllerService:57,78` 中的 `64.0D * 64.0D` 全部改为 `64.0D`（8 格）。

---

## WP-3：月球模块（`moon`）核心缺陷与生存闭环修复

### 3.1 温泉回血、梦眠祭坛时间与月明珠安全放置
- **[HotSpringSoakHandler.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/world/HotSpringSoakHandler.java#L22-L54)**：将 `EFFECT_DURATION` 改为 `100`，刷新条件改为 `existing == null || existing.getDuration() <= 49`（确保 `duration` 每次都能走过 `50` 触发原版再生 I 回血）。
- **[DreamsleepAltarBlock.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/block/DreamsleepAltarBlock.java#L133-L145)**：将 `fixed >= NIGHT_START || fixed < NIGHT_END` 改为 `&&`。
- **[MoonPearlItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/item/MoonPearlItem.java#L86-L115)**：
  1. 放置 `dreamsleep_alter` 前扫描 7×3×7 区域，禁止覆盖 `destroySpeed < 0`（基岩等）或带 `BlockEntity` 的方块（箱子/机器），不满足时给动作条提示并中止。
  2. `replaceOneWithBrokenPearl` 前判空 `player != null`，为空时仅 `stack.shrink(1)`。

### 3.2 打通 `moon_spirit_elixir` 与去皮月华木的生存获取
- **月灵丹药获取**：
  1. 新建箱子战利品表 `data/northstar_planet_addon/loot_table/chests/moon_sleep_temple.json`（必出或高概率出 `moon_spirit_elixir` 1–2 枚，附带 `mooncake`、`moon_pearl`、`lunar_sapphire` 等月球特色物）。
  2. 扩展 [nbt.mjs](file:///d:/game/mod/NorthstarPlanetAddon/tools/moonsleep/nbt.mjs) 的 `writeStructure` 支持方块实体 `nbt` 字段，并在 [gen.mjs](file:///d:/game/mod/NorthstarPlanetAddon/tools/moonsleep/gen.mjs) 中给主殿内殿与配殿宝箱挂上 `LootTable: "northstar_planet_addon:chests/moon_sleep_temple"`，重新生成 `moon_sleep_temple.nbt`（同时可补充一条 `moon_spirit_elixir` 合成配方或在 `lunar_deer.json` 实体掉落表中保底掉落 1 枚，让单人玩家能吃满 5 次）。
  3. [MoonSpiritElixirItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/item/MoonSpiritElixirItem.java#L130-L169)：`shrink(1)` 前加 `!player.getAbilities().instabuild`；食用成功播放音效、粒子与动作条进度提示 `(+2 生命上限，当前 X/5)`；`onPlayerClone` 复活重挂修饰符后把玩家当前血量补齐到新 `getMaxHealth()`。
- **去皮月华木**：[NMABlocks.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/registry/NMABlocks.java#L45-L71) 将 `MOONLIGHT_WOOD` / `STRIPPED_MOONLIGHT_WOOD` 改为 `RotatedPillarBlock`；为 `MOONLIGHT_LOG` 与 `MOONLIGHT_WOOD` 注册斧头去皮（覆写 `getToolModifiedState` 判断 `ItemAbilities.AXE_STRIP` 并保留 `AXIS`，或使用 `data/neoforge/data_maps/block/strippables.json`）。
- **月华树浮空花**：[moonlight_tree.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/worldgen/configured_feature/moonlight_tree.json#L91-L106) 移除在树叶下方放浮空 `moon_bloom` 的 `attached_to_leaves` 装饰器。

### 3.3 梦眠月鹿（`MoonDeerEntity`）与月球实体/客户端修复
- **[MoonDeerEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/entity/MoonDeerEntity.java)**：
  1. 覆写 `addAdditionalSaveData` / `readAdditionalSaveData`，保存 `Phase`、`MeteorUsed`，并在读取时强制 `setInvisible(false)`、重置 `activeSkill = NONE`，彻底解决重载后永久隐身和阶段重置。
  2. `tickShadow`（L699-706）：将 `target.getLookAngle()` 投影到水平面（`y = 0` 后归一化），用 `Heightmap`/安全空位扫描落地，并在瞬移后留 `10–12 tick` 预警再结算伤害。
  3. `tickMeteor`（L713-736）：预警圈投影到地面 `Y`，上升到顶点后增加下砸阶段，或免疫摔落伤（`causeFallDamage` 返回 `false`）。
  4. 所有服务端 `player.push(...)`（L496, 548, 670, 727 及 `MoonShellCrabEntity:176`）后补充 `player.hurtMarked = true;`。
  5. 和平模式处理：在 `aiStep` 中检测 `level.getDifficulty() == Difficulty.PEACEFUL` 时停止攻击或移除，避免 `Animal` 父类在和平模式继续打人。
  6. 同步 [MoonDeerModel.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/client/model/MoonDeerModel.java#L817-L927) 的动画除数与服务端技能总时长；在 [MoonDeerRenderer.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/moon/client/renderer/MoonDeerRenderer.java#L29-L34) 的 `EyesLayer` 中若 `entity.isInvisible()` 则跳过渲染。
- **其余月球小修**：
  - `MoonDustProjectileEntity` & `MoonlightBoltEntity`：保存/读取 NBT 时调用 `super`。
  - `MoonShellCrabEntity:120`：改为检查 `this.getCombatAnimation() != MoonShellCrabAnimation.IDLE`。
  - `MoonRabbitEntity:195-226`：持久化 `goldenCarrotEatTicks`，修改 `ItemEntity` 数量后调用 `itemEntity.setItem(remaining)`。
  - `MoonDeerAxeItem:34-47`：改为每 `10 tick` 或剩余时长 `<= 25` 才刷新抗性 I（不再每秒发 20 次包）。
  - `NMAClient.onClientSetup:75-78`：`setRenderLayer` 包进 `event.enqueueWork(...)`。

---

## WP-4：水星模块（`mercury`）核心机制与生存闭环修复

### 4.1 反射镜、墨丘利冲刺、分身 UUID 与灼阳鱼王休战
- **[ReflectionMirrorItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/item/ReflectionMirrorItem.java#L44-L47)**：
  - 先用 `level.clip(...)` 算方块遮挡距离，再用 `ProjectileUtil.getEntityHitResult(player, eye, end, box, e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable(), maxDistSqr)` 获取实体命中结果。
- **[MercuriusEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/MercuriusEntity.java#L532-L548)**：
  - `DashGoal.onCastTick` 同时做腰/脚双高度射线（`Y + 0.4` 与 `Y + 1.5`），并对位移包络箱 `getBoundingBox().expandTowards(step)` 内的方块逐个检查是否为 `TUNGSTEN_ANCHOR_PIN`（命中即破防并碎裂锚钉）。
  - `trySteal`（L368-396）增加 `if (!this.stolenItem.isEmpty()) return;`，并在 `resetEncounter()` 中调用吐出/掉落 `stolenItem`。
- **[MercuriusCloneEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/MercuriusCloneEntity.java#L157-L162)**：
  - 将 `owner.onSummonDied(this.ownerId, this.decoy)` 改为 `owner.onSummonDied(this.getUUID(), this.decoy)`；且类实现 `SolarStormImmune`。
- **[BlazingSunfishKingEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/BlazingSunfishKingEntity.java)** & [SunfishEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/entity/SunfishEntity.java)：
  - 在 `SunfishEntity` 增加 `protected boolean respectsSunbath() { return true; }`，由 `BlazingSunfishKingEntity` 覆写返回 `false`，解除白天/果烩休战。
  - 移除 `setPersistenceRequired()`（或改为脱战 3 分钟后允许消失）；暴露期用临时 `AttributeModifier` 真正把 `ARMOR` 归零；放大 `DIVE_HIT_RADIUS` 至 `2.6`–`3.0`。

### 4.2 陨石保护、Boss 速度修饰符、竞技场围栏与雅努斯修复
- **[SolarStormManager.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/world/SolarStormManager.java#L291-L353)**：
  - `carveCrater` 跳过 `existing.getDestroySpeed(level, pos) < 0`、`existing.is(ModTags.Blocks.BOSS_ARENA)`、`existing.getBlock() instanceof BossAltarBlock` 及带 `BlockEntity` 的方块。
  - `damageAroundImpact` 仅作用非创造/非旁观 `LivingEntity`（不炸毁掉落物），且 `push` 后设 `entity.hurtMarked = true;`。
- **[MercuryBossEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/MercuryBossEntity.java)**：
  - 声明 `implements SolarStormImmune`；把暮光减速与 P3 加速改为具名 `AttributeModifier`（`ADD_MULTIPLIED_TOTAL`），禁止直接改写 `baseValue`，并在 `resetEncounter()` 中清除修饰符与重置 `lastPhase`。
  - 所有昼夜判定统一复用 `SunbathManager.isDaytime(level)`（含 `JanusEntity`、`ReflectionMirrorItem`）。
- **[MercuryArenaGuard.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/MercuryArenaGuard.java#L40-L58)**：在拦截传送前加 `if (!boss.isInsideArena(player.position())) return;`。
- **[JanusEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/JanusEntity.java)** & [TemperatureField.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mercury/boss/TemperatureField.java)：
  - `FieldGoal.onWindup` 仅 `if (elapsed == 1)` 播音效；`BurstGoal` 冰刺缩小每根尖刺碰撞箱并用 `Set<UUID>` 去重每轮推击；`readAdditionalSaveData` 补 `entityData.set(DATA_DAY_FORM, this.dayForm)`；`switchForm` 时中断进行中的技能。
  - 反逃课：在 `checkTemperatureExpose()` 中，若破防由原版冰/岩浆/营火触发，破防瞬间将其融化/熄灭，或限制仅 `LIQUID_OXYGEN_FROST` / 点燃态 `TUNGSTEN_HEATER_PLATE` / `northstar:liquid_oxygen` 可提供完整 15 秒破防并附带 25 秒同源内置冷却。
- **道具性能与细节**：
  - `TungstenAnchorPinItem`：将 40,817 格 `betweenClosedStream` 改为按区块 `SavedData` 或扫描已加载 `ChunkSection`（先查 `section.maybeHas(s -> s.is(PIN))`，空段直接跳过，耗时下降 99%）。
  - `TungstenHeaterPlateBlock`：点燃时消耗火焰弹或扣打火石 1 耐久；方块注册补 `.lightLevel(s -> s.getValue(LIT) ? 13 : 0)`。
  - `MercuryBossEvents`：把 `kingSpawnedThisStorm` 挪进 `SolarStormData`（不再用静态字段），生成前校验 `canSeeSky` 与完整碰撞箱无阻挡。

### 4.3 水星 Boss 生存可达性与掉落物下游（需先拍板方案）
- **竞技场获取**：将 `MercuryArenaBuilder` 生成的晨昏线竞技场 / 双面神殿导出为 `.nbt` 结构接入 `worldgen/structure`（绑定 `#northstar:mercury_biomes`），或提供可合成的「竞技场信标/祭坛」；同时把 `mercurius_altar` / `janus_altar` 改为不可破坏（或掉落保留 `CooldownUntil`）。
- **解开 `janus_inscription` 循环死锁**：在 `loot_table/entities/mercurius.json` 或双面神殿宝箱中加入 `janus_inscription`，并评估是否把 `messenger_bell` / `janus_key` 中跨星球的 `sulfur_crystal` 替换为水星本土材料。
- **给 4 件 Boss 掉落物接上下游**：为 `caduceus_core`、`messenger_feather`、`janus_mask`、`corona_scale` 设计至少 2–3 件实用装备/饰品/终局合成（如接入宇宙合金或水星专属饰品/工具）。

---

## WP-5：火星模块（`mars`）修复与体验优化

### 5.1 群系注入跨存档重置 & 沙尘暴命令/客户端状态
- **[MarsBiomeInjector.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/world/MarsBiomeInjector.java#L197,L246-L249)**：监听 `ServerStoppedEvent` 重置 `injectionAttempted = false; injectionFailed = false;`（或用 `Collections.newSetFromMap(new WeakHashMap<>())` 记录已注入的 `BiomeSource`）。
- **[ModCommands.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/command/ModCommands.java#L35,L39)**：直接注册 `event.getDispatcher().register(sandstorm());` 修复 `/sandstorm sandstorm` 重复前缀。
- **[ClientSandstormState.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/client/ClientSandstormState.java#L40-L44)**：监听 `ClientPlayerNetworkEvent.LoggingOut` 清空 `active = false`，且 `remainingTicks` 归零时同步置 `active = false`。
- **[SandstormFogHandler.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/client/SandstormFogHandler.java#L68-L75)** & **[SandstormClientEffects.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/client/SandstormClientEffects.java#L60-L123)**：
  - 仅在 `event.getCamera().getFluidInCamera() == FogType.NONE` 且玩家无失明/黑暗效果时调整雾距；室内（`!level.canSeeSky(eyePos)`）屏蔽沙尘暴粒子与偏红滤镜；允许 `molten_core_helmet` 同等免疫沙尘暴视野遮挡。

### 5.2 阿瑞斯（`AresEntity`）5 项战斗与存档 Bug 修复
- **[AresEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/entity/AresEntity.java)**：
  1. **P2→P1 浮空软锁**（L688-751）：禁止阶段倒退（单调递增 `newPhase = Math.max(this.phase, computedPhase)`），或在回退 P1 时清理 `hovering = false; setNoGravity(false);` 并终止 Boss 沙尘暴。
  2. **狂暴近战 +50% 被无敌帧吞掉**（L1607-1636）：合并为单次 `target.hurt(source, baseDamage * (isEnraged() ? 1.5F : 1.0F))`，不要先调 `super.doHurtTarget` 再补第二次 `hurt`。
  3. **狂暴 60% 减伤死代码**（L1675-1684）：拆开 `OVERHEAT_TEMPERATURE` 与 `SHIELD_TEMPERATURE` 阈值，或在护盾未生效/被压制期间单独判断 `isEnraged()`。
  4. **`AresMeleeGoal` 虚弱期/P3 仍走动挥拳**（L331-396）：在 `canUse()` 与 `canContinueToUse()` 中增加 `vulnerabilityTicks <= 0 && !hovering && phase != 3`。
  5. **持久化**：将 `domainCenter` 写入/读出 NBT；`readAdditionalSaveData` 当 `phase == 3` 时重新应用 `BROKEN_ARMOR` 修饰符。同步在 [DemonMothEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/entity/DemonMothEntity.java#L250) 持久化 `summoned` 布尔值。

### 5.3 火星装备、冷却器与性能小修
- **[ArmorEvents.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/event/ArmorEvents.java#L60-L70)**：通过玩家 `AttachmentType<Boolean>` 记录「是否由熔核头盔施加了夜视」，仅在脱下头盔且该标记为 `true` 时移除 `NIGHT_VISION`，绝不误删其他来源夜视。
- **[PortableCoolerItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/item/PortableCoolerItem.java#L96,L300)**：换弹时若非创造模式，扣除满罐后返还 1 个空 `COOLANT_TANK` 给玩家。
- **[MoltenCoreSwordItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/item/MoltenCoreSwordItem.java#L102)** & **[StarcoreCannonItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/item/StarcoreCannonItem.java#L101)**：扣耐久改传 `LivingEntity.getSlotForHand(hand)`。
- **[KineticMachines.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/mars/world/KineticMachines.java#L41-L52)**：改为遍历范围内已加载区块的 `LevelChunk#getBlockEntities()`，替代 `25³ = 15,625` 次 `getBlockEntity` 扫描。

---

## WP-6：金星模块（`venus`）核心修复、Boss 战修复与生存闭环

### 6.1 刷怪规则、生物持久性、掉落与性能雷
- **[VenusModule.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/VenusModule.java#L75-L76)**：监听 `RegisterSpawnPlacementsEvent`，为 `acid_jelly`、`cloud_ray`、`mushroom_moth`、`thunder_chick` 注册 `NO_RESTRICTIONS`，为 `spore_walker`、`frost_stalker`、`lava_worm` 注册 `ON_GROUND`；统一 `mushroom_moth` 在 `ModEntities` 与 `fungal_forest.json` 中的 `MobCategory`。
- **移除常规怪持久性**：删除 `SporeWalkerEntity:22`、`MushroomMothEntity:21`、`FrostStalkerEntity:22`、`ThunderChickEntity:33`、`LavaWormEntity:22` 构造器中的 `this.setPersistenceRequired();`。
- **补全缺失生物生成与掉落**：
  - 在 `cloud_archipelago.json` / `metal_frost_highlands.json` 加入 `thunder_chick` 自然刷怪权重（解锁 `thunder_feather` 整条线）。
  - 新建 `loot_table/entities/acid_jelly.json`（掉 `acid_sac`）与 `loot_table/entities/cloud_ray.json`（掉 `cloud_sail_membrane`）。
  - `LavaWormEntity:40` 禁止直接 `y - 1` 埋进方块/虚空；`CloudHarborFeature:132-136` 生成 `BrassDeaconEntity` 后调用 `equipPressureHammer()`；`ThunderChickEntity:55-69` 跳过创造/旁观玩家并改用 `damageSources().lightningBolt()`。
- **[CloudChartItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/CloudChartItem.java#L24-L67)**：将 `1,081,665` 格同步循环替换为遍历范围内已加载区块的 `LevelChunk#getBlockEntities()` 统计箱子/木桶，并加 `player.getCooldowns().addCooldown(this, 80)`。

### 6.2 修复全部损坏的金星武器、工具与护甲模块
- **[ThunderCrossbowItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/ThunderCrossbowItem.java#L40-L90)**：`getUseDuration` 返回 `72000`；`releaseUsing` 使用 `ProjectileUtil.getEntityHitResult` 做实体射线（或发射真实雷箭实体）并加冷却与音效。
- **[CloudHookItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/CloudHookItem.java#L40-L62)**：实体判定改用 `ProjectileUtil.getEntityHitResult`；拉动玩家自身后补 `player.hurtMarked = true;` 并减免当次坠落伤。
- **[PlayerEvents.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/event/PlayerEvents.java)**：
  - 二段跳（L59-73）补 `player.hurtMarked = true; player.fallDistance = 0.0F;`。
  - `ACID_COATING`（L87-90）不要每 tick 减 1 腐蚀（-20/s），改为在增加腐蚀处乘 `0.4F`（兑现 `-60%` 文案）。
  - `tickCloudVoid`（L147-157）重做为「穿云下潜 / 未备弹回」机制（详见 WP-6.4）：跳过创造/旁观玩家；未满足下潜条件时弹回最近安全 `cloud_stone` 平台（清零 `fallDistance` 与 Y 速度 + `hurtMarked = true` + 5 秒缓降）并提示需击败云鲸与耐压保护；已满足条件则平滑下潜传送至 `northstar:venus`。
- **[CombatEvents.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/event/CombatEvents.java)**：接入 `ModItems.HEAT_SINK` 检查，受 `DamageTypeTags.IS_FIRE` 伤害时 `multiplier *= 0.75F`。
- **[FungusShearsItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/FungusShearsItem.java#L49-L60)**：移植成功后调用 `level.removeBlock(pos, false)` 堵住刷方块；在 `data/northstar_planet_addon/tags/block/fungus.json` 填入菌类方块与作物 ID。
- **[PressureDrillItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/PressureDrillItem.java#L44-L92)**：将右键瞬挖重构为 `BlockEvent.BreakEvent` 监听（左键挖完中心块后连锁破坏同平面 3×3 范围内匹配工具且硬度相近的可破坏方块，校验 `player.mayInteract`）。
- **[SulfurBackpackItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/SulfurBackpackItem.java#L68-L70)** & **[SulfurFlamethrowerItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/SulfurFlamethrowerItem.java#L81-L92)**：背包默认分支返回 `super.use(level, player, hand)` 允许右键穿戴；喷火器把 `consume` 移到 `!level.isClientSide` 之后、补 `stack.hurtAndBreak`、补视线检测并瞄准 `target.getBoundingBox().getCenter()`。
- **[ThrownAcidSpear.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/entity/ThrownAcidSpear.java#L70,L89-L95)** & **[AcidicSpearItem.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/item/AcidicSpearItem.java#L151)**：投掷伤害改用 `ModDamageSources.acid(level(), owner)` 避开 `BALLISTIC` 减伤；创造模式不缩减也不掉落矛。

### 6.3 金星三 Boss 共用管线与单 Boss 修复
- **[AbstractBossEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/entity/boss/AbstractBossEntity.java)** & **[BossDamagePipeline.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/combat/BossDamagePipeline.java)**：
  1. **消除双重护甲减伤**：将 `BossDamagePipeline` 的通用 20% 减伤与原版护甲解耦（Boss 属性 `ARMOR` 设为 `0` 全部交由管线控制，或把管线挪至 `LivingDamageEvent.Pre` 护甲后执行）。
  2. **修复近战弱点命中坐标**：在 `hitPosition()` 中，若 `source.getDirectEntity() instanceof Player p`（近战），用 `p.getEyePosition()` 沿 `p.getLookAngle()` 与 `boss.getBoundingBox()` 求交点作为命中点，而非返回 `p.position()`（脚底）。
  3. **NBT 持久化**：保存 `BaseMaxHealth`、`LastPhase`，加载后不再重复叠加多人血量倍率，也不重放已过的阶段切换。
  4. **客户端 HUD 同步**：`isOverloaded()` 与 `isWindowOpen()` 改为在客户端读取 `entityData.get(DATA_OVERLOAD) > 0` / `DATA_WINDOW > 0`；覆写 `remove()` 清理 `bossEvent`。
- **[HephaestusEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/entity/boss/HephaestusEntity.java)**：
  1. 把 P2 四个蒸汽口偏移 `VENTS` 从 `±3` 外扩至 `±7`（位于 `11×9.9` 碰撞箱外部，玩家可真正放置方块封口）。
  2. 删除覆写 `isOverloaded()`（改名为 `isP3OverloadBurst()`），恢复父类弱点过载加成。
  3. 每次近战后翻转 `meleeLeft = !meleeLeft`；`damagePlates()` 中去掉单甲 `break`；将 `DATA_PLATE_MASK` / `DATA_OVERLOADED` 持久化到 NBT；将 `HephaestusPlateLayer` 隐藏骨骼逻辑移到 `HephaestusRenderer#preRender()`；`acquireDemoTarget` 排除创造/旁观玩家；关闭或删除 `HephaestusAnimDiagnostics` 生产刷屏日志。
- **[AphroditeEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/entity/boss/AphroditeEntity.java)**：
  1. `acidNeedles()` 改为分 tick 发射真实弹体（或间隔 10 tick 命中 3 次并检查距离与视线）。
  2. `onPlateBroken()` 粒子坐标除以 `16.0D`（Blockbench 像素→方块单位）。
  3. P3 放大 2 倍时同步按 `2.0D` 缩放弱点坐标；所有酸液伤害（及 `CorrosionMobEffect`）改走 `ModDamageSources.acid(...)`。
  4. 持久化 `cocooned`/`cocoonHealth`/`acidBaseY`/`acidLevel`/`enrageTicks`，进 P3 强制清 `DATA_COCOONED`；P3 狂暴前增加 60s/30s/10s 动作条倒计时警告；按注释兑现首次击杀 100% 掉 `PHOSPHOROS_CORE`。
- **[NepheleEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/entity/boss/NepheleEntity.java)**：
  - `cloudBomb()` 在蓄力开始时锁定目标点并渲染预警；`dive()` 改为分段推进 + 碰撞检测防穿墙/出界；给 `NepheleEntity` 与 `AphroditeEntity` 的召唤小怪加上场数上限与 `summoned` 免掉落标记。

### 6.4 金星「先云海、后地表」二层架构、穿云下潜、酸雨季风与世界生成修正
- **核心设计：初到金星先落云海（`venus_clouds`），击败云鲸后再下潜金星地表（`northstar:venus`）**：
  1. **首次抵达拦截与安全着陆台（防掉虚空 + 防困死）**：
     - 保留 `northstar:venus` 作为 Northstar 星图与自动航线的基准维度（避免破坏 `industry` 航线与北极星起飞契约）。
     - 当玩家乘火箭首次进入 `northstar:venus`（且尚未解锁地表下潜权限——例如未持有「击败涅斐勒」进度的持久化标记或未装备 100 atm 耐压保护）时，在高空大气层（如 `Y >= 260`）触发「金星浓密云海截留」，将玩家/着陆体引导至 `northstar_planet_addon:venus_clouds` 对应 `(X, Z)` 安全着陆。
     - **着陆安全保底（必须实现）**：任何着陆/传送进入 `venus_clouds` 前，先在落点半径 48 格内搜索已有 `cloud_stone` 岛面；若未找到，**强制在 `(X, 180, Z)` 生成一座 9×9 `cloud_stone` 云港着陆台**（含围栏与标记灯），彻底杜绝火箭/玩家坠入虚空。
     - **返航不卡死保底（必须核验）**：检查 Northstar 0.6.5 是否允许从非 `northstar:*` 维度起飞火箭；若不允许，二选一：① 通过 Mixin 将 `venus_clouds` 登记为与 `northstar:venus` 同级的合法起飞/重力维度；② 提供「云海升空信标 / 高空跃迁」将玩家/火箭送回 `northstar:venus_orbit`（轨道）或允许原路撤离。
  2. **云海 ↔ 地表双向通道（结合重做后的 `tickCloudVoid`）**：
     - **向下穿云（`venus_clouds` → `northstar:venus`）**：当生存玩家在 `venus_clouds` 下降至 `Y < CLOUD_VOID_Y`（默认 64）：
       - **未解锁/无 100 atm 耐压保护**：受一次可控酸压警报伤害，给予 5 秒缓降并弹回最近安全 `cloud_stone` 岛面（清零 `fallDistance` 和速度 + `hurtMarked = true`），动作条提示「下方气压 100 atm，请先击败云鲸并穿戴耐压护甲后再下潜」。
       - **已击败涅斐勒且具备耐压保护**：平滑传送至 `northstar:venus` 对应 `(X, 250, Z)` 并给予缓降（持续至安全落地），正式踏上金星地表！解锁后，玩家后续乘火箭去 `northstar:venus` 也可自由直降地表矿区。
     - **向上返航（`northstar:venus` → `venus_clouds`）**：在 `northstar:venus` 飞升至 `Y >= 310` 或右键使用可合成的「气囊升空信标（消耗云海材料）」时，安全传回 `venus_clouds` 的对应安全云石岛面。
  3. **两层维度内容与材料链清晰分工（防前期缺钨卡关）**：
     - **上层 · 云海层（`venus_clouds`，前期，30°C）**：承载 `cloud_archipelago`、`fungal_forest`、`metal_frost_highlands`；承载云港、坠毁飞艇、瞭望塔、菌圃与 **Boss 1 涅斐勒**。**核查全部前期配方**（云行者套、`whale_bone_horn`、云钩、雷羽弩等），确保它们 100% 只需云海材料与箱子残片，**不依赖金星地表钨矿**。
     - **下层 · 金星地表（`northstar:venus`，中后期，430°C / 100 atm）**：承载北极星原生钨矿与硫酸、熔岩管城、酸泵站、启明星祭坛与 **Boss 2 赫菲斯托斯**、**Boss 3 阿佛洛狄忒**（将 `lava_tube_city`、`acid_pump_station`、`phosphoros_altar` 从云海挪至或挂入 `#northstar:venus_biomes` / `northstar:venus` 地表生成；`lava_tube_galleries` 与 `acid_flats` 若保留在云海则改为云海底层特色群系而非复制全部 7 种结构）。
- **打破 `whale_bone_horn` 死锁**：将 `recipe/whale_bone_horn.json` 中的 `whale_bone` 替换为 `cloud_sail_membrane` + `pre_civilization_alloy`（或在 `chests/cloud_harbor.json` 加入 `whale_bone`），保证玩家在云海层就能正常召唤涅斐勒。
- **作物与掉落闭环**：将 `giant_fungus_spore`、`acid_vegetable_seeds`、`cloud_algae_spore` 分别加入 `chests/{fungal_nursery,acid_pump_station,cloud_harbor}.json`；为 3 张作物方块掉落表加上 `age == 3` 条件（未成熟仅掉 1 种子，成熟掉产物 + 1–2 种子）；让 `phosphoros_core` 成为 `phosphoros_*` 终局护甲配方材料。
- **酸雨与硫磺季风天气系统**：参照 `mars/world/Sandstorm.java` 建立独立的金星 `AcidMonsoonManager`（`SavedData` + 客户端同步包），替代始终返回 `false` 的 `level.isRainingAt()`，与气压计/HUD 倒计时真正联动。
- **世界生成修正**：
  - 将 `CloudIslandFeature` 最大半径钳制在 `<= 15`，`LavaTubeCityFeature` 钳制在 `<= 15`（或迁移为标准 `worldgen/structure` NBT）。
  - 拆分金星各群系各自专属结构，不再 4 群系全复制同一套 7 个结构；把 `cloud_island` 提前到蘑菇放置之前生成。
  - 清理 `worldgen/noise_settings/venus_clouds.json` 中的主世界沼泽/恶地地表规则，改为金星群系专属地表规则；给 `ObservationTowerFeature` 开门与梯子，限制 `RuinPalette.detail()` 不乱插建筑内部。

---

## WP-7：UI、JEI / Ponder、本地化与统一成就树收口

### 7.1 工业 GUI / JEI / Ponder 修复
- **[RefuelingDockScreen.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/client/screen/RefuelingDockScreen.java#L51-L55,L124-L174)**：覆写 `keyPressed` 当 `aliasBox.isFocused()` 且非 `ESC` 时消费按键（阻止按 `E` 关界面）；整体下移 `alias_hint`/`aliasBox`/底部按钮 14px 消除重叠。
- **[ShuttleControllerScreen.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/client/screen/ShuttleControllerScreen.java#L88-L98,L528-L531)** & **[ShuttleControllerBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/ShuttleControllerBlockEntity.java#L154)**：用 `modeLabel(MODE_ROCKET)` 构造按钮、按 `enabled` 动态切换启停文案、本地化 `launchStatusName`、改用 `BuiltInRegistries.FLUID.getKey(runtime.fuel).toString()`。
- **[TitaniumCentrifugeBlockEntity.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/blockentity/TitaniumCentrifugeBlockEntity.java#L274-L277)** & **[VacuumPumpMenu.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/industry/menu/VacuumPumpMenu.java#L51-L57)**：客户端同样查 `RecipeManager` 防止 Shift-Click 闪回；`VacuumPumpMenu` 加 `!level.isClientSide()` 读同步 `values[]`。
- **JEI / Ponder / 渲染**：
  - `MinerOutputCategory:90-114` 行距由 `22` 调大到 `28` 防文字压槽位；`CentrifugingCategory` 按 `recipe.inputCount()` 显示数量；`IndustryJeiPlugin` 注册 `registerGuiHandlers` 进度条点击区域。
  - `IndustryPonderTags` 与 `VacuumPumpPonderScene` 补注册 `ModItems.VACUUM_SENSOR`；修正 Ponder 右键打开 UI 步骤手势为空手。
  - 为 7 台工业方块实体实现 Create `IHaveGoggleInformation`；修复 `VacuumPumpScreen` 底边裁切、`VacuumPumpRenderer` 关机仍转、`TitaniumCentrifugeScreen` 文本溢出与缺少储罐/真空灯悬停提示；允许 `UiMachine.rotateHorizontally` 处理朝向 `UP`/`DOWN` 的机器。
  - 调整 `PhosphorosHud` 坐标避开 `SandstormHud`（如移至右上角或下方）。

### 7.2 本地化补齐与物品 Tooltip 补全
- 在 `en_us.json` 与 `zh_cn.json` 补齐所有缺失键：`fluid.northstar_planet_addon.lunar_extract`、5 个金星群系键、`sulfur_backpack` 相关 5 键、`entity.northstar_planet_addon.{acidic_spear,moon_dust_projectile,moonlight_bolt}`，并修正 `message.northstar_planet_addon.barometer`（去掉已删气压读数）与 `advancement.northstar_planet_addon.acid_industry.description`（去掉已删高压熔炉描述）。
- 将 `IndustryCommands.java`、`CloudChartItem.java`、`PhosphorosHud.java`、`AbstractBossEntity.java:606`、`PhosphorosCommands.java` 的硬编码文本全部改为 `Component.translatable(...)`。
- 为月球、水星全部核心道具与宇宙合金工具补充 `appendHoverText` 提示（月兔金胡萝卜交易、月明珠用法、月灵丹药 `X/5` 与石坛机制、月鹿斧被动、钨锚钉/加热板/冷却弹/反射镜用法、宇宙合金工具重力吸附）。

### 7.3 重构统一成就树
- 将 `advancement/root.json` 改名为全模组总根（如「星海开拓 / Northstar Planet Addon」，不再用 `northstar:tungsten_ingot` 作为总前置），下挂 5 条分支：
  - **月球**：挂入 `lunar_deer_defeated` 消除黑底孤立页签 + 补月林 / 月眠神殿 / 月灵丹药。
  - **水星**：干涸海床 / 太阳风暴 / 灼阳鱼王 + `mercurius` / `janus`。
  - **火星**：抵达火星 / 沙尘暴 / 击杀阿瑞斯 / 熔核套。
  - **金星（按「先云海、后地表」重排顺序）**：`cloud_harbor`（初抵云海）→ `fungal_harvest` / `frost_highlands`（修正维度为 `venus_clouds`）→ `nephele`（击败云鲸解锁下潜）→ `arrival`（穿云降落金星地表并采钨）→ `lava_tube_city` / `acid_industry`（去掉高压熔炉旧文案）→ `hephaestus` → `aphrodite` → `phosphoros`。
  - **工业**：自动航线 / 真空泵 / 钛离心机 / 纯净集矿器 / 宇宙合金。

---

## WP-8：工程清理、缓存安全、测试补齐与文档同步

1. **删除死代码**：移除 `TwoPartMachineBlock`、`MachineOwner`、`MachineRelayBlockEntity`、`ModBlockEntities.MACHINE_RELAY`（确认无旧档依赖）、`IndustryCommonSetup` 中继能力注册、`PureMinerBlockEntity`/`TitaniumCentrifugeBlockEntity` 的 `relayedSpeed` 与 2 格 `getRenderBoundingBox`、`LocalVacuumIndex.coveredByOther`、`RocketLoadingService.vaultStorages`、`AresEntity` 未使用常量、`PhosphorosCropBlock.rollHarvest`。
2. **修复小工程瑕疵**：
   - `VacuumSensorBlockEntity:145-171` 移除无消费者每 10 tick BFS（或接入护目镜信息后降频）。
   - `CentrifugingRecipe:37,42` 的 `Codec.INT` 改为 `ExtraCodecs.POSITIVE_INT`。
   - `venus/registry/ModArmorMaterials.java:68` 将注册路径 `"northstar_planet_addon"` 修正为 `"phosphoros"`（同步核对贴图路径）。
   - 合并 `moon.mixin` 与 `mercury.mixin` 重复的 `BiomeSourceMixin` / `MultiNoiseBiomeSourceMixin`。
   - 客户端缓存加固：`ShuttleStatusCache`、`ShuttleBindOptionsCache`、`RocketLoadingPlatformStatusCache` 改按 `GlobalPos`（维度+坐标）键控并在 `ClientPlayerNetworkEvent.LoggingOut` 清空；`GeckoSelfLoad` 注册 `RegisterClientReloadListenersEvent` 在重载时清空缓存；`TechVfxManager` 在切换维度时清空活跃特效。
3. **补齐自动化测试与文档**：
   - `build.gradle` 接入 JUnit 5 并移除 `failOnNoDiscoveredTests = false`，为 `MinerPools`、`VacuumPumpBlockEntity.capacityForSpeed`、`ShuttleRouteData` NBT 往返补单元测试。
   - 在 [NorthstarPlanetAddonGameTests.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/NorthstarPlanetAddonGameTests.java) 增加 GameTest：
     - `dreamsleepAlterStructureLoads`（验证旧 modid 修复）
     - `northstarRocketReflectionAvailable`（断言 `NorthstarRocketAdapter.launchSupportAvailable()`）
     - `fuelAdapterSkipsOxygenTank`（验证带氧气罐火箭不会加油死锁）
     - `vacuumPumpAndSensorRedstone`（验证火把熄灭、露天判定、传感器红石方向）
     - `loadingPlatformDropsCacheOnBreak`（验证拆毁不吞物）
     - `centrifugeFluidDrainPersists`（验证抽液持久化）
     - `venusCloudLandingPadSafety`（验证云海无岛区域落点能自动生成 9×9 云石着陆台且下潜/返航判定正确）
   - 同步更新 `README.md` 与 `neoforge.mods.toml` 注释（补工业模块与水星三 Boss，删已移除的金星气压机器旧描述）。
