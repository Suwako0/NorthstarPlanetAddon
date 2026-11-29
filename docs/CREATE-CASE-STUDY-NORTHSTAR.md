# Create: Northstar Redux 0.6.5+1.21.1 源码技术分析（案例 C：星球与太空附属）

> 目标读者：写「北极星星球附属」的我们。本模组不是普通小附属，而是**我们依附的上游主模组**——理解它的星球数据模型、环境系统和火箭状态机，才能知道我们的月球/水星/火星/金星内容线哪些能纯数据接入、哪些必须写 Java。
> 分析对象：**Create: Northstar Redux**（中文常译「机械动力：北极星-重制版」，也就是本项目 `mods.toml` 里 `northstar [0.6.5,)` 依赖的那个 mod），版本 `0.6.5+1.21.1`。
> 源码来源（两份互校，均为真实源码）：
> - GitHub tag `v0.6.5+1.21.1`，HEAD `cd056dc875995a1f93ae2306ace480112bc78079`（Make iron spacesuits dyeable），克隆在 `.research/src/northstar-github/`（含 `build.gradle.kts`、`src/main/java-templates`、资源与 `interfaces.json`）。
> - Modrinth 官方 `-sources.jar`（9,997,149 字节，version id `DnRbB3Dp`），下载在 `.research/downloads/northstar-0.6.5+1.21.1-sources.jar`，`unzip -t` 校验通过。
> 行号以 GitHub tag 源码的 `read` 输出为准；jar 与 tag 内容一致（同一版本发布）。
> 与已有文档的关系：本文的 Create 动力学/应力结论以 [CREATE-STRESS-SYSTEM.md](CREATE-STRESS-SYSTEM.md) 与 [CREATE-KINETIC-TRANSMISSION.md](CREATE-KINETIC-TRANSMISSION.md) 为前置，不再重复推导 Create 内部算法。

---

## 0. 路径缩写与证据边界

| 缩写 | 实际路径 |
|---|---|
| `NS/` | `.research/src/northstar-github/src/main/java/com/lightning/northstar/` |
| `NSRES/` | `.research/src/northstar-github/src/main/resources/` |
| `CR/` | `.research/src/create/com/simibubi/create/`（Create 6.0.10 源码，见其他文档） |

阅读时记住三条硬约束：

1. **它有两个名字**：`northstar` 是 modid，包根是 `com.lightning.northstar`（老作者 `lightning2401`），维护方是 Astronauts-of-Create。中文资料里的「北极星重制版 / Redux / 重织」指同一个 mod。
2. **它体量很大**：579 个 Java 文件，其中 137 个 block、105 个 mixin、61 个 world、45 个 entity、27 个 planet。这不是「抄一个方块」的范例，而是「一整套星球玩法如何搭在 Create 上」的范例。
3. **它的可扩展性集中在数据层**：星球、维度、大气、燃料全部是 datapack registry；Java API 面反而很窄（只有 4 类）。想加星球优先写 JSON/KubeJS，不要急着写 Java。

---

## 1. 结论速览（先看这 14 条）

1. **入口骨架简单到可以照抄**：`NS/Northstar.java:73-112` 一个构造器里 `REGISTRATE.registerEventListeners(bus)` + 二十来个 `Xxx.register()`（多数是空方法，只为触发静态初始化）+ 配置注册 + 条件客户端入口。
2. **注册分三套**：block/item/fluid/entity/BE/menu 走 `CreateRegistrate` builder；sound/stat/data component/codec 类/POI/recipe serializer 走原版 `DeferredRegister`；**星球/维度/燃料走 datapack registry**（`NS/Northstar.java:135-140`）。第三套才是这个 mod 的灵魂。
3. **星球数据分两层**：`PlanetProperties` = 天体是谁、怎么转、绕谁转、怎么渲染；`PlanetDimension` = 某个维度的重力/大气/温度/风/阳光/上下层链接。一个天体可挂多个维度（表面 + 轨道）。
4. **运行时用 `PlanetTracker` 把两张表拼成树**：`NS/planet/PlanetTracker.java:59-160` 按外键反建索引、检测环与重复维度引用，每 tick 只更新轨道坐标（`:38-57`）。
5. **加星球不需要改火箭代码**：`RocketContraptionEntity` 全程用 `destination.dimKey()`，全包没有硬编码 `northstar:mars` 之类 ID；只需注册两个 registry + 提供维度 JSON（`NS/contraption/rocket/RocketContraption.java:221-232`）。
6. **但两端必须"属于某颗行星"**：`originPlanet != null && destinationPlanet != null`，否则火箭既不能组装也不能起飞（`NS/block/tech/rocket_station/RocketStationBlockEntity.java:54-56`）；未注册维度会被 `LevelMixin` 兜底成 `default-*` 对象，但 `planet` 仍为 null。
7. **重力不是 JSON 里那个向量**：真正生效的是 `PlanetDimension.gravity`（m/s²，`gravityScale = gravity/9.807`）；`NSRES/data/northstar/dimension_physics/*.json` 的 `base_gravity` **全仓库 Java 无读取**，是给外部物理 mod 的。两套数值要同步维护。
8. **可呼吸性是维度级的，不是高度级的**：`NS/world/oxygen/NorthstarOxygen.java:54-57` 在资源重载时缓存「大气组分里有 `breathable=true` 且带 `northstar:breathable` 标签的流体」；高度只影响视觉雾（`ServerConfig.java:88-96`）。
9. **密封是分帧 BFS**：`NS/world/sealer/ProgressiveBlockSealer.java:118-182` 用 `Long2LongOpenHashMap` 做 parent 指针、FIFO 队列、每 tick 限量；超限整批判泄漏并丢弃缓存（`:184-220`）。
10. **应力注册方式与我们的规范一致**：全部 `BlockStressValues.CAPACITIES/IMPACTS.register(block, () -> value)`，没有一处 `CStress.setImpact`（`NS/content/NorthstarBlocks.java:3830-4000`）。
11. **反向传动有官方接口**：`NS/api/create/ReceivingKineticBlockEntity.java:7-12` + `NS/mixin/compat/create/KineticBlockEntityMixin.java:19-31`，让 Create 的 `propagateRotationTo` 反向通知我们；large fan 已实现（`NS/block/tech/large_fan/LargeFanBlockEntity.java:165-204`）。
12. **网络包有 11 个但零限流**：`NS/content/NorthstarPackets.java:23-66` 用 Catnip 枚举注册；C2S 只靠旁观/冒险/20 格距离/状态校验，S2C 只判断实体存在。
13. **实体不建自定义基类**：每个外星生物直接 `extends Monster implements GeoAnimatable`，GeckoLib 四件套重复 15 次（`AnimatableInstanceCache` + `registerControllers` + `getTick` + `predicate`）。
14. **零重力是全局 mixin 改写的**：`NS/mixin/gravity/MobGravityMixin.java:36-75` 给所有 `Mob` 动态换 `moveControl`/`navigation`；我们的 Boss 若继承 `Mob` 会自动被接管，除非打 `northstar:ignore_zero_gravity_ai` 标签。

---

## 2. 源码获取与版本基线

### 2.1 获取过程与校验（可复现）

```bash
# 精确 tag 克隆（github 直连慢，约 6 分钟；浅克隆即可）
git clone --depth 1 --branch "v0.6.5+1.21.1" \
  https://github.com/Astronauts-of-Create/Northstar-Redux.git \
  .research/src/northstar-github
# HEAD = cd056dc875995a1f93ae2306ace480112bc78079

# 官方 sources jar（Modrinth API 拿 version id DnRbB3Dp）
curl --ssl-no-revoke -C - -o .research/downloads/northstar-0.6.5+1.21.1-sources.jar \
  "https://cdn.modrinth.com/data/UZiq3QVW/versions/DnRbB3Dp/Northstar-0.6.5%2B1.21.1-sources.jar"
unzip -t ...   # No errors detected
```

Windows 环境两个坑：curl 走 schannel 时 `CRYPT_E_REVOCATION_OFFLINE`，需要 `--ssl-no-revoke`；CDN 下载 10 MB 常在 7 MB 处超时，用 `-C -` 断点续传。

### 2.2 依赖与技术栈

