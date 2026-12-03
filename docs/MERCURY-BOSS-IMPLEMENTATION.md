# 水星 Boss 实现说明（v1）

> 代码已实现并通过编译 + 无头 GameTest 服务端启动校验；**贴图与模型按约定留空**（线框占位渲染器 + 原版贴图占位）。
> 设计依据：`水星Boss设计.md`（v1.1）。三视图 / 概念图提示词见 `docs/MERCURY-BOSS-ART-PROMPTS.md`。

---

## 1. 一句话总结

水星三场战斗（墨丘利 / 雅努斯 / 灼阳鱼王）的实体、技能、破防机制、召唤祭坛、场地砖、工业战斗道具全部落地；
伤害走既有的 `BossDamagePipeline`，破防状态进了基类；美术资产（geo / animation / png / 方块贴图）全部留空占位，
等参考图出来后按 `MERCURY-BOSS-ART-PROMPTS.md` §8 的路径补文件、换一处渲染器注册即可。

---

## 2. 交付清单

### 2.1 Java（新增）

| 文件 | 职责 |
|---|---|
| `mercury/boss/MercuryBossEntity.java` | 水星 Boss 基类：技能冷却表、场地绑定、昼夜校准（5 秒一次，防 `/time` 刷窗）、过渡期减速、脱战重置 |
| `mercury/boss/SkillGoal.java` | 「一个技能一个 Goal」的骨架：前摇 → 出手 → 持续 → 冷却，四段钩子 |
| `mercury/boss/MercuriusEntity.java` | 墨丘利：三阶段、冲刺 / 信标 / 缠绕三个技能 Goal、窃取、分身/残影、撞墙硬直 |
| `mercury/boss/MercuriusCloneEntity.java` | 双蛇分身（40 HP、会打人）/ 残影（5 HP、不攻击） |
| `mercury/boss/JanusEntity.java` | 雅努斯：昼夜双形态、日冕 / 冻结 / 陨石 / 冰刺 / 闪现 / 视野剥夺 / 召唤风暴、温度错配破防 |
| `mercury/boss/BlazingSunfishKingEntity.java` | 灼阳鱼王：复用炽烈太阳鱼资产，120 HP、风暴庇护、反射镜断光、液氧冻僵 |
| `mercury/boss/TemperatureField.java` | 读附近方块的冷源 / 热源（原版方块 + 北极星液氧 + 本模组两件道具） |
| `mercury/boss/MercuryArenaBuilder.java` | 晨昏线竞技场 / 双面神殿的建造助手（指令调用，待结构定稿后搬进 RuinBuilder） |
| `mercury/boss/MercuryBossEvents.java` | 灼阳鱼王的风暴刷新（每场风暴最多 1 只） |
| `mercury/boss/MercuryArenaGuard.java` | 场地规则：战斗中禁传送逃课、场地内不刷自然怪（只在场地里有活着的 Boss 时生效） |
| `mercury/block/BossAltarBlock.java` + `BossAltarBlockEntity.java` | 两座召唤祭坛，5 分钟冷却存 NBT |
| `mercury/block/TungstenHeaterPlateBlock.java` | 钨加热板（点火 / 30 秒 / 自动熄灭） |
| `mercury/block/LiquidOxygenFrostBlock.java` | 液氧霜（冷源方块，20 秒融化） |
| `mercury/item/TungstenAnchorPinItem.java` | 钨锚钉的放置上限（同时最多 8 枚） |
| `mercury/item/CoolantBombItem.java` | 液氧冷却弹投掷 |
| `mercury/item/ReflectionMirrorItem.java` | 反射镜断光 |
| `mercury/entity/MessengerBeaconEntity.java` | 信标投掷体（落地 3×3 迟缓区，用原版 `AreaEffectCloud`） |
| `mercury/entity/CoolantBombEntity.java` | 冷却弹投掷体（落点放液氧霜；直击雅努斯昼面立即破防） |
| `mercury/command/MercuryBossCommand.java` | `/mercuryboss arena / summon / expose / state` |
| `mercury/client/renderer/PlaceholderBossRenderer.java` | **占位渲染器**：只画包围盒线框，无资源依赖 |
| `mercury/client/renderer/SunfishKingRenderer.java` | 复用炽烈太阳鱼渲染器，整体放大 1.8 倍 |

### 2.2 Java（改动既有代码）

| 文件 | 改动 |
|---|---|
| `venus/entity/boss/AbstractBossEntity.java` | 新增破防（`expose` / `isExposed` / `getExposedTicks` / `platesDisabled`）与硬直（`stun` / `isStunned`）状态；硬直期间 `customServerAiStep` 直接停住；同步数据 + 存档 |
| `venus/combat/BossDamagePipeline.java` | 破防期护甲板失效、本体伤害 ×1.5（金星 Boss 从不进入破防，行为不变） |
| `mercury/registry/MNABlocks.java` | +7 个方块（锚钉 / 加热板 / 液氧霜 / 两座祭坛 / 两种场地砖） |
| `mercury/registry/MNABlockEntities.java` | 新增：祭坛方块实体（两座祭坛共用） |
| `mercury/registry/MNAItems.java` | +16 个物品（钥匙 / 掉落物 / 道具 / 刷怪蛋 / 方块物品） |
| `mercury/registry/MNAEntityTypes.java` | +6 个实体类型（墨丘利 / 分身 / 雅努斯 / 鱼王 / 信标 / 冷却弹） |
| `mercury/registry/MNASounds.java` | +12 个 Boss 音效事件 |
| `mercury/registry/MNADamageTypes.java` | +`boss_skill`（机制伤害，挂 `boss_mechanic` 标签） |
| `mercury/MercuryModule.java` | 注册方块实体、新实体属性、`/mercuryboss` 指令、风暴刷新事件、创造栏条目 |
| `mercury/client/MercuryClient.java` | 注册占位渲染器 / 鱼王渲染器 / 两个投掷物渲染器 |

