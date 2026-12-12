# 梦眠神殿 / 月眠神殿 · `moon_sleep_temple` 重建设计说明书

> 风格：中式梦幻风格·梦眠神殿（按三张参考图完整重建）
> 生成器：[gen.mjs](file:///d:/game/mod/NorthstarPlanetAddon/tools/moonsleep/gen.mjs)（确定性空间哈希，同参数复现同一栋）
> 产物：[moon_sleep_temple.nbt](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt)（`101 × 70 × 79`，42,256 方块，175 条调色板状态）
> 世界生成：[moon_sleep_temple.json](file:///d:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/worldgen/structure/moon_sleep_temple.json)（jigsaw，`#northstar:moon_biomes`，`max_distance_from_center: 112`，`beard_thin`）

---

## 1 总体尺寸与轴线布局

- **包围盒**：`101 (X) × 70 (Y) × 79 (Z)`，严格关于主轴 `CX = 50` 对称，面向正南（`+Z`）。
- **建筑分层（由低到高）**：
  1. **园面与水系（`y = 0..2`）**：切角八边台地，双弯月形温泉莲池（`northstar_planet_addon:hot_spring` 永不结冰，池底嵌海晶灯与海晶石）、南北跨岸双月桥、东西两座八角飞檐凉亭、中央石砖参道、暖白汉白玉石灯笼、假山叠石与翠竹丛。
  2. **双层石制台基（`y = 2..7`）**：下层台基（`y = 2..4`，前庭两侧植盆景古松）与上层主台基（`y = 5..7`），外沿通长配平滑石英 + 闪长岩墙汉白玉勾栏；中央宽 9 格 6 级主阶梯配平滑石英垂带石与发光望柱。
  3. **一层主殿 + 东西长廊 + 二层配殿（`y = 8..29`）**：
     - **中央主殿**：7 开间 29×17 一层大殿（深色橡木立柱、暖光花格窗、正中 3 格宽敞大门与蓝金匾额、外挑青白相间斗拱带）+ 一层重檐大屋顶与正中抱厦歇山小顶；二层内收 21×11 殿身（平座木栏、蓝金御匾、暖光花窗）+ 上层重檐歇山大屋顶（反宇曲线、飞檐翘角、发光正脊与两端鸱吻、檐角白玉纸灯笼）。
     - **东西对称长廊**：左右各 12 格开阔柱廊（汉白玉矮栏、廊下挂灯、青绿发光脊坡顶）无缝连通主殿与两翼配殿。
     - **东西二层配殿（角楼）**：左右各一座 9×9 重檐二层角楼（下层书阁/丹房，内梯直通二层平座观景阁）。
  4. **天象梦境光环与四座悬浮仙岛（`y = 26..58`）**：
     - 主殿正脊上方悬浮 1 大 1 中 2 小发光梦境光环（珠光蛙明灯 + 海晶灯）。
     - 后侧左右错落悬浮 4 座倒锥岩体仙岛（2 座发光垂柳岛 + 2 座樱花仙岛），配后台琉璃飞瀑与缭绕云气。

---

## 2 核心材料配比

| 部位 | 主要方块 |
|---|---|
| 青绿琉璃瓦（反宇飞檐） | `prismarine_bricks` / `oxidized_cut_copper` / `prismarine` / `warped_planks`（及对应楼梯/半砖），檐口与暗檐底用 `dark_prismarine` |
| 发光屋脊 / 梦境光环 | `sea_lantern` / `pearlescent_froglight` / `end_rod` / `prismarine_wall` |
| 台基 / 拱桥 / 假山 / 园路 | `stone_bricks` / `andesite` / `polished_andesite` / `cracked_stone_bricks` / `mossy_stone_bricks` / `deepslate_bricks` / `northstar:moon_stone_bricks` |
| 汉白玉栏杆 / 斗拱白饰 | `smooth_quartz` / `quartz_pillar` / `chiseled_quartz_block` / `diorite_wall` |
| 深色木构 / 格栅暖窗 | `dark_oak_log` / `dark_oak_planks` / `spruce_planks` / `spruce_fence` / `spruce_trapdoor` / `ochre_froglight` |
| 仙岛与园林植被 | `northstar_planet_addon:dreamsleep_grass` / `moon_bloom` / `hot_spring` / `moss_block` / `spruce_leaves` / `azalea_leaves` / `cave_vines_plant[berries=true]` / `cherry_leaves` / `bamboo` / `lily_pad` |
| 玩法核心交互 | 内殿正中高台供奉激活态 `northstar_planet_addon:moon_spirit_altar[active=true]` + 月轮圣像（`star_core` / `lunar_sapphire_block` / `gold_block` / `lunar_sapphire_crystal`） |

---

## 3 重建与预览命令

```powershell
# 生成并覆盖资源目录中的结构 NBT
node tools/moonsleep/gen.mjs --out src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt --palette out/palette.txt

# 渲染多角度预览图
node tools/moonsleep/render.mjs src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt out/front.png --view front --tile 8 --bg dark
node tools/moonsleep/render.mjs src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt out/iso.png --view iso --angle back --tile 6 --bg dark
node tools/moonsleep/render.mjs src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt out/top.png --view top --tile 6 --bg dark

# 运行无头 GameTest 校验结构加载与全部方块注册表解析
.\gradlew.bat runGameTestServer --offline
```