| 组件 | 版本 | 出处 | 声明强度 |
|---|---|---|---|
| 本模组 | `0.6.5+1.21.1` | `build.gradle.kts:10` | — |
| Java / NeoForge | 21 / `21.1.230` | `build.gradle.kts:15,32` | `mods.toml:24-29` required `[19,)` |
| Minecraft | 1.21.1 | `build.gradle.kts:34-37` | required `[1.21.1]` |
| Create | `6.0.10-280`（slim，非传递） | `gradle/libs.versions.toml:10`；`build.gradle.kts:133` | required `[6.0,)` |
| Geckolib | 4.7.2 | `libs.versions.toml:14` | required `[4.7,5.0)` |
| Registrate / Ponder / Flywheel | 1.3.0+67 / 1.0.82 / 1.0.6 | `libs.versions.toml:2-4,22-23` | implementation，未声明前置 |
| MixinExtras | 0.5.0 | `libs.versions.toml:3`；`NSRES/northstar.mixins.json:8` | jarJar 硬依赖 |
| JEI / Sable / KubeJS(+Create) / Copycats / CDG / TFMG / Iris | 见 `libs.versions.toml:15-26` | `build.gradle.kts:141-152` | **都不写进 mods.toml**，靠软探测 |

`NSRES/META-INF/neoforge.mods.toml:21-50` 只声明 4 个 required 依赖 + mixin 配置；JEI、Sable、KubeJS、CreateAddition、Copycats、CDG、TFMG、Iris 全部 `NS/data/ModCompat.java:5-35` 用 `ModList.isLoaded()` 探测，mixin 侧再用 `@WhenModLoaded` + `NS/mixin/NorthstarMixinPlugin.java:37-67` 门控。

**这对我们的意义**：我们 `mods.toml` 里对 `northstar`/`create`/`geckolib` 用 required + `ordering="AFTER"` 是对的；对可选模组也应该照这个模式——不在 toml 写 dependency，代码里软探测。

---

## 3. 模组骨架

### 3.1 入口：`Northstar.java`

`NS/Northstar.java:56-71` 是共享静态句柄：

```java
@Mod(Northstar.MOD_ID)
public class Northstar {
    public static final String MOD_ID = "northstar";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final FontHelper.Palette PALETTE = new FontHelper.Palette(...);  // 复用 Create 配色
    public static final NorthstarRegistrate REGISTRATE = new NorthstarRegistrate(MOD_ID);
    static {
        REGISTRATE.defaultCreativeTab((ResourceKey<CreativeModeTab>) null)   // 先关掉自动 tab
                .setTooltipModifierFactory(item -> new ItemDescription.Modifier(item, PALETTE)
                        .andThen(TooltipModifier.mapNull(KineticStats.create(item))));
    }
```

构造器（`:73-112`）是唯一注册总入口，三种写法混用：

- 传 `eventBus` 的（`NorthstarArmorMaterials.register(eventBus)`、particle、sound、recipe type……）——内部自己挂事件；
- 不传参数的（`NorthstarBlocks.register()`、items、fluids、entity types）——**空方法**（如 `NS/content/NorthstarBlocks.java:4185-4186`），作用只是强制加载含 `static final` 条目的类；
- 特殊顺序：`LevelFunction.register()` / `OrbitProvider.register()` / `PlanetSpriteRenderer.register()`（`:103-105`）注册 3 个自定义 Codec 类型，必须早于数据包加载；`NorthstarConfigs.register(container::registerConfig)` 在 `:107`；Sable 集成在 `:109` 条件初始化；客户端入口通过 `RegistrateDistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)` 在 `:111` 隔离。

`EventListeners` 内部类（`:114-215`，`@EventBusSubscriber(modid = MOD_ID)`，**双端**）承担：

| 事件 | 行号 | 作用 |
|---|---|---|
| `FMLCommonSetupEvent` | `:116-123` | 注册网络包 + `enqueueWork` 注册进度触发器 |
| `RegisterEvent` | `:125-133` | CUSTOM_STAT 格式化器、TRIGGER_TYPE |
| `DataPackRegistryEvent.NewRegistry` | `:135-140` | **三个核心 registry**（FUEL / PLANET / PLANET_DIMENSION） |
| `ModConfigEvent.Loading/Reloading` | `:142-150` | 转发给 `NorthstarConfigs` |
| `RegisterSpawnPlacementsEvent` | `:152-185` | 14 种生物 `ON_GROUND` + `Operation.REPLACE` |
| `TagsUpdatedEvent` | `:187-206` | 重算燃料缓存 + 两端 tracker 重载 + 重算星球 |
| `ServerTickEvent.Pre` | `:208-214` | `SERVER_TRACKER.tick(firstLevel, 0)` |

客户端入口 `NS/NorthstarClient.java` 是 `@EventBusSubscriber(modid, value = Dist.CLIENT)`（`:50`），负责 Ponder 注册（`:60-65`）、行星图集（`:67-71`）、4 种天空特效（`:73-79`）、流体渲染层（`:88-101`）、氧气 HUD（`:103-106`）、染色（`:108-121`）、每帧 tracker 与雾混合（`:137-177`）、火箭乘员相机（`:179-200`）。

> **注意坑**：`:141-143` 明确注释——退出单人世界时 `Minecraft.level` 还非空但 config 已卸载，所有客户端每帧逻辑必须先过 `northstar$shouldRenderLevel()`。

### 3.2 三套注册体系

#### A. CreateRegistrate（主力）

`NS/NorthstarRegistrate.java:8-25` 只扩展了一个 `gasFluid()` builder，因为气体用自定义 `GasFluid` 且纹理路径固定 `fluid/<name>_still/_flow`：

```java
public class NorthstarRegistrate extends CreateRegistrate {
    public FluidBuilder<GasFluid, CreateRegistrate> gasFluid(String name) {
        return entry(name, c -> new FluidBuilder<>(..., p -> new GasFluid(p, false))
                .source(p -> new GasFluid(p, true)));
    }
}
```

`NS/content/NorthstarBlocks.java:108-121` 是典型链式写法：

```java
public static final BlockEntry<Block> MARTIAN_STEEL_BLOCK = REGISTRATE
        .block("martian_steel_block", Block::new)
        .lang("Block of Martian Steel")
        .initialProperties(SharedProperties::netheriteMetal)
        .simpleItem()
        .tag(BlockTags.MINEABLE_WITH_PICKAXE)
        .transform(NorthstarDataGenTags.apply(...))
        .register();
```

`NS/content/NorthstarBlocks.java:97-99` 有一条重要警告：**不要用 `Class.ENTRY` 或 `Class.ENTRY::get` 直接引用，否则类被立即加载、破坏 Registrate 的 creative tab 全局状态**；要用 `() -> Class.ENTRY.get()`。

#### B. 原版 DeferredRegister

用于 Registrate 没有 builder 或是纯 codec/数据类型的对象：creative tab（3 个，`NS/content/NorthstarCreativeModeTab.java:29-50`）、armor material（`:22-24`）、ContraptionType（`NS/content/NorthstarContraptionTypes.java:13-15`）、DataComponents（`:24-29`）、附魔 entity effect、entity sub predicate、potion、POI、recipe serializer/type、sound、custom stat、Create 的 potato projectile action、18 个 feature、9 个 trunk placer、客户端 particle type。

Creative tab 尤其特殊：它反过来遍历 `REGISTRATE.getAll(Registries.ITEM)` 装填物品（`NorthstarCreativeModeTab.java:75-86`），若也用 Registrate 会形成循环依赖。

#### C. Datapack registry（核心）

`NS/content/NorthstarRegistries.java:14-22`：

```java
public static final ResourceKey<Registry<FuelType>> FUEL = key("fuel_type");
public static final ResourceKey<Registry<PlanetProperties>> PLANET = key("planet");
public static final ResourceKey<Registry<PlanetDimension>> PLANET_DIMENSION = key("planet_dimension");
public static final Codec<ResourceKey<PlanetProperties>> PLANET_KEY_CODEC = ResourceKey.codec(PLANET);
```

在 `Northstar.java:135-140` 声明为可重载 datapack registry，`NS/data/NorthstarDataGen.java:111-113` 用 `RegistrySetBuilder` 生成内置条目。**这是我们加星球的主入口**。

### 3.3 配置

