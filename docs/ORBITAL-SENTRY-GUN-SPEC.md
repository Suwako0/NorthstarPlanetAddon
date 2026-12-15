# 轨道哨戒机枪（`orbital_sentry_gun`）实施规格书

> **适用工程**：`NorthstarPlanetAddon`（MC 1.21.1 / NeoForge 21.1.x / Create 6.0 / Northstar Redux 0.6.5 / GeckoLib 4.7+）
> **文档性质**：面向编码会话的**自包含执行规格书**。按本文件可以直接实现、注册、出资源、补测试。
> **前置文档**：`docs/VENUS-BOSS-ORBITAL-REDESIGN-SPEC.md`（轨道系统硬约束）、`docs/ORBITAL-PAYLOAD-EXTENSION.md`（载荷扩展方式）、`docs/ORBITAL-PAYLOAD-ART-PROMPTS.md`（美术提示词）。
> **当前代码基线**：`OrbitalPayload` / `OrbitalPayloads` / `OrbitalStockSavedData` 多弹种框架已存在，已有 7 款载荷（穿甲弹头、照明弹、集束弹、庇护舱、补给舱、气象弹、声呐柱）。本方案新增第 8 款：**轨道哨戒机枪**。

---

## 0. 定位与硬性约束

1. **可选收益载荷**：工业玩家的省力选项，不是任何 Boss 或探索内容的必需前置；没有它，击杀和探索都必须成立。
2. **全自动哨戒机枪**：空投落地、三脚架展开、自动索敌、有限弹药持续射击。**不是**玩家手持操作的固定炮位，**不是**轨道加特林弹幕。
3. **唯一新弹种**：物品注册名 = 载荷 id = 实体注册名 = `northstar_planet_addon:orbital_sentry_gun`，中文名「轨道哨戒机枪」。不新增第二个哨戒机枪变体。
4. **不越权**：
   - 不打断金星 Boss `RECOVERING` 回血（不调用 `onOrbitalPiercerInterrupt`）；
   - 不提供 `NOVA_CAST` 掩体（不参与 `isProtectedByPiercer` / 安全阴影计算）；
   - 不参与「无弹头硬打 8% 兜底打断」的累计（见 §4.3）；
   - 不破坏任何世界方块、不放临时方块、不放火、不爆炸、不改地形；
   - 不对玩家、玩家宠物造成伤害；无范围伤害。
5. **可被拆除的哨戒机枪（有血量、会被 Boss 拆掉）不在本方案范围**；v1 与穿甲柱/支援载荷一致：免疫常规伤害、到期或打空弹药自行回收。
6. **不破坏旧机制**：水星三 Boss（`usesOrbitalCycle() == false` 的 `AbstractBossEntity`）不在索敌范围内；不动穿甲柱判定常数、发射井结构校验/状态顺序、月/火/水三模块既有逻辑。
7. **所有玩法数值走服务端配置** `[orbital.sentryGun]`；渲染需要的下落高度/时长等通过 `SynchedEntityData` 同步，远端客户端不读服务端配置。
8. **美术资产用 Blockbench 生成**（按 `docs/MODELING-CONVENTION.md` 与本项目实体建模规范），不手写 geo 的 elements。

---

## 1. 玩家可见流程与实体状态机

### 1.1 流程

```
机械合成 orbital_sentry_gun（1 枚/次）
  → 送入任意维度露天 3×3×3 轨道发射井 → 40 tick 发射入库（按载荷 id 分槽）
  → 轨道定位信标潜行切换选中「轨道哨戒机枪」→ 普通右键 32 格准星落点
  → 扣 1 枚库存、进冷却 → 生成 OrbitalSentryGunEntity
  → FALLING（下落）→ DEPLOYING（展开）→ ACTIVE（索敌开火）
  → 弹药耗尽或寿命到期 → 冒烟回收（discard）
```

发射井、库存、信标切弹/冷却/库存退还全部复用现有框架，不改这些类的流程；只在 `OrbitalPayloads` 里 `register(new SentryPayload())`。

### 1.2 实体状态

```java
public static final int STATE_FALLING = 0;    // 空中下落（渲染器按 dropHeight 抬升，逻辑坐标停在落点）
public static final int STATE_DEPLOYING = 1;  // 落地后三脚架/枪管展开，不索敌、不开火
public static final int STATE_ACTIVE = 2;     // 索敌开火
```

