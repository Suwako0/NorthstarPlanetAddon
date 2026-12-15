# 金星 Boss 战斗重构 & 轨道发射系统 —— 可执行技术改造方案

> **适用工程**：`NorthstarPlanetAddon`（MC 1.21.1 / NeoForge 21.1.x / Create 6.0 / Northstar Redux 0.6.5 / GeckoLib 4.7+）  
> **文档性质**：面向后续编码会话的**自包含执行规格书**。新会话阅读本文件后，可直接按第 1～6 节逐步实现代码、配方、资源与测试。  
> **配套美术设定与三视图**：
> - `docs/previews/aphrodite_p1_turnaround.png`（P1 蚀金星冕）
> - `docs/previews/aphrodite_p2_turnaround.png`（P2 反应釜涨潮）
> - `docs/previews/aphrodite_p3_turnaround.png`（P3 启明羽化星环）
> - `docs/previews/orbital_silo_ref.png`（1×1×1 轨道发射井基座核心）
> - `docs/ORBITAL-PAYLOAD-ART-PROMPTS.md`（穿甲巨桩、照明弹等载荷体素美术提示词包）

---

## 0. 硬性设计约束（必须严格遵守，禁止擅自加戏）

1. **彻底废除金星旧护甲板与弱点过载体系**：金星三 Boss（`nephele`、`hephaestus`、`aphrodite`）护甲板数全部改为 `0`，删除非窗口期 5% 刮痧与 15~20 秒自动定时开窗。
2. **绝不破坏水星 / 月球 / 火星既有机制**：`AbstractBossEntity` 的 `expose()`、`stun()`、`usesArmorPlates()` 契约保持兼容，确保水星三 Boss（`mercurius`、`janus`、`blazing_sunfish_king`）行为与 `mercuryBossesHaveNoArmorPlates` 等既有 GameTest 全数通过。
3. **本期实装 2 种差异化轨道载荷（共用分槽架构，方便后续扩展）**：
   - **① 轨道穿甲弹头（`orbital_piercer_rod`）**：高门槛 Create 机械合成，**每次合成产出 1 枚**；**唯一**能打断金星 Boss 回血并立起 9 格掩体柱的破甲重弹；
   - **② 轨道照明弹（`orbital_flare_pod`）**：中低门槛战术支援弹，**高空开伞部署**，大范围强照明并给周围敌对生物挂发光标记（`Glowing`），**不可**打断 Boss 回血也不提供掩体；
   - `OrbitalStockSavedData` 与定位信标按 `Map<ResourceLocation, Integer>` 分弹种存储与切换，后续扩展其他载荷零返工。
4. **穿甲巨桩无附加能力，仅作打断 + 9 格巨型实体掩体**：禁止给穿甲巨桩添加引力场、减速场、范围增伤光环等额外效果。弹头落地钉住后以 **9 格高、底座展开 3.8 格宽的天基巨桩** 形态充当实体掩体，用于抵挡 Boss 专属全向大招，扛完大招后自上而下崩碎退场。
5. **1×1×1 核心发射基座 + 3×3×3 空心井壁结构校验（无多方块占位实体）**：只新增 **1 台**机器方块 `orbital_silo`（1×1×1），置于玩家用现有工业方块搭建的 **3×3×3 空心发射井底部正中**，允许建在**任意维度**，井口上方必须满足**露天条件**（`level.canSeeSky(pos.above(3))`，支持配合 Create 机械井盖开关）；提供 Create 应力 + 弹头后将弹头发射进主世界全局 `SavedData` 轨道库，**彻底消除跨维度区块未加载问题**。
6. **禁止破坏地形方块**：弹头穿顶坠落、撞击冲击波、掩体柱解体、Boss 全向大招均**不得破坏任何世界方块**。

---

## 1. 工业线新增：轨道发射系统（`industry` 模块）

### 1.1 注册项总览（统一命名空间 `northstar_planet_addon`）

| 类别 | 注册名 | 中文名 | 归属注册表 |
|---|---|---|---|
| 方块 / 方块实体 | `orbital_silo` | 轨道发射井 | `industry/registry/ModBlocks` + `ModBlockEntities` |
| 物品（方块） | `orbital_silo` | 轨道发射井 | `industry/registry/ModItems` + `ModTabs` |
| 物品（消耗品） | `orbital_piercer_rod` | 轨道穿甲弹头 | `industry/registry/ModItems` + `ModTabs` |
| 物品（消耗品） | `orbital_flare_pod` | 轨道照明弹 | `industry/registry/ModItems` + `ModTabs` |
| 物品（工具） | `orbital_designator` | 轨道定位信标 | `industry/registry/ModItems` + `ModTabs` |
| 实体 | `orbital_piercer` | 轨道穿甲柱 | 新增 `industry/registry/ModEntities`（在 `IndustryModule.init` 注册） |
| 实体 | `orbital_flare` | 轨道照明弹 | `industry/registry/ModEntities` |