`NS/config/NorthstarConfigs.java:16-58` 基于 Catnip `ConfigBase`，用 `EnumMap<ModConfig.Type, ConfigBase>` 管理 CLIENT / COMMON / SERVER 三份 spec，由 `container::registerConfig` 注册。玩法参数全在 `NS/config/ServerConfig.java`（`atmosphere` / `rocket` / `fuel` / `gameplay` / `sealer` / `oxygen` / `temperature` / `largeFan` 八组），且 SERVER 类型由 NeoForge 自动同步到客户端，所以客户端可以直接读 `NorthstarConfigs.server()`。`CommonConfig` 是空壳（`:6-11`），显示参数在 `ClientConfig.java:10-19`。

**Northstar 没有自定义配置界面**（全仓无 ConfigScreen 类），直接用 NeoForge 通用配置屏——我们不需要为此造轮子。

### 3.4 datagen

`NS/data/NorthstarDataGen.java:50-67` 用两级 `GatherDataEvent`：

- `HIGHEST`：先注册 tag provider，挂 lang provider（合并 `assets/northstar/lang/default/{base,tooltips,tags}.json`，缺文件直接抛异常 `:151`）+ Ponder lang。
- `LOWEST`：`:78-114` 用 `RegistrySetBuilder` 生成 BIOME / CONFIGURED_FEATURE / DENSITY_FUNCTION / DAMAGE_TYPE / ENCHANTMENT / DIMENSION_TYPE / LEVEL_STEM / NOISE_SETTINGS / PLACED_FEATURE / STRUCTURE 系列 + 3 个自定义 registry；`:116-128` 输出 builtin entries 与 pack metadata；`:130-144` 挂 14 个配方生成器。

构建脚本 `build.gradle.kts:21-29` 把 `src/generated` 设为 resources 源，`data` run（`:55-65`）用 `--all --mod northstar --output src/generated --existing src/main/resources` 跑 datagen。tag 源码树里没有 `src/generated`（构建期生成直接打 jar）。

两个 hack 值得记：

- `NS/mixin/data/ProcessingRecipeGenMixin.java:21-33`：把 Create `ProcessingRecipeGen` 里硬编码的 `"create"` 命名空间改成 `northstar`，否则自定义配方跑到 `create:` 下。
- `NS/mixin/data/DataGenMainMixin.java:9-22`：datagen main 返回时 `System.exit(0)`，绕开未关闭线程池导致的挂起。

### 3.5 改名兼容

`NS/NorthstarContentRemapper.java:21-65` 双 map：

- `remapped`（普通 registry）在 `RegisterEvent` 里对每个 registry 调 `addAlias`（`:61-65`），老存档/配方的 `northstar:iron_plating` 自动指向钛版本；
- `mappings`（datapack registry 的 `ResourceKey` 重定向）由 `NS/mixin/RegistryFileCodecMixin.java:29-46` 在解码时调用；该文件 `:18` 自带 TODO：是否已被 `addAlias` 取代。

### 3.6 对外 API 面（很窄，别期待过高）

| API | 位置 | 用途 |
|---|---|---|
| `NorthstarDimensionEffectsExtension` | `NS/api/client/NorthstarDimensionEffectsExtension.java:5-17` | 4 个 default 方法（`northstar$onFrameStart/setupLight/setupFogColor/setupFogRender`），自定义维度接入雾/天空的唯一 Java 钩子 |
| `ReceivingKineticBlockEntity` | `NS/api/create/ReceivingKineticBlockEntity.java:7-12` | Create 动力反向传播 |
| `@WhenModLoaded` | `NS/api/WhenModLoaded.java:10-14` | mixin 门控注解 |
| `api/data/recipe/*` | `NS/api/data/recipe/StandardRecipeGen.java:30-259` 等 | 配方生成 DSL（createMaterial / createOre / Builder 链） |

**没有星球注册 Java API**。加星球的正规入口是 `NorthstarKubeDataEvent` 或直接写 datapack JSON。

### 3.7 KubeJS 桥接

`NSRES/kubejs.plugins.txt:1` 指向 `NS/compat/kubejs/NorthstarKubeJsPlugin.java`：

- `EVENTS = EventGroup.of("NorthstarEvents")`，`GENERATE_DATA_EVENT = EVENTS.server("generateData", ...)`（`:26-27`）；
- `NS/compat/kubejs/event/NorthstarKubeDataEvent.java:41-126` 暴露 `fuel()` / `planet()` / `dimension()` 三个重载，分别把 Codec 编码成 JSON 写到 `data/<ns>/<registry>/<path>.json`（`:130-142`，路径为空时用编码 hash 命名）；
- 三种配方 schema（`engraving` / `electrolysis` / `freezing`）只在 `kubejs_create` 安装时注册（`Plugin.java:32-36,58-77`）；
- 仓库里没有脚本样例，推导用法（非源码事实）：

```js
NorthstarEvents.generateData(event => {
    event.planet('my_planet', /* PlanetProperties.Builder 链 */);
    event.dimension(/* PlanetDimension.Builder 链 */);
    event.fuel(/* FuelType.Builder 链 */);
});
```

---

## 4. 星球数据模型（本文最重要的部分）

### 4.1 三层抽象

```
PlanetProperties（天体：轨道/外观/科学门槛）
        │ 1:N，靠 PlanetDimension.planet 外键
        ▼
PlanetDimension（维度：重力/大气/温度/风/阳光/上下层）
        │ 运行时由 PlanetTracker 反建索引
        ▼
Planet（运行时对象：properties + dimensions + satellites + position）
```

### 4.2 `PlanetProperties`：天体本身

`NS/planet/data/PlanetProperties.java:27-59` 的 record 字段：`centralBody`（可空父天体）、`orbit`、`type`（`star`/`planet`/`moon`/`gas_giant`/`dwarf_planet`）、`scienceDecayExp`、`requiredScience`（`-1` 表示星图不可解锁）、`canBeObserved`、`rotationPeriodDays`、`diameter`（km）、`obliquity`（弧度）、`axialPrecession`、`initialAxialPrecession`、`renderer`、`texture`、`notes`。

Codec 在 `:77-92`：`central_body`、`class`、`science_weight_exp` 可省；`orbit`、`required_science`、`diameter`、`renderer` 必填。`central_body` 用 `PLANET_KEY_CODEC`，所以星球之间靠 registry key 互相引用。

Builder 在 `:113-267`，`requiredScience == null` 时 build 写 `-1`（`:249-265`）。坑：`rotationPeriodTidalLock()`（`:188-191`）硬转 `SimpleOrbitProvider`，配 `FixedOrbitProvider`/`PhysicalOrbitProvider` 会 ClassCastException。

星际旅行判定（`:94-103`）：

```java
public static boolean isInterplanetary(Planet origin, Planet dest) {
    return !origin.equals(dest) && !origin.equals(dest.centralBody) && !dest.equals(origin.centralBody);
}
```

即「非同一星球、且非互为卫星/中心天体」才需要星际导航仪。

### 4.3 `PlanetDimension`：维度物理环境

`NS/planet/data/PlanetDimension.java:46-63` 的 record 字段：`planet`、`name`、`dimensionId`、`dimensionAbove`、`dimensionBelow`、`isOrbit`、`atmosphere`、`gravity`、`averageTemperature`、`temperature`、`wind`、`sun`、`heatIntercept`、`heatGradient`、`longitudeOffset`、`latitudeOffset`。

Codec（`:81-109`）缺省值非常关键：

| 字段 | 缺省 | 含义 |
|---|---|---|
| `planet` | 空 | 未挂天体 → `northstar$planet()` 为 null → 火箭禁用 |
| `is_orbit` | false | 轨道维度在空中悬停、无地面 |
| `atmosphere` | `Atmosphere.DEFAULT.get()` | 1 atm 氧气 |
| `gravity` | `9.807` | 地球重力；`gravityScale = gravity / 9.807`（`:111-113`） |
| `average_temperature` | 20°C | 望远镜显示用 |
| `temperature` | `LevelFunction.constant(20)` | 实际温度函数 |
| `wind_multiplier` | 1 | 风力倍率 |
| `sun_multiplier` | `SKY_DARKEN` | 太阳能板/恒星亮度 |
| `heat_intercept/heat_gradient` | 0 / 1 | 隔热需求 = `intercept + gradient × blockCount`（`:124-127`） |

快捷构造：`orbitBuilder(...)`（`:133-143`）自动设 `is_orbit=true`、无大气、重力 0、温度 `SPACE`、只设 `dimensionBelow`；`noAtmosphere()`（`:294-301`）清零压力、风、隔热需求。