- `DATA_STATE` 同步状态；`DATA_STATE_TICKS` 为当前状态已过 tick（ACTIVE 态即 `activeTicks`）。
- FALLING 完成时（`stateTicks >= fallTicks`）播落地音效/尘土/小冲击环，转 DEPLOYING。
- DEPLOYING 完成时（`stateTicks >= deployTicks`）播音效，转 ACTIVE，`stateTicks = 0`。
- ACTIVE 每 tick 推进 `activeTicks`；`activeTicks >= lifeTicks` 或 `ammo <= 0` 时进入回收并 `discard()`。
- 存档：状态、`stateTicks`、`ammo`、`ownerUuid` 必须写入 NBT；读档后下落高度/时长从配置重新同步。
- 物理契约与现有载荷一致：`noPhysics = true`、`setNoGravity(true)`、每 tick `setDeltaMovement(Vec3.ZERO)`、`isPushable() = false`、`push()` 空实现、`isInvulnerableTo()` 仅放行 `BYPASSES_INVULNERABILITY`、`hurt()` 在处决伤害下 `discard()`、`fireImmune() = true`。**不覆写 `canBeCollidedWith()`**（默认 false，不挡玩家移动、不作掩体）。
- **不接受方块支撑判定**：落点由信标射线解析（地面或命中点），实体不检查下方是否实心（与其他载荷一致），也不因悬空而坠落。

---

## 2. 索敌、瞄准与开火规则（服务端权威）

### 2.1 索敌

`acquireTarget(ServerLevel)`，在 ACTIVE 态满足 `target == null || activeTicks % scanIntervalTicks == 0` 时调用：

1. 扫描范围：以实体坐标为中心、边长 `2 × range` 的 AABB；再按 **3D 距离 ≤ range** 过滤。
2. 候选必须同时满足：
   - `entity instanceof LivingEntity living`，`living.isAlive()`，`!living.isSpectator()`；
   - `living instanceof Enemy`；
   - `!(living instanceof Player)`；
   - 不是 `OwnableEntity`（排除任何玩家拥有的宠物/驯服生物）；
   - **排除水星/旧机制 Boss**：若 `living instanceof AbstractBossEntity boss && !boss.usesOrbitalCycle()` 则跳过；
   - 若 `living instanceof AbstractBossEntity boss && boss.isDamageImmune()` 则跳过（不浪费弹药打无敌相位）；
   - 未被方块遮挡：从枪口点（`position + (0, 1.35, 0)`，再沿目标方向前移 0.5 格以避免打到自身）到目标碰撞箱中心做 `ClipContext.Block.COLLIDER / Fluid.NONE` 的 `level.clip`，命中点必须不近于目标中心（或直接 `living.hasLineOfSight(...)` 不可靠时用 clip 判定）。
3. 选分数最低者：
   `score = 3D 距离 + (living instanceof AbstractBossEntity ? bossPriorityPenalty : 0)`。
   —— 默认 `bossPriorityPenalty = 8.0`，清小怪优先，但附近没有小怪时会打金星 Boss。
4. 选定后把目标 id 存到实体字段（不保存 NBT，读档后重新索敌即可），并立即更新瞄准角。
5. 开火前必须再次校验当前目标：存活、在射程内、仍有视线；不满足则清空目标、本 tick 不开火（下一 tick 因 `target == null` 立即重新索敌）。

> **无主模式**：`ownerUuid == null` 时（仅测试/调试用）不索敌任何 `AbstractBossEntity`，只打普通敌对生物。正式派发永远传入玩家 UUID。

### 2.2 玩家归属检查

- ACTIVE 态每 20 tick 检查一次：`ownerUuid != null` 且 `server.getPlayerList().getPlayer(ownerUuid) == null`（玩家离线）时，立即播回收特效并 `discard()`（避免无主的哨戒机枪绕过玩家 DPS 预算）。
- 玩家在线但已死亡、处于旁观或已换维度时**不回收**，照常工作到弹药/寿命结束。
- 每次开火解析 `ServerPlayer owner = server.getPlayerList().getPlayer(ownerUuid)` 作为伤害来源的造成者（causing entity）；解析不到则本 tick 不开火。

### 2.3 瞄准

- 每个 ACTIVE tick 若目标有效，计算枪口指向目标碰撞箱中心的 yaw/pitch（MC 的 `Entity` 朝向约定：`yaw = atan2(dz, dx) * RAD_TO_DEG - 90`，`pitch = -atan2(dy, horizDist) * RAD_TO_DEG`），写入同步数据 `DATA_AIM_YAW` / `DATA_AIM_PITCH`。
- 枪口高度：视觉/逻辑枪口点 `position + (0, 1.35, 0)`；具体模型骨骼位置由渲染器对齐（见 §5），服务端只保证瞄准角与射线的方向正确。
- 目标丢失后保留最后一次瞄准角，不重置。

### 2.4 开火