### 1.2 全局轨道库存：`OrbitalStockSavedData`
- **包路径**：`com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData`
- **存储位置**：挂载于 `server.overworld().getDataStorage()`（文件键 `northstar_planet_addon_orbital_stock`），与 `ShuttleRouteSavedData` 一致，全服常驻、跨维度随时读写、存档持久化。
- **数据结构（分弹种存储）**：
  - `Map<ResourceLocation, Integer> stockByPayload`（按载荷注册名分槽计数，单弹种上限默认 `64`，可通过 `IndustryConfig` 配置；本期支持 `northstar_planet_addon:orbital_piercer_rod` 与 `northstar_planet_addon:orbital_flare_pod`）
  - 静态方法：
    - `static OrbitalStockSavedData get(MinecraftServer server)`
    - `int getCount(ResourceLocation payloadId)` / `int getMaxCapacity()`
    - `boolean tryDeposit(ResourceLocation payloadId, int amount)`（未满时累加并 `setDirty()`）
    - `boolean tryConsume(ResourceLocation payloadId, int amount)`（余量 ≥ 1 时扣减并 `setDirty()`）
    - `Map<ResourceLocation, Integer> snapshot()`（供护目镜与信标切弹展示）

### 1.3 轨道发射井：`OrbitalSiloBlock` & `OrbitalSiloBlockEntity`（路线 B：1×1×1 核心 + 3×3×3 结构校验）
- **包路径**：`industry/block/OrbitalSiloBlock.java`、`industry/blockentity/OrbitalSiloBlockEntity.java`
- **外形与动力学（零多方块占位实体）**：
  - 核心机器本身为 **1×1×1 单体方块**（贴图/造型对齐 `docs/previews/orbital_silo_ref.png`），继承 Create `KineticBlock` / 实现 `IRotate`（参考 `PureMinerBlock` / `TitaniumCentrifugeBlock` 写法），**底部与四侧可接传动轴/齿轮**（顶面为发射口）。
  - 应力登记于 `IndustryCommonSetup#onCommonSetup`：`BlockStressValues.IMPACTS.register(ModBlocks.ORBITAL_SILO.get(), () -> IndustryConfig.orbitalSiloStressImpact())`（默认 `8.0` SU/RPM）。
  - 物品能力登记于 `IndustryCommonSetup#onRegisterCapabilities`：暴露 1 格 `IItemHandler`（只接收标签 `#northstar_planet_addon:orbital_payloads` 内的载荷物品，本期包含 `orbital_piercer_rod` 与 `orbital_flare_pod`；外部管道不能抽出已入井的弹头；玩家手持载荷右键也可手动塞入）。
- **3×3×3 发射井结构校验（原版信标式低开销扫描，每 20 tick 校验一次并缓存结果）**：
  - 以 `orbital_silo` 坐标 `(0, 0, 0)` 为基准：
    1. **`y = 0`（基座层）**：周围 8 格（`dx ∈ [-1,1], dz ∈ [-1,1]` 且非 `(0,0)`）须全部属于方块标签 `#northstar_planet_addon:silo_casing`；
    2. **`y = +1` 与 `y = +2`（两层空心井壁）**：外圈 8 格须属于 `#northstar_planet_addon:silo_casing`，**中央 1×1 井道 `(0, +1, 0)` 与 `(0, +2, 0)` 必须为空气（`isAir()`）**；
    3. **`y ≥ +3`（井口露天）**：`level.canSeeSky(worldPosition.above(3))` 必须为 `true`（**任意维度均可**；且天然兼容玩家在井口 `y = +3` 处用 Create 机械活塞/轴承搭建可开合防爆井盖！）。
  - `#northstar_planet_addon:silo_casing` 标签默认收录：`create:brass_casing`、`create:industrial_iron_block`、`northstar:titanium_block`、`northstar:tungsten_block`、`minecraft:iron_block`、`minecraft:deepslate_tiles` 等常见工业金属/建材方块（兼容缺失依赖时 `required: false`）。
- **工作前置条件（按优先级检查，供护目镜 `IHaveGoggleInformation` 清晰显示）**：
  1. `NO_POWER`：`|getSpeed()| < 64.0F`（最低 64 RPM）；
  2. `INCOMPLETE_STRUCTURE`：3×3×3 井壁不完整或中央 2 格井道被阻挡；
  3. `SKY_BLOCKED`：`!level.canSeeSky(worldPosition.above(3))`（井口未露天）；
  4. `STOCK_FULL`：`OrbitalStockSavedData.get(server).getCount(payloadId) >= maxCapacity`；
  5. `IDLE`：内部弹头槽为空；
  6. `LAUNCHING`：满足全部条件，推进发射计时 `launchTicks`（总时长 **40 tick = 2.0s**）。
- **井内巨型导弹 BER 升空演出（`OrbitalSiloRenderer`）**：
  - 覆写 `getRenderBoundingBox` 向上外扩至少 18 格（避免抬头/升空途中视锥剔除）；
  - 当发射井结构完整且槽内有弹头（或正在发射）时，在 3×3 井道正中央竖直渲染一根 **~5.5 格高**的缩微版巨型穿甲弹体：
    - `LAUNCHING` 前 20 tick：弹体原地微颤、井底喷涌白烟与烈焰粒子；
    - `LAUNCHING` 后 20 tick：弹体沿 +Y 轴加速竖直冲出井口直刺云霄（伴随 `VfxNetwork.plasmaPillar` 尾焰柱 + `SoundEvents.FIREWORK_ROCKET_LAUNCH` + `SoundEvents.GENERIC_EXPLODE` 低音）；
  - 发射完成瞬间扣除槽内 1 枚弹头并调用 `OrbitalStockSavedData#tryDeposit(payloadId, 1)`。