`Atmosphere`（`NS/planet/data/Atmosphere.java:21-54`）记录 `composition` / `pressure`(Pa) / `daytimeStarBrightness`，Codec 支持 `pressure_atm` 或 `pressure_pa` 二选一（乘 101325）；`AtmosphereFluid`（`NS/planet/data/AtmosphereFluid.java:24-70`）记录流体、收集率（默认 10 mB/t @256 RPM）、`breathable`（**必填**）。

### 4.4 `PlanetTracker`：运行时拼树

`NS/planet/PlanetTracker.java:23-34` 六个缓存：`levelToPlanet`、`levelToDimension`、`systems`、`planetsById`、`roots`、`updateOrder`。

`reloadPlanets`（`:59-160`）的流程：

1. 按 `dimension.planet()` 反建索引（`:63-68`）；
2. 递归构造 `Planet` 并检测环依赖（`:70-105`）；
3. 引用不存在的星球直接抛异常（`:107-114`）；
4. 一个 Level 被两个 `PlanetDimension` 引用也抛异常（`:125-137`）；
5. `centralBody == null` 的生成根与 `GravitationalSystem`（`:139-159`）。

每 tick（`:38-57`）只按 `RULE_DAYLIGHT` 与 `getDayTime()` 算 `days`，沿 `updateOrder` 更新每个星球的绝对位置：`orbit().calculatePosition(days, localPosition)` 再加父天体位置。火箭航行燃料距离就来自这里。

### 4.5 `LevelFunction`：温度/风/阳光的表达式系统

`NS/planet/data/func/LevelFunction.java:20-45`：`CODEC` 允许直接写数字或 `{"type": ...}` 对象。注册类型：

- `arithmetic` / `constant`（`ConstantFunction.java:16-31`）/ `curve`（`curve/CurveFunction.java:23-40`，目前只有 `linear`）/ `light`（`LightFunction.java:19-47`，`sky`/`block`/`darken`/`sky_darken`/`min`/`max`）/ `time`（`TimeFunction.java:16-33`）
- `biome` / `block` / `weather` 分发（`DispatchableFunction.java:30-54,113-115`，`entries` 必须有 `fallback`）
- `internal/mercury_temperature`（`MercuryTemperatureFunction.java:13-31`）——**硬编码特例**：`return level.canSeeSky(pos) && !level.isNight() ? 434 : -200;`

新增函数类型必须走 `LevelFunction.register()` 的 `SimpleRegistry`（`:22-45`），纯数据做不到。

### 4.6 内置星球与维度数据

- 星球 ID 常量与 bootstrap：`NS/content/NorthstarPlanets.java:18-53`（`SOL`/`EARTH`/`THE_MOON`/`MARS`/`MERCURY`/`VENUS` 及大量卫星），`:56-492` 逐个 `context.register(...)`。例：月球 `:101-113`（`requiredScience(2)`、潮汐锁定、`PhasedPlanetRenderer`）、火星 `:187-199`、水星 `:225-237`、金星 `:479-491`。
- 维度 ID：`NS/content/world/NorthstarDimensions.java:34-43`（`EARTH = Level.OVERWORLD`）；内置 `PlanetDimension` 在 `:58-167`。关键四颗星球：

| 维度 | 重力 (m/s²) | 大气 | 温度 | 出处 |
|---|---|---|---|---|
| 月球 | `1.6`（为能跳 5 格从 1.625 下调） | 真空 | -183°C，sun 1.5 | `NorthstarDimensions.java:83-85` |
| 火星 | `3.71` | 610 Pa CO₂（收集率 5%） | -100°C，sun 0.4 | `:98-103` |
| 水星 | `3.7` | 真空 | `MercuryTemperatureFunction` | `:127-132` |
| 金星 | `8.87` | 90.8 atm CO₂ | 464°C，sun 0.6 | `:147-160` |

- 维度本体 JSON：`NSRES/data/northstar/dimension/{mars,mercury,moon,venus}.json`（`"type": "northstar:mars"` 等）。轨道维度没有 JSON，靠 Java 注册 `LevelStem`（`NorthstarDimensions.java:169-191`）。
- `NSRES/data/northstar/dimension_physics/*.json` 的 `base_gravity` / `base_pressure`：**全仓 Java 无读取**（`moon.json:2-4` 为 `1.62` / `0`，`mars.json:2-4` 为 `3.73` / `0.00636`，`venus.json:2-4` 为 `8.87` / `93`）。与 Java 侧数值不完全一致（月球 1.6 vs 1.62），改重力时两边都要动。

**红线**：不要重定义 `northstar:<已有星球>`，也不要让两个 `PlanetDimension` 指向同一 `dimension`——`PlanetTracker` 会直接抛 `IllegalStateException`（`:75,89,107-114,130-132`）。

---

## 5. 环境系统：重力 / 大气 / 氧气 / 温度 / 密封

### 5.1 注入接口是这一切的地基

`interfaces.json:2-12` 给 11 个原版类注入 `com.lightning.northstar.accessor.Northstar*` 接口（`Minecraft`/`GuiGraphics`/`RenderChunkRegion`/`MutableComponent`/`DamageSources`/`Entity`/`GroundPathNavigation`/`Player`/`Level`/`BiomeGenerationSettings$Builder`/`MobSpawnSettings$Builder`），`build.gradle.kts:40` 用 `interfaceInjectionData.from("interfaces.json")` 接入。因此 `level.northstar$dimension()` 这类调用才能存在。

`NS/accessor/NorthstarLevel.java:18-66` 定义 10 个方法：

| 方法 | 定义 | 实现 |
|---|---|---|
| `northstar$getPlanetTracker()` | `:24-26` | 默认按 `isClientSide()` 选 CLIENT/SERVER tracker |
| `northstar$temperature()` / `northstar$oxygen()` | `:28-34` | `NS/mixin/level/LevelMixin.java:62-70` |
| `northstar$queueBlockUpdates(LongCollection)` | `:36-38` | `ServerLevelMixin.java:54-57`（客户端空实现） |
| `northstar$onResourceReload()` | `:40-43` | `LevelMixin.java:77-105` |
| `northstar$planet()` / `northstar$dimension()` | `:45-52` | `LevelMixin.java:107-115` |
| `northstar$gravity()` | `:54-56` | 默认 = `northstar$dimension().gravity()` |
| `northstar$gravityScale()` / `northstar$isZeroGravity()` | `:58-64` | `LevelMixin.java:117-125` |

两份 tracker 实例（`NorthstarLevel.java:20-26`）是为避免单人内置服并发问题；分别由 `TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD` 与 `CLIENT_PACKET_RECEIVED` 触发重载（`Northstar.java:187-206`）。

**缺失维度兜底**：`LevelMixin.java:84-90` 会造一个 `default-<维度名>` 的 `PlanetDimension`，导致「为什么重力是 1？」类问题——先查这里。

### 5.2 重力与零重力

- 重力缩放：`NS/mixin/gravity/EntityGravityMixin.java:66-72` 把 `getGravity` 乘 `gravityScale()`；`:74-96` 修正离地竖直速度。
- 越界换维：`:98-126` 在 `tick` TAIL 检查 `dimensionAbove/Below` 与 Y 阈值（受 `allowDimensionTraversal` 配置控制），`:128-137` 用 `DimensionTransition` 传送并补发速度包。
- 零重力物理：`:139-185` 改 `Entity.push`；`LivingEntityGravityMixin.java:29-45`（上/下/静止）、`:47-52`（跳跃力 × `zeroGravityJumpStrength`）、`:63-72`（击退）。
- 其他适配：掉落方块、刷怪笼/漏斗、流体扩散（`FlowingFluidGravityMixin.java:27-50`）、玩家飞行、粒子（`ParticleGravityMixin.java` + 9 个内部类变体）。
- AI 层：`NS/entity/ai/ZeroGravityMoveControl.java:13-64`（改编自 `FlyingMoveControl`）、`ZeroGravityNavigation.java:19-67`（`GroundPathNavigation` + `FlyNodeEvaluator`，`isStableDestination` 恒 true），由 `MobGravityMixin.java:36-75` 动态替换。

**对我们的直接影响**：我们的 Boss 若继承 `Mob`，在低重力/零重力星球会被自动换成飞行导航；不想要就打 `northstar:ignore_zero_gravity_ai` 标签（`:40,68`）。不要在 Boss 里再写一套 `FlyingMoveControl`。

### 5.3 大气与高度的边界

可呼吸性在资源重载时缓存（`NS/world/oxygen/NorthstarOxygen.java:54-57`）：