- ACTIVE 态在 `activeTicks % fireIntervalTicks == 0` 时尝试开火（1 起始计数；默认 3 → 第 3、6、9… tick 开火）。若此时没有有效目标/视线/弹药或 owner 不可解析，跳过本次（不扣弹药、不重置计时）。
- 开火步骤（按顺序）：
  1. 用当前目标中心做 `ClipContext` 遮挡复检；若被方块挡住 → 清空目标并返回。
  2. 扣 1 发弹药（`ammo--`，同步 `DATA_AMMO`）。
  3. 伤害基数 = `attackDamage`；若目标是 `AbstractBossEntity`，再乘 `bossDamageMultiplier`（默认 0.5）。
  4. 构造伤害源 `ModDamageSources.orbitalSentryBullet(serverLevel, this, owner)`（直接实体 = 本哨戒机枪，造成者 = owner 玩家），`target.hurt(source, damage)`。
  5. 写同步数据：`DATA_AIM_YAW/PITCH`、`DATA_TRACER_LENGTH`（枪口到目标中心距离）、`DATA_FIRE_FLASH_TICKS = 2`（用于渲染枪口焰/曳光/后坐；服务端每 tick 递减到 0）。
  6. 播射击音效：`SoundEvents.CROSSBOW_SHOOT`，`SoundSource.PLAYERS`，音量 0.55、音高 0.55~0.63 随机；命中点用 `VfxNetwork.forceParticles` 撒 2~3 颗 `TechParticleOptions.spark(0xFFE59E, 0xFFFFFF, ...)` 火星。
  7. 不调用 `setBlock`、不生成爆炸、不破坏方块。
- 命中判定采用**必中 hitscan**（只做遮挡检测，不做散布/闪避），保证 GameTest 可确定性断言。
- 开火不移动实体、不推进状态；目标死亡后下一 tick 清空并重新索敌。

### 2.5 回收

- 弹药耗尽、寿命到期、owner 离线、或处决伤害时：在落点附近生成 `ParticleTypes.SMOKE`（约 14 个）+ `TechParticleOptions.spark` 少量，播放 `SoundEvents.IRON_GOLEM_DAMAGE`（0.8 音量、1.1 音高）后 `discard()`；不掉落物品、不改方块。

### 2.6 同时数量限制（派发时检查）

- `maxActivePerOwner`（默认 1）：遍历 `server.getAllLevels()` 与各 `ServerLevel#getAllEntities()`，统计 `e instanceof OrbitalSentryGunEntity s && ownerUuid.equals(s.getOwnerUuid()) && !s.isRemoved()` 的数量，达到上限则 `dispatch` 返回 `false`（信标自动退还库存、不进冷却）。
- `maxActivePerLevel`（默认 4）：统计目标维度 `level.getAllEntities()` 中所有 `OrbitalSentryGunEntity`（含 FALLING/DEPLOYING）数量，达到上限同样拒绝。
- 提供 `public static int countActiveFor(MinecraftServer server, UUID owner)` 与 `public static int countActiveInLevel(ServerLevel level)` 供派发与测试使用。

---

## 3. 数值与配置（`IndustryConfig`）

在 `IndustryConfig` 的轨道段 `builder.push("orbital")` 内新增一段 `builder.push("sentryGun")`（放在 `flarePod` 之后、外层 `pop()` 之前），字段与 getter 命名沿用现有 `ORBITAL_*` / `orbital*()` 风格：

| 配置项（TOML） | Java 字段 / getter 示意 | 默认 | 说明 |
|---|---:|---:|---|
| `cooldownTicks` | `ORBITAL_SENTRY_COOLDOWN_TICKS` / `orbitalSentryCooldownTicks()` | `200` | 信标呼叫冷却（tick），范围 0~72000 |
| `dropHeight` | `ORBITAL_SENTRY_DROP_HEIGHT` / `orbitalSentryDropHeight()` | `24.0` | 下落视觉起点高度（格），0~256 |
| `fallTicks` | `ORBITAL_SENTRY_FALL_TICKS` / `orbitalSentryFallTicks()` | `18` | 下落耗时（tick），0~1200 |
| `deployTicks` | `ORBITAL_SENTRY_DEPLOY_TICKS` / `orbitalSentryDeployTicks()` | `16` | 落地展开耗时（tick），0~1200 |
| `lifeTicks` | `ORBITAL_SENTRY_LIFE_TICKS` / `orbitalSentryLifeTicks()` | `900` | ACTIVE 态最长寿命（tick），≥1 |
| `ammo` | `ORBITAL_SENTRY_AMMO` / `orbitalSentryAmmo()` | `300` | 弹链总发数，1~2000 |
| `fireIntervalTicks` | `ORBITAL_SENTRY_FIRE_INTERVAL_TICKS` / `orbitalSentryFireIntervalTicks()` | `3` | 每几 tick 尝试开一枪，1~200 |
| `scanIntervalTicks` | `ORBITAL_SENTRY_SCAN_INTERVAL_TICKS` / `orbitalSentryScanIntervalTicks()` | `10` | 重新索敌周期，1~200 |
| `range` | `ORBITAL_SENTRY_RANGE` / `orbitalSentryRange()` | `18.0` | 索敌 3D 距离（格），4~64 |
| `attackDamage` | `ORBITAL_SENTRY_ATTACK_DAMAGE` / `orbitalSentryAttackDamage()` | `3.0` | 单发基础伤害（点），0.1~100 |
| `bossDamageMultiplier` | `ORBITAL_SENTRY_BOSS_DAMAGE_MULTIPLIER` / `orbitalSentryBossDamageMultiplier()` | `0.5` | 对 `AbstractBossEntity` 的额外倍率（再进 Boss 管线），0~1 |
| `bossPriorityPenalty` | `ORBITAL_SENTRY_BOSS_PRIORITY_PENALTY` / `orbitalSentryBossPriorityPenalty()` | `8.0` | 索敌评分里给 Boss 加的等效距离（越大越优先小怪），0~64 |
| `maxActivePerOwner` | `ORBITAL_SENTRY_MAX_PER_OWNER` / `orbitalSentryMaxPerOwner()` | `1` | 每名玩家全维度同时存在上限，1~8 |
| `maxActivePerLevel` | `ORBITAL_SENTRY_MAX_PER_LEVEL` / `orbitalSentryMaxPerLevel()` | `4` | 单维度同时存在上限，1~32 |

