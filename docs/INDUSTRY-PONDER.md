# 工业机器 Ponder（思索）场景

> 对应代码：`com.suwako.northstarplanetaddon.industry.client.ponder`
> 适用版本：Minecraft 1.21.1 / NeoForge 21.1.x / Create 6.x / Ponder 1.0.x

## 1. 场景一览

| 物品 | 场景 id | 结构图 | 内容 |
|---|---|---|---|
| 真空装置 | `vacuum_pump` | `ponder/vacuum_pump.nbt` | 密闭房间判定、吸气口/背面动力、转速→容量、开关不耗应力、真空传感器、叠加容量、破口→未密封、界面 |
| 钛离心机 | `titanium_centrifuge` | `ponder/titanium_centrifuge.nbt` | 单格/正面观察窗/背面接轴、无最低转速、输入、输出罐与输出槽、真空配方、暂停规则、界面 |
| 纯净集矿器 | `pure_miner` | `ponder/pure_miner.nbt` | 放置条件、真空要求、转速→间隔、钻头档位与耐久、维度矿池、3 格缓存、界面 |

三项都挂在 Ponder 分类 **「工业机器」**（`northstar_planet_addon:industry_machines`）下。
**真空传感器没有单独场景**，只在真空装置的场景里说明用途与红石行为（题目要求）。

## 2. 代码位置

| 文件 | 作用 |
|---|---|
| `industry/client/ponder/IndustryPonderPlugin.java` | 场景/分类/共享文本入口 |
| `industry/client/ponder/VacuumPumpPonderScene.java` | 真空装置场景 |
| `industry/client/ponder/CentrifugePonderScene.java` | 钛离心机场景 |
| `industry/client/ponder/PureMinerPonderScene.java` | 纯净集矿器场景 |
| `industry/client/ponder/MachinePonderText.java` | 机器场景共享文本 id + 英文默认值 |
| `industry/client/ponder/IndustryPonderTags.java` | `industry_machines` 分类 |
| `tools/ponder/PonderSchematicGen.java` | 结构图生成器 |

## 3. 结构图与坐标

```powershell
# 仓库根目录
javac -encoding UTF-8 -d tools/ponder/out tools/ponder/PonderSchematicGen.java
java -cp tools/ponder/out PonderSchematicGen src/main/resources/assets/northstar_planet_addon/ponder
```

| 场景 | 关键坐标（x,y,z） |
|---|---|
| `vacuum_pump` | 房间外壳 `x3..9 / z3..9 / y1..4`（内部 5×5×3 = 75 格空气，**四面墙与屋顶全玻璃、四角钛柱**，方便从任意镜头看清内部）；吸气口 `9,2,6`（朝西进房间）、轴 `10,2,6`、齿轮 `11,2,6`；传感器 `6,2,9`（朝南，探头朝房间）、贴合面外侧红石灯 `6,2,10`、墙内指示灯 `5,2,9`、破口演示玻璃 `4,2,9` |
| `titanium_centrifuge` | 机器 `5,1,5`、轴 `5,1,6`/`5,1,7`、齿轮 `5,1,8`、溜槽 `5,2,5`、输出罐 `8,1,5` |
| `pure_miner` | 机器 `5,1,5`、轴 `6,1,5`/`7,1,5`、齿轮 `8,1,5`；展示台用月岩 |

真空房间的判定和游戏内一致：**只有空气格算空间，任何非空气方块（玻璃、轴、机器）都算墙**。
场景故意用**全玻璃房**：默认镜头从西北看，实心墙会把设备挡死，玻璃既保持「非空气=墙」的判定，
又能看清泵、传感器和指示灯。传感器在 z=9 的南墙上（`facing=south`，贴合面朝外、探头朝房间），
贴合面外侧是红石灯，墙内还嵌了一盏指示灯；吸气口在 z=6 的东墙上（`facing=west`，朝房间），背面接轴。

## 4. 语言键

- 标题：`northstar_planet_addon.ponder.<场景>.header`
- 正文：`northstar_planet_addon.ponder.shared.<id>`（`vac_1`…`vac_8`、`centrifuge_1`…`centrifuge_7`、`miner_1`…`miner_7`）
- 分类：`northstar_planet_addon.ponder.tag.industry_machines` 与 `.description`

中英文分别在 `assets/northstar_planet_addon/lang/zh_cn.json` 与 `en_us.json`。

## 5. 无头回归

`NorthstarPlanetAddonGameTests#ponderSchematicsLoad` 现在会读 **8 张**结构图
（5 张自动航线 + 3 张工业机器）：校验尺寸、关键方块、方块数量，并断言调色板里没有
`minecraft:air`（拼错 / 被移除的方块会退化成 air）。

```powershell
.\gradlew.bat runGameTestServer
```