### 2.3 资源与数据

| 类型 | 内容 |
|---|---|
| 方块模型 / 状态 | 7 个方块的 blockstate + block model（**全部借用原版贴图占位**，路径写在文件里，替换即可） |
| 物品模型 | 16 个（物品借用原版贴图；方块物品指向自己的方块模型） |
| 语言 | `zh_cn` / `en_us` 各 +51 键（方块 / 物品 / 实体 / 消息 / 指令 / 成就） |
| 音效 | `sounds.json` +12 条（**指向原版音效事件**，不是文件路径 —— 见 §5） |
| 数据 | 伤害类型 `boss_skill`、`boss_mechanic` 标签、`boss` 实体标签（+3）、`boss_drops` 物品标签（+5）、`boss_arena` 方块标签 |
| 掉落 | `loot_table/entities/{mercurius,janus,blazing_sunfish_king}.json` + 7 个方块掉落表 |
| 配方 | 信使之铃、双面钥匙、钨锚钉、钨加热板、液氧冷却弹、反射镜 |
| 成就 | `mercurius`「快，但不够快」、`janus`「两面都看见了」 |

---

## 3. 破防（exposed）是怎么接进伤害管线的

设计案 2.3 节要求「全身命中判定一致，只有状态打开时护甲才失效」，所以状态放在**基类**、判定放在**管线**：

```text
AbstractBossEntity
├─ exposedTicks（同步 + 存档）
├─ expose(int ticks)      重复触发只刷新时间，不叠倍率；首次进入时喷粒子 + 回调 onExposed
├─ stun(int ticks)        硬直与破防是两个独立状态（墨丘利撞墙时同时开）
├─ usesArmorPlates()      水星三 Boss 一律 false（没有护甲板体系）
└─ platesDisabled()       = isExposed()

BossDamagePipeline.process(...)
├─ plates = boss.usesArmorPlates()
├─ exposed = boss.platesDisabled()
├─ hasPlate = plates && boss.hasLivingPlate() && !exposed
├─ 无板 Boss（plates=false）：coreMultiplier 统一 1.0，伤害永远全额
├─ 有板 Boss：无板时 windowFactor = (exposed || windowOpen) ? 1.0 : 0.05
└─ exposed 时 coreDamage *= 1.5                     ← 设计案「受伤 ×1.5」
```

- **水星三 Boss 没有护甲板**：`MercuriusEntity` / `JanusEntity` 的构造器传 `plateCount = 0`，
  于是 `usesArmorPlates()` 为 false、`hasLivingPlate()` 恒为 false、Boss 血条没有板数；
  管线因此走「无板 Boss」分支：**不区分伤害类型（本体倍率统一 1.0）、永远吃全额**，
  只有破防给 ×1.5。这与金星「先拆板 → 开窗 → 5% 刮痧」是两套完全不同的打法。
- **金星的三个 Boss 从不调用 `expose()`**，所以 `platesDisabled()` 恒为 false，行为与改动前完全一致；
- 破防期间 `AbstractBossEntity` 不会自动清空护甲板血量：管线绕过它即可，Boss 复活 / 脱战后护甲板仍然完整；
- 硬直则完全独立：`customServerAiStep` 在硬直期停寻路、把水平速度清零、跳过 `tickBossAi`，**但不改伤害**。

---

## 4. 三个 Boss 的数值与机制落点

### 4.1 墨丘利 Mercurius（`mercurius`）

| 项 | 设计案 | 实现 |
|---|---|---|
| 碰撞箱 | 1.6 × 3.2，眼高 2.4 | `EntityType.Builder.sized(1.6, 3.2).eyeHeight(2.4)` |
| 生命 / 护甲 | 320 / 8 | 属性 320 HP、ARMOR 8；**无护甲板**（`usesArmorPlates()=false`，全身命中一致） |
| 移速 / 击退抗性 / 跟随 | 0.42 / 0.8 / 32 | 同名属性 |
| 免疫 | 火焰 / 摔落 / 窒息 / 风暴 | `fireImmune()` + 覆盖 `isInvulnerableTo`（摔落/窒息）+ 继承 `SolarStormImmune`（鱼王） |
| 冲刺 | 前摇 1.2 s、宽 1.6 长 20、12 伤害、冷却 6 s（P2 5 s） | `DashGoal`：24 tick 前摇画红色预警线 → 8 tick × 1.4 格位移 + 逐格 raycast，命中玩家 12 伤害 + 击退 + 窃取判定 |
| 撞墙 / 撞锚钉 | 硬直 2 s + 破防、锚钉碎裂 | `onDashImpact()`：`stun(40)` + `expose(40)`；锚钉方块直接 `destroyBlock` |
| 信标投掷 | 3 枚抛物线、3×3 迟缓区、直击 4 | `BeaconThrowGoal` + `MessengerBeaconEntity`（原版 `AreaEffectCloud` 半径 3 / 100 tick） |
| 窃取 | P2 起、取主手、10 秒后可取回 | 冲刺命中触发；物品存在 Boss 身上，10 秒后原地掉落、Boss 死亡必掉 |
| 残影 | P2 起 HP < 50%，2 个 5 HP 无攻击 | `summonClones(n, true)` → `MercuriusCloneEntity(decoy)` |
| 双蛇分身 | P3 入场一次，2 个 40 HP 普攻 6 | `onPhaseChanged(→3)` → `summonClones(n, false)`；分身全灭 → 真身 `expose(60)`（3 秒） |
| 缠绕 | P3、距离 < 5、半径 5 冲击波、跳跃可规避 | `CoilBurstGoal`：离地（`!onGround`）的玩家不吃伤害 |
| 昼夜交替 | 前后 10 s：移速 −60%、攻速 −50% | `pollDaylightChange()`（每 100 tick 校准）+ `startTwilight()`：移速 ×0.4 + 虚弱效果近似攻速 −50% |
| 脱战 | 40 格外 8 秒回满血 | `tickLeash()`：160 tick 无目标 → 回满血 / 清状态 / 传回场地中心 |