**派生参考值（默认）**：满输出 300 发 × 3.0 = 900 原始伤害 / 45 秒 = 20 原始 DPS；对 Boss 再 ×0.5 = 10 原始 DPS，进入 `BossDamagePipeline` 后还受四态倍率、R3 单次上限与 R4 每人 DPS 窗口约束。寿命 900 tick 与「每 3 tick 一发、共 300 发」刚好对齐；若开火因目标丢失而跳过，则弹尽前先到寿命。

---

## 4. 代码改动清单

### 4.1 新建文件

| 文件 | 内容 |
|---|---|
| `industry/orbital/OrbitalSentryGunEntity.java` | 实体与状态机（§1、§2） |
| `industry/client/model/OrbitalSentryGunModel.java` | GeckoLib `GeoModel<OrbitalSentryGunEntity>`，使用 `GeckoSelfLoad.resolve` 解析动画（照 `OrbitalFlareModel`） |
| `industry/client/renderer/OrbitalSentryGunRenderer.java` | 渲染器（§5） |
| `data/northstar_planet_addon/damage_type/orbital_sentry_bullet.json` | 自定义伤害类型 |
| `data/northstar_planet_addon/recipe/mechanical_crafting/orbital_sentry_gun.json` | 机械合成配方 |
| `assets/northstar_planet_addon/models/item/orbital_sentry_gun.json` | 物品模型（`item/generated` 或 3D 物品模型，照现有载荷选一种） |
| `assets/northstar_planet_addon/textures/item/orbital_sentry_gun.png` | 物品图标 16×16 |
| `assets/northstar_planet_addon/geo/entity/orbital_sentry_gun.geo.json` | Blockbench 导出实体模型 |
| `assets/northstar_planet_addon/textures/entity/orbital_sentry_gun.png` | 实体贴图 |
| `assets/northstar_planet_addon/textures/entity/orbital_sentry_gun_glowmask.png` | 发光层贴图（枪口/传感器/弹药指示） |
| `assets/northstar_planet_addon/animations/entity/orbital_sentry_gun.animation.json` | `deploy` / `idle`（可选 `recoil`）动画 |

### 4.2 修改文件

1. **`industry/orbital/OrbitalStockSavedData.java`**：新增常量
   `public static final ResourceLocation PAYLOAD_SENTRY_GUN = IndustryModule.id("orbital_sentry_gun");`（放在其他 `PAYLOAD_*` 常量之后；`ids()` 顺序由 `OrbitalPayloads` 注册决定）。
2. **`industry/orbital/OrbitalPayloads.java`**：静态块末尾（`SCANNER_POD` 之后）`register(new SentryPayload());`。`SentryPayload` 实现 `OrbitalPayload`：
   - `id()` 返回 `PAYLOAD_SENTRY_GUN`；
   - `cooldownTicks()` 返回 `IndustryConfig.orbitalSentryCooldownTicks()`；
   - `dispatch()`：先做 §2.6 的数量检查（任一失败直接 `return false`），再 `level.addFreshEntity(OrbitalSentryGunEntity.create(level, target, player.getUUID()))`，用动作条发 `message.northstar_planet_addon.orbital_designator.deployed_sentry`（参数：剩余库存），返回 `true`。
   - 不改 `PiercerPayload` / `FlarePayload` / `SupportDropPayload`。
3. **`industry/config/IndustryConfig.java`**：新增 §3 的 14 个字段、TOML 条目与 getter；顺手把轨道段顶部「5 款支援载荷」的注释更新为包含哨戒机枪的说明（只改注释）。
4. **`industry/registry/ModItems.java`**：`public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_SENTRY_GUN = ITEMS.register("orbital_sentry_gun", () -> new OrbitalSupportPayloadItem(Rarity.RARE, "tooltip.northstar_planet_addon.orbital_sentry_gun"));`（放在 `ORBITAL_SCANNER_POD` 之后）。
5. **`industry/registry/ModEntities.java`**：注册
   `ORBITAL_SENTRY_GUN = ENTITY_TYPES.register("orbital_sentry_gun", () -> EntityType.Builder.<OrbitalSentryGunEntity>of(OrbitalSentryGunEntity::new, MobCategory.MISC).sized(1.4F, 1.8F).clientTrackingRange(10).updateInterval(1).fireImmune().build("orbital_sentry_gun"));`
   （`updateInterval(1)` 保证瞄准角与开火闪光同步够顺）。