- **工程师护目镜显示（`IHaveGoggleInformation`）**：显示工作状态（未通动力 / 需搭 3×3×3 井壁 / 井口未露天 / 轨道库已满 / 待机 / 发射进度%）与「当前轨道待命弹头：X / 64」。

### 1.4 轨道载荷物品与配方（`orbital_piercer_rod` & `orbital_flare_pod`）
- **① 轨道穿甲弹头（`orbital_piercer_rod`）**：
  - 堆叠上限 `16`，`Rarity.RARE`，Tooltip 写明「送入任意维度露天 3×3 轨道发射井，由轨道定位信标呼叫空投打断金星 Boss 回血并提供掩体」。
  - **高门槛配方**（`data/northstar_planet_addon/recipe/mechanical_crafting/orbital_piercer_rod.json`，`create:mechanical_crafting`，**`result.count = 1`**）：
    - 弹尖：`northstar_planet_addon:cosmic_alloy_ingot` ×3 + `northstar:tungsten_sheet` ×2
    - 弹体外壳：`northstar_planet_addon:acid_proof_alloy_plate` ×2 + `northstar_planet_addon:lunar_silicate_residue` ×2
    - 制导核心：`create:precision_mechanism` ×1 + `#northstar_planet_addon:orbital_rod_cores` ×1（兼容 `corona_scale` / `star_core_shard` / `sand_mantis_jaw`）
    - 尾翼：`northstar:titanium_ingot` ×2
    - **仍是金星期高门槛配方**：攻击类弹头留给最终 Boss 阶段，不在火星 / 水星阶段解锁。
    - **严格产出**：`count: 1`。
- **② 轨道照明弹（`orbital_flare_pod`）**：
  - 堆叠上限 `16`，`Rarity.UNCOMMON`，Tooltip 写明「送入露天 3×3 轨道发射井，由轨道定位信标呼叫部署于高空：大范围强照明并持续标记周围敌对生物」。
  - **战术配方**（`data/northstar_planet_addon/recipe/crafting/orbital_flare_pod.json`，工作台合成，**`result.count = 2`**）：
    - `northstar:martian_steel_sheet` ×4（弹体外壳）+ `northstar:tungsten_sheet` ×2（照明芯）+ `northstar:titanium_ingot` ×2 + `create:brass_sheet` ×1 + `minecraft:glowstone_dust` ×2（全部为火星 / 水星材料）。
- **轨道发射井配方**（`data/northstar_planet_addon/recipe/mechanical_crafting/orbital_silo.json`）：
  - 使用 `create:brass_casing`、`northstar:titanium_ingot`、`northstar:tungsten_sheet`、`create:precision_mechanism`、`create:shaft` 合成 1 台。
  - **获取时间与钨板挂钩**：钨板只来自水星钨矿（水星在星图进度上位于火星之后），因此只要解锁水星、能压出钨板，就能立刻造出整套发射井（`orbital_silo` + `orbital_silo_wall`）；配方里不再包含宇宙合金锭等需要额外离心机 / 混合链的材料。
- **轨道定位信标配方**（`data/northstar_planet_addon/recipe/crafting/orbital_designator.json`）：
  - 工作台合成：红石火把 ×1 + `northstar:tungsten_sheet` ×2 + `minecraft:spyglass` ×1 + `northstar:titanium_ingot` ×2 + `create:precision_mechanism` ×1（全部为水星可获取材料）。
- **维生 / 照明采矿类功能弹头（火星水星阶段即可制造）**：
  - `orbital_flare_pod`：`northstar:martian_steel_sheet` ×2 + `northstar:tungsten_sheet` ×2 + `northstar:titanium_ingot` ×2 + `create:brass_sheet` ×1 + `minecraft:glowstone_dust` ×2 → ×2；
  - `orbital_shelter_pod`：`northstar:martian_steel_ingot` ×2 + `northstar:martian_steel_sheet` ×1 + `northstar:tungsten_sheet` ×2 + `northstar:tungsten_ingot` ×2 + `minecraft:glass` ×1 + `create:precision_mechanism` ×1 → ×1；
  - `orbital_scanner_pod`：`minecraft:amethyst_shard` ×2 + `create:brass_sheet` ×1 + `northstar:titanium_ingot` ×4 + `northstar:tungsten_sheet` ×1 + `create:precision_mechanism` ×1 → ×1；
  - `orbital_supply_pod`（`northstar:titanium_ingot` + `create:brass_sheet` + 箱子 + 精密构件）与 `orbital_weather_rod`（浮冰 + 铜锭 + 红石 + 钛锭）本就不含金星材料，无需改动；
  - 攻击类弹头（`orbital_piercer_rod` / `orbital_cluster_missile` / `orbital_sentry_gun`）保持金星期高门槛。

