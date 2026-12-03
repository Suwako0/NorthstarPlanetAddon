# 水星 Boss · 三视图 / 概念图提示词包

> 用途：喂给文生图模型（MOSS-Image / 即梦 / Midjourney / ComfyUI 同类流程）出**三视图设定稿与概念设定图**，
> 作为 GeckoLib 建模与贴图的唯一参考。
> 本轮代码交付时**贴图与模型全部留空**：实体只有线框占位渲染器，方块/物品借用原版贴图占位。
> 参考图完成之后，按本文第 8 节的落地约定补 `geo` / `animation` / `png`，再换掉注册即可，玩法代码不用改。
>
> 依据：`水星Boss设计.md`（3.1 / 4.1 / 5.1 节的外观与尺寸）+ 本仓库 `MercuriusEntity` / `JanusEntity` /
> `BlazingSunfishKingEntity` 的碰撞箱常量 + `docs/ares-art-prompts.md` 的已验证出图流程。
>
> **⚠ 2026-11 修订**：出图提示词已改为 **ComfyUI / MOSS-Image 用的方块体素版**，见 **`docs/MERCURY-BOSS-VOXEL-PROMPTS.md`**
> （三段正向 + 共用负向 + 形态 img2img 追加句，不含尺寸规格）。本文的 §1 基底块、§2.2 / §3.2 三视图、
> §4 鱼王出图段**已被那份取代**；形象要点、部件清单、色板、形态差异仍然有效。

---

## 0. 怎么用（建议顺序）

1. **先出墨丘利 P2 / 雅努斯昼面**：它们是各自的基准形象，一次出图成功率最高；
2. **用基准图做图生图**，只改「形态 / 温度 / 发光」描述，得到另一形态 —— 这样三张才像同一个角色；
3. **三视图单独出**（§2.4 / §3.5）：这是建模时真正要用的图，必须正交、同比例、带标尺；
4. **配件单独出**（双蛇杖、脚踝翼、双面面具、基座）：拼设定板比让模型一次画全更稳；
5. 每张图都带上 §1 的「基底块」，否则三张图会飘画风。

**比例基准（务必写进提示词，AI 很容易画成普通人类）**

| Boss | 碰撞箱（格） | 模型高度（模型单位，16 u = 1 格） | 剪影关键词 |
|---|---|---|---|
| 墨丘利 | 1.6 × 3.2 | 51 u | 细长、收腰、腿长、肩窄、背后信袋、脚踝小翼 |
| 雅努斯 | 2.2 × 4.0 | 64 u | 双面方碑、宽肩、悬浮基座、无腿 |
| 灼阳鱼王 | 2.8 × 2.4 | 复用 `blazing_sunfish` 放大 1.8 倍 | 大一圈的同一条鱼 |

> 墨丘利的压迫感来自**速度**，不要画成肌肉巨兽；雅努斯的压迫感来自**体量与两面性**，不要画成瘦长人形。
> 这两个方向写不对，模型做出来就一定不好看 —— 这是本 Boss 组的设计核心，不是美术偏好。

---

## 1. 基底块（每张图都拼在最前面）

```text
Minecraft 风格化 Boss 概念设定图，单一角色，全身完整入画，站姿，
纯色浅灰背景（无场景、无地台、无文字），柔和均匀的棚拍打光 + 一处明确方向性主光，
硬边方块化造型但表面有真实材质细节：金属有铸造痕与磨损、边缘有倒角、缝隙有管线与铆钉，
禁止圆滑曲面、禁止写实肌肉、禁止写实人脸；
比例基准：身高 {H} 格（按 §0 表填），肩宽 {W} 格，头部占身高约 1/6；
四分之三侧身微转向镜头，中高对比，清晰的边缘，高细节设定图风格
```

**风格切换**（按需替换第一行）：
- 像素/游戏内质感：`Minecraft 原版 128×128 贴图质感的 Boss 设定图，像素边缘干净，色块明确，发光线用纯色块表现`
- 写实概念稿：`次世代游戏 Boss 概念设定图，PBR 材质，金属反光与自发光结合`

**负向词（通用，直接粘）**

```text
nsfw, worst quality, low quality, blurry, watermark, text, signature, logo,
extra limbs, extra digits, deformed, realistic human face, human skin, muscle anatomy,
smooth curves, flat shading, multiple characters, busy background, floor, stage,
cape, wizard hat, glitch artifact
```

---

## 2. 墨丘利 Mercurius（主 Boss）

### 2.1 形象要点