6. **`industry/registry/ModTabs.java`**：在轨道发射系统条目里 `output.accept(ModItems.ORBITAL_SENTRY_GUN.get());`。
7. **`industry/client/IndustryClientSetup.java`**：在 `onRegisterRenderers` 里
   `event.registerEntityRenderer(ModEntities.ORBITAL_SENTRY_GUN.get(), OrbitalSentryGunRenderer::new);`
8. **`venus/combat/ModDamageSources.java`**：新增
   ```java
   public static final ResourceKey<DamageType> ORBITAL_SENTRY_BULLET =
           ResourceKey.create(Registries.DAMAGE_TYPE, IndustryModule.id("orbital_sentry_bullet"));

   public static DamageSource orbitalSentryBullet(Level level, Entity directEntity, @Nullable Entity causingEntity) {
       Holder<DamageType> holder = level.registryAccess()
               .registryOrThrow(Registries.DAMAGE_TYPE)
               .getHolderOrThrow(ORBITAL_SENTRY_BULLET);
       return new DamageSource(holder, directEntity, causingEntity);
   }
   ```
   注意构造顺序是 `(type, directEntity, causingEntity)`：直接实体 = 哨戒机枪，`getEntity()`（造成者）= 玩家，这样 `BossDamagePipeline` 的 `attacker = source.getEntity()` 能拿到玩家、R4 记到玩家名下。
9. **`venus/combat/BossDamagePipeline.java`**（唯一需要动 Boss 管线的改动）：
   - `process()` 里对 `processOrbitalCycle(...)` 的调用改为传入 `DamageSource source`；
   - `processOrbitalCycle(AbstractBossEntity boss, DamageSource source, float amount, DamageKind kind, @Nullable Player player)`；
   - 在第 221 行附近的 RECOVERING 累计处增加条件：
     ```java
     if (state == AbstractBossEntity.OrbitalCycleState.RECOVERING && coreDamage > 0.0F
             && !(source.getDirectEntity() instanceof OrbitalSentryGunEntity)) {
         boss.recordRecoveryDamage(coreDamage);
     }
     ```
   - 不改水星分支、不改穿甲柱撞击分支、不改 R3/R4 逻辑。伤害源已被 `#northstar_planet_addon:ballistic` 收录，因此被分类为 `BALLISTIC`。
10. **`industry/orbital/OrbitalPayloadDropEntity.java`**：**不改**（哨戒机枪是独立实体，避免把 5 款支援载荷的 switch 越写越大）。
11. **资源/数据文件修改**：
    - `data/northstar_planet_addon/tags/damage_type/ballistic.json` 的 `values` 增加 `"northstar_planet_addon:orbital_sentry_bullet"`；
    - `data/northstar_planet_addon/tags/item/orbital_payloads.json` 增加 `"northstar_planet_addon:orbital_sentry_gun"`；
    - `assets/northstar_planet_addon/lang/zh_cn.json` / `en_us.json`：物品名、实体名、tooltip、部署播报、死亡消息；并把 `tooltip...orbital_designator.use` 里写死的冷却秒数改成通用描述（可加「见各载荷 tooltip」）。
12. **测试**：见 §7；需同步修改现有 `orbitalSystemRecipesAndLootTable` 里的 7 → 8 断言与配方清单。
13. **文档**：更新 `docs/ORBITAL-PAYLOAD-EXTENSION.md`（7 款 → 8 款、配置段、新测试名）与 `docs/ORBITAL-PAYLOAD-ART-PROMPTS.md`（总览表加第 8 行 + 追加哨戒机枪提示词节）。

### 4.3 伤害源与归属约定（容易做错，单独列）

- `orbital_sentry_bullet` 放在 `data/northstar_planet_addon/damage_type/orbital_sentry_bullet.json`，内容照 `boss_skill.json` 的结构：
  `{"exhaustion": 0.1, "message_id": "orbitalSentry", "scaling": "when_caused_by_living_non_player"}`；语言文件补 `death.attack.orbitalSentry`。