```java
hasOxygen = level.northstar$dimension().atmosphere().composition().stream()
    .anyMatch(fluid -> fluid.breathable() && isBreathable(fluid.fluid()));
```

判定只看大气组分 + `northstar:breathable` 标签，**不按高度/压力衰减**。高度只通过 `ServerConfig.calculateAtmosphereBlend`（`ServerConfig.java:88-96`，`atmosphereBaseHeight + thickness` 区间线性插值）影响雾、星空、雨渲染（`NorthstarClient.java:145-177`、`NS/mixin/client/LevelRendererMixin.java:73-110`）与火箭音效。

### 5.4 氧气

`NS/world/oxygen/NorthstarOxygen.java` 每 Level 一个实例（`:43-52`），持有 `Set<Provider>` 与 `ProgressiveBlockUpdater(SealingMode.OXYGEN)`。

呼吸事件（`:159-204`）：

1. 若眼位在某 sealer 的密封体积内 → `setCanBreathe(true)`，按 `oxygenSealerEntityActiveDrain`（默认 0.05 mB/实体/tick）扣气；
2. 否则四槽护甲必须全为 `northstar:oxygen_sealing` 且至少一个 `northstar:oxygen_sources`，再按 `getGameTime() % 20 == 0` 每 20 tick 扣 1 mB；
3. 否则按错开 tick 造成 `suffocationNoOxygen` / `suffocationNoSuit` 伤害。

氧气值存在数据组件 `NorthstarDataComponents.OXYGEN`（`NS/content/NorthstarDataComponents.java:24-29`，`DataComponentType<Integer>`，带 `Codec.INT` + `VAR_INT` 网络同步）；容量 = `spacesuitBaseOxygen`（1800）+ `spacesuitAdditionalOxygen`（600）× Capacity 附魔等级（`ServerConfig.java:41-42`，`NorthstarOxygen.java:154-157`）。

扩展点 `NS/world/oxygen/OxygenConsumer.java:13-58`：`northstar$isOxygenConsumptionDynamic` 决定密封时算一次还是每 tick 算。默认注册火把/灯笼×2（`DefaultOxygenConsumers.java:7-15`），原版方块靠 mixin 实现（`mixin/oxygen/AbstractFurnaceBlockMixin.java:18-27` 燃烧×5、`BaseFireBlockMixin.java:17-20` ×10、`CampfireBlockMixin.java:17-20` ×5、`LeavesBlockMixin.java:17-20` **-0.2 产氧**）。

### 5.5 密封体积：分帧 BFS

`NS/world/sealer/ProgressiveBlockSealer.java` 核心：

- 数据（`:34-56`）：`Long2LongMap visited`（parent 指针兼已访问集）、`LongArrayFIFOQueue queue`、`MutableAABB bounds`、`LongSet sealedBlocks`（缓存）、`LongList updatedBlocks`、`leakPath`、`checkCooldown`。
- 分帧（`:118-182`）：`maximumChecked` 每 tick 加 `extraCheckedPerTick`，上限 `sealerMaxCheckedBlocksPerTick`；六向 BFS，遇到遮挡或已访问则跳过。
- 面判定（`:229-240`）：优先 `SealableBlock.northstar$isFaceSealed(...)`，其次 `northstar:blocks_air` 标签（视为空气），最后 `Block.isFaceFull(...)` 且不在 `air_passes_through` 标签。
- 完成（`:184-220`）：超限判 `hasLeak` 并沿 parent 链重建泄漏路径用于粒子提示（`:246-284`），整批丢弃缓存；否则把 `visited.keySet()` 换成 `sealedBlocks` 缓存。
- 缓存失效不直接刷方块而是入队：`NS/world/sealer/ProgressiveBlockUpdater.java:25-52`，每 tick 最多 `max(4096, queue.size()/32)`，回调 `SealReactiveBlock.northstar$onSealUpdated`。
- 容量扩展：`SealerExtensionSource.java:6-13` 可在扫描中追加可密封块数与每 tick 检查数（被 `ProgressiveBlockSealer.java:152-161` 消费）。

耗氧统计 `NS/world/oxygen/OxygenTrackingSealer.java:21-77`：`getPassiveDrain() = 密封块数 × 0.0001`；动态方块 0.01 mB/块/t；设备侧 `NS/block/tech/oxygen_sealer/OxygenSealerBlockEntity.java:88-119` 汇总 passive + active + dynamic + 实体。最大密封块数 = `16 × |RPM|`（`:158-160`）。

### 5.6 温度

`NS/world/temperature/NorthstarTemperature.java:43-67` 常量：`MIN=-273`、`MAX=1500`、`SPACE=-270`、`DEFAULT=20`。查询（`:89-130`）：先做 contraption 变换，遍历 temperature provider，命中多个密封区取**平均值**；未命中时返回 `baseTemperature.get(level,pos)`；`includeDefault=false` 返回 `Float.NaN` 用于 `isSealed` 判定（`:69-75`）。

对实体影响（`:209-235`）：`temp < -32` 且无 `northstar:insulating` 四槽 → 冻结伤害；`temp > 300` 且无 `northstar:heat_resistant` 四槽 → 着火 5 秒。流体沸点表硬编码在 `:248-283`（水 100、岩浆 1200、液氧 -180、液氢 -253）。温控设备复用同一扫描器但用 AABB 限制范围（`NS/block/tech/temperature_regulator/BaseTemperatureRegulator.java:20-28,42-52`）——**大房间一定要设 bounds**。

### 5.7 环境系统坑清单

1. 退出世界时 config 卸载竞态（见 3.1）。
2. 密封扫描超限会整批丢弃缓存，别把 `getSealedBlocks()` 当永久真值。
3. 任何 `TagsUpdatedEvent` 都全量重建 PlanetTracker，缓存对象不能跨 reload 存活；Mob 会重建导航。
4. 客户端/服务端 tracker 独立，读数可能有 1 tick 级偏差。
5. `OxygenSealerBlockEntity.initialize()` / `invalidate()` 必须成对（`:65-79`），`destroy()` 另需 `enqueueUpdates(sealer.getSealedBlocks())`（`:81-86`）。
6. 金星雷暴（`NS/mixin/level/VenusServerLevelMixin.java:24-42`）与火星沙暴（`NS/mixin/entity/LivingEntityMixin.java:30-48`）是硬编码维度的特例，数据无法扩展。

---

## 6. 火箭与星际旅行

### 6.1 组装与发射校验

`NS/contraption/rocket/RocketContraption.java:41` `extends TranslatingContraption`；`NS/contraption/rocket/RocketContraptionEntity.java:73` `extends AbstractContraptionEntity implements IEntityWithComplexSpawn`。状态枚举 `LaunchStatus` 只有 4 个值：`WAITING`/`COUNTDOWN`/`ASCENDING`/`DESCENDING`（`NS/contraption/rocket/LaunchStatus.java:14-17`）——**没有 EXPLODE 状态**，爆炸内联在 DESCENDING 停稳分支。

组装期 `assemble()` → `searchMovedStructure` + `startMoving`（`RocketContraption.java:66-72`）；`capture()`（`:75-125`）收集标记方块：

- 创造流体罐 → `infiniteFuel`；创造马达 → `thrusterCount = 1_000_000`（`INFINITE_THRUSTERS`，`:44`）；创造箱子 → 无限隔热；
- `RocketControlsBlock` → `hasControls`；`AutoLanderBlock` → `hasAutoLander`；`InterplanetaryNavigatorBlock` → `hasInterplanetaryNavigator`；`RocketThrusterBlock` → `thrusterCount++`；`TargetingComputerRackBlockEntity` → `computerCount += rack.getComputerCount()`。
- 重量：普通块 ×1、`HEAVY_BLOCKS` ×5、`SUPER_HEAVY_BLOCKS` ×10（`:128-134`）；隔热：T1/T2/T3 = +3/+8/+20（`:136-144`）。

发射校验（`:221-232`）必须同时满足：

```java
return originPlanet != null && destinationPlanet != null &&
   (availableFuel >= requiredFuel.total() || infiniteFuel) &&
   (thrusterCount >= ceil(max(gFrom, gTo) * weight / thrusterPower)) &&
   (heatShielding >= max(两端 heatShieldingRequirement(blockCount))) &&
   (hasInterplanetaryNavigator || !PlanetProperties.isInterplanetary(origin, dest));
```

