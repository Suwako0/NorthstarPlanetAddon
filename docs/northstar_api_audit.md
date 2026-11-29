# Northstar Redux 源码审计报告（自动往返火箭 / Automatic Shuttle）

> 审计对象：`libs/northstar-0.6.5+1.21.1.jar` 对应的源码包
> `.research/downloads/northstar-0.6.5+1.21.1-sources.jar`（解包于 `.research/src/northstar-065/`）。
> 本报告只记录**真实存在**的类、字段与方法，以及与规格书的差异。规格书中出现的
> `NorthstarRocketAdapter` 等接口是设计层概念，不是 Northstar 的 API。
>
> 审计环境：Minecraft 1.21.1 / NeoForge 21.1.249 / Create 6.0.10 / Northstar Redux 0.6.5。
> 审计日期：2026-11-29。

## 0. 结论速览（先看这里）

| 规格要求的能力 | Northstar 0.6.5 的实际入口 | 可用性 |
|---|---|---|
| 识别“已着陆/可操作”的火箭 | `RocketContraptionEntity#getStatus()` == `LaunchStatus.WAITING` | ✅ 公开方法 |
| 火箭运行时对象 | `RocketContraptionEntity`（实体）+ `RocketContraption`（数据） | ✅ 公开类 |
| 火箭稳定标识 | `Entity#getUUID()`（跨维度 `changeDimension` 由 `restoreFrom` 保留 UUID） | ✅ 可用 |
| 读取火箭重量/推进器/隔热/导航/自动着陆器 | `RocketContraption` 的 `weight / thrusterCount / heatShielding / hasInterplanetaryNavigator / hasAutoLander` 均为 `public` 字段 | ✅ 公开字段 |
| 读取火箭燃料 | `RocketContraption#calculateAvailableFuel()`（返回总 gJ） | ✅ 公开方法 |
| 读取/写入火箭储罐 | `RocketContraption#getStorage().getFluids()` → `MountedFluidStorageWrapper implements IFluidHandler` | ✅ 公开链，可 `fill/drain` |
| 原生航段燃料需求 | `RocketContraption#calculateRequiredFuel(Planet, PlanetDimension, Planet, PlanetDimension)` → `FuelCost#total()` | ✅ 公开方法 |
| 原生发射条件检查 | `RocketContraption#isClearForLaunch(Level, Level)` | ✅ 公开方法 |
| 燃料合法性 / `gj_per_mb` | `FuelType.getFuelType(Fluid)` → `FuelType#gjPerMb()` | ✅ 公开静态方法 |
| 目的地表示 | `RocketDestination(ResourceLocation dim, @Nullable BlockPos pos, @Nullable Direction dir)` | ✅ 公开 record |
| **无人驾驶发射** | `RocketContraptionEntity#control(...)` 需要 `Player`，且校验玩家距离 ≤ 8 格 | ⚠️ **需最小范围反射适配**（见 §7） |
| 着陆完成事件 | 无原生事件；只有 `LaunchStatus` 状态机与 `contraption.origin` 在着陆时被置空 | ❌ **无事件，用状态轮询**（见 §8） |
| 火箭内部流体能力（NeoForge Capability） | 不对外暴露；仅 `Contraption` 内部 `MountedStorageManager` 持有 | ⚠️ 只能通过 `getContraption().getStorage()` 访问 |

**核心结论：**

1. 识别火箭、读取重量/组件、读取当前燃料、计算原生航段需求、写入火箭储罐，**全部可以通过公开 API 完成**，
   不需要 Mixin。
2. **无人发射没有公开入口**。原生入口 `control(...)` 必须传入一个 `Player` 实例并校验距离，
   这是唯一需要“最小范围适配”的地方：附属模组复刻原生发射前置校验后，
   通过反射设置 `countdown` / `launchingPlayer` 并调用 `setStatus(LaunchStatus.COUNTDOWN)`。
   这段代码被完整封装在 `NorthstarRocketAdapter#requestNativeLaunch` 内。
3. **没有着陆完成事件**。只能轮询 `RocketContraptionEntity#getStatus()`，轮询频率按规格书
   每 10 tick 一次、且只在端点区块已加载时执行。