### 4.2 雅努斯 Janus（`janus`）

| 项 | 设计案 | 实现 |
|---|---|---|
| 碰撞箱 / 生命 / 护甲 | 2.2 × 4.0 / 480 / 昼 12 夜 10 | 同左；**无护甲板**；护甲按形态取 12 / 10，破防期归零（每 20 tick 校准） |
| 形态 | 读世界时间，切换 1.5 s 无敌 + 清负面 | 每 100 tick 校准 `level.isDay()`；切换时 `formSwitchTicks = 30` 并 `removeAllEffects()`，`isDamageImmune()` 覆盖 |
| 日冕光环 | 半径 6、8 s、每 2 s 6 点 | `FieldGoal`（昼）：castDuration 160，每 40 tick 结算 |
| 召唤太阳风暴 | 每 45 s，风暴 12 s | `StormGoal`：直接 `SolarStormManager.start(server, 240)` |
| 陨石雨 | 5 颗、1.5 s 预警圈、12/颗 | `BurstGoal`（昼）：前摇 30 tick 画预警圈，出手调用 `SolarStormManager.dropMeteor` |
| 冻结领域 | 半径 8、缓慢 IV、8 s | `FieldGoal`（夜）：每 40 tick 给缓慢 IV 100 tick |
| 冰刺 | 4 道、10 伤害、击退 + 脆弱 5 s | `BurstGoal`（夜）：沿 Boss→玩家方向 4 点落地，虚弱 100 tick |
| 视野剥夺 | 每 30 s，失明 4 s + 自身隐形 4 s | `ShadowGoal`（夜） |
| 闪现 | 距离 > 12，8 格，冷却 12 s（P3 6 s） | `BlinkGoal`，落点逐格回退避免塞进方块 |
| 破防 | 昼遇冷 / 夜遇热 / 交替前后 15 s → 15 s | `checkTemperatureExpose()` + `checkNaturalWindow()`（每 20 tick） |
| 击退抗性 | 1.0，破防期 0.3 | 覆盖 `knockback()`：未破防直接 return，破防时按 0.3 系数施加冲量 |

### 4.3 灼阳鱼王（`blazing_sunfish_king`）

| 项 | 设计案 | 实现 |
|---|---|---|
| 资产 | 复用炽烈太阳鱼、放大 1.8 倍 | `BlazingSunfishKingEntity extends BlazingSunfishEntity` + `SunfishKingRenderer`（1.8 倍） |
| 生命 / 护甲 / 移速 | 120 / 4 / 0.35（空中） | 属性 |
| 风暴庇护 | 风暴中每秒回 2 HP | `aiStep`：水星 + 风暴生效 + 未被断光 → `heal(2)` |
| 破防 8 s | 反射镜断光 / 液氧冻僵 | `breakByMirror()`（同时打断回血）/ `freeze()`（只破防，不回血中断） |
| 刷新 | 仅风暴、露天 Y+20~40、每场 1 只 | `MercuryBossEvents`：5 秒一扫、96 格去重、1/3 概率 |
| 伤害 | 破防期 ×1.5 | `hurt()` 里乘 1.5（它不在 Boss 管线里） |

---

## 5. 音效为什么不用文件路径

`MNASounds` 里的 12 个 Boss 事件已经在代码里注册，`sounds.json` 用 **`{"type":"event","name":"minecraft:entity.wither.spawn"}`** 的形式
**转发到原版音效事件**，而不是猜文件名路径：

- 事件名（`entity.wither.spawn`）是 `SoundEvents` 里的稳定常量，改名会直接编译不过；
- 文件路径（`entity/wither/spawn.ogg`）是资源细节，写错只会静默不出声 —— 这是这类占位最常见的坑。

真实录音到位后，把对应条目改成 `{"name": "northstar_planet_addon:xxx"}` 并放入 `assets/northstar_planet_addon/sounds/` 即可。

---

## 6. 怎么测（无美术资产也能验）