- 必须把该 id 加进 `tags/damage_type/ballistic.json`，否则 `DamageClassifier` 会按 `getDirectEntity()` 是实体（非 `LivingEntity`，是 `Entity`）落到 `OTHER`，拿不到弹道的 R3/R4 上限。
- 对 `AbstractBossEntity` 的伤害必须带玩家 causing entity；因此哨戒机枪在 owner 离线时回收、在 owner 解析失败时不开火。测试里的无主模式只允许打普通怪，且 `BossDamagePipeline` 对无主模式 Boss 不可达。
- 只在 `processOrbitalCycle` 的 RECOVERING 累计里排除本实体；伤害本身照常吃 `COMBAT 0.30 / RECOVERING 0.20 / VULNERABLE 1.50 / NOVA 0.50` 四态倍率与 R3/R4。

---

## 5. 客户端表现与资源规格

### 5.1 同步数据（`SynchedEntityData`）

| accessor | 类型 | 用途 |
|---|---|---|
| `DATA_STATE` | int | FALLING / DEPLOYING / ACTIVE |
| `DATA_STATE_TICKS` | int | 当前状态进度（部署动画、寿命进度） |
| `DATA_FALL_TICKS` | int | 下落耗时（服务端配置同步） |
| `DATA_DROP_HEIGHT` | float | 下落视觉起点高度（服务端配置同步） |
| `DATA_AMMO` | int | 剩余弹药（渲染/调试用，可选做弹链显示） |
| `DATA_AIM_YAW` | float | 瞄准偏航（度） |
| `DATA_AIM_PITCH` | float | 瞄准俯仰（度） |
| `DATA_FIRE_FLASH_TICKS` | int | 开火闪光剩余 tick（服务端开火时置 2，每 tick 递减） |
| `DATA_TRACER_LENGTH` | float | 本发曳光长度（枪口到目标中心距离） |

### 5.2 渲染器 `OrbitalSentryGunRenderer`

- 继承 `GeoEntityRenderer<OrbitalSentryGunEntity>`；`addRenderLayer(new AutoGlowingGeoLayer<>(this))`（需要 `_glowmask.png`）。
- `shouldRender`：FALLING 时恒 `true`（下落视觉高度最多 24 格，不能靠默认剔除盒）；其余走父类。`getBoundingBoxForCulling` 外扩 `(2.0, 2.5, 2.0)`。
- `render`：FALLING 时照 `OrbitalPayloadDropRenderer` 的公式
  `yOffset = dropHeight * (1 - progress^2)`，`progress = clamp((stateTicks + partialTick) / fallTicks, 0, 1)`，抬起模型绘制；其余状态正常绘制。
- 在 `preRender` 里用 `model.getBone("yaw")` / `model.getBone("gun")` 按 `DATA_AIM_YAW` / `DATA_AIM_PITCH` 设置旋转（**不**给这两根骨骼打动画关键帧，避免动画覆写；`deploy`/`idle` 只驱动三脚架与枪身部件）。
- 开火闪光：`DATA_FIRE_FLASH_TICKS > 0` 时在枪口点画发光枪口焰（`RenderType.lightning()` 或粒子），并从枪口沿瞄准方向画一条长度 `DATA_TRACER_LENGTH` 的细亮曳光线（用顶点条/细长方片，`RenderType.lightning()`，冷白到暖黄）；时长 2 tick，逐发刷新。曳光是纯客户端表现，不发额外网络包。
- 枪口点与骨骼名必须与 geo 一致：**骨骼 `base`（三脚架根）、`leg_front` / `leg_left` / `leg_right`、`yaw`（旋转座）、`gun`（枪身）、`muzzle`（枪口）**；模型正面方向与 `applyRotations` 的 yaw 约定在游戏内校准（参考现有 `OrbitalPiercerRenderer` / `OrbitalFlareRenderer`）。

### 5.3 模型、动画与美术要点

- 比例：总高约 **2.2 格**、三脚架展开宽约 **1.9 格**、枪管长约 1.2 格；1 单位 = 1/16 格，Blockbench 生成并导出。
- 剪影必须和现有 7 款载荷区分开：**三脚架 + 单根粗枪管 + 右侧弹药鼓 + 顶部小传感器**，不要做成又一个圆筒/舱体。
- 配色：暗钨钢 `#383C44 / #505662`、钛灰 `#8E96A0`、做旧黄铜 `#B68B3C / #7A5928`、警戒黄 `#E0B422`、弹药/枪口暖橙 `#FFE59E / #FF6A1E`、传感器青白 `#5CE6E0`（与穿甲柱/照明弹同一工业色系）。
- 动画：`deploy`（约 16 tick：三条腿撑开 + 枪身抬起）播放一次；`idle` 循环（轻微扫描/待机）；后坐可由渲染器按 `DATA_FIRE_FLASH_TICKS` 程序化位移 `gun` 骨骼（可选，不做也不影响验收）。
- 发光层 `_glowmask.png`：枪口、传感器、弹药指示条；`AutoGlowingGeoLayer` 自动使用。
- 物品图标：16×16，三脚架 + 短枪管剪影，暗钨钢/黄铜/橙黄点；物品模型照现有载荷用 `minecraft:item/generated` 即可（若想要立体物品模型则照 `orbital_designator.json` 的写法，二选一）。
- 在 `docs/ORBITAL-PAYLOAD-ART-PROMPTS.md` 的总览表加一行「8 | 轨道哨戒机枪 `orbital_sentry_gun` | 2.2 格高 × 1.9 格三脚架宽 | 三脚架 + 单粗枪管 + 侧弹药鼓 + 顶传感器 | 暗钨钢 + 黄铜 + 警戒黄 + 青白传感器 | 自动索敌 / 有限弹链清场」，并照该文件现有中文/英文三视图提示词格式追加第 8 节（纯 Blockbench 方块风、16×16 贴图、中性灰底、无粒子/无文字）。