4. 原生发射流程的燃料扣减发生在 `COUNTDOWN → ASCENDING` 的切换瞬间
   （`RocketContraption.consumeFuel`），因此**必须真正走原生倒计时**，不能直接跳到 `ASCENDING`，
   否则会产生“无燃料飞行”的漏洞。这也是反射适配只设置 `countdown` 而不改状态机的原因。

---

## 1. 目标环境与依赖锁定

| 项 | 值 | 来源 |
|---|---|---|
| Minecraft | 1.21.1 | `gradle.properties` `minecraft_version` |
| NeoForge | 21.1.249 | `gradle.properties` `neo_version` |
| Create | 6.0.10（`create-1.21.1-6.0.10.jar`） | `libs/` |
| Northstar Redux | 0.6.5+1.21.1 | `libs/northstar-0.6.5+1.21.1.jar` |
| Flywheel / Ponder / Registrate / GeckoLib | 1.0.6 / 1.0.82 / 1.3.0+67 / Grwn5rUB | `libs/` |
| 构建 | NeoForge ModDev 2.0.144, Java 21 | `build.gradle` |

`libs/` 里的联动模组 jar 一律 `compileOnly + runtimeOnly`，不会进入发布 jar，
因此**本功能必须自己处理 Northstar 缺失时的降级**（本文档 §9）。

---

## 2. Rocket Station（火箭核心）

| 对象 | 类 | 位置 |
|---|---|---|
| Block | `com.lightning.northstar.block.tech.rocket_station.RocketStationBlock` | 注册名 `northstar:rocket_station` |
| BlockEntity | `...RocketStationBlockEntity extends SmartBlockEntity` | 持有 `SimpleContainer container(2)`、`RocketDestination destination`、`AssemblyException lastException` |
| Menu | `...RocketStationMenu extends MenuBase<RocketStationHolder>` | `northstar:rocket_station` |
| Screen | `...RocketStationScreen extends AbstractSimiContainerScreen<RocketStationMenu>` | 客户端 |
| 配置包 | `...RocketStationEditPacket implements ServerboundPacketPayload` | C2S，写 `destination` |

关键方法：

```java
// RocketStationBlockEntity
public RocketContraption assembleContraption();   // 组装校验 + 生成 RocketContraption（不落世界）
public void assemble();                          // 生成 RocketContraptionEntity 并移除世界方块
```

- 组装入口就是 `assembleContraption()` → `RocketContraption#assemble(Level, BlockPos)` →
  `searchMovedStructure(...)`。**附属模组不参与、不绕过组装检查**。
- `RocketStationMenu.open(ServerPlayer, SimpleContainer, BlockPos, RocketContraption,
  @Nullable RocketStationBlockEntity, @Nullable RocketContraptionEntity)` 已有静态入口，
  但需要 `RocketStationHolder`（`MenuBase` 体系）——**扩展它需要改 Northstar 的菜单类，不安全**，
  因此本实现按规格书 3.1 的退路，新增独立控制器方块（见 §11）。

## 3. 火箭运行时数据结构

```java
public class RocketContraptionEntity extends AbstractContraptionEntity   // 世界里的火箭实体
public class RocketContraption extends TranslatingContraption            // 火箭数据（重量、组件、目的地、储罐）
```

`RocketContraption` 的公开字段（审计确认全部 `public`，无需反射）：

```java
public boolean hasControls;
public boolean infiniteFuel;
public boolean hasAutoLander;              // ← Auto Lander 判定
public boolean hasInterplanetaryNavigator; // ← 星际导航判定
public int thrusterCount;
public int computerCount;
public float heatShielding;
public float weight;
public RocketDestination destination;
public RocketDestination origin;
```

> ### ⚠️ 坑：`hasControls` 不持久化（v1.1 修复的严重 bug）
>
> `hasControls` 只在组装时的 `capture()` 里被置 `true`；
> `RocketContraption#writeNBT` 写入的是 `InfiniteFuel / HasAutoLander / HasInterplanetaryNavigator /
> ThrusterCount / ComputerCount / HeatShielding / Weight / Destination / Origin`，
> **没有 `HasControls`**，`readNBT` 自然也不读它。
>
> 后果：火箭**跨维度或世界重载后** `contraption.hasControls` 永远为 `false`。
> 任何用它做“能不能发射”的判断都会变成：
> **第一次发射成功 → 到另一端后 / 返回后，自动流程永远报“Northstar 拒绝发射”，但玩家手动还能发射**
> （因为原生 `control()` 根本不检查这个字段，只有组装阶段的 `assembleContraption()` 检查）。
>
> 本模组的处理：`NorthstarRocketAdapter#hasControls` 改为**扫描 contraption 的方块**
> （找 `RocketControlsBlock`），不再读那个字段。
>
> 其余组件字段（`hasAutoLander` / `thrusterCount` / `heatShielding` / `weight` /
> `hasInterplanetaryNavigator` / `infiniteFuel`）都是持久化的，可以放心读。