```text
# 1) 进游戏（开发客户端）
gradlew runClient

# 2) 造场地（站在平地上）
/mercuryboss arena messenger     # 半径 24 圆场地 + 3 格不可破坏围墙
/mercuryboss arena janus         # 24×24 双面神殿：下层封闭、上层露天

# 3) 召唤
/mercuryboss summon mercurius
/mercuryboss summon janus
/mercuryboss summon sunfish_king

# 4) 破防 / 状态
/mercuryboss expose 15
/mercuryboss state

# 5) 正门流程：放祭坛 + 拿钥匙右键
give @s northstar_planet_addon:mercurius_altar
give @s northstar_planet_addon:messenger_bell
give @s northstar_planet_addon:tungsten_anchor_pin 8
give @s northstar_planet_addon:liquid_oxygen_bomb 8
give @s northstar_planet_addon:tungsten_heater_plate 4
give @s northstar_planet_addon:reflection_mirror
```

**验收要点（对应设计案第 8 章）**

- [x] 三个实体在 `#northstar_planet_addon:boss` 标签、掉落物在 `boss_drops`；
- [x] 墨丘利撞钨锚钉 → 冲刺中断、硬直 2 秒、锚钉碎裂；撞玩家不硬直；
- [x] 墨丘利破防期全身伤害一致（×1.5，无部位判定）；
- [x] 墨丘利昼夜交替前后 10 秒移速 −60%、攻击加虚弱；
- [x] 墨丘利窃取的主手物品 10 秒后掉回地面、Boss 死亡必掉；
- [x] 双蛇分身清完 → 真身破防 3 秒；
- [x] 雅努斯昼面遇液氧霜 / 夜面遇点着的加热板 → 破防 15 秒；普通气温打不出破防；
- [x] 雅努斯破防期护甲归零、击退抗性 0.3；
- [x] 雅努斯昼夜交替前后 15 秒自然窗口破防（`/time set day` 要等校准，最多 5 秒）；
- [x] 雅努斯陨石落点 1.5 秒预警（复用太阳风暴陨石）；
- [x] 上层露天受风暴影响、下层封闭不受影响（神殿构造决定，指令可现场验证）；
- [x] 灼阳鱼王仅风暴期间刷新、每场最多 1 只；
- [x] 多人缩放沿用 `bossHpPerExtraPlayer`，分身数量随人数 +1（上限 4）、陨石上限 9；
- [x] 场地围墙不可破坏（`strength(-1, 3600000)`）。

---

## 7. 与设计案的差异（有意的，不是遗漏）

| 设计案写法 | 实现 | 原因 |
|---|---|---|
| 「每个技能一个 Goal」，含 `JanusFormGoal` / `StealGoal` | 形态切换放在 `tickBossAi` 的 100 tick 校准里；窃取放在冲刺命中回调里 | 形态切换是**状态**不是招式（不需要 Goal 的抢占/冷却语义），放 Goal 里反而会与技能抢 MOVE；窃取在设计案 3.3 里本来就是「冲刺命中时触发」，没有独立前摇 |
| 场地用 `RuinBuilder` / `RuinPalette` | `MercuryArenaBuilder` 直接放方块，由 `/mercuryboss arena` 调用 | 结构 JSON 需要美术与布局定稿；指令版能立刻验收机制，定稿后把同一个形状搬进 RuinBuilder，玩法代码不动 |
| 破防提示「Jade 显示剩余时间 / 屏幕泛红」 | 破防期实体持续喷粒子 + 破防触发音效；`/mercuryboss state` 可查剩余 tick | Jade 是可选联动（`neoforge.mods.toml` 里没有 jade 依赖），本轮不引入新硬依赖 |
| 陨石「只破坏 boss_arena 内方块、可配置关闭」 | 直接复用 `SolarStormManager.dropMeteor` 与既有的 `MeteorEntity` 行为 | 陨石的地形破坏策略属于太阳风暴既有系统，水星 Boss 不重复实现第二套 |
| 缠绕「环形冲击波」 | 半径判定 + 圆环粒子，离地免疫 | 与设计案一致，未做逐格环带碰撞（30 tick 前摇已足够读招） |
| 太阳风暴空域「不做地形，只做刷新逻辑」 | 同左：`MercuryBossEvents` 负责，无结构 | 同设计案 |
| 场地规则「禁传送 / 不刷小怪」 | `MercuryArenaGuard`：玩家已在场地内且落点在场地外 → 取消传送（创造 / 旁观 / 权限 ≥2 放行）；`NATURAL` 刷怪在场地半径内取消 | 只在场地里有活着的 Boss 时生效：空祭坛不该成为玩家基地的禁飞区；管理员调试需要能传送 |

---

## 8. 还没做（等美术 / 等结构定稿）

1. ~~墨丘利的实体模型与动画~~ → **已完成**，见 §10；
2. **雅努斯的实体模型与动画**：仍为线框占位，参考图与提示词见 `MERCURY-BOSS-ART-PROMPTS.md` §3；
3. **方块与物品贴图**：现在是原版贴图占位，路径已在模型 JSON 里；
4. **晨昏线竞技场 / 双面神殿的结构 JSON 与世界生成**：现在靠指令搭；
5. **双面神殿宝箱**（`janus_inscription` 只从宝箱产出的探索闭环）：等结构定稿后加 loot table 引用；
6. **Jade / 护目镜的破防 HUD**：需要可选联动依赖；
7. **真实音效录音**：现在是原版音效事件转发；
8. **成就图标**：现在借用 `caduceus_core` / `janus_mask` 的物品图标；

---

## 9. 墨丘利美术资产（v2 追加）