### 1.5 轨道定位信标（`OrbitalDesignatorItem`）
- **包路径**：`industry/item/OrbitalDesignatorItem.java`
- **属性**：`stacksTo(1)`，不损耐久，用自定义 `DataComponent` 记录当前选中的载荷 ID（默认 `northstar_planet_addon:orbital_piercer_rod`）。
- **右键交互流程**：
  1. **潜行 + 右键**：在已注册的轨道载荷类型间循环切换（`orbital_piercer_rod` ⇄ `orbital_flare_pod`），动作条即时提示当前选中载荷名称及所有载荷库存余量（如 `[轨道频道] 轨道照明弹 (余弹: 4) | 穿甲弹头: 2`），不触发冷却、不消耗弹头；
  2. **普通右键**：
     - 服务端射线检测准星落点（最远 `32.0D`，`ClipContext.Block.COLLIDER`；未命中方块则落于射线末端正下方首个实心方块表面）；
     - 检查玩家冷却（穿甲弹头 **`240 tick = 12s`**；照明弹 **`160 tick = 8s`**）；
     - 检查 `OrbitalStockSavedData.get(server).tryConsume(selectedPayload, 1)`：
       - 余额为 0：拒绝发射并给玩家发送动作条红字提示 `该轨道载荷库存为空，请先通过露天 3×3 轨道发射井补弹`；
       - 扣弹成功：按 `selectedPayload` 派发对应实体：
         - `orbital_piercer_rod` → 在目标点生成 `OrbitalPiercerEntity`（记录 `ownerUUID` 与随机 4°~6° 斜插偏转角）；
         - `orbital_flare_pod` → 在目标点上方高空净空处生成 `OrbitalFlareEntity`；
       - 施加对应冷却并在动作条提示部署状态与该弹种剩余库存。

### 1.6 轨道穿甲巨桩实体（`OrbitalPiercerEntity` —— 9 格高天基重工业巨桩）
- **包路径**：`industry/orbital/OrbitalPiercerEntity.java`
- **体量与视觉规格（对标金星巨型 Boss）**：
  - **视觉总高 `9.0 格`**（底段 4 片液压防爆锚爪落地撑开宽 **`3.8 格`** + 中段八棱暗钨黄铜弹身宽 **`2.2 格`** + 顶段 4 片大型减速尾翼与信标灯）；
  - **碰撞箱尺寸**：`sized(2.2F, 6.0F)`（兼顾厚重掩体实体感与室内穹顶净空；地下大厅屋顶低于 9 格时，上半截视觉自然呈“贯顶而入”状态，**不破坏任何方块**）；
  - **必须覆写 `getBoundingBoxForCulling()`**：上下左右外扩 `3.5D`，防止玩家贴近柱脚抬头时 9 格巨桩被视锥剔除闪现消失；
  - **斜插电影感**：生成时同步随机小倾角（`pitch ∈ [4°, 6°]`，`yaw ∈ [0°, 360°)`），落地像天外陨星炮弹斜贯大地；
  - 无重力、不可推动、免疫所有常规伤害（不可被 Boss 普攻打碎，只在 Boss `NOVA_CAST` 爆发时被剧情摧毁）。
- **同步状态（`EntityDataAccessor<Integer> DATA_STATE`）**：
  1. **`STATE_LOCKING`（0，持续 40 tick = 2.0s）**：
     - 起始帧调用 `VfxNetwork.targetBeacon(serverLevel, x, y + 0.08, z, 5.0F, 64.0F, 42, 0x5CE6E0, 0xFFE59E)`；
     - 每 8 tick（后半段每 4 tick）播渐急锁定蜂鸣音（`SoundEvents.NOTE_BLOCK_PLING`，音高渐升）。
  2. **`STATE_DROPPING`（1，持续 8 tick = 0.4s）**：
     - 视觉上 9 格巨桩从 `y + 72` 沿微斜轨道高速砸落（无视上方非基岩方块，**不破坏任何方块**），下落途经 `y + 30` 与 `y + 12` 时额外释放两圈音爆冲击环；
     - 派发 `VfxNetwork.plasmaPillar(serverLevel, x, y, z, 2.2F, 72.0F, 14, 0xF4FFD6, 0x5CE6E0, 0.70F)`；
     - 第 8 tick 落地瞬间结算撞击：
       - `VfxNetwork.shockwave(serverLevel, x, y + 0.15, z, 1.2F, 10.5F, 2.0F, 22, 0x5CE6E0, 0xFFF4D2, 0.90F, 48.0F)` + 重型低频撞击爆炸音；
       - 底部 4 片液压防爆锚爪瞬间向外弹开锁死地面，整柱进入 3 秒白热散热冷却（格栅发光强度由白热→熔橙→暗红渐变 + 大量上升蒸汽粒子）；
       - **打断金星 Boss 回血**：扫描水平距离 ≤ **5.5 格**（垂直容差 ±6 格）的 `AbstractBossEntity`：若 Boss 正处于 `RECOVERING` 态，调用 **`boss.onOrbitalPiercerInterrupt(this)`**（立即打断回血、切入 `VULNERABLE`、绑定本柱为当前掩体柱）；
       - 对 5.5 格内敌对实体（排除施放者与友方玩家）造成 **30.0F** 固定冲击伤（Boss 走独立标定，不靠砸弹头秒杀 Boss）；
       - 切入 `STATE_ANCHORED`。
  3. **`STATE_ANCHORED`（2，巨型实体掩体态，最长存活 600 tick = 30s）**：
     - 稳稳钉在地面充当实心巨型掩体（无任何减速/引力/增伤光环！）；
     - 暴露方法 `public void shatterByBossNova()`：当 Boss 完成 `NOVA_CAST` 爆发后调用此方法，播放自上而下分段崩碎的金属碎屑/火星粒子与沉重破碎音效（`SoundEvents.IRON_GOLEM_DAMAGE` + `SoundEvents.ANVIL_LAND` + `SoundEvents.GLASS_BREAK`）后 `discard()`；
     - 超过 30 秒未触发大招则自然解体 `discard()`。