`RocketContraptionEntity` 的公开方法：

```java
public static RocketContraptionEntity create(Level, Contraption);
public RocketContraption getContraption();
public LaunchStatus getStatus();
public void setStatus(LaunchStatus);
public int getCountdown();
public float getVelocity();
public boolean areThrustersEnabled();
public Map<UUID,Vec3> getVirtualSeats();
public BlockPos getAnchorPosition(BlockPos waypointPos, @Nullable Direction waypointDir);
public boolean isOutOfWorld();
public boolean control(BlockPos controlsLocalPos, Collection<Integer> heldControls, Player player);
```

## 4. 发射入口与状态机

原生发射链（`RocketContraptionEntity#control`，`LaunchStatus.WAITING` + `heldControls.contains(4)` 即空格）：

1. `contraption.destination != null`，否则拒绝（`northstar.contraption.rocket.launch.no_destination`）。
2. 目的维度可加载（`ServerLevel` 非空）。
3. 同维度同坐标拒绝。
4. `destination.pos() != null && destination.dir() != null` 时要求该点存在 `northstar:rocket_waypoint` POI。
5. `contraption.isClearForLaunch(originLevel, destinationLevel)` 必须通过（燃料/推进器/隔热/星际导航）。
6. `mountPassengers()`（把火箭包围盒内的实体塞进座位）。
7. `contraption.origin = new RocketDestination(level.dimension().location(), blockPosition(), null)`。
8. `launchingPlayer = player.getUUID()`，`countdown = LAUNCH_COUNTDOWN_TICKS + 1`（= 201）。
9. `setStatus(LaunchStatus.COUNTDOWN)`。

`LaunchStatus`（`com.lightning.northstar.contraption.rocket.LaunchStatus`）只有 4 个值：

```java
WAITING,      // 停在地面/已着陆（含“刚组装完成”）
COUNTDOWN,    // 倒计时（20 秒 = 400 tick? 常量 LAUNCH_COUNTDOWN_TICKS = 10*20 = 200）
ASCENDING,    // 上升 → 跨维度 → DESCENDING
DESCENDING    // 下降 → 着陆后回到 WAITING
```

- **“已着陆”唯一可靠的判据就是 `status == WAITING`**，没有单独的 LANDED。
- 着陆点在 `DESCENDING` 分支里由 `calculateLandingHeight(...)` 决定；`doStop` 时
  `setStatus(WAITING)`、`dismountPassengers()`、`contraption.origin = null`。
- 燃料扣减在 `COUNTDOWN` 倒数到 0 时执行：
  `RocketContraption.consumeFuel(contraption.getStorage().getFluids(), fuel)`。
- 坠毁：`hasCollided && |velocity|*20 > landingMaxSafeSpeed && !hasAutoLander` → `explode()`，
  实体 `disassemble()`。**自动航线必须能识别“火箭实体消失/被拆解”**。

`RocketContraptionEntity` 的实体 UUID：原版 `Entity#changeDimension` 通过 `restoreFrom` 复制 UUID，
跨维度后 UUID 不变；实体随区块存档持久化。**因此 `getUUID()` 可以作为稳定火箭标识**
（唯一例外：玩家主动拆解后重新组装，会得到新 UUID —— 这一点写进「已知限制」）。

## 5. 目的地模型

```java
public record RocketDestination(ResourceLocation dim, @Nullable BlockPos pos, @Nullable Direction dir)
```

- `pos == null`：保持当前坐标的“直飞”。
- `pos != null && dir != null`：以 `rocket_waypoint` 方块 + 朝向定义的锚点，**要求 POI 存在**。
- `pos != null && dir == null`：**绝对坐标着陆**（返程票 `RETURN_DESTINATION` 就是这个形态），
  **不要求 POI**。火箭在目标维度按 `getAnchorPosition(pos, null) == pos` 作为锚点，
  再按 `calculateLandingHeight` 决定落地 Y。