- 罗马神使 / 盗贼之神：**细长金属躯体**、收腰、腿长、肩窄，整体像「被拉长的信使机械人」；
- 背部挂**信袋**（信标与偷来的东西都往那儿塞）；
- 右手**双蛇杖**（纯外观，不参与判定），**脚踝带小翼**（纯外观）；
- 主色是水星晨昏线的冷金 + 深铁灰；破防时金属缝隙透出青色电弧，**不是熔岩橙**（那是火星的语汇）。

| 部件 | 造型要求 |
|---|---|
| 头部 | 小、无五官，只有一道横向发光缝隙当「眼」，额前有一枚倒三角信徽 |
| 躯干 | 收腰的细长胸腔，胸口有 3 枚同轴圆盘（信使徽记），金属薄片堆叠 |
| 肩 | 窄而尖的斜肩甲，只有一层，不向外扩张（与火星阿瑞斯的宽肩形成对照） |
| 手臂 | 上臂细、前臂略粗、手掌修长，五指分明；右手握杖 |
| 双蛇杖 | 一根竖直金属杖，杖顶两条细蛇对称缠绕成 S，杖尾一截短尖 |
| 腿脚 | 腿长（约占身高 55%），小腿有反关节倾向，脚掌小而窄 |
| 脚踝翼 | 左右脚踝各一对小金属翼，收拢时贴在脚踝两侧，奔跑时张开 |
| 信袋 | 背部斜挎的扁方袋，有搭扣与绑带，袋口露出一角信纸 |

### 2.2 三视图（建模前必出，最优先）

**中文正片**

```text
[基底块，身高改成 3.2 格、肩宽 0.55 格] +
角色三视图设定稿：正面、侧面、背面三个视角并排，同一比例、同一姿态、同一光照，正交投影，不要透视夸张；
角色是 Minecraft 风格化的细长金属信使机械体：身高 3.2 格、肩窄、腰极细、腿长占身高约 55%，
头部小、没有五官（只有一道横向发光缝隙），背部斜挎扁平信袋，右手竖直持双蛇杖，
左右脚踝各有一对收拢的小金属翼；
配色：冷金色（#C9A227）约占 40%、深铁灰（#3B3F46）占 45%、青色微光（#7FE3E0）不超过 5%；
右侧附一条等高的身高标尺（标注 3.2 格），下方附色板条：
主色 #C9A227、次色 #3B3F46、暗部 #22252A、高光 #F0DDA0、能量色 #7FE3E0；
线条清晰、结构可读、装甲分层明确、无背景
```

**English tag 版（模型对英文的「三视图」理解更稳）**

```text
character turnaround sheet, orthographic front view, side view, back view side by side,
same scale, same neutral pose, same lighting, plain light grey background, no perspective distortion,
tall slender blocky messenger automaton, 3.2 blocks tall, narrow shoulders, very thin waist,
long legs (55% of height), small head with a single glowing horizontal slit instead of a face,
flat messenger satchel slung across the back, holding a vertical caduceus staff with two entwined snakes,
small folded metal wings at both ankles,
cold-gold armor panels #C9A227 over dark iron #3B3F46, thin cyan energy seams #7FE3E0,
height ruler on the right labelled 3.2 blocks, color swatch strip below,
clean line art, readable layered armor, high detail, no background
```

### 2.3 形态差异（用基准图图生图）

| 形态 | 差异 | 提示词追加 |
|---|---|---|
| P1 疾行（100%–66%） | 常态，金属干净 | `装甲完整、只有一道眼缝微光、无电弧、姿态笔直` |
| P2 盗信（66%–33%） | 信袋鼓起、多一条斜挎带 | `信袋塞满、袋口多出一角信纸、肩后挂着三枚信标、眼缝更亮` |
| P3 双蛇杖（33%–0%） | 双蛇杖发光、脚踝翼张开、身上多两道蛇形纹 | `双蛇杖的蛇身发出青色光、脚踝翼张开、躯干上浮现两条对称蛇形纹路` |
| 破防 / 硬直（2 秒） | 金属缝隙炸开青色电弧、单膝下沉 | `全身装甲缝隙迸出青色电弧、外甲错位、单膝下沉、眼缝过曝` |

**破防状态单独一段（可直接出图）**

```text
[基底块] +
同一名细长金属信使机械体的受创瞬间：全身装甲板沿缝隙向外错开，
缝隙里迸出密集的青色电弧（#7FE3E0）与细碎金属屑，金属表面被电弧照出冷白高光，
眼缝过曝成一条白线，单膝半跪、重心塌下、双蛇杖撑地，
姿态是「被急刹住」而不是「被打倒」；深灰背景以衬托发光
负向：不要熔岩、不要橙红火光、不要破碎到解体
```

### 2.4 配件专项（单独出图，再拼设定图）

**双蛇杖**