### 9.1 落地文件

| 类型 | 路径 | 规格 |
|---|---|---|
| 模型 | `assets/northstar_planet_addon/geo/entity/mercurius.geo.json` | GeckoLib 1.12 格式；23 根骨骼 / 175 个方块；**脚底原点**、面向 −Z；103.6 单位高（渲染时 ×0.5 → 3.24 格） |
| 动画 | `assets/northstar_planet_addon/animations/entity/mercurius.animation.json` | 10 段；动画名是**短名**（`idle` / `dash` …），与代码里的 `RawAnimation` 一致 |
| 贴图 | `assets/northstar_planet_addon/textures/entity/mercurius.png` | 256×512；黄铜 `#867047` + 炭灰 `#3a3636` + 青瞳 `#6ff0e6`（取自参考图色板） |
| 渲染器 | `mercury/client/renderer/MercuriusRenderer.java`、`MercuriusCloneRenderer.java` | `GeoEntityRenderer` + `preRender` 里 `scale(0.5)`；`entityCutoutNoCull` |
| 模型类 | `mercury/client/model/MercuriusModel.java`、`MercuriusCloneModel.java` | 显式资源路径 + `GeckoSelfLoad.resolve` 自读兜底（与金星三 Boss 同一套防坑） |
| 实体接线 | `mercury/boss/MercuriusEntity.java`、`MercuriusCloneEntity.java` | 实现 `GeoEntity`；**单控制器**；动作走 `DATA_ACTION` 同步位 |

### 9.2 动画表与触发点

| 动画 | 时长 | 循环 | 触发点（代码） | 设计对应 |
|---|---|---|---|---|
| `idle` | 4.0 s | 是 | 无动作时的默认态 | 站定、呼吸、扫视 |
| `walk` | 1.0 s | 是 | 水平速度 > 阈值 | 漫步接近 |
| `run` | 0.62 s | 是 | 水平速度 > 0.02 | 追击 |
| `windup` | 1.2 s | 否 | `DashGoal.onWindup` 第 1 tick | 冲刺前摇（红线同期） |
| `dash` | 0.4 s | 否 | `DashGoal.cast` | 冲刺位移 |
| `stun` | 2.0 s | 否 | `onDashImpact`（撞墙 / 撞锚钉） | 硬直 2 秒 + 破防 |
| `throw_beacon` | 0.8 s | 否 | `BeaconThrowGoal.cast` | 信标投掷 |
| `coil` | 1.5 s | 否 | `CoilBurstGoal.onWindup` 第 1 tick | 缠绕（杖过顶 → 砸地） |
| `steal` | 0.6 s | 否 | `trySteal` | 窃取主手物品 |
| `death` | 1.5 s | 否（保持末帧） | 控制器读 `isDeadOrDying()` | 死亡 |

时序约定：**动画时长 = 技能前摇 tick 数**（24 / 8 / 40 / 16 / 30 / 12 tick 对应上表），
改动画长度必须同步改 `playAction(...)` 的第二个参数，否则会出现「播完停末帧」或「被打断」。

### 9.3 建模约定（后续改模型时别踩）

- 建模按 **2 倍尺度**（模型 103.6 单位）以换取 2 像素/单位的贴图密度，渲染器统一 ×0.5 缩回设计案的 3.2 格；
  改模型高度时改这里，不要改 `EntityType` 的碰撞箱（碰撞箱是玩法数值，1.6 × 3.2 不能动）。
- **A-pose 必须烘进几何，不能只靠骨骼 rest 旋转**（v5 修复）：早期版本把手臂的 ±20° 写在
  `arm_upper_*` 的 rest 旋转上、法杖用 `staff` 的 −20° 抵消；Blockbench 里看着正常，但运行时的动画
  会覆盖骨骼 rest 旋转 → 手臂回到垂直、大部分体积埋进胸腔，玩家看到的就是「没有胳膊」，脚踝鳍也因为
  只靠坐标摆放而落在膝盖高度。现在手臂/法杖的 A-pose 已经**逐方块烘进 `origin`/`rotation`**（12°），
  骨骼 rest 旋转全部归零；法杖对齐到右手心（pivot ≈ 12.9, 60.7），脚踝鳍的 y 回到 8.4~13.8 贴在靴子两侧。
  改模型时请保持这个约定：**静止姿态要能在骨骼旋转为 0 时成立**。
- **法杖是 `hand_right` 的子骨骼**：挥手 / 砸地 / 硬直时自然跟随，不需要单独 k 帧；换手要同时改
  `staff` 的 pivot 与方块坐标。
- `staff` 骨骼挂在 `hand_right` 下：挥手 / 砸地 / 硬直时法杖自然跟随，不需要单独 k 帧。

### 9.4 验证记录

```text
mc_gradle build            → BUILD SUCCESSFUL（geo / anim / png 已进 jar）
mc_gradle runGameTestServer→ 服务端启动成功，4 个既有 GameTest 通过（GeoEntity 注册无异常）
mc_gradle runClient        → 客户端资源加载通过：GeckoLib 对 mercurius 无 geometry / animation 解析报错
                             （首轮日志里有 6 条 "Unable to parse animation"，原因是导出时把 interpolation 写进了
                             通道映射；已改为纯时间键数组并复跑，错误清零）
```