→ 实现选择：**用 `new RocketDestination(dim, dockPos, null)` 作为自动航线目的地**，
这样不需要玩家在每个落点额外放一个 `rocket_waypoint`，也不会被 POI 检查拒绝，
同时落点固定可预测（规格书 7.2 允许“没有合法着陆点时禁止启用”，我们给出了更强的方案：
落点 = 加注接口坐标本身）。

## 6. 燃料系统

### 6.1 Fuel Type（数据驱动）

```java
public record FuelType(List<String> fluids, float gjPerMb, float combustionEngineUse, float combustionEngineRpm)
public static FuelType getFuelType(Fluid fluid)   // 静态缓存，仍流体（still）为键
public static void recacheFuels(RegistryAccess)   // 数据包重载时刷新
```

- 注册表：`NorthstarRegistries.FUEL`，数据目录 `data/<ns>/northstar/fuel_type/*.json`。
  现有 11 个定义：`biofuel, cdg_biodiesel, cdg_diesel, cdg_gasoline, hydrocarbon, hydrogen,
  liquid_hydrogen, methane, tfmg_diesel, tfmg_gasoline, tfmg_kerosene, tfmg_naphtha`。
- `gj_per_mb` 是“每 mB 提供的 gJ”，火箭燃料必须 `> 0`；只有 `combustion_engine_use` 的燃料不算火箭燃料。
- 缓存键是 `FluidHelper.convertToStill(fluid)`，所以判断前要归一化到 still 流体。

### 6.2 火箭储罐

```java
Contraption#getStorage() -> MountedStorageManager
MountedStorageManager#getFluids() -> MountedFluidStorageWrapper (implements IFluidHandler)
```

- 该 wrapper 是 `CombinedTankWrapper` 子类，支持 `getTanks / getFluidInTank / getTankCapacity /
  fill / drain`，直接对应火箭内所有流体储罐（Create 流体罐、流体舱等）。
- 写入即写进 contraption 的挂载存储，随火箭实体 NBT 存档；**无需额外能力注册**。
- 注意：客户端不会自动同步流体量（`RocketSyncPacket` 不含流体），但这不影响服务端逻辑。

### 6.3 航段燃料需求（原生公式，不复制）

```java
public FuelCost calculateRequiredFuel(Planet planetFrom, PlanetDimension dimensionFrom,
                                     Planet planetTo, PlanetDimension dimensionTo)
public float calculateAvailableFuel()
public boolean isClearForLaunch(Level origin, Level destination)
```

`FuelCost`（record）字段：`takeoff / travel / landing / efficiency`，`total() = (takeoff+travel+landing)*efficiency`。

- 距离来自 `planetFrom.position.distance(planetTo.position)`，而 `PlanetTracker#tick` 每 tick 按
  `level.getDayTime()` 重新计算轨道位置 → **需求会随时间变化**，所以规格书「发射前必须重算」是必要的。
- 重力取 `PlanetDimension#gravityScale()`，下限 0.05。
- 系数来自 `NorthstarConfigs.server()`：`takeoffFuelScale=30`、`landingFuelScale=10`、`travelFuelScale=10`、
  `thrusterPower=500`、`targetingComputerEfficiency=0.4`、`targetingComputersNeeded=48`。
  **附属模组不重复暴露这些配置**。

### 6.4 需求换算

```text
requiredEnergy(gJ) = calculateRequiredFuel(...).total()
requiredMb        = ceil(requiredEnergy / fuelType.gjPerMb())
targetMb          = ceil(requiredMb * safetyMultiplier)
```

## 7. 无人发射：可用性与适配方案

**事实：** `control(...)` 是全服唯一的“起飞”入口，签名要 `Player`，且：

```java
if (player.isSpectator() || !toGlobalVector(...).closerThan(player.position(), 8) || heldControls.contains(5))
    return false;
```

**结论：** 不伪造玩家就无法调用 `control(...)`。规格书 0 节第 4 条要求默认不伪造玩家；
`FakePlayer` 还得满足“距离 ≤ 8 格”，等于要凭空造一个实体放在火箭旁边，副作用（事件、AI、
`level.getEntities` 可见性）比反射大得多。