```text
[基底块，改为武器特写，竖构图] +
一根竖直的金属信使杖：杖身是细长的深铁灰金属杆，带 3 段环形锁扣与一圈细刻线，
杖顶是两条对称缠绕的细长金属蛇，蛇身呈 S 形相互交缠、蛇头相对、蛇眼是两粒青色光点，
杖尾是一截短尖锥；金属有铸造痕与磨损，青色能量沿着蛇身缝隙流动，
浅灰背景、棚拍打光、局部过曝的高光
```

**脚踝翼（飞行 / 冲刺时）**

```text
[基底块，改为下肢特写] +
机械小腿与脚踝的特写：脚踝外侧有一个球形铰链座，从铰链伸出三片薄金属翼，
翼片呈扇形张开、边缘有细密的羽状刻痕，翼根有锁扣与铆钉，
翼片是冷金色并带青色描边，收拢时三片叠成一片贴在脚踝侧面；
浅灰背景、棚拍打光
负向：不要羽毛、不要鸟翼、不要生物翅膀
```

### 2.5 色板（三阶段共用，只改占比与明度）

| 用途 | P1 疾行 | P2 盗信 | P3 双蛇杖 | 破防 |
|---|---|---|---|---|
| 主装甲 | `#C9A227` 冷金 | `#C9A227` | `#D9B23A` | `#A98C2A` 压暗 |
| 机构件 | `#3B3F46` 深铁灰 | `#3B3F46` | `#2F3339` | `#22252A` |
| 高光 | `#F0DDA0` | `#F0DDA0` | `#FFEFC0` | `#FFFFFF` 过曝 |
| 能量 / 眼缝 | `#7FE3E0` 5% | `#7FE3E0` 8% | `#9BF0EC` 15% | `#C8FFFF` 25% |
| 布料（信袋） | `#6B4A2F` 皮革 | `#5C3F27` | `#6B4A2F` | `#4A3220` |

---

## 3. 雅努斯 Janus（Minecraft 风格 · 现行）

> 与墨丘利同一套「方块风」写法：**只写外形要点和比例，不追求写实细节**，出的图能直接照着搭方块。
> 详细机械设定（可选，用于更精细的一版）见 `JANUS-MECH-CONCEPT-PROMPTS.md`。

### 3.1 形象要点

- 水星双 Boss：**宽肩窄腰的方块机甲**，悬浮在圆盘上，头顶一圈大光环；
- 形体像「**被压扁加宽的搬运机**」：肩极宽、腰收、腿粗短，没有任何曲面；
- 胸口一枚**发光圆核**（太阳纹），是全身唯一的大面积亮点；
- 右手竖握**长矛**，左前臂挂**环刃**（纯外观，不参与判定）；
- 主色昼夜两套：**昼 = 米白 + 金 + 橙**，**夜 = 冷白 + 银 + 冰蓝**，发光部件不超过 10%。

| 部件 | 造型要求 |
|---|---|
| 头 | 小方碑，无五官，只有一条横向发光眼缝；顶部悬浮一个大光环（直径约肩宽 0.8） |
| 肩 | 两块**超大方形肩甲**，向外扩到肩宽约 2.2 格，带金色顶盖与两条通气发光口 |
| 躯干 | 方块胸腔 + 分段腹甲，正中一枚发光圆核（半径约 0.5 格） |
| 手臂 | 粗短机械臂：大臂方块 + 方肘 + 小臂方块 + 三指方手；右握长矛 |
| 腿 | 粗短机械腿：大腿方块 + 膝盖方块 + 小腿方块；站姿略外八 |
| 脚 | 宽脚掌 + 三根方爪，脚底离地半格（悬浮） |
| 底座 | 金属圆盘：一圈方环 + 12 个小方喷口 + 中央一格宽能量柱 |
| 武器 | 右手长矛（细长方杆 + 亮色方尖）；左臂环刃（一圈方块拼的圆环） |

### 3.2 三视图

**中文正片**

```text
[基础块，身高改成 4.0 格、肩宽 2.2 格] +
角色三视图设定稿：正面、侧面、背面并排，同一比例、同一站姿，正交投影，纯浅灰背景，不画环境；
角色是一台 Minecraft 方块风的机械裁判体：身高 4 格，肩极宽（2.2 格）、腰收窄、腿粗短；
头部是小方碑，只有一条横向发光眼缝，头顶悬浮一个直径约 1.2 格的光环，光环中央一颗发光球；
两块超大方形肩甲向两侧外扩，肩甲顶部有金色薄板与两条发光通气口；
方形胸腔正中一枚发光圆核（太阳辐纹），胸腔下方分段腹甲；
粗短机械臂，方肘、方手三指，右手竖握一根细长矛，矛尖朝下；
左前臂外侧挂一个方块拼成的圆环刃；
粗短机械腿，膝盖方块突出，脚是宽脚掌加三根方爪，悬空半格；
脚下是一个金属圆盘：一圈方块环、12 个方喷口、中央一格宽能量柱；
配色：米白（#E6DFCE）约 50%、冷灰（#55565C）约 30%、金（#C08A45）约 12%、橙色发光（#FF8A1E）不超过 8%；
右侧附一条 4 格身高标尺，下方附色板条：主色 #E6DFCE、次色 #55565C、边饰 #C08A45、能量 #FF8A1E；
线条清晰、方块感强、结构可读、无背景
```