`RocketStationBlockEntity.assembleContraption()`（`:50-72`）在维度 `northstar$planet() == null` 时直接抛 `unsupported_dimension`（`:54-56`）。

### 6.2 状态机

`RocketContraptionEntity` 常量（`:75-88`）：倒计时 200 tick、换维停顿 40 tick、最大速度 5 b/t（100 m/s）、最小下降速度 0.1 b/t、最小重力 0.05、最大加速度 0.5 m/s²。

服务端 `tickContraption()` switch 在 `:146-383`：

- **WAITING**（`:148-166`）：按当前重力缓慢沉降，零重力出界时套用 `MINIMUM_GRAVITY`。
- **COUNTDOWN**（`:167-193`）：取目标 `ServerLevel`（`:172-176`）、扣燃料（`:178-184`）、记 `ROCKET_LAUNCHES`、转 ASCENDING。
- **ASCENDING**（`:194-249`）：加速度公式（`:202-208`）

  ```java
  acceleration = -level.northstar$gravity() + contraption.thrusterCount
          * NorthstarConfigs.server().thrusterPower.getF() / contraption.weight;
  acceleration = Mth.clamp(acceleration, -MAX_ACCELERATION, MAX_ACCELERATION) * 0.05f;
  ```

  过传送高度后停顿 40 tick，用 `changeDimension(new DimensionTransition(...))` 换维（`:213-247`）。
- **DESCENDING**（`:250-382`）：`calculateLandingHeight()` 逐列求着陆面（`:680-723`）；无自动着陆器时提示玩家按住跳跃减速；`doStop` 后生成/消耗返回票（`:352-361`）、转 WAITING、弹出乘客；坠毁判定（`:367-374`）：

  ```java
  if (hasCollided && Math.abs(velocity) * 20 > landingMaxSafeSpeed && !contraption.hasAutoLander) { ... explode(); }
  ```

  `explode()`（`:494-507`）先 `disassemble()`，再按 `rocketExplosionFraction` 随机炸若干方块。

`isActorActive()`（`:482-492`）：WAITING 全开；其余只允许 `northstar:rocket_always_active_actors` 标签或实现 `RocketMovementBehaviour.isActive(status)` 的 actor（`NS/contraption/rocket/RocketMovementBehaviour.java:3-7`）。

### 6.3 燃料与数值

`FuelType` 是 datapack registry（`NS/contraption/FuelType.java:30-41`），字段 `fluids` / `gjPerMb` / `combustionEngineUse` / `combustionEngineRpm`；`recacheFuels()`（`:105-160`）按 tag、直接流体、同名流体三级建缓存。内置能量密度（`NS/content/NorthstarFuelTypes.java:18,27,36,45,54,109`）：biofuel 0.25、氢 0.5、液氢 0.75、碳氢化合物 1、甲烷 2、kerosene 1 GJ/mB。

燃料需求（`RocketContraption.java:191-207`）：

```java
float distance = (float) planetFrom.position.distance(planetTo.position);
float takeoffFuel = weight * Math.max(dimensionFrom.gravityScale(), 0.05f) * config.takeoffFuelScale.getF();
float landingFuel = weight * Math.max(dimensionTo.gravityScale(), 0.05f) * config.landingFuelScale.getF();
float travelFuel = weight * distance * config.travelFuelScale.getF();
return new FuelCost(takeoffFuel, travelFuel, landingFuel, 1 - getTargetingComputerReduction());
```

`FuelCost.total() = (takeoff + travel + landing) × efficiency`（`NS/contraption/rocket/FuelCost.java:10-12`）；效率 reduction = `0.4 × min(computerCount / 48, 1)`（`RocketContraption.java:187-189`，`ServerConfig.java:23-24`）。消耗按罐逐个扣减（`:289-301`）。

### 6.4 目的地与 science 解锁

- 星图/返回票：`RocketStationActor.java:15-43`（2 格容器）、`NS/contraption/rocket/RocketContraptionEntity.java:638-678`（落地生成 `RETURN_TICKET`，带 `RETURN_DESTINATION` 组件）。
- `RocketStationMenu.getPossibleDestinations()`（`:176-225`）按 science 门槛过滤：

  ```java
  if (planet == null || planet.properties.requiredScience() < 0
          || entry.getValue().science() < planet.properties.requiredScience()) continue;
  ```

- `NS/contraption/rocket/RocketDestination.java:30-47` 是 `(dimKey, pos, direction)` record + CODEC/STREAM_CODEC，火箭实体全程用它，**没有维度 ID 硬编码**。
- 望远镜单次读数 science **硬编码为 1**（`NS/block/tech/telescope/TelescopeBlock.java:144-145`，源码自带 TODO）；星图按 `science += reading.science() × decayExp^n` 衰减（`NS/item/atlas/SpaceAtlasContent.java:140-148`）。
- `PlanetProperties.isInterplanetary()` 决定是否需要星际导航仪（见 4.2）。

### 6.5 给火箭加一个新目的地的最小清单

1. 注册 `PlanetProperties`（`centralBody`/`orbit`/`requiredScience`/`canBeObserved`/`diameter`/`renderer`）——datapack JSON 或 KubeJS；
2. 注册 `PlanetDimension` datapack 条目：真实 dimension id、串好 `dimensionAbove/Below`、设 `isOrbit`/`atmosphere`/`gravity`/`heat_*`；
3. 提供实际 `data/<ns>/dimension/*.json`、可选 `dimension_physics/*.json` 与 worldgen 设置；
4. 玩家用望远镜取读数 → 星图解锁 → 火箭站自动列出该维度；
5. 星际跳跃需正确的 `centralBody` 链；
6. **不需要**改 `RocketContraption` / `RocketContraptionEntity` 的维度判断代码。

---

## 7. Create 动力学整合与配方

### 7.1 应力表（全部 `BlockStressValues`，与我们的规范一致）

`NS/content/NorthstarBlocks.java:3830-4000`：

| 方块 | 类型 | 值 | 出处 |
|---|---|---|---|
| 铁齿轮 / 大铁齿轮 | IMPACTS | 0 | `:3837`、`:3850` |
| solar_panel | CAPACITIES + 转速 | 128 / 16 | `:3864-3865` |
| combustion_engine | CAPACITIES | 256 | `:3879`（`setGeneratorSpeed` 注册被注释，`:3880`） |
| circuit_engraver / electrolysis_machine | IMPACTS | 8 | `:3893`、`:3906` |
| atmospheric_concentrator / oxygen_sealer / temperature_regulator | IMPACTS | 16 | `:3919`、`:3953`、`:3979` |
| large_fan | IMPACTS | 8 | `:3996` |

全仓无 `CStress.setImpact`（对应我们 `CREATE-STRESS-SYSTEM.md` 的「附属禁止用 CStress」结论）。

### 7.2 应力源

- 太阳能板 `NS/block/tech/solar_panel/SolarPanelBlockEntity.java:12-54`：`MAXIMUM_SPEED=16`，`rpm = 16 × level.northstar$dimension().sun().get(...)`，变化时才 `updateGeneratedRotation()`（`:31-35`）。
- 燃烧机 `NS/block/tech/combustion_engine/CombustionEngineBlockEntity.java:46,154-177`：`getGeneratedSpeed()` 用 `convertToDirection(generatorSpeed * 符号, facing)`；无大气且无氧化剂且无 sealer 时停机（`:116-123`）；耗氧 = `oxygenSealerBlockActiveDrain × 20`（`:48,128`）。
- 第三方引擎靠 mixin 覆写：`NS/mixin/compat/cdg/DieselEngineBlockEntityMixin.java:20,30`、`NS/mixin/compat/tfmg/EngineBlockEntityMixin.java:22`；风车受风力影响用 `ModifyReturnValue` 注入 `getGeneratedSpeed`（`NS/mixin/block/WindmillBearingBlockEntityMixin.java:19-28`）。

### 7.3 反向传动

`NS/api/create/ReceivingKineticBlockEntity.java:7-12` 定义 `propagateRotationFrom(...)`；`NS/mixin/compat/create/KineticBlockEntityMixin.java:19-31` 在 Create `propagateRotationTo` 头部检查 target 是否实现该接口，是则反转参数调用并 `setReturnValue`。`NS/block/tech/large_fan/LargeFanBlockEntity.java:165-204` 已实现，风量公式在 `:206-211`：