**采用方案（最小范围适配，无 Mixin）：**

在 `NorthstarRocketAdapter#requestNativeLaunch` 中复刻原生 1–7 步的前置校验（全部用公开 API），
然后只做两件反射：

| 反射目标 | 类型 | 原因 |
|---|---|---|
| `RocketContraptionEntity.countdown` | `private int` | 没有 setter；不设值则 `COUNTDOWN` 分支永远数不到 0 |
| `RocketContraptionEntity.launchingPlayer` | `private @Nullable UUID` | 只在统计/报错信息里用，设为 `null` 表示“无人” |
| `RocketContraptionEntity.mountPassengers()` | `private void` | 保持与原生一致的座位行为 |

- 反射句柄在类加载时缓存一次，失败则记录一次 WARN 并让航线进入 `LAUNCH_REJECTED` 错误，
  绝不静默降级。
- 目标字段名在 NeoForge 运行时使用官方（Mojang）映射，因此 `"countdown"` / `"launchingPlayer"`
  在开发环境与生产环境一致。
- 该适配**不修改** Northstar 的状态机、飞行逻辑与燃料扣减：真正的耗油仍由原生
  `COUNTDOWN → ASCENDING` 触发。

**被否决的方案：** 直接 `setStatus(ASCENDING)` —— 会跳过 `consumeFuel`，产生“免费飞行”漏洞。

## 8. 着陆检测：没有事件

- 全仓检索 `NorthstarCommonEvents` 与 `events/`：没有火箭起飞/着陆事件。
- `RocketDestinationPacket` / `RocketSyncPacket` 都是**单向 S2C 状态同步**，不是可监听的游戏事件。
- 因此停靠检测采用：端点区块已加载 → 每 `dockDetectionIntervalTicks`（默认 10）在
  接口周围固定检测盒内 `level.getEntitiesOfClass(RocketContraptionEntity.class, box)`，
  再逐个要求 `getStatus() == WAITING` 且 UUID 与航线绑定一致。
- **不做全维度扫描**，不做无限半径搜索。

## 9. 依赖关系与降级策略

`gradle.properties` / `libs/` 里的 Northstar 是 `compileOnly + runtimeOnly`，但
`neoforge.mods.toml` 把它声明为 `required`（`northstar_version_range=[0.6.5,)`）。
也就是说：**Northstar 缺失时本模组整体不加载**，不会出现“只有自动往返功能崩”的情况。
因此 `industry` 模块可以直接引用 Northstar 类，不需要为每个类做反射守卫。

唯一需要运行期守卫的是 §7 里那三个 `private` 成员：反射句柄解析失败时，
`NorthstarRocketAdapter#launchSupportAvailable()` 返回 false，
`ShuttleControllerService#enable` 会直接拒绝启用并给出
`gui.northstar_planet_addon.shuttle.msg.reason.launch_unsupported` 提示，
而不是在运行中静默失败。

## 10. 与规格书的差异与取舍

| 规格书 | 实际 | 处理 |
|---|---|---|
| 优先扩展 Rocket Station 菜单 | `RocketStationMenu extends MenuBase<RocketStationHolder>`，`RocketStationHolder` 是 record，无扩展点 | 按 §3.1 退路：独立 **Shuttle Controller** 方块 |
| 停靠检测优先用事件 | 无事件 | 端点区块内低频轮询 `LaunchStatus.WAITING` |
| 端点应为 `GlobalPos` | `GlobalPos` 只存 `ResourceKey<Level> + BlockPos` | 直接用 `GlobalPos`；目的地用其 `dimension().location()` + `pos()` |
| 复用 Rocket Waypoint | Waypoint 需要 POI + 玩家手动放置 | 用 `RocketDestination(dim, pos, null)` 绝对坐标，免 POI |
| 无人发射不得 FakePlayer | `control()` 需要 Player | 反射设置 `countdown`，其余全部走原生状态机 |
| 规格：端点通过“读取当前停靠点/航点”设置 | 实现 v2：加注接口登记到 SavedData，控制器界面列出**全部接口**（别名+维度+坐标）直接点选绑定 | 见 §11；即使接口所在区块未加载也能列出与绑定 |
| 规格：启用时自动识别某艘火箭 | 实现 v2：玩家在控制器界面**显式绑定火箭核心**，再判定该火箭是否可用（控制台/Auto Lander/推进器/隔热/导航） | 见 `NorthstarRocketAdapter#evaluateUsability` |
| 规格：达到下一程需求即停止加注 | 实现 v2：把火箭储罐**加满**（目标 = 当前 + 可用剩余容量），同时要求存量 ≥ 需求×安全系数 | 见 `NorthstarFuelAdapter.FuelPlan` |
| 规格：两端各自加注返程燃料 | 实现 v3：**单边加油**——只有始发站（端点 A）加油且必须备足「去 + 回」两段原生需求之和；远端（端点 B）接口只做停靠定位，拒收燃料 | 见 `NorthstarFuelAdapter.plan(..., roundTrip, requireFull, ...)` 与 `RefuelingDockBlockEntity#isRemoteOnlyDock` |