**English tag 版**

```text
character turnaround sheet, orthographic front view, side view, back view side by side,
same scale, same stance, plain light grey background, no perspective distortion,
blocky Minecraft-style mechanical arbiter, 4 blocks tall, very wide shoulders (2.2 blocks), narrow waist,
short thick legs, small monolith head with a single glowing horizontal eye slit,
large thin halo ring floating above the head with a glowing orb at its center,
two oversized square shoulder pauldrons with gold top plates and glowing vents,
square chest with a glowing circular sunburst core, segmented ab plates,
short thick mechanical arms with blocky elbows and three-finger hands,
right hand holding a vertical long spear, left forearm carrying a blocky ring blade,
wide clawed feet with three blocky toes, floating half a block above a metal disc,
metal disc base with a ring of blocks, twelve small square thrusters and a central energy column,
warm ivory #E6DFCE 50%, cool grey #55565C 30%, gold #C08A45 12%, orange emissive #FF8A1E under 8%,
height ruler labelled 4 blocks on the right, color swatch strip below,
clean blocky shapes, readable silhouette, no background
```

### 3.3 昼夜两副配色（同一几何，只换颜色）

| 状态 | 装甲 | 骨架 | 边饰 | 发光 |
|---|---|---|---|---|
| 昼面 | `#E6DFCE` 米白 | `#55565C` 冷灰 | `#C08A45` 金 | `#FF8A1E` 橙 |
| 夜面 | `#DCE6F0` 冷白 | `#3E4A57` 深蓝灰 | `#9FB3C4` 银 | `#7FE3E0` 冰蓝 |
| 破防 | `#7B7466` 灰烬 | `#1A1A1A` 近黑 | `#6B5A2A` 暗金 | `#FFF0B0` 白热 |

追加词：昼面加 `warm orange energy`，夜面加 `ice cyan energy, frost vapor`，破防加 `cracked armor, white-hot seams`。

### 3.4 一句话版

```text
three-view blocky Minecraft mech turnaround, 4 blocks tall, very wide square pauldrons, narrow waist,
small monolith head with one glowing eye slit and a halo ring above, glowing sunburst chest core,
short thick limbs, wide clawed feet, metal disc base with thrusters, long spear and blocky ring blade,
ivory + grey + gold with orange emissive seams, orthographic, plain grey background
```

---
## 3-旧. 雅努斯 Janus（石雕双面神，已作废）

> **已作废（v4）**：本节的石雕双面神像方向被否掉，机械风重制版见
> [`JANUS-MECH-CONCEPT-PROMPTS.md`](JANUS-MECH-CONCEPT-PROMPTS.md)。
> 下面的旧提示词仅留档，不要再用。

### 3.1 形象要点

- 罗马门神 / 双面神：**4 米高的双面石像**，正面熔金色（昼）、背面粉蓝色（夜），**悬浮于基座上方**；
- 没有腿 —— 下半身是一段逐渐收窄的石柱状裙摆，柱底悬在基座上方半格，靠能量环维持；
- 两张脸背对背长在同一块「头石」上，中间由一道竖向发光缝分开；
- 主色是「熔金 vs 粉蓝」的硬对比，**两半永远同时存在**，只是朝向观众的哪一面更亮。

| 部件 | 造型要求 |
|---|---|
| 头部 | 一块方正的双面头石：正面熔金面具（闭眼、眉骨厚重）、背面粉蓝面具（睁眼、裂纹细密），两侧有门轴状圆盘 |
| 躯干 | 厚方碑式石身，胸口嵌一枚旋转的日轮 / 冰轮环，随形态转向 |
| 肩 | 巨大方肩，正面熔金、背面冰蓝，接缝处有熔岩线与霜纹并存 |
| 手臂 | 粗壮石臂，手掌巨大如门板；昼面手背有日纹，夜面手背有霜纹 |
| 下半身 | 无腿：石柱状裙摆向下收窄，边缘垂挂 8 片石叶，柱底离基座 0.5 格 |
| 基座 | 悬浮的能量环基座（不是实体台），环上有 6 枚刻度石 |
| 能量 | 昼面橙金、夜面冰蓝，两色在腰线处交汇成一条竖向发光缝 |