---

## 6. 数据文件内容

### 6.1 伤害类型

`src/main/resources/data/northstar_planet_addon/damage_type/orbital_sentry_bullet.json`

```json
{
  "exhaustion": 0.1,
  "message_id": "orbitalSentry",
  "scaling": "when_caused_by_living_non_player"
}
```

### 6.2 配方（产出 1 枚）

`src/main/resources/data/northstar_planet_addon/recipe/mechanical_crafting/orbital_sentry_gun.json`

```json
{
  "type": "create:mechanical_crafting",
  "accept_mirrored": false,
  "category": "misc",
  "key": {
    "W": { "item": "northstar:tungsten_sheet" },
    "M": { "item": "create:precision_mechanism" },
    "B": { "item": "create:brass_casing" },
    "T": { "item": "northstar:titanium_ingot" },
    "C": { "item": "northstar_planet_addon:cosmic_alloy_ingot" }
  },
  "pattern": [
    "  W  ",
    "  M  ",
    " B B ",
    " T T ",
    "  C  "
  ],
  "result": {
    "count": 1,
    "id": "northstar_planet_addon:orbital_sentry_gun"
  },
  "show_notification": false
}
```

> 5×5 竖长「枪管—火控—机匣—三脚架—底座」构型；若 `create:mechanical_crafting` 要求所有行等宽，上面 5 行均为 5 列（空格是空槽）。配方产物必须为 `count: 1`。

### 6.3 语言键（zh_cn / en_us 都要）

| key | zh_cn 示例 |
|---|---|
| `item.northstar_planet_addon.orbital_sentry_gun` | 轨道哨戒机枪 |
| `entity.northstar_planet_addon.orbital_sentry_gun` | 轨道哨戒机枪 |
| `tooltip.northstar_planet_addon.orbital_sentry_gun` | 送入露天 3×3 轨道发射井，由轨道定位信标呼叫空投：自动索敌压制周围敌对生物的临时哨戒机枪（不破坏方块、不打断 Boss 回血、不提供大招掩体）。 |
| `message.northstar_planet_addon.orbital_designator.deployed_sentry` | 轨道哨戒机枪已锁定空投 · 该弹种剩余库存：%1$s |
| `death.attack.orbitalSentry` | %1$s 被轨道哨戒机枪击毁 |

另把 `tooltip.northstar_planet_addon.orbital_designator.use` 里的「穿甲弹头冷却 12 秒 / 照明弹冷却 8 秒」改为通用句（例如「冷却时间随所选载荷而变」），避免新增载荷后文案继续过期。

---

## 7. 测试与验收

### 7.1 更新现有测试

`NorthstarPlanetAddonGameTests.orbitalSystemRecipesAndLootTable`：

- `extraPayloads` 数组加入 `"orbital_sentry_gun"`；
- `OrbitalPayloads.ids().size() == 7` 改 `== 8`；
- 切弹循环次数 `7` 改 `8`（并更新提示文字与注释）；
- 配方路径数组加入 `"mechanical_crafting/orbital_sentry_gun"`；
- 循环里的 geo/贴图/物品模型/图标存在性检查会自动覆盖新载荷（要求资源路径严格为 `geo/entity/orbital_sentry_gun.geo.json`、`textures/entity/orbital_sentry_gun.png`、`models/item/orbital_sentry_gun.json`、`textures/item/orbital_sentry_gun.png`）。
- 其他断言（默认选中穿甲弹头、240/160 冷却常量等）保持不变。

### 7.2 新增 GameTest

1. **`orbitalSentryGunDeploysTargetsAndFires`**（`@GameTest(template = "dreamsleep_alter", timeoutTicks = 100)`）：
   - 在测试结构中心上方生成一只带 `setNoGravity(true)` 的僵尸（如 `(6.5, 3.0, 6.5)`），用 `OrbitalSentryGunEntity.create(level, targetAbs, null)`（无主模式）生成哨戒机枪并 `addFreshEntity`；
   - 手动循环 `entity.tick()` 覆盖 `fallTicks + deployTicks`（用 `IndustryConfig` 读取，默认 34）：断言状态进入 `STATE_ACTIVE`；
   - 再手动推进约 `fireIntervalTicks * 10` tick：断言僵尸血量下降（3 点/发，多次命中后死亡或明显掉血）、`entity.getAmmo()` 小于初始值、未误伤玩家（无玩家时无需断言）；
   - 在无目标后继续推进到寿命结束（循环 `lifeTicks + 若干`）：断言实体已 `isRemoved()`；
   - 不修改任何方块（可在测试前后记录落点下方方块状态并断言一致）。