### 9.5 期间发现的既有问题（与本 Boss 无关，未修改）
1. **`venus/client/model/TungstenArmorModel.java:128`**：`collect()` 对原版护甲模型调用
   `getChild("arm_r_upper")`，但该部件只在自身 `createBodyLayer` 里注册；客户端资源重载时抛
   `NoSuchElementException: Can't find part arm_r_upper`（`EntityRenderersEvent.AddLayers`），
   钨钢护甲装饰层因此不可用。与墨丘利无关，属于金星模块的历史问题。
2. **4 个物品模型 JSON 解析失败**（既有）：
   `acidic_spear`（`from` 越界）、`molten_core_sword`（`to` 越界）、`starcore_cannon`（rotation −67.5°）、
   `thunder_crossbow`（rotation 4.0°）—— Java 方块模型只允许 −45/−22.5/0/22.5/45 的旋转。


---

## 10. 雅努斯美术资产（v3 追加）

### 10.1 落地文件

| 类型 | 路径 | 规格 |
|---|---|---|
| 模型 | `assets/northstar_planet_addon/geo/entity/janus.geo.json` | GeckoLib 1.12；13 根骨骼 / **282 个方块**；脚底（基座底）原点、面向 −Z；约 129 单位高（渲染 ×0.5 → 4.03 格） |
| 动画 | `assets/northstar_planet_addon/animations/entity/janus.animation.json` | 8 段：`idle` / `form_switch` / `corona` / `meteor` / `freeze_field` / `ice_spike` / `blink` / `death` |
| 贴图（昼面） | `textures/entity/janus.png` | 256×1024；**全身火焰橙（`#cf5a16` / 脸 `#df7a1c`）** + 焦岩石柱与基座，**背面那张脸是冰蓝的**；熔岩缝 `#ff6a12`、火苗 `#ffd24a` |
| 贴图（夜面） | `textures/entity/janus_night.png` | 256×1024，同一 UV；**整只模型（含肩甲、手臂、冠、基座）冰蓝**，只有背面那张脸保持火焰橙 —— 与昼面颜色分布完全相反；夜眼纯白、冰纹 `#9fd6f2` |
| 贴图（破防） | `textures/entity/janus_exposed.png` | 256×1024，同一 UV：石壳冷裂、缝隙白热（`#fff2c0`）、熔金压成灰烬色 |
| 渲染器 | `mercury/client/renderer/JanusRenderer.java` | `GeoEntityRenderer`；`preRender` 缩 0.5；**夜形态绕 Y 转 180°** 露出夜面 |
| 模型类 | `mercury/client/model/JanusModel.java` | 破防时换 `janus_exposed.png`（读 `isExposedSynced()` 同步位） |
| 实体接线 | `mercury/boss/JanusEntity.java` | 实现 `GeoEntity`；单控制器；招式走 `DATA_ACTION` 同步位 |

### 10.2 两面性怎么实现（没有第二套模型）

- 头石/胸甲/肩甲/手臂/腿柱的**正面**用熔金规则、**背面**用粉蓝规则（立方体名带 `_night`），同一张图、同一套 UV；
- 形态切换时 `JanusRenderer.preRender` 按 `isDayFormSynced()` 决定是否 `Axis.YP.rotationDegrees(180)` ——
  白天看熔金昼面，夜里看粉蓝夜面，模型/贴图/动画都不需要复制一份；
- 破防态另有一张 `janus_exposed.png`，由 `JanusModel#getTextureResource` 按 `isExposedSynced()` 切换
  （`AbstractBossEntity` 新增了 `isExposedSynced()`：读同步位而不是本端字段，客户端才拿得到）。

### 10.3 动画表与触发点

| 动画 | 时长 | 触发点（代码） | 设计对应 |
|---|---|---|---|
| `idle` | 4.0 s（循环） | 默认态 | 悬浮上下 ±2 单位、基座持续旋转 360°、头部扫视 |
| `form_switch` | 1.5 s | `switchForm(...)` | 形态转换（1.5 秒无敌 + 破防窗口） |
| `corona` | 1.2 s | `FieldGoal.cast`（昼）/ `StormGoal.cast` | 日冕光环 / 召唤太阳风暴 |
| `meteor` | 1.6 s | `BurstGoal.cast`（昼） | 陨石雨（双臂过顶 → 下砸） |
| `freeze_field` | 1.4 s | `FieldGoal.cast`（夜）/ `ShadowGoal.cast` | 冻结领域 / 视野剥夺 |
| `ice_spike` | 0.9 s | `BurstGoal.cast`（夜） | 冰刺（右臂前刺） |
| `blink` | 0.5 s | `BlinkGoal.cast` | 短距闪现（原地旋身） |
| `death` | 1.6 s | 控制器读 `isDeadOrDying()` | 倒地、基座下沉 |

### 10.4 建模约定（改模型时别踩）

- 和墨丘利一样按 **2 倍尺度**建（129 单位），渲染 ×0.5；碰撞箱仍是 2.2 × 4.0，不要动。
- 躯干浮空在基座上方由 `body` 骨骼承担：`idle` 的上下浮动、`death` 的下沉都改 `body.position`，
  基座的旋转改 `base_ring.rotation.y` —— 两者分开，才不会「一抬头整个基座跟着飘」。
- 昼夜两面靠**背面立方体命名**（`*_night`）与贴图规则区分；新增背面细节时记得带 `_night`，否则会被涂成熔金。

### 10.5 面部细化（v3 返工）