### 3.2 三视图（建模前必出）

**中文正片**

```text
[基底块，身高改成 4.0 格、宽 2.2 格] +
角色三视图设定稿：正面、侧面、背面三个视角并排，同一比例、同一姿态、同一光照，正交投影；
角色是 Minecraft 风格化的双面石像神：身高 4.0 格、宽 2.2 格，没有腿，
下半身是向下收窄的石柱裙摆，柱底悬在一块悬浮的能量环基座上方 0.5 格；
头部是一块方正的双面头石：正面是熔金色闭眼面具、背面是粉蓝色睁眼面具，中间由一道竖向发光缝分开，
两侧有门轴状圆盘；肩部巨大而方正，正面熔金、背面冰蓝，接缝处熔岩线与霜纹并存；
配色：熔金（#E0A33C）与粉蓝（#8FB6E8）各占约 35%，石灰（#6E6A66）占 25%，发光缝（#FFF1C8）不超过 5%；
三视图右侧附图例，下方附色板条：昼金 #E0A33C、夜蓝 #8FB6E8、石灰 #6E6A66、暗部 #3A3633、高光 #FFF1C8；
线条清晰、石块分层明确、无背景、无透视夸张
```

**English tag 版**

```text
character turnaround sheet, orthographic front, side and back views side by side,
same scale, same pose, plain light grey background, no perspective,
4.0 blocks tall, 2.2 blocks wide, legless two-faced stone idol,
lower body is a tapering stone pillar skirt hovering half a block above a floating energy ring base,
head is one square two-faced stone: front is a closed-eye molten-gold mask,
back is an open-eye pale-blue frost mask, separated by a vertical glowing seam, with door-hinge discs on the sides,
huge square shoulders, molten gold in front and icy blue in the back, lava lines and frost patterns meeting at the seams,
molten gold #E0A33C and pale blue #8FB6E8 about 35% each, stone grey #6E6A66 25%, seam glow #FFF1C8 under 5%,
colour swatch strip below, clean line art, readable stone layers, no background
```

### 3.3 两种形态（用昼面基准图图生图）

| 形态 | 差异 | 提示词追加 |
|---|---|---|
| 昼面（白天） | 正面朝向观众、熔金占主导、闭眼 | `正面朝向观众、熔金面具闭眼、胸口日轮环发橙金光、肩缝冒热浪、基座环橙金` |
| 夜面（夜晚） | 背面粉蓝朝前、睁眼、霜纹 | `身体转向让粉蓝面具朝向观众、冰蓝睁眼、胸口冰轮环发冷白蓝光、石面结霜、基座环冰蓝` |
| 破防（温度错配） | 护甲裂开、石壳剥落、两色失衡 | `外石壳沿纹路裂开、露出内层发光骨架、熔金一半被冻成青灰、粉蓝一半被烧成焦黄、全身冒白汽与碎屑` |

**破防状态单独一段**

```text
[基底块，背景改深灰] +
双面石像的破壳瞬间：外层石壳沿原有纹路整片裂开、向两侧错位，
露出内层的发光骨架（一半橙金、一半冰蓝），碎屑与白汽同时往外冒，
两道竖向发光缝过曝，悬浮基座的能量环剧烈抖动、刻度石离位；
姿态仍悬停，但整体向一侧倾斜
负向：不要碎成一地石头、不要变成纯能量体
```

### 3.4 配件专项

**双面面具（头石特写）**

```text
[基底块，改为头部特写，方形构图] +
一块方正的双面石头颅：正面是熔金色闭眼面具，眉骨厚重、表面有细密日纹与铸造痕；
背面是粉蓝色睁眼面具，眼窝里是冷白蓝光、石面布满细裂纹；
两张脸在头石中线由一道竖向发光缝分开，缝里透出白热光；
头石两侧各有一枚门轴式金属圆盘（带铆钉与刻度），顶部有一道浅凹槽；
浅灰背景、棚拍打光、左右两脸的色温对比极强
```

**悬浮基座**

```text
[基底块，改为基座特写，去掉角色或只留裙摆剪影] +
一个悬浮能量环基座：两层同心石环微微错开、之间夹着一条发光的能量带，
环外缘均匀分布 6 枚刻着门形符号的小石柱，环下方拖着 3 道细弱的能量丝连接到地面（不接触）；
石环表面有磨损与裂纹，能量带是橙金与冰蓝交替流动；深灰背景
```

### 3.5 色板