2. **`orbitalSentryGunDoesNotProgressRecoveryThreshold`**（`@GameTest(template = "hephaestus_arena", timeoutTicks = 80)`）：
   - 用 `helper.spawn(ModEntities.APHRODITE, ...)` 生成 Boss 并 `boss.enterRecoveringState()`；
   - 生成一台无主哨戒机枪 `sentry`（不 `addFreshEntity` 也可以，或者直接放旁边），调用
     `boss.hurt(ModDamageSources.orbitalSentryBullet(level, sentry, null), 3.0F)`；
   - 断言 Boss 血量下降（证明伤害源经过球道 B 且不是环境伤害），且 `boss.getRecoveryDamageAccumulated()` 仍为 `0.0F`（哨戒机枪不计入硬打断累计）；连续多次调用仍为 0；
   - 对照：用普通 `level.damageSources().mobAttack(...)` 或其他非哨戒来源验证 `recordRecoveryDamage` 的正常路径不受影响（可由现有兜底测试覆盖，不必重复）。
3. 若实现时发现 `create(..., null)` 被 `dispatch` 限制影响：测试直接调用 `create` + `addFreshEntity`，不经过信标；生产 `SentryPayload.dispatch` 永远传玩家 UUID。

### 7.3 必须全绿的命令

```powershell
.\gradlew.bat compileJava
.\gradlew.bat test
.\gradlew.bat runGameTestServer --offline
.\gradlew.bat build
```

重点确认：新增两条测试通过；`orbitalSiloRequiresStructureAndSky`、`orbitalPiercerLifecycleAndImpact`、`orbitalPiercerInterruptsBossRecoveryAndBlocksNova`、`orbitalFlareDeploysInSkyAndMarksHostiles`、`orbitalSupportPayloadsDeploy`、`orbitalWeatherRodClearsVanillaRain`、`orbitalScannerSurveysRuinsAndOreVeins`、`orbitalShelterFieldProtectsAndClearsOnRemove`、`venusBossesUseOrbitalCycleWithoutPlates`、`orbitalSystemRecipesAndLootTable` 全部继续通过。

### 7.4 人工验收（游戏内）

- 信标潜行切换能看到第 8 个载荷「轨道哨戒机枪」与库存余量；
- 送入发射井能正常发射、库存分槽独立；
- 空投 → 落地 → 三脚架展开 → 自动转向 → 射击 → 弹尽冒烟回收的完整观感；
- 对 Boss 使用时，确认 Boss 血条掉血但不会触发回血打断累计/破防窗口（配合 `BossDamagePipeline` 的 trace 或日志）；
- 同时呼叫第二台被拒绝（库存/冷却均不消耗）；玩家下线后哨戒机枪在下一次 20 tick 检查时回收。

---

## 8. 实施顺序（建议）

1. `IndustryConfig` 字段 + getter（先让代码可编译）；
2. 伤害类型 JSON + 两张 tag（ballistic / orbital_payloads） + 配方 JSON + 语言键；
3. 注册：`OrbitalStockSavedData.PAYLOAD_SENTRY_GUN`、`ModItems`、`ModEntities`、`ModTabs`、`OrbitalPayloads.SentryPayload`；
4. `OrbitalSentryGunEntity` 服务端逻辑（先用占位 geo/贴图保证资源存在，跑通部署/索敌/开火/回收）；
5. `ModDamageSources.orbitalSentryBullet` + `BossDamagePipeline` 排除累计；
6. Blockbench 出模型/贴图/动画 + 物品图标 + `OrbitalSentryGunModel` / `OrbitalSentryGunRenderer` + 客户端注册；
7. 测试（先更新现有 7→8 断言，再加两条新测试）；
8. 文档更新（`ORBITAL-PAYLOAD-EXTENSION.md`、`ORBITAL-PAYLOAD-ART-PROMPTS.md`）与构建验收。

### 已知边界与后续可扩展（不在本期）

- 哨戒机枪实体所在区块卸载时会暂停 tick（与其他轨道载荷一致）；寿命计时随区块重新加载继续，不做额外区块加载票据。
- 若以后要「可被 Boss 拆掉」：需要给实体加血量、接收 `LivingEntity` 伤害、并让 Boss 的 AoE 技能主动调用破坏入口（目前 Boss 技能只针对玩家），属于独立扩展，不要在本期顺手加。
- 可后续扩展：哨戒机枪型号（机枪/重机枪/火箭巢）共用同一实体按配置/载荷 id 区分；本期只注册 `orbital_sentry_gun` 一种。