```java
(int) Math.round((Math.log(blades)/Math.log(2) + 1)
    * Math.pow(width, largeFanSizeExponent) * Math.abs(effectiveSpeed.getValue()) * largeFanMultiplier)
```

### 7.4 自定义配方

`NS/content/NorthstarRecipeTypes.java:21-41,65-73` 实现 Create `IRecipeTypeInfo`，三种：

| 类型 | 实现 | 约束 |
|---|---|---|
| electrolysis | `NS/block/tech/electrolysis_machine/ElectrolysisRecipe.java:18-103` | `extends StandardProcessingRecipe<RecipeWrapper>`，强制 1 流体输入 / 2 流体输出，`matches()` 恒 true |
| engraving | `NS/block/tech/circuit_engraver/EngravingRecipe.java:26-70` | 1 输入 1 输出，`implements IAssemblyRecipe` 接入 Create 序列装配 |
| freezing | `NS/block/tech/ice_box/FreezingRecipe.java:33-237` | `extends ProcessingRecipe<RecipeInput, Params>`，Params 带 `minTemperature/maxTemperature` CODEC/STREAM_CODEC（`:157-165`） |

生成器继承 Create `BaseRecipeProvider`（`NS/block/tech/ice_box/FreezingRecipeGen.java:16-87`），注册 14 个 Gen（`NorthstarDataGen.java:130-144`）。KubeJS schema 见 3.7。

---

## 8. 实体 / 渲染 / 网络 / Ponder

### 8.1 GeckoLib 四件套（没有自定义基类）

每个外星生物直接 `extends Monster implements GeoAnimatable`（`NS/entity/MarsCobraEntity.java:42`、`MarsWormEntity.java:55`），重复四件事：

```java
// MarsCobraEntity.java:47,60-73
private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
controllers.add(new AnimationController<>(this, "controller", 2, this::predicate));
@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animatableCache; }
@Override public double getTick(Object o) { return this.tickCount; }
```

动画谓词（`:75-92`）优先级：`attackTick > 0 → bite(PLAY_ONCE)` → `limbSwing → walk(thenLoop)` → `idle(thenLoop)`，并用 `setAnimationSpeed(event.getLimbSwingAmount())` 同步步频。

AI 状态 → 动画不另写网络包，用 `broadcastEntityEvent((byte)n)` + `handleEntityEvent`（`MarsCobraEntity.java:117-123,169-174`；`ChargeAtTargetGoal.java:46,111,164,176`）。注意 Cobra 无条件 `super.handleEntityEvent`，Worm 只在非 4 时调用（`MarsWormEntity.java:189-197`）——复制模板时易出协议不一致。

### 8.2 渲染与行星贴图

- Geckolib 实体渲染器模板（`NS/entity/renderers/MarsCobraRenderer.java:13-22`）：`extends GeoEntityRenderer` + `new DefaultedEntityGeoModel<>(裸资源ID, true)` + `getRenderType` 返回 `RenderType.entityCutout(...)`。资源三处必须齐备：`assets/<ns>/geo/entity/<id>.geo.json`、`animations/entity/<id>.animation.json`、`textures/entity/<id>.png`（裸 ID 表在 `NS/content/NorthstarEntityResources.java:29-90`）。
- 行星渲染是可插拔 Codec：`NS/planet/data/render/PlanetSpriteRenderer.java:21-45` 用 `SimpleRegistry` + `dispatch` + `CODEC_OR_INLINE`（裸字符串 = SimplePlanetRenderer），4 种实现：`SimplePlanetRenderer`（`:22-44`）、`PhasedPlanetRenderer`（相位，`PhasedPlanetRenderer.java:22-69`）、`ConditionalPlanetRenderer`、`NoopPlanetRenderer`。注册在 `Northstar.java:105`。
- 图集：`NS/client/NorthstarAtlas.java:13-22` 继承 `TextureAtlasHolder`，在 `NorthstarClient.java:67-71` 注册；`NSRES/assets/northstar/atlases/planets.json` 用 `minecraft:directory` 源扫描 `planet` 前缀。
- 望远镜屏幕 `NS/block/tech/telescope/TelescopeScreen.java:284-345`：矩阵平移/缩放/相机 → `orbit().getVisualAngle(days)` → `node.planet.properties.renderer().render(...)`，用 `BufferBuilder(QUADS, POSITION_TEX_COLOR)` 批量收集后一次绘制。天空渲染 `NS/client/renderer/effect/SpaceEffects.java:31-181`。
- HUD：`NS/client/renderer/RemainingOxygenOverlay.java:16-52`，注册在 `VanillaGuiLayers.AIR_LEVEL` 之上（`NorthstarClient.java:103-106`）。

### 8.3 网络包

`NS/content/NorthstarPackets.java:23-66` 用枚举 + Catnip `CatnipPacketRegistry(MOD_ID, NETWORK_VERSION=8)` 循环注册：

- C2S 5 个：浓缩机编辑、火箭站编辑、星图编辑、温控编辑、望远镜打印；
- S2C 6 个：强制接管控制、火箭目的地、座位、火箭同步、actor 配置（补丁 Create `setBlock()` 不同步 NBT，`NS/contraption/ActorConfigPacket.java:21`）、相对传送。

**零 tick 限流**。C2S 防护仅旁观/冒险/20 格距离/状态与 NBT 合法性（如 `NS/block/tech/atmospheric_concentrator/AtmosphericConcentratorEditPacket.java:35-41`）；`RelativeTeleportPacket` 几乎无校验。我们要发自己的包时应独立枚举 + 独立 `NETWORK_VERSION`，并自行加强校验。

### 8.4 Ponder / 音效 / 粒子

- Ponder 插件 `NS/ponder/NorthstarPonderPlugin.java:17-52`，`withKeyFunction(RegistryEntry::getId)` → `forComponents(...).addStoryBoard(name, Scene::program, tags)`；场景 `NS/ponder/scene/CombustionEnginePonder.java:12-159` 用 `CreateSceneBuilder` + keyframe/idle/overlay 流式写法，场景 NBT 与 storyboard 名一一对应。
- 音效 `NS/content/NorthstarSounds.java:93-101`：`registerSound`（可变范围）/ `registerRangedSound`（固定范围）；`NSRES/assets/northstar/sounds.json` 483 行，多变体 + subtitle，也有直接引用 `minecraft:` 音效的省力做法。注意 Northstar 自己漏了 `mars_cobra_death` 的 sounds.json 键（`NorthstarSounds.java:29` 注册但资源缺失）。
- 粒子 `NS/particle/NorthstarParticles.java:28-66`：9 种 `SimpleParticleType`，`simpleSprite(name, supplier)` 注册时顺手登记工厂，`RegisterParticleProvidersEvent` 到达时统一消费。

---

## 9. 对 NorthstarPlanetAddon 的复用矩阵与红线

### 9.1 可直接复用 / 借鉴

|  ours 要做的事 | 复用什么 | 证据 |
|---|---|---|
| 加星球/维度 | `PlanetProperties` / `PlanetDimension` CODEC + datapack registry + KubeJS `generateData` | `Northstar.java:135-140`；`NorthstarKubeDataEvent.java:81-126` |
| 改重力/温度/风 | `PlanetDimension` 字段 + `LevelFunction` 表达式 | `PlanetDimension.java:81-109`；`LevelFunction.java:20-45` |
| 读星球状态 | `level.northstar$planet()/dimension()/gravity()/gravityScale()/isZeroGravity()` | `NorthstarLevel.java:18-66` |
| 生物在星球存活 | `northstar:can_survive_cold` / `doesnt_require_oxygen` / `ignore_zero_gravity_ai` 标签 | `NorthstarTags.java:295-302`；`MobGravityMixin.java:36-75` |
| 密封/耗氧交互 | `SealableBlock` / `SealReactiveBlock` / `OxygenConsumer` / `SealerExtensionSource` | `NS/world/sealer/`、`NS/world/oxygen/` |
| 新传动/机器 | `BlockStressValues` 注册 + `ReceivingKineticBlockEntity` | `NorthstarBlocks.java:3830-4000`；`KineticBlockEntityMixin.java:19-31` |
| 自定义机器配方 | 三种 recipe type 范式 + KubeJS schema + `api/data/recipe` DSL | `NorthstarRecipeTypes.java:21-73` |
| 实体动画/AI 同步 | GeckoLib 四件套 + `broadcastEntityEvent` | `MarsCobraEntity.java:47,60-92,117-123,169-174` |
| 维度天空/雾 | `NorthstarDimensionEffectsExtension` + `RegisterDimensionSpecialEffectsEvent` | `api/client/NorthstarDimensionEffectsExtension.java:5-17`；`NorthstarClient.java:73-79` |