| 用途 | 昼面 | 夜面 | 破防 |
|---|---|---|---|
| 熔金面 | `#E0A33C` | `#8A6428` 压暗 | `#6E5A2E` 冻成青灰 |
| 粉蓝面 | `#6E86A8` 压暗 | `#8FB6E8` | `#C9A16A` 烧成焦黄 |
| 石材 | `#6E6A66` | `#5C5A60` | `#4A4848` |
| 暗部 | `#3A3633` | `#2C2F38` | `#242424` |
| 发光缝 | `#FFF1C8` | `#DCEBFF` | `#FFFFFF` 过曝 |
| 基座环 | `#E0A33C` 60% | `#8FB6E8` 60% | 两色抖动交替 |

---

## 4. 灼阳鱼王（精英，不需要新模型）

设计案 5.1：**复用 `blazing_sunfish` 资产，放大 1.8 倍**，加两个技能。所以这里只需要一张「放大后的比例确认图」，
确认 1.8 倍之后它在玩家视角里仍然可辨、且不会与普通炽烈太阳鱼混淆：

```text
[基底块，改为飞行生物三视图] +
一条 Minecraft 风格化的巨型熔岩飞鱼三视图：正面、侧面、背面并排，
身体是炽烈太阳鱼的造型（钩状喙、须、胸口发光核心、背鳍尖刺、层叠火焰鳍、火焰尾刃），
但整体比普通个体大 1.8 倍、背鳍与鳍膜更大更张扬，胸口核心过曝、体侧多一圈日冕状发光环；
配色：暗红 #B32D0C 为主、橙金 #FF9A3C 为鳍膜、核心 #FFF2C0 白热、鳞片暗部 #5A1A08；
右侧附标尺（标注 2.4 格高 / 2.8 格翼展），下方附色板条；浅灰背景、无透视夸张
```

**与普通个体区分的三条硬要求**（出图后自检）：
1. 体型明显更大（对比图里普通个体的 1.8 倍），不是换色；
2. 多一圈日冕环 + 更张扬的背鳍，剪影能一眼区分；
3. 核心更亮、更过曝，观感上「更危险」。

---

## 5. 战斗道具与方块（贴图参考，可选）

这一组是为了补 `assets/.../textures/block` 与 `textures/item` 的贴图，不涉建模。
每件都按「单件、正交、纯灰底、16×16 或 32×32 像素风」出图即可；出图后按像素画重绘。

```text
钨锚钉：一根矮胖的钨钢地钉，六棱柱钉身、顶部一圈斜向棱台与十字凹槽，
钉身中段有 3 道环形卡箍，金属呈冷灰钢色 #6E7480 带铸造痕，底部有与地面接触的磨损亮边
```

```text
钨加热板：一块方形钨钢底板，四角有螺栓与卡扣，中央是一块烧红的发热格栅（橙金 #FF7A1E 网格），
格栅周围有一圈散热鳍片与 3 枚状态指示灯（红 / 橙 / 白）
```

```text
液氧冷却弹：一只厚壁玻璃瓶，瓶身冷蓝色 #8FD8F0 半透明、能看到内部液面与气泡，
瓶口用金属环箍紧、扎着一条白色标识带，瓶身外侧结霜
```

```text
反射镜：一面圆形手持镜，镜面是月球蓝宝石色 #7FB8E8 的高反光面，
背面是钨钢镜框、带握把与三枚调整螺栓，镜缘有一圈刻度
```

```text
晨昏线祭坛：一座方形祭坛，台面是冷金色金属盘、刻着对称信使徽记，
四角各立一枚矮柱，柱顶有信标灯的凹槽；石材偏暖灰
```

```text
双面祭坛：一座方形祭坛，台面从中央一分为二 —— 半边熔金日纹、半边粉蓝霜纹，
四角各立一枚门形小石柱，台面中央有一道竖向发光缝
```

```text
晨昏线场地砖：方形深色石砖，表面有一道横贯的冷金色饰线（像晨昏线），
砖缝里有细碎的金色反光颗粒
```

```text
双面神殿砖：方形粉灰石砖，砖面一半有熔金裂纹、一半有霜白裂纹，
两种纹路在砖面对角线处交汇
```

---

## 6. ComfyUI 参数与一致性流程（已验证）

> 标准 txt2img：`UNet → KSampler`、`CLIP → 正/负向编码`、`空Latent → KSampler`、`KSampler → VAE解码 → 保存图像`。

### 6.1 一次出一张