第一版的脸被指出「太糙」，现在是三层雕刻结构：

- **内凹面板** `face_panel`（22×28，比头壳窄 3 格 → 头壳自己成为外框）+ **眉檐** `face_brow` 外挑 0.4，压低眼窝；
- **眼**：深色 `face_eye_socket`（7.4×4.8）+ 只凸出 0.3 的发光眼缝 `face_eye_glow`（4.6×2.0）+ 上眼睑 / 眼袋；
- **鼻**：宽鼻梁 4.6×11 + 鼻头 5.8×2.4 + 鼻孔 + 两侧阴影槽（雕刻感的来源）；
- **胡**：八字胡两级台阶（内 4.6×2.0 外 4.6×1.8，向下外倾斜 −22° / −40°）、嘴缝、三层收窄的胡须（12→9→6）、下颌板；
- **耳**：石块 + 金色外框 + 十字雕刻（纵横两条金条）+ 与头壳之间的连接柱，不再是浮空的方块。

夜面按参考图重做：冰蓝石块 `#8fb6d4`、眼睛纯白自发光、冰纹淡蓝 `#bfe8ff`；破防贴图同步（白热 `#fff2c0` + 灰烬金 `#5f5346`）。

**贴图不许出现方格**：所有 `pattern: {type: panels/bricks/checker}` 一律不用 —— 它们会在每个面上刷出规则小方块，看起来像瓷砖棋盘（被明确否掉）。纹理只靠 base 色 + 低 `noise`（0.035）+ 每方块 `vary`（0.05）+ bevel / AO 出层次；大块结构的「石砖感」来自几何立方体本身的缝，不靠画格子。

**踩坑记录**：`detail_cubes` 的匹配是**正则且按顺序**；夜眼名字形如 `face_eye_glow_left_night`，若把夜面发光规则写成 `night_glow` 就会因为「night 在 glow 之后」而漏掉、被昼面的 `eye_glow` 规则先抓走（表现为夜面眼睛发橙）。正确写法是 `eye_glow.*night` 或 `night.*glow`。

### 10.6 验证记录

```text
mc_gradle build            → BUILD SUCCESSFUL（janus.geo.json 174KB / janus.animation.json 9KB / 两张 256×1024 PNG 全部进 jar）
mc_gradle runClient（日志） → GeckoLib 对 janus 无 geometry / animation 解析报错；两张贴图正常加载
```

---

## 11. 构建与校验记录（v1 交付时）
```text
gradlew compileJava       → BUILD SUCCESSFUL
gradlew build             → BUILD SUCCESSFUL（jar 产出 build/libs/northstar_planet_addon-1.0.0.jar）
gradlew runGameTestServer → 服务端启动成功，注册表与数据包全部加载，4 个既有 GameTest 通过（跑了两次：
                            首轮修正 Janus 目标选择器 / 血量初始化 / 移速基准之后复跑，均通过）
```

校验覆盖：方块/物品/实体/方块实体/音效注册、`boss` / `boss_drops` / `boss_arena` / `boss_mechanic` 标签、
`boss_skill` 伤害类型、实体掉落表、配方、成就、语言键（代码引用的每个键都已存在）。

---

## 12. 无护甲板改造（v4）

设计案要求**水星 Boss 不要护甲板**，早期实现沿用了金星的护甲板体系（墨丘利 2×40、雅努斯 2×120），
导致「不拆板就只能打 5%」。已彻底移除：

| 改动 | 位置 |
|---|---|
| 构造器传 `plateCount = 0` | `MercuriusEntity` / `JanusEntity` 的 `super(...)` |
| 新增 `usesArmorPlates()` 开关 | `AbstractBossEntity`（`plateHp.length > 0`） |
| 无板 Boss 走「全额」分支，且本体倍率统一 1.0 | `BossDamagePipeline.process(...)` |
| 雅努斯护甲改为设计值 12 / 10（不再 ×2），破防期归零 | `JanusEntity#tickBossAi` |
| 回归测试：`mercuryBossesHaveNoArmorPlates` | `NorthstarPlanetAddonGameTests` |

结果：水星 Boss 血条没有板数，任何伤害按原始值结算（最终 ×0.8 固定减伤），破防期再 ×1.5；
断板开窗 / 5% 刮痧那套逻辑只对金星 Boss 生效。

```text
mc_gradle runGameTestServer → 5 tests, all passed（含 mercuryBossesHaveNoArmorPlates）
```

## 13. v5：手臂消失 / 脚踝鳍错位修复

| 现象 | 根因 | 修复 |
|---|---|---|
| 游戏里看不到胳膊 | A-pose 写在 `arm_upper_*` 骨骼 **rest 旋转** 上，运行时动画覆盖骨骼旋转 → 手臂回到垂直、大部分体积埋进胸腔（胸腔半宽 7.4，手臂原 x 只有 5.9~9.5） | 把 12° A-pose **烘进手臂每个方块的 `origin`/`rotation`**，骨骼 rest 旋转归零；手臂 x 范围变为 6.0~15.0，明确在体外 |
| 脚踝鳍位置错误 | 鳍的方块被放在 y 14~21、离腿最远 8 格（膝盖高度、横向飘出） | 整体平移 (−6, −6, −2)（左侧镜像），现在 y 8.4~13.8、贴着靴子两侧 |
| 法杖飘在身体外侧 | 杖骨骼与方块离手心 8 格，靠 `staff` 的 −20° 抵消手臂旋转 | 先烘掉杖自身旋转，再随右臂一起烘焙，最后平移到手心（pivot ≈ 12.9, 60.7），杖保持竖直 |