## 11. 本实现选择的类与调用链（供交叉检查）

```text
ShuttleControllerBlockEntity            (industry/blockentity)
  └─ ShuttleRouteSavedData              (industry/shuttle/data, Overworld SavedData)
       └─ ShuttleRouteData
  └─ ShuttleBindOptionsPayload (S2C)    (可选接口 / 可选火箭列表)

RefuelingDockBlockEntity                (industry/blockentity)
  ├─ FluidTank buffer (input-only capability)
  ├─ onLoad → RefuelingDockRegistry.ensure(...)      (别名 / 端点归属的唯一权威)
  └─ tick → sendStatusToViewers()

RefuelingDockRegistry                   (industry/shuttle/data, Overworld SavedData)
  └─ DockRecord { GlobalPos, alias, routeId, side }

ShuttleStateMachine
  ├─ isDockBound(...) ← RefuelingDockRegistry
  ├─ NorthstarRocketAdapter#findByUuid / findLandedNear / collectNear
  ├─ NorthstarFuelAdapter#plan(...)                (加满 + 起飞门槛)
  ├─ RefuelingService#transfer(...)
  └─ NorthstarRocketAdapter#requestNativeLaunch(rocket, destination)

ShuttleControllerService
  ├─ bindEndpoint(...)  → RefuelingDockRegistry.bind + route.setEndpoint
  ├─ bindRocket(...)    → route.setRocketIdentity + evaluateUsability
  └─ enable(...)        → 端点/接口/火箭/可用性 四组校验
```

## 12. 审计用到的源码位置（可复查）

源码包已随仓库保存：`.research/downloads/northstar-0.6.5+1.21.1-sources.jar`。
需要复查时解包即可（审计过程用的就是这份 jar，审计后已清理解包目录）：

```powershell
mkdir .research/src/northstar-065
cd .research/src/northstar-065
& "$env:JAVA_HOME\bin\jar.exe" xf ..\..\downloads\northstar-0.6.5+1.21.1-sources.jar
```

关键文件（相对 `com/lightning/northstar/`）：

```
  contraption/rocket/RocketContraptionEntity.java     ← 状态机、control()、着陆
  contraption/rocket/RocketContraption.java           ← weight/thruster/fuel/目的地
  contraption/rocket/RocketDestination.java           ← 目的地模型
  contraption/rocket/FuelCost.java
  contraption/rocket/LaunchStatus.java
  contraption/FuelType.java                           ← gj_per_mb
  block/tech/rocket_station/RocketStationBlockEntity.java
  block/tech/rocket_station/RocketStationMenu.java
  block/tech/rocket_station/RocketStationEditPacket.java
  block/tech/rocket_controls/RocketControlsBlockEntity.java
  block/tech/auto_lander/AutoLanderBlock.java
  block/tech/rocket_waypoint/RocketWaypointBlock.java
  planet/Planet.java / planet/PlanetTracker.java / planet/data/PlanetDimension.java
  accessor/NorthstarLevel.java                        ← northstar$planet() / northstar$dimension()
  content/NorthstarBlocks.java                        ← rocket_station / rocket_controls / auto_lander 注册
  content/NorthstarPois.java                          ← rocket_waypoint POI
```

NeoForge 侧签名（`FluidTank` / `IMenuTypeExtension` / `RegisterMenuScreensEvent` /
`RegisterCapabilitiesEvent`）核对自
`~/.gradle/caches/modules-2/files-2.1/net.neoforged/neoforge/21.1.249/*-sources.jar`。