1. 正向框：**§1 基底块 + 某一节（§2.2 / §2.3 / §3.2 / §3.3 任选其一）**，一次只粘一节；
2. 负向框：§1 通用负向 + 该节负向；
3. KSampler：`steps 30`、`cfg 3.8~4.2`、`dpmpp_2m` / `karras`、seed 先 `randomize`；
4. 空Latent：**竖构图 768×1152**（立绘）或 **1024×1024**（三视图 / 设定板）；
5. `batch_size 4` 先挑再精修。

### 6.2 形态一致性（图生图，别用三次 txt2img）

1. 先出墨丘利 P2 / 雅努斯昼面，挑一张满意的；
2. `加载图像 → VAE编码`，把 VAE编码 的 LATENT 接到 KSampler 的 `latent_image`（拔掉空Latent）；
3. `denoise 0.45~0.6`（越低越像原图）；正向只换成另一形态那一段，其余一字不改；
4. 出图后检查：**比例、剪影、姿态必须一模一样**，只允许材质 / 发光 / 局部结构变化。

### 6.3 三视图是最难的一张，按这个顺序做

1. 先只出「正面」标准像（最容易成功）；
2. 用这张正面图做 img2img，提示词改成正视图 → 侧面 → 背面，`denoise 0.35~0.45` 保比例；
3. 三张在任意编辑器里并排拼成一张，再加上标尺与色板条（手画比让 AI 画更准）；
4. 三张拼好后**统一裁切对齐**：脚底线对齐、头顶线对齐 —— 建模时直接照着量。

### 6.4 常见问题

| 问题 | 原因 | 修法 |
|---|---|---|
| 墨丘利被画成肌肉战士 | 比例基准缺失 | 把「身高 3.2、肩宽 0.55、腿占 55%、肩窄收腰」放在开头，负向加 `human, realistic warrior, broad shoulders` |
| 雅努斯长出两条腿 | 「石像」先验 | 正向明写 `legless, tapering stone pillar skirt, hovering above a floating ring base`，负向 `legs, feet, standing on ground` |
| 两张脸画成一前一后两个头 | 双面理解偏差 | 正向明写 `one single square head stone, two faces back to back, separated by a vertical glowing seam` |
| 三视图透视仍很强 | 只有「三视图」没有「正交」 | 正向加 `orthographic projection, no perspective distortion, technical turnaround sheet`，分辨率改 1024×1024 |
| 破防状态画成碎裂解体 | 负面过度 | 正向「外甲错位 / 电弧 / 单膝下沉」替代「碎裂」，负向加 `crumbled into pieces, disassembled` |
| 色板不统一 | 每次重新写色号 | 用 §2.5 / §3.5 的色板表，**色号照抄**，只改占比 |

---

## 7. 出图后自检（对应设计案验收清单）

- [ ] **3 秒辨角色**：墨丘利（细长、速度感）与雅努斯（方正、体量）并排，剪影不会混淆；
- [ ] **墨丘利不是巨兽**：肩窄、收腰、腿长；把图压成纯黑剪影后仍能看出「细长」；
- [ ] **雅努斯没有腿**：柱裙 + 悬浮基座，柱底离地 0.5 格；
- [ ] **双面同时存在**：正面熔金、背面粉蓝，中线有一道发光缝；
- [ ] **比例对得上碰撞箱**：墨丘利 3.2 格高、1.6 格宽；雅努斯 4.0 高、2.2 宽；
- [ ] **破防是状态不是部位**：两张破防图里伤害点仍然「全身一致」，没有画出「只该打某处」的高亮部位；
- [ ] **配色符合水星语汇**：墨丘利是冷金 + 青电弧（不是火星的熔岩橙）；雅努斯是熔金 vs 冰蓝；
- [ ] **配件能对上骨骼**：双蛇杖在右手、脚踝翼在脚踝、信袋在背部；雅努斯的面具、日/冰轮、基座环都能独立建模；
- [ ] **鱼王能一眼区分**：与普通炽烈太阳鱼并排时，体型 1.8 倍 + 日冕环可辨。

---

## 8. 参考图 → 模型落地的约定（出图之后照着填）

> **状态（v3）**：墨丘利（§2）与雅努斯（§3）都已按参考图完成建模 / 贴图 / 动画，资源与接线见
> `MERCURY-BOSS-IMPLEMENTATION.md` §9 与 §10。雅努斯额外交付了**破防态贴图** `janus_exposed.png`。

补资源时按下面的路径放，渲染器只在 `MercuryClient#onRegisterRenderers` 一处换掉即可，
**玩法代码（AI / 技能 / 破防 / 掉落）完全不用改**：