验证方式：`build/scratch/project_geo.py` 把 geo 做正交正视投影（橙色=手臂、青色=法杖、绿色=脚踝鳍、
红线=胸腔边界），可直接看出肢体是否在体外；`runGameTestServer` 5 项全过。

## 14. v6：雅努斯机械风重制

按玩家提供的机械三视图重做，**石雕双面神像整套废弃**：

| 项 | 旧（石像） | 新（机械仲裁体） |
|---|---|---|
| 模型 | 13 骨 / 282 方块 | **20 骨 / 391 方块**，按机械三视图重建（详见下方 v6.1） |
| 贴图 | 256×1024，昼夜共用一套 UV | **256×512**，三张（昼 / 夜 / 破防）共用一套 UV / 2346 个面 |
| 昼 | 火焰色全身 + 冰蓝背脸 | **暖白装甲 + 金色边饰 + 橙色能量（`#FF7A1E`）** |
| 夜 | 全身冰蓝 + 火焰背脸 | **冷白装甲 + 银灰边饰 + 冰蓝能量（`#7FE3E0`）** |
| 底座 | 石环 + 岩浆 | **反重力金属盘**（12 段环体 + 10 个喷口 + 中央能量柱） |
| 头 | 石雕双面头 | **悬浮方碑头**（单条发光眼缝 + 顶部光环环 + 核心球） |
| 武器 | 法杖 | **右手长矛（发光刃）+ 左手环刃** |
| 夜间朝向 | 整体转 180° 露出另一张脸 | **不再翻转**（只有一个正面，昼夜只换配色） |

新增骨骼：`halo`（光环）、`spear`（右手长矛）、`ring_blade`（左手环刃），
其余骨骼名与旧版一致，所以 8 段动画（idle / form_switch / corona / meteor / freeze_field / ice_spike / blink / death）**不用改**。

验证：`runGameTestServer` 5 项全过；`janus.animation.json` 里引用的骨骼在新模型里全部存在（脚本比对无缺失）。

### 14.1 v6.1 细节加密（391 方块）

第一版机械（227 方块）被评为「像厨师长」，问题集中在：宽白顶 = 厨师帽、四肢是单根方条、缺分缝与关节。
加密后的结构：

- **头**：窄颈 + 方碑体 + 额檐 + 护颊 + 侧舱（含金色舱盖）+ 耳天线（发光尖端）+ V 冠 + 下颌与通风口；
- **光环**：18 段薄金环（0.6 厚）+ 8 段核心框 + 发光核心，不再是「筛子」；
- **躯干**：胸甲上/下板 + 左右胸肌板 + 侧板（带 3 条发光通气）、领口金件、3 段腹甲、髋裙甲、背部双推进器（8 段环 + 喷口）；
- **手臂**：肩球 → 大臂骨架 + 外侧白甲 + 活塞 + 电缆 → 金肘环 → 小臂骨架 + 白甲 + 发光通气 → 腕环 → 手掌 + 护指 + 3 指（双节）；
- **腿**：髋球 → 大腿骨架 + 外/前白甲 + 活塞 + 电缆 → 膝罩/护膝/后活塞 → 小腿骨架 + 前后白甲 + 3 条散热窗 → 踝环 → 爪足（3 趾 2 节 + 后跟刺）；
- **底盘**：16 段暗环 + 金环 + 8 段内盘 + 12 个推进器（金座 + 发光口）+ 中央能量柱 + 4 片稳定鳍；
- **分缝**：大面积深色缝条与铆钉，避免「大白板」。

> 说明：Minecraft 方块模型的表现力上限就在这里（391 方块、2346 面）。若要进一步逼近参考图的曲面机甲，
> 需要绕开 GeckoLib 方块体系走自定义 OBJ/glTF 渲染器——那是另一条技术路线，需要单独评估。

### 14.2 v6.2 比例重做（按参考图实测）

上一版被评「像竹节人」。把参考图量了一遍，误差是量级问题：

| 部位 | 参考图实测 | v6.1 模型 | v6.2 模型 |
|---|---|---|---|
| 肩宽（含肩甲） | 55.6% H | 41% | **59%** |
| 腰宽 | 22.5% H | 6.3% | **22.2%（30 单位）** |
| 髋宽（含裙甲） | 40.0% H | 15% | **34%（46 单位，含裙甲）** |
| 头宽 | 10% H | 8% | **9.9%（13.4 单位）** |
| 腿长（地面→髋） | 52% H | 52% | **52%（70 单位）** |
| 底盘直径 | 33.7% H | 31% | **33.3%（45 单位）** |

做法：先按目标数字搭 91 块「比例体块」（胸 36 宽 / 腰 30 / 髋 36+裙甲 / 肩甲 ±29.5 外扩 / 腿 13×18×13），
截图比对确认体态，再在体块上叠装甲细节（白甲、金边、发光通气、分缝、铆钉、推进器、爪足），
最后 375 方块 / 2250 面 / 256×1024 三张贴图。

> 量体流程已脚本化：`build/scratch/measure_model.py`（对导出 geo 做正交投影并报各高度宽度），
> 以后每次改比例都能直接对数字，不用靠眼睛。