### 1.7 轨道照明弹实体（`OrbitalFlareEntity` —— 高空伞降照明 & 标敌信标）
- **包路径**：`industry/orbital/OrbitalFlareEntity.java`
- **外形与体量**：`sized(1.2F, 2.4F)`（视觉高约 `4.5 格`、顶伞跨度 `3.2 格`，对应 `docs/ORBITAL-PAYLOAD-ART-PROMPTS.md` §7），无重力、免疫常规伤害，覆写 `getBoundingBoxForCulling()` 外扩 `2.5D`。
- **高空部署高度自适应（露天与洞穴通用）**：
  - 从目标坐标 `targetY` 向上扫描最多 `+20` 格；若全程畅通则部署于 `targetY + 18` 格高空；若上方存在实心屋顶（如地下熔管层/矿洞），则部署于**屋顶下方 3.5 格**的净空高度（最低不低于 `targetY + 3.0`）。
- **两态运行逻辑**：
  1. **`STATE_DESCENDING`（20 tick = 1.0s）**：从部署点上方 `+14` 格拖着暖金磷光尾迹快速降落至部署高度，到达瞬间展开八角云帆伞翼并点亮白热磷光灯笼（播 `SoundEvents.FIREWORK_ROCKET_BLAST` + `SoundEvents.AMETHYST_BLOCK_CHIME`）；
  2. **`STATE_DEPLOYED`（持续 600 tick = 30s）**：
     - **缓降悬停**：每 tick 缓降 `0.008` 格（伴随轻微摇摆），距下方实心方块不足 `5.0` 格时原地悬停不再下降；
     - **高空大范围强照明（零方块破坏、零残留）**：每 10 tick 在自身坐标与正下方投影空气格（至多 2 处）放置 `Blocks.LIGHT`（`LEVEL = 15`），且**仅替换 `isAir()` 方块**；实体记下放置坐标集合，在位置迁移、超时解体或 `onRemovedFromLevel` 时**严格还原为 `Blocks.AIR`**（参考 `moon/world/MoondustFireflyJarLightHandler.java`）；
     - **持续标敌（高空光学扫描）**：每 20 tick 扫描以自身为中心的 **水平半径 40 格、垂直 ±28 格** 内所有敌对生物（`entity instanceof Enemy`，跳过玩家与非敌对生物），刷新 **`MobEffects.GLOWING`（持续 60 tick = 3s）**；每 40 tick 向下扩散一圈青白扫描光环（`VfxNetwork.shockwave` 轻量版）并持续飘落白金磷光火星粒子；
     - **Boss 战边界**：照明弹**绝不打断**金星 Boss 的 `RECOVERING` 回血，也**不提供** `NOVA_CAST` 掩体阴影（仅辅助玩家在酸雾、沙尘暴、暗区中看清 Boss 与杂兵位置）。
     - 30 秒到期时清理全部临时光源、播熄灭烟尘与轻音后 `discard()`。

---

## 2. 金星 Boss 统一四态循环 & 战斗管线重构（`venus` 模块）

### 2.1 四态枚举与统一接口（放入 `AbstractBossEntity`）

为金星三 Boss 引入独立开关 `protected boolean usesOrbitalCycle()`（默认 `false`，**水星 Boss 恒为 `false`，金星三 Boss 覆写为 `true`**），彻底隔离水星与金星逻辑：

```java
public enum OrbitalCycleState {
    COMBAT,      // 空中游击 / 高减伤压制态（受伤 ×0.30）
    RECOVERING,  // 落地减伤回血态（受伤 ×0.20，可被轨道弹头打断）
    VULNERABLE,  // 打断后的破防输出窗口（受伤 ×1.50，含前期硬直）
    NOVA_CAST    // 窗口结束后的全向大招（3s 蓄力 + 爆发，弹头柱背面免伤）
}
```