| 内容 | 路径 | 规格 | 状态 |
|---|---|---|---|
| 墨丘利模型 | `assets/northstar_planet_addon/geo/entity/mercurius.geo.json` | GeckoLib 1.12，23 骨 / 175 方块，脚底原点，103.6 单位高（渲染 ×0.5） | ✅ 已交付 |
| 墨丘利动画 | `assets/northstar_planet_addon/animations/entity/mercurius.animation.json` | idle / walk / run / windup / dash / stun / throw_beacon / coil / steal / death | ✅ 已交付 |
| 墨丘利贴图 | `assets/northstar_planet_addon/textures/entity/mercurius.png` | 256×512，黄铜 + 炭灰 + 青瞳 | ✅ 已交付 |
| 雅努斯模型 | `assets/northstar_planet_addon/geo/entity/janus.geo.json` | 13 骨 / 227 方块，原点在基座底，约 129 单位高（2 倍尺度，渲染 ×0.5） | ✅ 已交付 |
| 雅努斯动画 | `assets/northstar_planet_addon/animations/entity/janus.animation.json` | idle / form_switch / corona / meteor / freeze_field / ice_spike / blink / death | ✅ 已交付 |
| 雅努斯贴图 | `assets/northstar_planet_addon/textures/entity/janus.png` | 256×1024：正面熔金昼面 + 背面粉蓝夜面（同一 UV） | ✅ 已交付 |
| 雅努斯破防贴图 | `assets/northstar_planet_addon/textures/entity/janus_exposed.png` | 256×1024，同一 UV：石壳冷裂、缝隙白热 | ✅ 已交付 |
| 鱼王 | 无需新文件 | 继续复用 `blazing_sunfish`，`SunfishKingRenderer` 负责 1.8 倍 | ✅ 已交付 |

**墨丘利建模时踩过、后续别重复的坑**：

1. **按 2 倍尺度建、渲染 ×0.5**：box UV 的密度等于几何尺寸，51.2 单位的模型在 128 贴图上只有 1 px/单位；
   做成 103.6 单位 + 256×512 贴图，每个面才有 2 px/单位，才能画出眼缝、三角徽记这种细节。
2. **A-pose 写进骨骼 rest 旋转**：`arm_upper_right` z=+20、`arm_upper_left` z=−20；法杖骨骼 `staff`
   用 z=−20 抵消父级，静止时才是竖直的。动画里改手臂角度要保留这个 Z 分量。
3. **动画名用短名**（`idle` 而不是 `animation.mercurius.idle`）：GeckoLib 的控制器按名字查。
4. **导出动画时不要把 `interpolation` 写进通道映射**：`{"0": [...], "interpolation": "catmullrom"}`
   会让 GeckoLib 报 `Unable to parse animation`；用纯时间键数组即可。
5. **模型原点在脚底、面向 −Z**：与 GeckoLib 的渲染旋转约定一致，Ares 也是这么做的。

**换渲染器时的三条硬约束**（踩过的坑，别重复）：

1. **模型原点必须在脚底**：GeckoLib 的 `translate` 是相对实体原点的，原点在模型中心会导致 Boss 半埋进地里；
2. **近黑贴图会被渲染成纯黑**：贴图最暗不要低于 `#1E1E1E`，否则游戏里看不见结构；
3. **动画名必须和代码里调用的一致**：`dash` 播冲刺、`stun` 播硬直，`SkillGoal` 只发事件不猜动画名。

**骨骼命名**（已落地，动画 / 特效代码按这套找骨头）：

- 墨丘利：`root / hips / chest / head / tunic / satchel / arm_upper_{left,right} / arm_lower_{left,right} /
  hand_{left,right} / staff / pauldron_{left,right} / leg_upper_{left,right} / leg_lower_{left,right} /
  foot_{left,right} / ankle_wing_{left,right}`
- 雅努斯（待建）：`root / base_ring / skirt / chest / head_day / head_night / arm_left / arm_right /
  sun_ring / frost_ring / mask_front / mask_back`

---

## 9. 一句话版（懒得拼长词时用）

```text
墨丘利：细长金属信使机械体，3.2 格高、肩窄收腰长腿，冷金装甲 + 深铁灰机构件，背部信袋、右手双蛇杖、脚踝小翼，无五官只有一道发光眼缝
墨丘利破防：同一躯体被急刹住，装甲错位迸出青色电弧，单膝下沉，眼缝过曝
雅努斯：4 米高无腿双面石像，正面熔金闭眼面具、背面粉蓝睁眼面具，中线一道发光缝，方肩石臂，柱状裙摆悬浮在能量环基座上方
雅努斯破防：石壳沿纹路裂开露出内层发光骨架，一半冻成青灰一半烧成焦黄，白汽与碎屑外冒，基座环抖动
鱼王：普通炽烈太阳鱼放大 1.8 倍，背鳍更张扬、多一圈日冕环、核心更过曝
```