### 9.2 必须写 Java / mixin

- 新的 `DimensionSpecialEffects`（自定义天空/雾）；
- 新的 `LevelFunction` 类型（`LevelFunction.register()` 的 SimpleRegistry）；
- 新的 `OrbitProvider` / `PlanetSpriteRenderer`（`Northstar.java:103-105`）；
- 原版方块要参与密封/耗氧 → `SealableBlock`/`SealReactiveBlock`/`OxygenConsumer` 或 mixin；
- `Level`/`Entity` 上加 `northstar$*` 方法 → 必须同时改 `interfaces.json` 并提供默认实现或 mixin，否则 `MissingMixinException`（`NS/accessor/MissingMixinException.java:3`）。

### 9.3 硬编码与红线（不要碰 / 必须小心）

1. 不要重定义 `northstar:<已有星球>`，也不要让两个 `PlanetDimension` 指向同一 `dimension`（`PlanetTracker.java:75,89,107-114,130-132`）。
2. 未注册星球的维度无法组装/起飞（`RocketStationBlockEntity.java:54-56`；`RocketContraption.java:221-232`）。
3. 星图目的地受 `requiredScience` + 读数衰减双重限制；`requiredScience < 0` 禁止星图访问（`PlanetProperties.java:31-33`；`RocketStationMenu.java:183`）。
4. 望远镜 science 固定 1（`TelescopeBlock.java:144-145`），不要假设会随星球/望远镜变化。
5. 重力两套数据源：Java 侧 `PlanetDimension.gravity` 影响游戏物理，`dimension_physics/*.json` 只给外部 mod；改一处要同步另一处。
6. `rotationPeriodTidalLock()` 只支持 `SimpleOrbitProvider`（`PlanetProperties.java:188-191`）。
7. 客户端 tick 必须先判 `northstar$shouldRenderLevel()` 再读服务端 config（`NorthstarClient.java:141-143`）。
8. 不要在扫描中缓存 `getSealedBlocks()` 当永久真值（泄漏/冷却结束整批替换）。
9. 不要调用 Create 的 `CStress.setImpact`（见 `CREATE-STRESS-SYSTEM.md:162-180`），用 `BlockStressValues`。
10. 音效 ID 与 `sounds.json` 键、`.setMaxLength()` 与服务端 `LABEL_MAX_LENGTH`（128，`SpaceAtlasEditPacket.java:24`）都要逐一核对——Northstar 自己都有不一致。
11. `DefaultedEntityGeoModel` 三处资源命名必须完全匹配，改名易静默失效。
12. 网络包独立 `NETWORK_VERSION`，不要复用 Northstar 的 8。

### 9.4 与我们已有 docs 的交叉索引

| 主题 | 本文 | 已有文档 |
|---|---|---|
| 应力源/消耗注册 | §7.1-7.2 | `CREATE-STRESS-SYSTEM.md` |
| 传动/转速/方向 | §7.2-7.3 | `CREATE-KINETIC-TRANSMISSION.md` |
| Registrate/builders/BE/Visual/Ponder | §3.2、§8.4 | `CREATE-REGISTRATION-RENDER-PONDER.md` |
| 附属如何复用 Create 装备/配方 | §7.4、§8.1 | `CREATE-CASE-STUDY-JETPACK.md`、`CREATE-CASE-STUDY-ENCHANTMENT-INDUSTRY.md` |
| 星球内容线的维度/群系/Boss 约定 | §4、§5、§9 | 本仓库 `README.md` §1-§6 |

---

## 附录 A：关键数值表

| 项目 | 值 / 公式 | 出处 |
|---|---|---|
| 起飞 / 降落 / 航行燃料 | `weight × max(gScale,0.05) × 30/10`；`weight × distance × 10` | `ServerConfig.java:33-35`；`RocketContraption.java:198-200` |
| 燃料效率 | `0.4 × min(computers/48, 1)` | `ServerConfig.java:23-24`；`RocketContraption.java:187-189` |
| 推力功率 / 需求 | 500 N；`ceil(g × weight / 500)` | `ServerConfig.java:26`；`RocketContraption.java:217-219` |
| 倒计时 / 换维停顿 | 200 / 40 tick | `RocketContraptionEntity.java:76,78` |
| 最大速度 / 最小下降 / 加速度上限 | 5 b/t / 0.1 b/t / 0.5 m/s² | `RocketContraptionEntity.java:80,84,88` |
| 安全降落速度 / 坠毁爆炸 | 5 b/s；方块数 ×0.005，单处强度 8 | `ServerConfig.java:27-29`；`RocketContraptionEntity.java:367-374,497-506` |
| 大气过渡 | 起点 `maxBuildHeight + 480`，厚 200，再 +1000 换维 | `ServerConfig.java:14-18,84-95` |
| 重量 / 隔热采集 | 普通×1、重×5、超重×10；T1/T2/T3 = 3/8/20 | `RocketContraption.java:128-144` |
| 密封耗氧 | 被动 0.0001、动态 0.01 mB/块/t，实体 0.05 mB/个/t | `ServerConfig.java:59-61` |
| 密封/温控容量 | 16 块/RPM，上限 4096 | `ServerConfig.java:57-58,70-71` |
| 密封扫描 | 基础 128 块/tick、绝对上限 4096、复查冷却 20 tick | `ServerConfig.java:51-53` |
| 宇航服氧气 | 1800 mB（1 mB/s），每级 Capacity +600 | `ServerConfig.java:41-42` |
| 大气收集速率 | `10 mB/t @256RPM × 转速绝对值 / 256` | `AtmosphereFluid.java:19-21,31`；`AtmosphericConcentratorBlockEntity.java:90-92` |
| 大型风扇 | 尺寸上限 5，指数 2.2，倍率 12，叶片 2~8 | `ServerConfig.java:75-77`；`LargeFanBlockEntity.java:44-46,210` |
| 太阳能板 | 16 RPM，容量 128 | `SolarPanelBlockEntity.java:14,31`；`NorthstarBlocks.java:3864-3865` |
| 地球参考 | `9.807 m/s²`，`101325 Pa` | `PlanetDimension.java:75-77` |

## 附录 B：源码路径速查

```
northstar-github/
├── build.gradle.kts                    # 依赖 / run 配置 / interface injection / Blossom
├── interfaces.json                     # 给 11 个原版类注入 Northstar* 接口
├── src/main/java-templates/.../NorthstarVersionInfo.java.peb
└── src/main/
    ├── java/com/lightning/northstar/
    │   ├── Northstar.java              # 入口 + 三个 datapack registry + 双端事件
    │   ├── NorthstarClient.java        # 客户端渲染/HUD/雾/相机
    │   ├── NorthstarRegistrate.java    # gasFluid() builder
    │   ├── NorthstarContentRemapper.java # 跨版本改名兼容
    │   ├── api/                        # 4 个对外扩展点（很窄）
    │   ├── accessor/                   # northstar$* 接口（依赖 interface injection）
    │   ├── planet/                     # PlanetProperties / PlanetDimension / Tracker / LevelFunction
    │   ├── world/{oxygen,temperature,sealer}/  # 环境三套系统
    │   ├── contraption/rocket/         # 火箭状态机 / 燃料 / 目的地
    │   ├── block/tech/                 # 12 类 Create 联动机器
    │   ├── content/                    # 所有注册入口 + 内置星球/维度/燃料数据
    │   ├── mixin/                      # 105 个 mixin（gravity 独占 21 个）
    │   ├── entity/ client/ compat/ data/ network/ ponder/ config/
    └── resources/
        ├── META-INF/neoforge.mods.toml # 4 个 required 依赖
        ├── northstar.mixins.json       # 96 通用 + 20 客户端，priority 1200
        ├── META-INF/accesstransformer.cfg
        ├── kubejs.plugins.txt
        └── data/northstar/{dimension,dimension_physics,loot_table,structure,worldgen}/
```

> 分析完成时间：2026-11。所有行号以 `v0.6.5+1.21.1` tag 为准；升级版本后需重新核对（尤其 mixin 注入点与 `SoundEvent.createVariableRangeEvent` 等 1.21.1 API）。