### 2.2 `BossDamagePipeline` 精确改动规则
改动文件：[BossDamagePipeline.java](file:///d:/game/mod/NorthstarPlanetAddon/src/main/java/com/suwako/northstarplanetaddon/venus/combat/BossDamagePipeline.java)

- **分支 A：`!boss.usesOrbitalCycle()`（水星三 Boss）**：
  - 保持现有代码 100% 不变（无板全额 ×0.8，破防 `exposed` ×1.5，保留 R3/R4 枪械上限）。
- **分支 B：`boss.usesOrbitalCycle()`（金星三 Boss）**：
  - **不再使用护甲板、不再使用 5% 关窗刮痧、不再使用旧弱点过载**；
  - 伤害倍率直接由 `boss.getOrbitalCycleState()` 决定：
    - `COMBAT`：`× 0.30F`（高额减伤，可打但收益很低）
    - `RECOVERING`：`× 0.20F`（落地减伤回血；同时累加至 `recoveryDamageAccumulated`，用于无弹头兜底打断）
    - `VULNERABLE`：`× 1.50F`（真破防输出窗口！）
    - `NOVA_CAST`：`× 0.50F`（大招蓄力期间）
  - 保留 **R3 单次上限**与 **R4 每人 DPS 窗口**（防止第三方枪械模组 1 秒融化），但对 `VULNERABLE` 窗口期适度放宽或维持近战 45 DPS 足够畅快输出；
  - 轨道穿甲柱的 30 点撞击伤通过专用伤害类型/标记绕过 `COMBAT/RECOVERING` 减伤与 R3/R4 拦截。

### 2.3 四态转换与关键数值（统一可配置）

| 参数 | 默认值 | 说明 |
|---|---|---|
| `COMBAT` 持续时长 | `440 ~ 560 tick`（22 ~ 28s） | 到时自动切入 `RECOVERING`（飞行 Boss 降落到地面/低空固定点） |
| `RECOVERING` 最长时长 | `200 tick`（10s） | 每 20 tick 回复 `1.5%` MaxHP（单轮回血上限 `15%` MaxHP）；期间 Boss 固定不动、张开明显恢复光环 + 动作条提示「Boss 正在落地恢复，呼叫轨道穿甲弹头打断！」 |
| 轨道弹头打断收益 | 立刻切入 `VULNERABLE` | 硬直 **50 tick（2.5s）** + 总输出窗口 **160 tick（8.0s）**，记录打断它的 `OrbitalPiercerEntity` UUID 作为掩体柱 |
| 无弹头硬打兜底 | 累计折算伤害 ≥ `8%` MaxHP | 勉强打断回血，进入 `VULNERABLE` 但窗口减半（**80 tick = 4.0s**）且**没有掩体柱**（下一招全向大招需硬扛或远距离脱逃） |
| `RECOVERING` 超时未打断 | 10s 结束 | 切回 `COMBAT` 重新升空（不触发 `VULNERABLE` 与 `NOVA_CAST`） |
| `NOVA_CAST` 前摇与爆发 | 蓄力 **60 tick（3.0s）** → 爆发 | `VULNERABLE` 结束时自动进入 `NOVA_CAST`；蓄力期间向全场地绘制危险预警圈 + **在所有存活掩体柱背面绘制蓝白安全阴影扇区粒子** |

### 2.4 弹头掩体挡大招：安全阴影区判定算法（公平、防穿模）

在 `AbstractBossEntity` 中提供公共静态判定方法 `isProtectedByPiercer(Vec3 bossPos, Vec3 playerPos, Collection<OrbitalPiercerEntity> anchors)`：

1. 遍历以 Boss 为中心 32 格内所有处于 `STATE_ANCHORED` 的 `OrbitalPiercerEntity`；
2. 计算水平二维向量：
   - `vPillar = normalize(pillarPos - bossPos)`（从 Boss 指向弹头柱的方向）
   - `vToPlayer = playerPos - pillarPos`（从弹头柱指向玩家的位移）
   - `distBossToPillar = horizDist(bossPos, pillarPos)`
   - `distPillarToPlayer = horizDist(pillarPos, playerPos)`
3. 满足以下全部条件即判定**受掩体完美保护（完全免伤）**：
   - 玩家在柱子**背面**（即距离 Boss 比柱子更远，且 `dot(vPillar, normalize(vToPlayer)) >= cos(25°)` ≈ `0.906`，匹配展开 3.8 格宽的底座防爆裙板）；
   - 玩家紧贴柱后有效遮蔽距离：`0.4 <= distPillarToPlayer <= 10.0`；
   - 垂直高度差 `|playerPos.y - pillarPos.y| <= 5.5`（覆盖 9 格巨桩有效掩体高度）。
4. **视觉引导（极其重要）**：在 `NOVA_CAST` 3 秒蓄力期间，每 4 tick 在每根有效 `ANCHORED` 弹头柱背面的扇形区域（`dist 1.8 ~ 9.5`、`±24°`）地面刷出一片明亮青白安全光粒，让玩家一眼识别躲藏位置。
5. **大招结算**：
   - 36 格内所有玩家：受保护者播格挡音效（`SoundEvents.SHIELD_BLOCK`）+ 柱子正面炸出一簇火星，**0 伤害**；未受保护者吃 `24.0F` 穿透伤害（可配置，P3 阿佛洛狄忒提高至 `30.0F`）+ 强击退；
   - 结算完毕后，调用范围内所有参与格挡的 `OrbitalPiercerEntity#shatterByBossNova()`，弹头柱当场崩碎退场！

---

## 3. 金星三 Boss 适配与「启明星圣骸 · 阿佛洛狄忒」全面重做

### 3.1 阿佛洛狄忒（`AphroditeEntity`）全面重做
- **定位**：金星终局飞行 Boss —— **启明星圣骸（Phosphoros Sovereign）**，对照已定稿的三阶段方块体素三视图（`docs/previews/aphrodite_p1/p2/p3_turnaround.png`）。
- **基础属性**：`MAX_HEALTH = 1000`、`FLYING_SPEED = 0.36`、`ARMOR = 0`、**护甲板数 `0`**、`usesOrbitalCycle() = true`、`setNoGravity(true)` + `FlyingMoveControl`。
- **彻底移除旧机制**：
  - 删除 `cocooned` / `COCOON_HEALTH` / 酸位上升；
  - 删除 P3 `enrageTicks` 4 分钟超时 999 秒杀；
  - 删除 P3 `scale(2)` 粗暴放大（三阶段保持统一 6 格级神像碰撞箱 `EntityDimensions.scalable(3.2F, 5.8F)`，靠**形态变化 + 翅膀/星环展开**区分阶段）。
- **三阶段技能设计（阈值 `66% / 33%`）**：
  - **P1 蚀金星冕（100% ~ 66%）**：
    - `COMBAT`（悬停离地 6~9 格巡航）：**酸晶三连射**（中远程）、**扇形蚀金酸浪**（中近程）、**召唤酸潮水母**（上限 2 只）；
    - `RECOVERING`：降落至地面 +0.5 格悬停，双翼下压、脚下展开黄绿硫晶法阵回血；
    - `NOVA_CAST`：**《蚀金酸暴》**（全向高压紫绿酸浪冲击波，必须躲在弹头柱后）。
  - **P2 反应釜涨潮（66% ~ 33%）**：
    - `COMBAT`（悬停离地 5~8 格，节奏加快）：**三向高压酸雾喷射**（对应 P2 三根排气喷口）、**追踪硫火球**（2 枚）、**定时脚下沸腾酸池**；
    - `RECOVERING`：落地收拢 6 翼呈尖塔状，反应釜沸腾高减伤回血；
    - `NOVA_CAST`：**《高压釜爆》**（全向沸腾酸火冲击波，附带酸蚀效果，躲弹头柱后完全免疫）。
  - **P3 启明羽化星环（33% ~ 0%）**：
    - `COMBAT`（高机动浮空）：**星环扫射射线**（青白高能光束）、**星芒散射弹幕**、**短距跃迁拉距**；
    - `RECOVERING`：降落地面，背后启明星环收束并降下白青星光柱回血；
    - `NOVA_CAST`：**《启明耀斑》**（全屏白青耀金星环毁灭波，伤害 `30.0F`，躲弹头柱后完美抵挡并击碎掩体柱）。

### 3.2 涅斐勒（`NepheleEntity`）与赫菲斯托斯（`HephaestusEntity`）同步适配
- **`NepheleEntity`（云鲸）**：
  - `super(type, level, 0, 0.0F, ...)`（板数改 0），`usesOrbitalCycle() = true`；
  - `COMBAT`：保留现有高空云爆弹、尾扫、穿云俯冲、云帆鳐；
  - `RECOVERING`：主动降落至目标上方 1~2 格高度悬停吸云回血；
  - `NOVA_CAST`：**《雷云音爆》**（全向紫蓝雷暴气浪，22 点伤害，躲弹头柱后免伤）。
- **`HephaestusEntity`（熔炉巨像）**：
  - `super(type, level, 0, 0.0F, ...)`（板数改 0），`usesOrbitalCycle() = true`；
  - `COMBAT`：地面重甲推进（保留现有直驱行走、左右手熔岩拳/横扫、熔渣投掷、地震踏，享受 70% 高减伤）；
  - `RECOVERING`：停止移动，背部炉盖打开进入熔炉自修回血态；
  - `NOVA_CAST`：**《熔炉全图热浪》**（复用 `ACTION_BURST` 过载爆发动画，全向熔橙热浪 24 点伤害 + 点燃，躲弹头柱后免伤）。

---

## 4. 代码改动文件清单

### 新建文件
1. `industry/orbital/OrbitalStockSavedData.java`（主世界全局轨道弹头库存，`Map<ResourceLocation, Integer>` 分弹种存储）
2. `industry/orbital/OrbitalSiloStatus.java`（发射井状态枚举：NO_POWER / INCOMPLETE_STRUCTURE / SKY_BLOCKED / STOCK_FULL / IDLE / LAUNCHING）
3. `industry/block/OrbitalSiloBlock.java`（1×1×1 Create 动力发射井基座核心方块）
4. `industry/blockentity/OrbitalSiloBlockEntity.java`（3×3×3 井壁校验 + 露天校验 + 应力驱动 + 弹头发射入库 + 护目镜信息）
5. `industry/item/OrbitalPiercerRodItem.java` + `industry/item/OrbitalFlarePodItem.java`（轨道穿甲弹头与轨道照明弹物品）
6. `industry/item/OrbitalDesignatorItem.java`（轨道定位信标工具，支持潜行切弹/查余弹）
7. `industry/orbital/OrbitalPiercerEntity.java`（9 格天基穿甲巨桩三态实体：LOCKING / DROPPING / ANCHORED，带外扩剔除盒与斜插角）
8. `industry/orbital/OrbitalFlareEntity.java`（高空伞降照明与标敌实体：DESCENDING / DEPLOYED，临时 `Blocks.LIGHT` 照明与 `GLOWING` 标记）
9. `industry/registry/ModEntities.java`（工业线实体注册表，注册 `orbital_piercer` 与 `orbital_flare`）
10. `industry/client/renderer/OrbitalPiercerRenderer.java` + `OrbitalFlareRenderer.java` + `OrbitalSiloRenderer.java`（9 格巨桩、高空伞灯与 3×3 井内导弹升空 BER 渲染）
11. 配方与数据文件：
    - `data/northstar_planet_addon/recipe/mechanical_crafting/orbital_piercer_rod.json`（**count: 1**）
    - `data/northstar_planet_addon/recipe/crafting/orbital_flare_pod.json`（**count: 2**）
    - `data/northstar_planet_addon/recipe/mechanical_crafting/orbital_silo.json`
    - `data/northstar_planet_addon/recipe/crafting/orbital_designator.json`
    - `data/northstar_planet_addon/tags/item/orbital_rod_cores.json`
    - `data/northstar_planet_addon/tags/item/orbital_payloads.json`（收录 `orbital_piercer_rod` 与 `orbital_flare_pod`）
    - `data/northstar_planet_addon/tags/block/silo_casing.json`
    - `data/northstar_planet_addon/loot_table/blocks/orbital_silo.json`
    - 对应 blockstate / item model / 贴图占位 & `en_us.json` / `zh_cn.json` 语言键

### 修改文件
1. `industry/IndustryModule.java`、`IndustryCommonSetup.java`、`IndustryConfig.java`、`industry/registry/ModBlocks.java`、`ModBlockEntities.java`、`ModItems.java`、`ModTabs.java`、`industry/client/IndustryClientSetup.java`
2. `venus/entity/boss/AbstractBossEntity.java`（新增 `OrbitalCycleState` 四态状态机、落地回血逻辑、轨道弹头打断入口、扇形掩体阴影判定与地面安全区粒子）
3. `venus/combat/BossDamagePipeline.java`（区分 `usesOrbitalCycle()` 与水星分支，移除金星护甲板与 5% 刮痧逻辑）
4. `venus/entity/boss/AphroditeEntity.java`（按第 3.1 节完全重写为飞行三阶段启明星圣骸）
5. `venus/entity/boss/NepheleEntity.java`、`venus/entity/boss/HephaestusEntity.java`（接入四态循环与全向大招，清零护甲板）
6. `docs/APHRODITE-ART-BRIEF.md`（更新美术与阶段文档以对齐新三视图与技能表）
7. `NorthstarPlanetAddonGameTests.java`（更新旧的 `hephaestusMoveSet` 护甲板断言，并新增以下回归测试）

---

## 5. 必过验证与回归测试

1. **新增 GameTest 用例**：
   - `orbitalSiloRequiresStructureAndSky`：仅放孤立的 `orbital_silo` 报 `INCOMPLETE_STRUCTURE` 不发射；搭好 3×3×3 空心井壁但在 `y+3` 井口加盖报 `SKY_BLOCKED`；移开井口盖子保持露天且给足 ≥64 RPM 时，40 tick 后成功将弹头存入 `OrbitalStockSavedData`。
   - `orbitalPiercerInterruptsBossRecoveryAndBlocksNova`：金星 Boss 进入 `RECOVERING` 后，召唤 `OrbitalPiercerEntity` 撞击可立即打断回血并切入 `VULNERABLE`；`NOVA_CAST` 结算时，躲在 9 格巨桩背后扇形阴影区（±25°、1~10 格）的玩家免伤且巨桩碎裂，暴露区玩家吃伤。
   - `orbitalFlareDeploysInSkyAndMarksHostiles`：将 `orbital_flare_pod` 送入露天 3×3 发射井入库并呼叫部署，验证 `OrbitalFlareEntity` 在目标上方安全净空悬停、给范围内敌对生物挂上 `MobEffects.GLOWING`、绝不打断 `RECOVERING` 态金星 Boss，且实体移除后临时 `Blocks.LIGHT` 光源彻底清理无残留。
   - `venusBossesUseOrbitalCycleWithoutPlates`：验证 `nephele` / `hephaestus` / `aphrodite` 均满足 `usesOrbitalCycle() == true` 且 `getPlateCount() == 0`；同时 `mercuryBossesHaveNoArmorPlates` 继续通过。
2. **构建与测试命令（全部必须绿）**：
   ```powershell
   .\gradlew.bat compileJava
   .\gradlew.bat test
   .\gradlew.bat runGameTestServer --offline
   .\gradlew.bat build
   ```
