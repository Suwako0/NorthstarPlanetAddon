# 装备武器 · 三视图美术需求 + MOSS-Image 直用提示词 v1.5

> **范围**：`northstar_planet_addon` 里**穿在身上与拿在手里的全部战斗物件** ——
> 火星线 2 件武器 + 熔核套（4 件甲）+ 2 件随身装备；金星线 6 件武器 + 4 套甲（16 件甲）；
> 附录 A 补月球线 1 件武器（梦眠月斧），附录 B 补随身装备的三视图规范。
> **不做什么**：本文**不产出** 16×16 图标、128×128 图集、64×32 穿戴层 —— 那些是
> [EQUIPMENT-ART-BRIEF.md](EQUIPMENT-ART-BRIEF.md) 的交付物。本文只解决一件事：
> **出一张能直接拿去做 Blockbench / Java 建模的三视图设定稿**。
> **提示词口径（v1.1 改）**：提示词里**不写长度、宽度、百分比、比例倍数** —— 那些会给模型一个
> 它其实控制不住的硬几何，最后只会换来"形状被数字压扁"的稿子。提示词只锁**身份、结构清单、配色、气质**，
> 体量关系交给模型自己给一个合理的。要精确尺寸的场合，等三视图出来了再在 Blockbench 里拉尺子。

---

## 0. 为什么"三视图"要单独出一份

原来的提示词包（`docs/AI-PROMPT-PACK.md`）给武器定的是**双视图**（45° 主视 + 侧视）、给护甲定的是
**正 / 3-4 / 背**。这两个框架解决的是"给像素美术看设计"，**解决不了建模**：

| 建模真正要的信息 | 双视图 / 3-4 视角给不了 | 三视图给得了 |
|---|---|---|
| 厚度 | 45° 里厚度被透视吃掉 | 侧视图的**纯厚度轮廓** |
| 背面结构 | 背面根本不画 | 背视图（护甲的后颈、披风内衬、背部熔核全在这） |
| 对称与否 | 因为视角斜，判断不了左右差 | 正视 + 背视并排，差 1 px 都看得见 |
| 同缩放 | 两格各自"适配画面"，比例不可比 | 三格一条基线、一个缩放，可以直接比 |

所以本文的口径是：**武器出「主视 / 侧视（或俯视）/ 背视」，护甲出「正视 / 侧视 / 背视」**，
三格等宽等高、同一缩放、共用一条隐形基线。这条版式是硬约束，不通过就重出（§6）。
**版式是硬的，物体本身是软的** —— 这是 v1.1 最核心的一条。

---

## 1. 三视图版式硬规范

### 1.1 三种版式

| 版式 | 用于 | 三格内容 | 画布 | 一句话 |
|---|---|---|---|---|
| **A1 · 冷兵器** | 融核巨剑 / 酸蚀矛 / 压力锤 / 高压钻 / 梦眠月斧 | 左 **主视**（刃面或钻头正面全宽，尖端朝上、握把朝下）· 中 **侧视**（绕长轴转 90°，只看厚度与护手/锤头的横向进深）· 右 **背视**（主视的反面） | 1536×768 | 立着放，三根同高的杆子 |
| **A2 · 器械** | 星核炮 / 雷羽弩 / 硫火喷射器 / 云钩 / 便携式冷却器 | 左 **主视**（侧面轮廓，枪口或钩头朝右）· 中 **俯视**（从正上方看横向展开：弩臂、喇叭口、抓钩开口）· 右 **后视**（从枪托/柄尾看） | 1536×768 | 横着放，左尾右头 |
| **B · 穿戴** | 五套护甲 + 护目镜 | 左 **正视**（正对镜头）· 中 **侧视**（脸朝画面左，与需求案 §4 一致）· 右 **背视** | 1536×1024 | 站在一条地面上，三具同高的人台 |

> 版式 B 的"人台"是**无面部特征的哑光灰人台**（featureless mannequin）。不要画活人、不要画脸、
> 不要画手。这一条在旧提示词包里已经写死，这里继承 —— MOSS-Image 画人脸太强，不明确禁止就会给你一张立绘。

### 1.2 硬指标（三格）

| # | 指标 | 值 |
|---|---|---|
| 1 | 格数 | **正好三格**，不多不少（第四格会被读成"变体"） |
| 2 | 同缩放 | 三格**同一缩放**；三格主体高度接近（差 ≤3%），每格占格高约八成 |
| 3 | 基线 | 共用一条**隐形水平地面基线**，三格脚底/握把尾端落在同一条线上 |
| 4 | 投影 | **正交（orthographic）**、机位水平、无透视缩短、无仰俯角 |
| 5 | 间距 | 格间留白 ≈ 单格宽度的 5%，三格不许互相压边、不许重叠 |
| 6 | 背景 | 纯色浅灰 `#6C7078`，无渐变、无地面投影、无场景 |
| 7 | 光 | 主光左上 45°，柔和环境补光；三格**光照方向完全一致**（不然三格会比色） |
| 8 | 文字 | **全画面零文字**：无标题、无编号、无字母、无箭头、无尺寸线、无色卡、无边框、无水印 |
| 9 | 设计一致 | 三格是同一件物品，不许任何一格的零件、宝石、绑带数量不同 |
| 10 | 输出 | 纯灰底 PNG，不做排版美化 —— 建模时要能直接吸色 |

> **第 8 条为什么最容易被违反**：MOSS-Image 的招牌能力恰恰是**渲染文字**，它看到引号里的词就会当成"要印上去的字"。
> 所以本文所有提示词里**不出现引号包裹的内容**（§2.4 有专门的防坑说明）。

### 1.3 三格坐标表（Layout 工作流直接抄）

MOSS-Image 的 Layout 引导支持**给每个元素一个框**，框坐标是"以画布中心为原点的绝对像素"，
顺序 `[y_min, x_min, y_max, x_max]`（`bbox_format: yxyx`，`bbox_coord_space: abs_centralized`）。
下面两张表是按画布算好的，**三个框固定不动，只换每格的描述**。

**1536×768（A1 / A2 版式）** —— 画布范围 x −768…768、y −384…384：

| 格 | 位置 | bbox |
|---|---|---|
| 左 · 主视 | x −744…−264 | `[-352, -744, 352, -264]` |
| 中 · 侧视 / 俯视 | x −240…240 | `[-352, -240, 352, 240]` |
| 右 · 背视 / 后视 | x 264…744 | `[-352, 264, 352, 744]` |

**1536×1024（B 版式）** —— 画布范围 x −768…768、y −512…512：

| 格 | 位置 | bbox |
|---|---|---|
| 左 · 正视 | x −744…−264 | `[-480, -744, 480, -264]` |
| 中 · 侧视 | x −240…240 | `[-480, -240, 480, 240]` |
| 右 · 背视 | x 264…744 | `[-480, 264, 480, 744]` |

> 换算规则（自己改画布时用）：设画布 W×H，先把左上原点的像素坐标减掉 W/2、H/2，
> 得到中心原点坐标，再按 `[y_min, x_min, y_max, x_max]` 填。宽高都必须是 **16 的倍数**。

---

## 2. 提示词骨架（复制粘贴的边界）

### 2.1 中文单段版（主用）

MOSS-Image 吃**描述最终画面**的长句（约 4K token 上限），不吃"帮我画一个"这种指令。所以骨架是
"**先定版式 → 再定主体 → 再给气质 → 最后定配色与工艺**"，四段用**真实换行**隔开：

```text
{版式段：三视图设定稿 + 三格各是什么 + 同缩放 + 同基线 + 正交 + 背景 + 零文字}
主体：{这件东西是什么 + 三个必须能被认出来的结构 + 必画的小件}
气质：{沉重还是轻快、粗野还是精致、工业还是礼仪，以及哪一头更重}
配色纪律：{主色 hex + 辅助色 + 只在什么地方发光}
材质与风格：{硬表面 + 哑光 + 三阶明度 + 左上高光 + 2D 平涂赛璐璐 + 缩到四分之一仍能数结构}
```

**为什么不给数字**（v1.1 的改动）：

1. 模型对"占全长 62%""刃宽是柄宽三倍"这类**比例倍数**的理解是"把这句话写进画面"，实际输出会走向
   两种失败：要么画成一张带标注的示意图，要么把物体硬掰成那个比例、其它结构全丢；
2. 三视图的作用是**定结构、定材质、定配色**，尺寸在 Blockbench 里拉尺子比在图上量更准；
3. 真正需要"数得清"的是**可数的结构件**（三道裂纹、六组冠峰、两只压力表），不是毫米级比例 ——
   所以本文只保留"数得清"的约束，删掉了所有长度/宽度/百分比。

### 2.2 英文单段版（模型对中文结构不稳时用）

```text
A three-view design sheet of a {item}, three panels of equal width and height in one horizontal row:
left panel front view, middle panel side view, right panel back view, the same object in all three panels,
the same scale in all three, sharing one invisible ground baseline, orthographic projection, level camera,
no perspective foreshortening, flat neutral grey background #6C7078, even studio lighting with the key light
from the upper left, absolutely no text, numbers, letters, arrows, dimension lines, colour chips, watermarks or border.
Subject: {structure list}. Overall read: {heavy and top-weighted, thin and light, brutal, ceremonial}.
Colours: {main hex, secondary hex, and where the glow appears only}.
Materials: matte hard-surface industrial design, three-value cel shading, crisp edges, readable at quarter size.
```

中文段和英文段**不要混用在同一条提示词里**，模型会把语种切换当成风格切换。

### 2.3 Layout JSON 骨架（三格精确落位，推荐）

| 字段 | 填什么 |
|---|---|
| `summary.meta` | `["concept art", "turnaround sheet", "game asset"]` |
| `summary.canvas` | `"single"` |
| `summary.caption` | 总体描述：三格是什么、什么风格、什么背景 |
| `items[0..2]` | 每格一条：`label` 一律 `object`（**不要用 `character`**，会被当人物画）、`caption` 是该格的描述 |
| `bbox` | 抄 §1.3 的表 |
| `bbox_coord_space` / `bbox_format` | `abs_centralized` / `yxyx`（固定值） |

```json
{
  "summary": {
    "meta": ["concept art", "turnaround sheet", "game asset"],
    "canvas": "single",
    "caption": "A three-view design sheet on a flat neutral grey background, three panels side by side in one row with the same scale and one shared baseline, orthographic and level, no text anywhere. A colossal two-handed greatsword of black basalt split by glowing ember cracks, matte industrial hard-surface, three-value cel shading."
  },
  "items": [
    {"label": "object", "caption": "Front view: the flat of the blade faces the camera, tip up, grip down, guard spread horizontally.", "bbox": [-352, -744, 352, -264]},
    {"label": "object", "caption": "Side view: rotated ninety degrees, only the blade thickness, the guard sweep and the pommel depth are visible.", "bbox": [-352, -240, 352, 240]},
    {"label": "object", "caption": "Back view: the reverse face of the identical blade, the same three cracks seen from behind, the burnt tassel hangs on the opposite side.", "bbox": [-352, 264, 352, 744]}
  ],
  "bbox_coord_space": "abs_centralized",
  "bbox_format": "yxyx"
}
```

> **Layout 工作流有两件事必须手动确认**：① 在 ComfyUI 里把 `enable_prompt_enhancer` 关掉（开着会把框改写掉）；
> ② `character_boxes` 留空 —— 那是给"人物"用的，填了会把装备画成人。

### 2.4 三条防坑（比参数更重要）

1. **不要写引号**。`"正面"`、`"Front"` 这种带引号的词会被当成要印在图上的文字。要强调就写"正面视图"，不加引号。
2. **不要在一条提示词里既描述三格又要求一致**（如"三格完全一样"）。MOSS 会把它读成"要三份拷贝"，
   于是同一格出现三次。正确写法是**逐格写各自视角**，一致性靠 bbox + 同 seed 保证，不靠嘴说。
3. **不要留占位符**。`{主色}`、`<部位>` 这种没替换的尖括号会被当成排版符号，直接进画面。

---

## 3. MOSS-Image 参数与负向词

### 3.1 两种跑法，参数不同

| 设置 | 用哪套 | steps | cfg | sampler | shift | SLG | 尺寸 |
|---|---|---|---|---|---|---|---|
| **A. ComfyUI 模板默认**（快，先挑构图） | `MOSS-Image: Text to Image` / `Layout-Guided Text to Image` | 25 | 2.5 | `er_sde` | 5.0 | 开（22 层） | 1536×768 或 1536×1024（`ResolutionSelector`，默认 1 MP） |
| **B. 官方推荐**（定稿、细节多时） | 同上，改采样器 | **50** | **3.0**（3.0–6.0，长提示词 3.0 够） | `euler` | 5.0 | 开（22 层） | 同上；总像素落在 1–2 MP |

- **定稿换 B**：三视图里要"数清裂纹 / 看清炮膛 / 数出焊点"，25 步会糊。
- **批量挑构图**：`batch_size` 改 4，同一 seed 出 4 张挑一张，别一条提示词只跑一张。
- **不要把分辨率堆到 2 MP 以上**：模型在 4 MP 开始靠外推，三格的细件会重复而不是变细。
- **旧提示词包的 `896×1152 / steps 32 / cfg 6.5 / MJ --ar` 一律不适用**，那是 SDXL 和 MJ 的参数。

### 3.2 负向词（短，别堆）

MOSS-Image 官方只给了五个 tag（`nsfw, worst quality, bad anatomy, watermark, jpeg artifact`），并建议负面**保持简短**。
三视图真正需要额外压的只有"字"和"多出来的格子"，所以核心负面就九项，**每条都带**：

```text
nsfw, worst quality, bad anatomy, watermark, jpeg artifact, text, letters, numbers, arrows, extra views
```

卡片里的「负向追加」按需挑 **3–5 个**贴在后面，全部加起来不要超过 20 个 tag —— 三视图的崩坏主要靠
**正向写清楚**（"三格同一设计""正交""无文字"）来防，负面堆太长只会把零件细节一起压没。

> 旧提示词包里那串 40+ 项（`glossy plastic, neon glow haze, lens flare...`）是给 SDXL/MJ 的，
> MOSS-Image 对负面不敏感但**对过长负面敏感**。要禁止什么，优先写进正向
> （"哑光材质，只有左上缘一道窄高光"）而不是只写负向。

### 3.3 出图顺序（三视图的正确流水线）

1. **先出单件主视**（把三格改成"单个正面全文"），挑一张最像的 —— 这一步用 25 步足够；
2. **再用 Layout 骨架**出三格，`summary.caption` 抄第 1 步挑中那张的描述，seed **固定**；
3. 三格里哪一格崩了（最常见的：侧视图塌成正面、背视图长出新零件），**只改那一格的 caption**，其他两格一个字不动，重跑；
4. 定稿后按 3.1 的 B 套参数重跑一次 50 步，作为交付稿。

> **MOSS-Image 没有图生图输入**（模板里的 `ref_image` 只喂提示词增强器，不进扩散过程），
> 所以旧文档里"先出正面再 img2img 出侧面"的做法在这个模型上**不成立**。
> 同 seed + 同 bbox + 只改一格描述，是这个模型上最接近"保持一致"的手段。

### 3.4 星球化配色总表（v1.4 定案：高饱和主色）

**决定**：不再用"中性灰金属当主色 + 一点点亮色做点缀"（实测那套结果是 93% 灰色，看着像废土）。
改成 **每族一个高饱和主色相**，主色本身就是材料色 —— 一眼能分出这是哪条线的装备。

| 阵容 / 族 | 主色相 | 主色三阶（暗 / 中 / 亮） | 材料依据（要能追到真实染色） | 点缀（合计 ≤12%，且只做小面积） |
|---|---|---|---|---|
| 火星 · 熔核/星核 | 赤红 8–20° | `#6b1f12` / `#b0391c` / `#d95a2a` | 赤铁矿熔壳、回火赤铁、黑曜石 | 熔橙 `#ff7a2a`、白热 `#ffd9a0`、硫金 `#d8a838` |
| 金星 · 硫火系统（矛 / 锤 / 喷 / 背负罐） | 硫黄绿 70–95° | `#4a5a12` / `#9ab52e` / `#cfe04a` | 硫磺涂层、硫酸铜绿 | 酸绿 `#7dff4a`、火橙 `#ff9a3c` |
| 金星 · 雷羽弩 | 电青 195° | `#17414f` / `#2f7f96` / `#8fd8ff` | 静电囊、抛光钢冷光 | 电弧白 `#eaf6ff` |
| 金星 · 钨钢压力服 | 钛蓝 200° | `#1d4a63` / `#2f7aa0` / `#5fb8d8` | **阳极氧化钛**（真实的钛蓝） | 黄铜 `#d0a03a`、橙黄宝石 `#ffb648` |
| 金星 · 云系（云行者 / 云钩） | 云青 188° | `#16515e` / `#2f92a8` / `#6fd6e6` | 云帆膜染色、氧化铜绿 | 云白 `#d8f2ff`、亮青 `#67f5ff` |
| 金星 · 熔管重甲 | 熔渣紫 330° | `#33121f` / `#6a2340` / `#a03a5a` | **热变色钢的回火紫** | 硫黄 `#e8c83c`、熔橙 `#ff6a2a` |
| 金星 · 启明星 | 明金 42° | `#8a5a10` / `#d2a02c` / `#f2cc5c` | 金 | 黎明玫瑰 `#e0643f`、天青 `#67f5ff`、宝石 `#e83b6b` |
| 月球 · 梦眠 | 月青 195°（冷高明度） | `#2f4d5c` / `#7fb0c4` / `#cfeaf2` | 月华木染色、月银 | 月青 `#8fe0ff`、梦眠紫 `#6b5aa8` |
| 水星（提案） | 日冕橙 30° | `#7a2b18` / `#c85a2c` / `#ff8a3c` | 日冕/黑子 | `#ffd166` |

**四条纪律（改配色也要守）**：

1. **主色必须是材料色**，不是"荧光"。高饱和来自材料本身（钛阳极氧化、回火紫、铜绿、硫黄），不是发光；
2. **每族最多 2 个色相**（主色相 + 一个点缀相）。三色平摊依旧是红线；
3. **发光件（余烬/电弧/酸/星核/光环）面积不变**，只是它们现在落在有色的底上，对比更强；
4. **同族必须可并排**：一套甲四件、或同族武器摆一排时，主色要一致到"看不出是两次调的"。

> 一个显式例外：**火星便携式冷却器**属于火星线，主色仍是赤红，但它允许"冷雾白 + 仪表青"这一对冷色作为唯一冷色点缀 ——
> 不给它冷色，玩家看不出这是降温工具。

---

## 4. 逐件需求 + 直达提示词

> 每张卡：**版式**（§1.1）→ **三格要交代什么** → **体量与气质** → **配色纪律** → **必画 / 禁画** →
> **提示词**（整段复制，已含版式段与风格尾）→ **负向追加** → **三格 caption（Layout 用）** → **验收**。
> 结构来源沿用 [EQUIPMENT-ART-BRIEF.md](EQUIPMENT-ART-BRIEF.md) §4；**长度与宽度比例一律不进提示词**（v1.1），
> 只在「禁画」里挡住明显跑偏的体量。**配色以本文 §3.4 为准**（v1.4 起已覆盖需求案 §7A 的旧低饱和色表）。

### 4.0 先分清：哪些已经有 3D 模型

三视图对这两类东西的用途完全不同 —— 有模型的用来**校准与改比例**，没模型的就是**从零建模的唯一依据**。
判据是 `assets/northstar_planet_addon/models/item/*.json` 里有没有 `elements`（有 = 真 3D 几何）：

| 武器 | 3D 模型 | 实测包围盒（模型单位 / 格） | 三视图的用途 |
|---|---|---|---|
| 融核巨剑 | 48 元素 | 9.5 × **33.8** × 2.5 u（2.11 格） | 校准刃面宽度与厚度 |
| 星核炮 | 91 | **23.4** × 11.6 × 4.0 u（1.46 格） | 校准炮口口径与炮身关系 |
| 酸蚀矛 | 27 | 5.6 × **59.8** × 2.9 u（3.74 格） | 校准杆长与枪头占比 |
| 压力锤 | 50 | 11.1 × **17.9** × 5.1 u（1.12 格） | 校准锤头质量块与柄 |
| 雷羽弩 | 86 | 17.8 × 11.6 × **20.8** u（1.30 格） | 校准臂展与弩身 |
| 高压钻 | 45 | 4.5 × **34.0** × 6.2 u（2.12 格） | 校准钻杆与机体 |
| 硫火喷射器 · 云钩 · 梦眠月斧 · 便携式冷却器 · 沙尘暴护目镜 | 无（`item/handheld` 平面图标） | — | **三视图就是建模依据** |

> **需求案里的 u 值不要当尺子。** 它写的融核巨剑 26 u / 星核炮 34 u / 酸蚀矛 48 u / 压力锤 30.8 u /
> 雷羽弩 34 u，与上表实测比对，六件里五件差 20%–70%（只有高压钻的 34 u 对上了）。
> 那些数字是估的，**实测包围盒才是准的** —— 这也是本文提示词里不写长度的第二个理由。

### 4.0.1 两条硬规则（v1.3 加）

1. **模型里有的几何件，三视图不许省。** 省一件 = 建模时对不上，最后要么返工画图、要么改代码删件；
   想删先改 `*ArmorModel`（例如钨钢的毛领），改完再改图。
2. **模型里没有主壳的地方，主壳靠 64×32 贴图。** 钨钢 / 熔管 / 启明星的头盔壳与胸甲、云行者的胸/腿/靴壳
   都不是几何 —— 三视图必须把这些画成"贴图件"，否则看上去像一副没穿衣服的装饰架。

> 五套护甲的"几何 / 贴图"分界、以及三个 `PartPose` 叠错导致的悬空件（v1.5 已全部修好、并编译验证），
> 全部记在 **§8 审计记录**。

> **平面图标不能当真实比例读。** 16×16 的构图是把零件挤在一格里凑满像素 ——
> 硫火喷射器就是因为图标里"罐在左、枪管在右、横向 14 px"被误解成"短器械"，
> 而它实际是 4.5 格锥形喷射的长杆喷火器。看图标只能读**有哪些件**，不能读**谁有多长**。

---

### 4.1 火星线 · 熔炉与战神

#### 4.1.1 `molten_core_sword` · 融核巨剑 〔EPIC · 伤害 12〕

**版式** A1（主视 / 侧视 / 背视）· 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 刃面全宽、分叉裂纹、刃根熔核、护手两端不对称（一端四芒星 / 一端凹槽） |
| 侧视（中） | 刃的厚度（薄板）、护手向两侧的进深、配重球与两条流苏的下垂方向 |
| 背视（右） | 同一片刃的反面：裂纹从背面看是**同几道**，血槽余烬线偏到另一侧，流苏在相反一边 |

- **体量与气质**：宽厚的双手巨剑，**刃身明显长于柄**，护手横向外扩压住重心 —— 读起来是"沉"，不是"快"
- **配色纪律**：**赤红三阶为主**（`#6b1f12` / `#b0391c` / `#d95a2a`，熔壳与赤铁）· 黑曜石只做血槽与暗部 · 熔橙与白热**只在裂纹与血槽**、硫金只做箍与包边，合计 ≤12%
- **必画**：可数的分叉裂纹（缝里透余烬）；血槽里一条**断续**余烬线（不许连成整条）；护手一端四芒星 + 另一端一道凹槽；握柄数道缠绳（靠护手一端更密）；配重球 + 两条**烧焦毛边**流苏
- **禁画**：整条刃口发光 · 左右对称的双面装饰 · 卡通火焰轮廓 · 发光宝珠 · 剑柄变细杆
- **动效对位**：右键的火弧是**从玩家前方按扇形打出**（`MoltenCoreSwordItem` 的 `SLASH_RADIUS = 8.0`，粒子起点是玩家眼睛，不是剑尖）→ **刃身不需要做"喷口/开口"结构**，裂纹只是材质语言，别把它画成会喷火的管道

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为正视图，中格为侧视图，右格为后视图，三格是同一件武器的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一把宽厚的双手巨剑，刃身是一整块黑色玄武岩，几道裂纹从刃身中部向刃口分叉、缝里透出橙色余烬；刃根嵌着一颗熔核，血槽里一条断续的余烬线略微偏在一侧；护手厚重且左右不对称，一端镂空一颗四芒星、另一端只有一道凹槽；握柄缠绳、靠近护手一端更密，尾部配重球下垂两条烧焦毛边的流苏。
气质：沉重粗野，刃身明显比柄部长，护手横向外扩，重心靠前，读起来像砸下去的东西而不是快剑。
配色纪律：赤红的熔壳是三阶主色，黑曜石只做血槽与暗部，硫金只出现在箍与包边上，余烬橙与白热只出现在裂纹和血槽里，刃的其余部分哑光、不整体发亮。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数清裂纹与流苏。
```

**负向追加**：`pure energy blade, symmetric guard, glowing sword edge, cartoon flame, magic rune, floating gem, elegant silver blade`

**三格 caption（Layout 用）**
- 主视 `Front view: the flat of the blade faces the camera, tip up, grip down, ember cracks fork toward the edge, guard spread horizontally.`
- 侧视 `Side view: rotated ninety degrees, only the blade thickness, the guard sweep depth and the two tassels hanging down are visible.`
- 背视 `Back view: the reverse face of the identical blade, the same cracks seen from behind, the ember line in the fuller sits on the opposite side.`

**验收**：① 三格裂纹根数一致；② 侧视看得到"薄"；③ 背视与主视不是镜像（流苏在反侧）；④ 刃面没有大面积发光。

---

#### 4.1.2 `starcore_cannon` · 星核炮 〔EPIC · 伤害 20〕

**版式** A2（主视 / 俯视 / 后视）· 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 炮身前粗后细、炮口可见同心膛线（最内圈最亮）、中段宽铜箍、侧面星核观察窗、尾部压力罐 + 两根软管、炮口下方横向格栅 |
| 俯视（中） | 炮口的圆、观察窗的凸出、两根软管往哪一侧绕、握把偏在哪一边 |
| 后视（右） | 枪托端面、压力罐的圆、扳机护圈的内轮廓 |

- **体量与气质**：手持重炮 —— **前段明显粗过后段**，一眼读出"炮"而不是"法杖"；粗野、重、不灵巧
- **配色纪律**：**赤红三阶为主**（同火星族：`#6b1f12` / `#b0391c` / `#d95a2a`）· 火星钢只做机械件与内膛 · 星核橙与白热**只在观察窗内部与炮膛最内圈**、硫金只做箍与边框
- **必画**：可见的炮膛同心环（由外向内逐级变亮）；圆形观察窗（黄铜框 + 玻璃 + 内部星核）；尾部压力罐与两根**带肋纹**软管；炮口下方横向格栅；扳机护圈 + 握把缠绳
- **禁画**：法杖细杆 · 科幻能量纹 · 整根发光 · 整支变成榴弹发射器的短管造型
- **为什么不做长管**：`AIM_RANGE = 48.0` 是**瞄点距离**（用 `player.pick` 取 48 格内的方块当轰炸落点），不是弹丸飞行距离，长管没有机制依据；现有模型实测包围盒 23.4 × 11.6 × 4.0 u（约 1.46 格），是一只**宽短的重迫击炮**。所以识别点是**大口径炮口 + 星核观察窗**，不是管长

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为主视图（侧面轮廓，炮口朝右），中格为俯视图，右格为后视图，三格是同一件器械的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一门手持重型迫击炮，炮身前粗后细，炮口内壁露出同心膛线、由外向内逐级变亮；中段一道宽黄铜箍；炮身侧面一颗圆形观察窗，黄铜边框里是玻璃与内部一颗星核；尾部斜挂一只压力罐，两根带肋纹的软管绕回炮身；炮口下方一排横向格栅散热窗；下方扳机护圈与缠了绳的握把。
气质：重型、粗壮、端着沉的工程器械，前段体量明显大于后段，读起来像炮而不是法杖。
配色纪律：赤红的熔壳炮身是三阶主色，火星钢只出现在机械件与内膛，硫金只做箍、边框与接头，星核橙与白热只出现在观察窗内部与炮膛最内圈，炮身其余部分哑光不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能读出炮口与炮尾。
```

**负向追加**：`staff, wand, thin rod, sci-fi laser rifle, energy cannon, glowing whole barrel, rocket launcher, toy proportions`

**三格 caption（Layout 用）**
- 主视 `Side silhouette of a heavy handheld mortar cannon, muzzle to the right, concentric rifling rings inside the bore, brass band mid-barrel, round star-core window on the side, rear pressure tank with two ribbed hoses.`
- 俯视 `Top view: the round muzzle, the window bulge on one flank, the two hoses looping along one side only.`
- 后视 `Rear view: the stock end face, the round pressure tank, the inner outline of the trigger guard.`

**验收**：① 一眼分清炮口/炮尾；② 膛线层次可数；③ 俯视图能看出软管只走一侧；④ 无科幻能量线。

---

#### 4.1.3 熔核套 `molten_core_{helmet,chestplate,leggings,boots}` 〔EPIC · 护甲 5/12/9/5 · 韧性 4.5〕

**版式** B（正视 / 侧视 / 背视）· 画布 1536×1024 · **一套四件画在同一张三视图上**（人台穿全套）

| 格 | 必须交代 |
|---|---|
| 正视（左） | 冠的六组峰（前五组 + 脑后一组）、**眉脊—下颌之间的一条横向眼窗**、颊甲、领甲、胸前环 + 发光核、每肩三根上指短刺 + 卷边、三道腰垂、膝甲、靴头护片 |
| 侧视（中） | 冠的进深与脑后那组峰、肩甲卷边的厚度、腰封与皮腰带、锁链的垂坠、护胫与靴的层次 |
| 背视（右） | 脑后冠峰、背板、八节锁链（每侧四节）、腰垂背片、腰带扣在后腰的结构 |

- **体量与气质**：**高瘦剪影**（肩线高、腰线收），从熔岩里捞出来的板甲 —— 厚重、灼热、不修边幅
- **配色纪律**：**赤红三阶为主**（甲面 `#6b1f12` / `#b0391c` / 亮边 `#d95a2a`）· 黑曜石只做暗部与缝 · 硫金只做包边与腰扣 · 余烬橙只在眼窗、熔核与靴底，宝石极小
- **必画（`MoltenCoreArmorModel` 实为 63 件：18 片主体甲壳 + 45 件装饰）**：
  - **主体甲壳（有真几何，不是贴图）**：胸甲 10×10×7 把躯干整圈包住、背板、盔顶 + 两侧壁 + 后板、大腿 + 胫、靴底盘 + 靴头、上臂 + 护腕；
  - **冠**：11 件堆成 **6 组峰** —— 前方/两侧 5 组（中央最高，比头顶再高出一截）+ 脑后 1 组；
  - **面甲**：只有眉脊与下颌两条横带，**中间是一整条横向开口**（眼窗）；"两条窄眼缝"要画在这条开口**里面**，不是独立的两条几何；
  - **肩**：每侧 **3 根朝上的短刺 + 一道下沿卷边**（刺在模型里是等高方柱，**尖端靠贴图收**）；
  - **胸心**：硫金环 + 内部发光核两层；**颈口领甲**；腰：皮腰带 + 方扣 + 两条斜带 + 三道腰垂；**锁链每侧四节**
- **禁画**：披风 / 光翼 / 背鳍（**模型里没有任何翼或披风件**，画了就是逼模型加件）· 圆头盔 · 可爱化短腿大头 · 整块甲面发光 · 把三根肩刺画成圆锥（它们是方柱，尖在贴图里）
- **模型实况**：它是五套里唯一"厚甲" —— 18 片甲壳把躯干与四肢都包住，其余 45 件是冠、刺、链、腰垂、包边；贴图是 `molten_core_armor.png`（128×256，已有实际内容）
- **已知代码缺陷（验收前要知道）**：11 件冠与眉条被 `showChest` 门控 → **只戴头盔时整顶冠不显示**；肩刺左右各有 1 根偏心约 1 u、中央冠峰偏心 0.5 u、腰带跨 −5…6 不居中（这些是模型侧要修的，三视图按"对称"画、验收时以模型为准）

```text
一张 Minecraft 模组护甲的三视图设定稿，画在三具无面部特征的哑光灰人台上，
横向三格等距并排：左格为正视图，中格为侧视图（脸朝画面左），右格为背视图，三格是同一套护甲的同一设计，同一缩放，共用一条隐形水平基线，脚底落在同一条线上，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套从熔岩里捞出来的重型板甲，头盔顶上是六组峰状的冠、中央那组最高、脑后还有一组，面甲只有眉脊与下颌两条横带、中间一整条横向眼窗、窗里画成两道窄缝只透一点暗光；头两侧有颊甲，颈口围一圈领甲；胸口是一圈硫金环、环里嵌着发光的熔核；每侧肩甲外缘并排三根朝上的短刺、下沿一道卷边；腰上一条皮腰带配方形硫金扣与两条斜带，下面挂三道腰垂；每侧四节锁链从胸口垂下；手臂与腿各有护臂、护胫、膝甲与靴头护片，靴底前掌一块赤热橙红；甲片边缘是硫金包边，表面有铸造痕与崩口。
气质：高瘦而厚重，肩线抬高、腰线收紧，整套压在身上而不是贴在上面；表面粗野、有使用痕迹；没有任何披风或翅膀。
配色纪律：赤红的甲面是三阶主色，黑曜石只做暗部与缝隙，硫金只出现在包边与腰带扣，余烬橙只在眼窗、胸前熔核与靴底，宝石极小、不抢视觉，亮部不整片发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数出五个冠尖与两条锁链。
```

**负向追加**：`cape, cloth cloak, glowing wings, back fins, twin fin pauldrons, cute chibi proportions, round helmet, symmetric halo, floating armor pieces, visible face, thin legs`

**三格 caption（Layout 用）**
- 正视 `Front view of a full armor set on a featureless matte grey mannequin: six-peak crown helmet (five across the front, one behind) with a brow ridge and a chin guard and one open eye window between them holding two narrow slits, cheek plates, collar plate, a brass ring in the chest with a glowing core inside, three short upward spikes plus a curled lip along each pauldron, three hanging tassets, knee guards, hot orange boot soles.`
- 侧视 `Side view, facing left: the depth of the crown with its rear peak, the thickness of the curled pauldron lip, the waist belt and tassets, the four-link chains hanging down, the layers of greave and boot.`
- 背视 `Back view: the rear crown peak, the back plate, the eight chain links running down, the rear tasset, the belt buckle closing at the lower back.`

**验收**：① 冠是 6 组峰（前 5 + 后 1）；② 每肩三根刺 + 卷边，刺是方柱、尖端靠贴图；③ 背视图里锁链每侧四节；④ 全套没有任何披风或翼；⑤ 眼窗里是"两道缝"，不是两块独立几何。

---

### 4.2 金星线 · 六把武器

#### 4.2.1 `acidic_spear` · 酸蚀矛 〔UNCOMMON · 伤害 9 / 攻速 1.4〕

**版式** A1 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 叶形枪头 + 两条开槽（槽内两段不连续酸液）、枪头根部的蚀孔、两道铜箍、握柄缠绳与一处油污、尾端配重球 + 分叉酸绿流苏 |
| 侧视（中） | 枪头的薄、开槽的通透、箍的进深 |
| 背视（右） | 枪头反面（开槽从背面是两道透光缝）、蚀孔集中在根部与箍下 |

- **体量与气质**：**长杆为主、枪头只占很小一截**的工业长枪；冷、细、有积液与蚀痕，不发光不圣洁
- **配色纪律**：**硫黄绿三阶为主**（`#4a5a12` / `#9ab52e` / `#cfe04a`，硫磺涂层与铜绿）· 钨钢只做枪头芯与杆芯（压到三成以内） · 酸绿**只在枪头开槽与流苏**
- **必画**：槽内**两段**不连续酸液（不是一条直线）；根部的蚀孔；间距不等的两道箍；握柄油污；分叉流苏
- **禁画**：整根发绿光 · 圣枪式镜面反光 · 光滑对称的装饰箍
- **机制对位**：`AcidicSpearItem` 继承 `SwordItem` 但用 `UseAnim.SPEAR` 握姿、右键蓄力后 `releaseUsing` 真的**把矛整支掷出去**（`ThrownAcidSpear`，`THROW_SPEED = 2.4`）→ 必须画成长矛（实测模型 59.8 u ≈ 3.74 格），重心与握把位置要读得出"能扔"，不能按长剑画

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为正视图，中格为侧视图，右格为后视图，三格是同一件武器的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一支钨钢长枪，枪头是叶形，中间两条细开槽里各有一段不连续的酸液，枪头根部沿受力方向有几个蚀孔；杆身中段两道黄铜箍、间距一宽一窄；握柄区缠绳，绳间有一处油污；尾端一颗配重球，垂一条分叉的酸绿色短流苏。
气质：又长又细的工业长杆，枪头只是杆顶的一小截；冷、克制、有积液与蚀痕，没有圣器感。
配色纪律：硫黄绿的三阶包覆是主色（涂层与铜绿），钨钢只出现在枪头芯与杆芯、面积压到三成以内，酸绿只出现在枪头开槽与流苏上，枪杆不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能看出一宽一窄两道箍。
```

**负向追加**：`glowing whole shaft, holy lance, mirrored silver spear, magic runes, halo, symmetric ornaments`

**三格 caption（Layout 用）**
- 主视 `Front view of a tungsten spear, leaf-shaped head with two grooves each holding one separate green acid segment, etch pits at the head root, two brass bands at unequal spacing, cord wraps on the grip, forked acid-green tassel at the butt.`
- 侧视 `Side view: the blade is thin, the grooves read as through-slots, the bands show their depth.`
- 背视 `Back view: the reverse of the head where the two grooves appear as two light slots, etch pits concentrated under the root and below the bands.`

**验收**：① 槽里是两段酸液；② 两道箍间距明显不等；③ 侧视看得到开槽通透；④ 枪杆不发光。

---

#### 4.2.2 `pressure_hammer` · 压力锤 〔RARE · 伤害 13 / 攻速 0.75〕

**版式** A1 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 锤头两侧各一个圆形压力表（**指针角度不同**）、锤面六角凹坑与铆钉、加强肋与泄压阀、柄部缠绳 + 尾端粗箍 + 防脱绳、锤头一侧旧裂纹与焊补 |
| 侧视（中） | 锤头横向的进深、两个表分别在哪个面、锤面朝下还是朝前 |
| 背视（右） | 另一侧压力表、焊补痕的另一半、加强肋背面 |

- **体量与气质**：**锤头大、柄短粗**，头重柄轻；工业、被砸过、有旧伤与焊补
- **配色纪律**：**硫黄绿三阶为主**（`#4a5a12` / `#9ab52e` / `#cfe04a`，压力容器的硫黄漆）· 钢只做锤面与棱 · 仪表青只做表盘 · 黄铜只做泄压帽
- **必画**：两只指针角度不同的压力表；锤面六角凹坑 + 铆钉；三角加强肋 + 小泄压帽；柄部缠绳 + 尾端粗箍 + 防脱绳；一处旧裂纹与焊补（不抢主视觉）
- **禁画**：幻想巨锤（超大锤面/尖刺）· 发光锤面 · 木柄

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为正视图，中格为侧视图，右格为后视图，三格是同一件武器的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一柄用高压容器做锤头的战锤，锤头两侧各嵌一只圆形压力表、两只表针指向不同角度，锤面正中一个六角凹坑、四周一圈铆钉；锤头与短粗锤柄的连接处有三角加强肋和一只小黄铜泄压帽；锤头一侧有一道旧裂纹与焊补痕迹；锤柄缠绳，尾端一道粗箍并挂一根防脱绳。
气质：头重柄短，锤头的体量压过手柄；工业、被砸过，读起来是工具而不是礼器。
配色纪律：硫黄绿的压力容器漆是三阶主色，钢只出现在锤面与棱上提亮，仪表青只出现在表盘，黄铜只做泄压帽，锤面不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能看出两只表与短粗柄。
```

**负向追加**：`fantasy giant hammer, spiked maul, glowing hammer face, wooden handle, magic rune, steam burst`

**三格 caption（Layout 用）**
- 主视 `Front view of a war hammer whose head is a pressure vessel: one round gauge on each flank with needles at different angles, hexagonal recess and rivets on the striking face, triangular gussets and a small brass relief cap at the neck, cord wraps and a wrist strap.`
- 侧视 `Side view: the depth of the head, one gauge on the near face, the striking face pointing down-forward.`
- 背视 `Back view: the gauge on the far flank, the weld patch continuing, the gussets seen from behind.`

**验收**：① 两只表指针角度不同；② 锤头体积明显重于柄；③ 焊补不抢主视觉。

---

#### 4.2.3 `thunder_crossbow` · 雷羽弩 〔RARE · 伤害 9 / 蓄力 1.2s / 连锁 3〕

**版式** A2（主视 / 俯视 / 后视）· 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 两段式弩臂 + 臂尖雷羽状薄刃、弦上断续电弧、弦槽与上膛弩矢（箭头 + 双尾羽）、侧面充能窗、瞄具 + 扳机护圈 |
| 俯视（中） | 弩臂展开宽度、托肩的偏侧、瞄具在中轴 |
| 后视（右） | 托肩端面、充能窗在侧面的位置、弦的走线 |

- **体量与气质**：**横向展开的弩臂是主体量**，弩身偏短；精密、带电、但不发整片蓝光
- **配色纪律**：**电青三阶为主**（`#17414f` / `#2f7f96` / `#8fd8ff`，静电囊与冷光钢）· 深石墨只做弩身暗面 · 电弧白**只在线与窗**
- **必画**：两段式臂、臂尖雷羽状薄刃（不是羽毛笔）；弦上**不连续**电弧；可见的弩矢（箭头 + 双尾羽）；充能窗（有刻度）；瞄具 + 扳机护圈 + 缠绳
- **禁画**：整把发蓝光 · 卡通闪电贴纸 · 羽毛笔式羽毛 · 枪托式长枪身
- **弹丸说明**：`ThunderCrossbowItem` 继承的是 `Item` 而不是 `CrossbowItem`，射击走 `player.pick(24)` **纯射线**、**没有箭矢实体** —— 弦槽里画**一支**待发弩矢就够（造型需要），不要画箭袋、掉落的箭或尾羽拖尾；真正交代"发射"的是弦上那几段电弧

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为主视图（侧面轮廓，弩口朝右），中格为俯视图，右格为后视图，三格是同一件器械的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一把以雷羽作弓臂的弩，弩臂分两段、臂尖各装几片薄刃状的雷羽；弦上浮着断续的电弧，没有连成一条；弩身中段有弦槽和一支上膛的弩矢，能看到箭头与双尾羽；侧面一扇带刻度的充能窗，顶部一段瞄具，下方扳机护圈，托肩缠绳。
气质：横向展开的弩臂是最大体量，弩身相对短；精密、带电、机械感强，但没有整片蓝光。
配色纪律：电青的三个明度阶是主色（静电囊与冷光钢），深石墨只做弩身暗面，电弧白只出现在弦与充能窗附近，弩身本身不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能看出一段式臂尖与充能窗。
```

**负向追加**：`glowing whole bow, cartoon lightning bolt sticker, feather quill, long rifle body, magic bow, energy arrow`

**三格 caption（Layout 用）**
- 主视 `Side view of a crossbow with thunder-feather limbs, muzzle to the right, two-segment limbs tipped with blade-like feathers, separate short arcs on the string, a loaded bolt with arrowhead and two fletchings in the groove, a ticked charge window on the flank, sight and trigger guard.`
- 俯视 `Top view: the full span of the two limbs, the stock offset to one side, the sight on the centre line.`
- 后视 `Rear view: the stock end face, the charge window on the flank, the string running straight across.`

**验收**：① 弩臂能看出两段；② 电弧是不连续的几段；③ 充能窗有刻度。

---

#### 4.2.4 `sulfur_flamethrower` · 硫火喷射器 〔RARE · 6 伤/秒 · 4.5 格锥形 · 点燃 3 秒 · 600 mB ≈ 6 秒〕

**版式** A2 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | **长喷管**横贯画面、管身多道散热环、喇叭口多段收口 + 喷口引火嘴、前段下方垂一个**前握把**、后段枪身 + 手枪握把 + 扳机护圈、后下方硫黄燃料罐（带背带）+ 两根软管绕到枪身、喷口外的**点状**火苗 |
| 俯视（中） | 喷管与罐的关系（罐偏在后下/侧挂）、两根软管走哪一侧、前握把的转折方向 |
| 后视（右） | 罐底阀与背带扣、枪身后端面、软管接口 |

- **体量与气质**：**长杆火器** —— 喷管明显长过其余部分，燃料罐压在后下方，双手一前一后端持；笨重、工业、有烟熏与油污，绝不是短粗火铳
- **配色纪律**：**硫黄绿三阶为主**（硫火系统的家族色：`#4a5a12` / `#9ab52e` / `#cfe04a`）· 钢灰只做喷管与握把 · 火橙少量 · 硫焰芯绿**只做火苗内核**
- **必画**：长喷管 + 多道散热环；喇叭口多段收口 + 喷口引火嘴（常明小火）；前握把；罐体液位带 + 背带扣；两根软管；**点状不连续**火苗
- **禁画**：短粗火铳 / 霰弹枪式短管 · 罐体兼作枪身（罐必须在后段或侧背）· 整片火焰糊住枪身 · 科幻能量罐
- **数据依据**：`SulfurFlamethrowerItem` 里 `RANGE = 4.5`（4.5 格锥形喷射）、每 4 tick 烧 5 mB（≈100 mB/s）、命中点燃 `3.0F` 秒 —— 需求案写的"点燃 8s"与代码不符，**以代码为准**
- **燃料在背上，不在枪上（关键）**：喷枪自己**不存燃料**，`use()` / `onUseTick()` 全部读 `SulfurBackpackItem.fuelOf(player)` —— 燃料来自**穿在胸甲槽的 `sulfur_backpack`（2000 mB）**，没穿罐子直接喷不了。所以喷枪本体只有：长喷管 + 前握把 + 手枪握把 + 扳机护圈 + **接到背后的软管接口**；罐、阀、背带、软管全部属于 `sulfur_backpack`（见 §4.6 B3）
- **现状**：`models/item/sulfur_flamethrower.json` 是 `minecraft:item/handheld` 的**平面图标，还没有 3D 模型** —— 这张三视图就是建模依据，比例按真实喷火器来（长喷管 + 背部供弹），别照 16×16 图标的横排构图去理解
- **尺度对位**：4.5 格 = 4.5 米，正好是真实喷火器的有效射程 —— 所以"长喷管"不是过度设计，而是它本来的形态；反过来，短喷管才和它的手持方式对不上
- **燃料表现**：这个类**没有** `isBarVisible` / `getBarWidth` 覆写，物品栏**不显示燃料条** → 燃料读数只在**背负罐**上（罐身液位带 + tooltip）；喷枪本体不需要画液位窗，只需要画一根软管接口

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为主视图（侧面轮廓，喷口朝右），中格为俯视图，右格为后视图，三格是同一件器械的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一支长杆式硫火喷射器，前段是一根很长的喷管、管身排着多道散热环，前端是分三段收口的喇叭口、喇叭口根部一小簇常明引火；前段下方垂一个前握把，后段是一段较短的枪身、手枪握把与扳机护圈；枪身后端只有一个软管接口，不挂燃料罐，罐子在穿戴者背上（另见背负罐）；喷口外只有几团点状不连续的火苗。
气质：长杆火器，喷管的长度明显压过其余部分，双手一前一后端持；身上背着一只双罐，枪与罐之间靠软管连着；笨重、工业、有油污与烟熏，读起来像清理管道用的喷火器，不是短粗火铳。
配色纪律：硫黄绿的三阶是主色（喷管外壳的硫火家族标记），钢灰只做喷管与握把，软管接口一处黄铜，火焰橙只出现在喷口外，硫焰芯的绿只做火苗内核一小点。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能分出长喷管、前握把与火苗三段。
```

**负向追加**：`short sawn-off barrel, shotgun, pistol-length barrel, tank mounted on the gun, flame covering the whole gun, fire cloud, sci-fi energy canister`

**三格 caption（Layout 用）**
- 主视 `Side view of a long-barrelled sulfur flamethrower, nozzle to the right: a long tube with several cooling rings, a three-stage flared nozzle with a small pilot flame at its root, a foregrip hanging under the front section, a short rear body with pistol grip and trigger guard and a single hose socket at its end — no tank attached to the gun — a few separate dots of flame outside the nozzle.`
- 俯视 `Top view: the long tube on the centre line, the foregrip angle, the hose socket at the rear end.`
- 后视 `Rear view: the hose socket face-on, the rear end of the body, the trigger guard outline.`

**验收**：① 喷管明显长过枪身其余部分；② 前握把可见（"双手端持"的依据）；③ **枪上没有罐**，只有一处软管接口；④ 火苗是点状、不遮结构。

---

#### 4.2.5 `pressure_drill` · 高压钻 〔RARE · 挖掘 10 · 3×3〕

**版式** A1 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 螺旋排屑槽钻头 + 收锥钻尖 + 钻头环、侧面圆形压力表与朝后的气喉接口、机体箍 + 横条散热窗、握把缠绳 + 扳机 + 托底、一圈螺栓其中一颗松动 |
| 侧视（中） | 钻头螺旋的进深、气喉从哪一侧出、机体厚度 |
| 背视（右） | 气喉接口正面、机体背面散热窗、握把背弧 |

- **体量与气质**：**钻头长、机体粗、后段短握把**的气动工具；重、吵、油污感的工程器械
- **配色纪律**：**硫黄绿三阶为主**（黄绿机身，同硫火系统）· 钢只做钻头与机体硬边 · 锈色做沟槽与缝隙 · 仪表青只有表盘一点
- **必画**：可数的螺旋排屑槽 + 收锥钻尖；压力表 + 气喉接口；机体箍与横条散热窗；握把缠绳 + 扳机；一颗明显松动的螺栓
- **禁画**：钻头过短（读成锤子）· 整体发光 · 科幻等离子钻

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为正视图，中格为侧视图，右格为后视图，三格是同一件武器的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一把气动钻机，前段是带螺旋排屑槽的钻头、钻尖收锥、根部几道钻头环；中段机体最粗，侧面一只圆形压力表与一个朝后的气喉接口，机体上有几道箍与横条散热窗；后段手枪握把缠绳，带扳机与托底；机体上的一圈螺栓里有一颗明显松动。
气质：钻头很长、机体很粗、后段握把短，读起来是重型气动工具；有油污与锈迹，不是精密仪器。
配色纪律：黄绿的机身是三阶主色，钢只出现在钻头与机体硬边上提亮，锈色进排屑槽与缝隙，黄铜只做箍，仪表青只有表盘一点亮色。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数出螺旋段数。
```

**负向追加**：`short drill bit, hammer head, glowing plasma drill, laser cutter, magic drill, oversized gem`

**三格 caption（Layout 用）**
- 主视 `Front view of a pneumatic drill: a helical bit with a tapered tip and a few rings, the widest body in the middle with one round gauge and a rear air-hose port, hoops and louver vents, a pistol grip with cord wraps, one bolt visibly loose.`
- 侧视 `Side view: the depth of the helix, the hose port leaving from one flank, the body thickness.`
- 背视 `Back view: the hose port face-on, the rear louvers, the curve of the grip.`

**验收**：① 螺旋段数可数；② 表与气喉在视觉上连成一条气路；③ 钻头明显比机体长。

---

#### 4.2.6 `cloud_hook` · 云钩 〔UNCOMMON · 伤害 2 / 24 格〕

**版式** A2 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | J 形钩头、钩尖内弯带倒刺、钩背蒙半透明云帆膜、**短柄** + 一道铜箍、柄尾**缠满的绳圈**（第二体量） |
| 俯视（中） | 钩口的宽度与开口方向、膜的薄、绳圈的外径 |
| 后视（右） | 钩背膜的外表面、绳圈的绕向与绳头 |

- **体量与气质**：**钩头 + 短柄 + 一大圈绳**的抓钩；绳圈是仅次于钩头的第二块体量；轻、薄、是要扔出去挂住东西的器械，不是假肢也不是长杆
- **配色纪律**：**云青三阶为主**（`#16515e` / `#2f92a8` / `#6fd6e6`，与云行者同族）· 轻钢只做钩与短柄 · 云白只做膜缘高光
- **必画**：内弯倒刺；钩背半透明膜（膜缘比膜亮一阶）；短柄 + 一道铜箍；**缠好的绳圈 + 一截自然垂下的绳头**
- **禁画**：海盗铁钩（假肢感）· 长杆/长矛式柄 · 拖到地上的长绳 · 绳梯 · 发光钩体
- **为什么是短柄 + 绳圈**：`CloudHookItem` 的 `RANGE = 24.0`，右键用 `player.pick(24)` 取命中点，而且**能把玩家自己拽过去** —— 24 格是"绳能放出去的长度"，靠的是绳不是柄；柄做长了既没有依据，也和 24 格的手感对不上

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为主视图（侧面轮廓，钩头朝右上），中格为俯视图，右格为后视图，三格是同一件器械的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一支用云帆膜与轻钢做成的抓钩，钩头是 J 形、钩尖向内弯并带一枚短倒刺，钩背蒙着一层半透明云帆膜、膜缘比钩体亮一阶；钩柄很短、中间一道铜箍，柄尾盘着一大圈缠好的绳、留一截绳头自然垂下。
气质：钩头小、柄短、绳圈大，三块体量依次递减；整体轻、薄，读起来是要扔出去挂住东西的抓钩，不是假肢也不是长杆。
配色纪律：云青的三个明度阶是主色（膜与涂层），轻钢只出现在钩与短柄上，云白只出现在膜缘的高光处，钩体不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能读出钩与柄。
```

**负向追加**：`pirate hook hand, prosthetic hook, glowing hook, rope ladder, thin wire hook, anchor`

**三格 caption（Layout 用）**
- 主视 `Side view of a grappling hook made of light steel and translucent cloud sail membrane, J-shaped head at the upper right, barb on the inner tip, membrane on the hook back, a very short shaft with one brass band, and a large coil of rope wound at the butt with one loose end hanging down.`
- 俯视 `Top view: the width of the hook opening and its direction, the membrane reading as a thin sheet, the outer diameter of the rope coil.`
- 后视 `Rear view: the outer face of the membrane on the hook back, the winding of the rope coil and its loose end.`

**验收**：① 一眼读成钩 + 短柄 + 绳圈；② 倒刺可见；③ 膜的透光边可辨；④ 柄没长成杆子、绳没拖到地上。

---

### 4.3 金星线 · 三套常规护甲

#### 4.3.1 钨钢压力服 `tungsten` 〔T2 · 护甲 4/8/6/3 · 韧性 2.0 · 耐压 100 atm〕

**版式** B · 画布 1536×1024

| 格 | 必须交代 |
|---|---|
| 正视（左） | 头顶**向后掠的一束羽饰**（带一道束带）、**左右两只向上外张的角**、宽肩甲、两颗间距不等的铆钉、颈口一圈**毛领**（带上翻毛尖）、双线包边、胸口铭牌划痕 |
| 侧视（中） | 羽饰的后掠角度与长度、角与毛领的前后层次、肩甲外扩的厚度、护胫的层次、肘膝铰接缝 |
| 背视（右） | 羽饰后段、**后脑一只短角**、毛领背面一圈、肩甲背面、背部双线包边 |

- **体量与气质**：**宽肩 + 带角带羽**的硬壳压力服 —— 比其它套更"宽"，剪影顶部还有明显的角与羽，不是圆头；封闭、工程师味
- **配色纪律**：**钛蓝三阶为主**（`#1d4a63` / `#2f7aa0` / `#5fb8d8`，阳极氧化钛）· 暗钢只做内衬与关节 · 黄铜与宝石合计 ≤8%
- **必画（与 `TungstenArmorModel` 的 13 个部件一一对应）**：**后掠羽饰 + 束带**；**左右两只角 + 后脑一只短角**；**一圈毛领 + 上翻的毛尖**；两片外扩肩甲；两颗间距不等的铆钉；两条护胫。**贴图层还要画**：偏方盔形、盔前压力表、胸口铭牌划痕、后颈波纹管、每片甲缝的双线包边、肘膝铰接缝
- **禁画**：发光纹 · 布料飘带 · 光翼 · 把毛领画成围巾（它是几何件，不是布）· 把角画成分叉鹿角
- **模型实况（关键）**：13 个部件 = **11 件装饰 + 2 片胫甲壳** —— **没有头盔壳、没有胸甲、没有大腿/护腿壳、没有靴子**，这些主面全靠 64×32 的 `tungsten_layer_1/2.png`（现为占位 312 / 138 字节）。而 `plume` / `plume_band` / `horn_left` / `horn_right` / `horn_back` / `fur_collar` / `fur_collar_tip` 是**真几何**，三视图必须把它们画出来
- **模型缺陷（v1.5 已修）**：① `plume` 与 `plume_band` 原被 `PartPose.offset(0,-8,0)` 多叠了一次、悬在头顶上方 8.3–13 u，现已改回 `(0,0,0)` 并把羽饰盒子压到 `-12.7`，基座扎进头顶；② 两颗铆钉都在 +X 半侧、盒子互相穿插（会闪面），**这条没动**（是几何问题，不是偏移问题）；③ 肩甲 x ±11.5 精确镜像。三视图按"羽饰长在盔顶、束带箍住"画即可
- **要改毛领的话**：需求案提过"毛领与本套硬壳调性冲突，建议改成加厚密封领圈" —— 那是一次**模型改动**（删 `fur_collar` 与 `fur_collar_tip` 或换件），必须先改 `TungstenArmorModel`，三视图再跟着改；**不许三视图单方面不画**，否则建模时对不上

```text
一张 Minecraft 模组护甲的三视图设定稿，画在三具无面部特征的哑光灰人台上，
横向三格等距并排：左格为正视图，中格为侧视图（脸朝画面左），右格为背视图，三格是同一套护甲的同一设计，同一缩放，共用一条隐形水平基线，脚底落在同一条线上，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套能顶住极高气压的硬壳压力服，头盔偏方形、正面嵌一枚小圆形压力表，后颈接着几节波纹管，头顶一束向后掠的羽饰被一道束带箍住，头两侧各有一只向上外张的角、后脑还有一只短角；颈口围着一整圈毛领、毛尖向上翻；肩甲明显外扩、背面有肋条，肩前两颗铆钉间距不等；每块甲片边缘都是双线包边、外亮内暗；胸口一块小铭牌上有几道划痕；肘与膝是断开的铰接缝；小腿两侧各一片护胫。
气质：宽肩、方头、带角带羽的工程师装备，第一印象是宽而不是高，顶部还有明显的角与羽；读起来像能密封的容器。
配色纪律：钛蓝的三个明度阶是主色（阳极氧化钛壳），暗钢只做内衬与关节，黄铜与宝石合计不超过一成，全身不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能看出羽饰、角与双线包边。
```

**负向追加**：`cloth scarf instead of fur collar, cloth cloak, glowing trim, sci-fi neon lines, astronaut bubble helmet, antler branches, cape, visible face`

**三格 caption（Layout 用）**
- 正视 `Front view of a hard-shell pressure suit on a featureless mannequin: squared helmet with a small round gauge on the front, a swept-back plume bound by a band on top, one horn rising on each side of the head, a ring of fur collar with upturned tips at the neck, broad pauldrons with two uneven rivets, double-line edging on the plates, small nameplate with scratches.`
- 侧视 `Side view, facing left: the sweep and length of the plume, the layering of horn and fur collar, the depth of the widened pauldrons, the greaves, the open hinge seam at the knee.`
- 背视 `Back view: the rear part of the plume, the short third horn at the back of the head, the fur collar seen from behind, the back of the pauldrons, the double-line edging.`

**验收**：① 羽饰 + 三只角（左右 + 脑后）+ 毛领四件都在；② 双线包边处处成立；③ 与熔核套并排能立刻分出宽/高；④ 三视图里的件数与模型 13 个部件对得上。

---

#### 4.3.2 云行者 `cloud_walker` 〔T2 · 轻甲 · 护甲 3/6/5/2 · 韧性 1.0 · 滑翔〕

**版式** B · 画布 1536×1024

| 格 | 必须交代 |
|---|---|
| 正视（左） | 肩后**整片薄膜翼**（一整块薄板、向外张开）、膜上几道短膜骨、膜远端的小爪、头顶冠脊、头侧垂片、**胸前中板 + 腰封与结**、前裙与前侧翻片 |
| 侧视（中） | 膜是薄板、头侧垂片的长度、腰封与裙片的前后层次、肘部小鳍 |
| 背视（右） | 膜的外表面与根部、**背后的蝴蝶结 + 两条下垂丝带**、背脊板、后裙 |

- **体量与气质**：**展翼**的轻甲 —— 比其它套更"薄"、更"布"；有风感、轻，绝不像重甲
- **配色纪律**：**云青三阶为主**（`#16515e` / `#2f92a8` / `#6fd6e6`）· 布料深青 · 包边云白提亮 · 强调亮青**只在膜缘与宝石**
- **必画（与 `CloudWalkerArmorModel` 的 79 个部件对应）**：**一整块薄膜翼**（不是羽翼）+ 短膜骨 + **膜远端的小爪**；头顶冠脊 + 头侧两片垂片；肩甲为**多段叠片**（盖 + 甲条 + 尖 + 脊）；**胸前中板 + 腰封 + 腰侧结**；**背后的蝴蝶结 + 两条不等长下垂丝带**；**分片裙摆**（前裙 + 两侧翻片 + 后裙）；袖与护腕；**肘部小鳍**；腿绑带、护胫、靴翻口/鞋尖/鞋跟；金属件细包边（轻量化）
- **禁画**：厚板甲 · 重金属铆钉阵列 · 天使羽毛（膜是光滑薄膜，不是羽）· 斗篷
- **模型实况**：79 个部件 = **6 件兜帽壳（顶盖 ×2 / 侧壁 ×2 / 后壁 / 下巴）+ 73 件装饰**，胸、腿、靴、臂**都没有壳**（只有胸前一条 1 宽竖条、锁骨带与背板），这些主面靠 `cloud_walker_layer_1/2.png`（占位 312/138 字节）。翼膜 `wing_membrane_l/r` 是一块 18×13 u 的**薄板**（厚度 1 u）挂在躯干上，向外张开约 1.1 格/侧，两片合计翼展约 2.65 格；蝴蝶结与丝带全部挂在躯干背后，**不是头巾尾带**；两条丝带长度 10 / 8 u、不等长

```text
一张 Minecraft 模组护甲的三视图设定稿，画在三具无面部特征的哑光灰人台上，
横向三格等距并排：左格为正视图，中格为侧视图（脸朝画面左），右格为背视图，三格是同一套护甲的同一设计，同一缩放，共用一条隐形水平基线，脚底落在同一条线上，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套用云帆膜和轻钢骨架拼成的滑翔轻甲，背后一对整片的薄膜翼向两侧张开、膜上有几道短膜骨、膜远端各有一只小爪、膜缘是一条比膜本身亮一档的透光边；头上的头巾有冠脊、两侧各垂一片长片；肩甲由盖片、甲条、尖端与脊线叠成；胸前一块中板，腰上一条腰封、腰侧打一个结；背后一个蝴蝶结、垂下两条长度不等的丝带；腰下是分片的裙摆，前面一片、两侧各一片外翻、后面一片；袖口与护腕齐全，肘部各有一片小鳍；腿上绑带、护胫、靴子有翻口、鞋尖与鞋跟；所有金属件只有细包边，没有厚焊缝。
气质：横向张开的薄膜翼是最大特征，整套薄、轻、有风感，读起来像布与骨架而不是板甲；背后的蝴蝶结与丝带是第二个识别点。
配色纪律：云青的三个明度阶是主色，布料用更深的青，包边用云白提亮，强调亮青只出现在膜缘与宝石上，其余部分不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能读出薄膜翼与分片裙摆。
```

**负向追加**：`heavy plate armor, rivet array, angel feather wings, cape, thick welding seam, glowing whole body, knight armor, feathered wings`

**三格 caption（Layout 用）**
- 正视 `Front view of a glider light armor on a featureless mannequin: two whole sheet-like membrane wings spread sideways from the shoulders with short spars, a small claw at each membrane tip and one bright rim edge, hood with a crest and a long flap on each side of the head, layered shoulder plates, a chest centre plate, a waist sash with a knot, and a divided skirt.`
- 侧视 `Side view, facing left: the membrane reads as a thin sheet, the hood flap hangs down the side of the head, the sash and the skirt layers stack, a small fin at the elbow.`
- 背视 `Back view: the outer face of the membrane with its root, a bow knot with two ribbons of unequal length hanging from the back, the spine plate, the rear skirt panel.`

**验收**：① 与钨钢并排能立刻分出轻/重；② 膜是整片薄板、远端有小爪；③ 背后有蝴蝶结 + 两条不等长丝带；④ 裙摆是分片的。

---

#### 4.3.3 熔管重甲 `tube_heavy` 〔T4 · 护甲 5/9/7/4 · 韧性 3.0 · 击退抗性 0.2 · 耐压 120 atm〕

**版式** B · 画布 1536×1024

| 格 | 必须交代 |
|---|---|
| 正视（左） | 面甲两条眼缝（黑洞、不发光）、头顶羽饰 + 束带、**上胸三根朝上的短刺**（一侧两根、另一侧一根，间距不等，**没有加强座**）、胸前焦黑烧伤区、竖向排酸沟槽若干处连续 |
| 侧视（中） | 三根刺贴身的进深、**披风从肩垂到胯下**的轮廓、沟槽深度 |
| 背视（右） | 披风整背 + 下摆一道镶边、三根刺的背面、背部沟槽走向 |

- **体量与气质**：**带刺、披长披风**的重板甲 —— 比熔核套更脏更凶；粗野、破损、有熔痕
- **配色纪律**：**熔渣紫三阶为主**（`#33121f` / `#6a2340` / `#a03a5a`，回火钢的紫）· 焦黑只做烧伤区 · 硫黄只做包边 · 披风深紫红 · 熔橙**只做缝与孔**
- **必画（`TubeHeavyArmorModel` 实为 15 件）**：**3 根短刺在躯干上**（2 根在一侧、1 根在另一侧，全部朝上、无锥度，尖靠贴图）；**披风 9×11.7 u，从肩线一直垂到胯下 0.74 格，下摆一道镶边**；**头顶羽饰 + 束带**；面甲两条黑眼缝；膝片 ×2 + 胫甲 ×2（**唯一的甲壳件**）；两颗铆钉（不对称）。**贴图层还要画**：偏方盔形、竖向排酸沟槽（槽底暗两档）、胸前不规则烧伤区、披风下摆的烧熔缺口、双线包边
- **禁画**：漂亮完整的披风 · 每肩对称等长的刺 · 眼缝透红光 · 干净无伤的甲面 · 给刺画"加强座"（模型里没有这个件）
- **模型实况与缺陷（v1.5 已修）**：15 件里只有 2 片胫甲是真壳，躯干/头/腿的主面靠 `tube_heavy_layer_1/2.png`（占位 312/138 字节）。原来的两处 `PartPose` 叠错（`plume` 被抬到头顶上方 7–13 u、`visor_slit_l/r` 被抬到头顶上方 3.6–4.4 u）**已修好**：羽饰现在 `-13…-7`（扎进头顶）、眼缝现在 `-4.4…-3.6`（正在眼位）
- **剪影对照**：与熔核套并排时，它是"最脏"的那件

```text
一张 Minecraft 模组护甲的三视图设定稿，画在三具无面部特征的哑光灰人台上，
横向三格等距并排：左格为正视图，中格为侧视图（脸朝画面左），右格为背视图，三格是同一套护甲的同一设计，同一缩放，共用一条隐形水平基线，脚底落在同一条线上，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套在熔岩管道里干活的重板甲，最脏最凶的一套；头盔顶上有一束被束带箍住的羽饰，面甲是平的、上面两条窄眼缝，缝里是纯黑没有光；上胸并排三根朝上的短刺，一侧两根、另一侧一根，长短与间距都不齐；胸甲上有一大块不规则的焦黑烧伤痕迹；全身甲面有竖向的排酸沟槽，槽底比甲面暗两档、多处连续下来；背后一件长披风，从肩线一直垂到胯下，下摆一道窄镶边、边缘有几处被烧熔的缺口。
气质：粗野、破损、带刺，比同族其它套更脏更凶；体积压身，读起来是在极端环境里干过活的甲。
配色纪律：熔渣紫的三个明度阶是主色（回火钢），焦黑只做烧伤区，硫黄只做包边，披风用更深的紫红，熔橙只出现在缝隙与损坏处，眼缝完全不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数出三根刺与披风镶边。
```

**负向追加**：`clean new cape, symmetric equal spikes, spike sockets, glowing eyeslits, polished armor, knight armor, angel wings, short cape`

**三格 caption（Layout 用）**
- 正视 `Front view of a brutal tunnel plate armor on a featureless mannequin: flat faceplate with two black eyeslits, a plume bound by a band on top of the head, three short upward spikes clustered across the upper chest with uneven spacing, a large irregular scorched patch, vertical acid drainage grooves running down the plates.`
- 侧视 `Side view, facing left: the shallow depth of the three chest spikes, a long cape hanging from the shoulders down past the hips, the channel depth.`
- 背视 `Back view: the full cape down the back with one narrow hem trim, the backs of the three spikes, the drainage channels continuing down the back plates.`

**验收**：① 三根刺在**上胸**、间距不齐、没有加强座；② 披风长及胯下并有一道镶边；③ 排酸沟槽可读；④ 比熔核套更脏；⑤ 眼缝是黑洞。

---

### 4.4 金星线 · 终局护甲

#### 4.4.1 启明星战甲 `phosphoros` 〔T5 · 护甲 5/10/8/4 · 韧性 4.0 · 耐压 130 atm · ★基准样板〕

**版式** B · 画布 1536×1024

| 格 | 必须交代 |
|---|---|
| 正视（左） | 双光环（外环断几处 / 内盘刻八芒）、冠的两只角不等高、菱形胸宝 + 四爪金托、护腕刻痕数量不同、腰垂小宝石 |
| 侧视（中） | 光环的厚度与离头距离、披肩前缘、腰垂与膝宝的层次、披肩内衬的黎明玫瑰色只露一道窄边 |
| 背视（右） | 光环背面、披肩后的长度、腰垂背片、膝宝背面 |

- **体量与气质**：**带披肩、带双光环**的礼仪重甲 —— 金为主、结构为骨、光只做点缀；终局感来自"整"与"贵"
- **配色纪律**：**明金三阶为主**（`#8a5a10` / `#d2a02c` / `#f2cc5c`）占 ≥65% · 黎明玫瑰做内衬与布 · 天青**只在光环与宝石** · 宝石红极小
- **必画（`PhosphorosArmorModel` 实为 20 件）**：**两层光环**（外层大、内层小，都是水平圆盘）；**冠两只尖角**，各自向外倾约 13°，左右不等高；肩甲 ×2（最宽处 ±11 u）；**肩披 ×2**（带前倾与小角度外翻）；**菱形胸宝 + 四金爪 + 细金托**；护腕 ×2（刻痕数不同）；腰垂 ×2 + 膝宝 ×2；胫甲 ×2（唯一的甲壳件）；3 颗不对称铆钉。**贴图层还要画**：偏方盔形、光环的断开缺口（几何是实心平板，"断"只能靠贴图 alpha 挖出来）、内盘八芒、披肩内衬的黎明玫瑰窄边
- **禁画**：全身发光 · 三色平摊（需求案 R2 红线）· 青紫混用 · 变成天使或教会骑士 · 给光环加发光描边以外的粒子/光晕（模型没有特效层）
- **模型实况与缺陷（v1.5 已修）**：20 件里只有胫甲与腿根环是壳，胸/头主面靠 `phosphoros_layer_1/2.png`（占位 391/197 字节）。原来光环与冠角因 `PartPose` 叠错被抬到头顶上方 9.5–14.4 u，**已修好**：光环现在在头顶上方 5.4–6.4 u（光环本来就该浮着），冠角 `-12…-8` 坐在盔顶、外倾约 13° 不变。**仍待处理**：两层"环"几何上是实心平板（8×8 与 10×10，没挖孔），环感只能靠贴图 alpha

```text
一张 Minecraft 模组护甲的三视图设定稿，画在三具无面部特征的哑光灰人台上，
横向三格等距并排：左格为正视图，中格为侧视图（脸朝画面左），右格为背视图，三格是同一套护甲的同一设计，同一缩放，共用一条隐形水平基线，脚底落在同一条线上，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套前文明遗落的礼仪重甲，金色为主；头部后面浮着双层光环，外环在几个位置断开，内环是一块刻着八道放射线的圆盘；头盔顶上一对尖角、左右不等高；胸甲中心一颗菱形宝石、四只金爪扣住、四周一圈细金托；两件护腕上的刻痕数量不同；腰下垂着甲片、每片一颗小宝石，膝部也各镶一颗更小的宝石；披肩宽厚，内衬是黎明玫瑰色的布，只在侧面露出一道窄边。
气质：完整、贵重、有仪式感，金色压倒性地占主导；体积稳重但不臃肿，读起来是终局那套。
配色纪律：明金的三个明度阶占六成以上，黎明玫瑰只做内衬与布面，天青只出现在光环与宝石上，宝石红极小，甲面本身不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数出光环的断开处与两只不等高的角。
```

**负向追加**：`full body glow, three equal colours, purple accent, angel wings, church knight, magic rune circle, floating gems, neon cyan armor, halo made of light`

**三格 caption（Layout 用）**
- 正视 `Front view of a ceremonial gold aegis on a featureless mannequin: double halo behind the head, outer ring broken in places and an inner disc engraved with eight rays, two horns of unequal height, diamond chest gemstone held by four gold claws, bracers with different numbers of engraved lines.`
- 侧视 `Side view, facing left: the halo thickness and its distance from the head, the front edge of the shoulder mantle, the layered tassets and knee gems, a thin dawn-rose lining visible at the mantle edge.`
- 背视 `Back view: the reverse of the halo, the long mantle down the back, the rear tasset plates, the small gems behind the knees.`

**验收**：① 金压倒性地占主导；② 天青只出现在光环/宝石；③ 光环断开处可数、内盘八芒可见；④ 冠角外倾且不等高；⑤ 与熔管重甲并排能读出"终局"。

---

### 4.5 附录 A · 月球线武器（需求案未覆盖，本文补）

#### `moon_deer_axe` · 梦眠月斧 〔2200 耐久 · 速度 9.5 · +4.5 · 附魔性 22〕

> 需求案 v1.0 明确把月球线排除在外，所以这件**本文第一次给设计**。设定依据全部来自代码与月球线资源：
> 斧由**梦眠月鹿的鹿角**锻成（`MoonDeerAxeItem` 注释）、持有者常驻抗性、命中时迸射 `END_ROD` 月华粒子。

**版式** A1 · 画布 1536×768

| 格 | 必须交代 |
|---|---|
| 主视（左） | 月牙形斧刃 + 内弧的月华细线、刃根被**分叉鹿角**包住、角尖无刃上翘、月华木柄、月银箍、柄首鹿角角基 |
| 侧视（中） | 斧刃的薄、鹿角包刃的包覆深度、柄的直径 |
| 背视（右） | 斧刃背面（月华细线从背面是断续的）、鹿角包背面的分叉走向、柄首角基的断面 |

- **体量与气质**：单手斧 —— **刃大柄短**，木质与骨质压过金属；冷、静、月下器物的气质（与火星巨剑的"热"对撞）
- **配色纪律**：**月青三阶为主**（`#2f4d5c` / `#7fb0c4` / `#cfeaf2`，月华木与月银）· 鹿角骨做刃根与角基 · 月华青**只在斧刃内弧那道线** · 梦眠紫极小
- **必画**：月牙刃 + 内弧月华线（断续，不许连成整条）；**分叉**鹿角包刃（鹿角是结构件，不是装饰贴片）；木纹顺柄方向；月银箍；柄首角基断面（可见髓腔）
- **禁画**：发光整刃 · 弯月魔法符号 · 羽毛/丝带 · 银白圣斧 · 鹿头雕塑

```text
一张 Minecraft 模组武器装备的三视图设定稿，
横向三格等距并排：左格为正视图，中格为侧视图，右格为后视图，三格是同一件武器的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一把用梦眠月鹿的鹿角锻成的单手斧，斧刃是月牙形，内弧上有一条断续的淡青月华细线；刃根被一段分叉的鹿角紧紧包住，鹿角的分叉从刃背向后上方翘出一截、没有开刃；斧柄是月华木、木纹顺着柄方向；中段两道月银箍，柄首收在一段鹿角角基上、断面能看到细小的髓腔。
气质：刃大柄短的单手斧，木与骨压过金属；冷、静、像月亮那边的器物，与火焰系武器形成对照。
配色纪律：月青的三个明度阶是主色（月华木与月银），鹿角骨只出现在刃根与角基，月华青只出现在斧刃内弧那道细线上，梦眠紫只做很小的暗部，整刃不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能读出月牙刃与分叉鹿角。
```

**负向追加**：`glowing whole blade, crescent moon symbol, magic rune, feather, ribbon, holy silver axe, deer head sculpture, neon cyan`

**三格 caption（Layout 用）**
- 主视 `Front view of a hand axe forged from a moon deer antler: crescent blade with a broken pale-cyan glow line along the inner curve, a forked antler clamping the blade root and sweeping up without an edge, moon-wood haft with grain, two silver bands, antler base at the butt with a visible marrow cavity.`
- 侧视 `Side view: the thinness of the blade, how deep the antler clamps the root, the diameter of the haft.`
- 背视 `Back view: the reverse of the blade where the glow line reads as broken dashes, the fork of the antler from behind, the cross-section of the butt.`

**验收**：① 月牙刃 + 分叉鹿角两个识别点都在；② 月华线是断续的；③ 斧柄有木纹；④ 与火星巨剑并排时能读出"冷/静"对"热/躁"。

> **待登记**：月青三阶 / 鹿角骨 / 月华青 / 梦眠紫已在本文 **§3.4** 登记；需求案 §7A 的开机色表仍是旧的低饱和版，正式开工前要把这一行并过去。
> **发光口径**：月华青是**高亮色**，不是自发光 —— 物品模型没有 emissive 通道（`moon_deer_axe.json` 是 `item/handheld` 平面图标），
> 想真发光得另写渲染层，本期不做；同理，本文所有武器卡里的"发光"都按"画得很亮的色块"理解。

---

### 4.6 附录 B · 随身装备三件（三张小图）

这三件不是甲也不是武器，三视图按"器械"口径出，格数同样三格，尺寸可以降到 1024×512（仍是 16 的倍数，0.5 MP 在模型可外推范围内）。

#### B1. `sandstorm_goggles` · 沙尘暴护目镜 〔UNCOMMON · 占头盔位 · 耐久 220〕

- **三格**：正视（正面朝观众）/ 侧视 / 俯视（从上往下看两只镜片的张开角度）
- **体量与气质**：**横向铺开的飞行眼镜**，窄而宽；野外作业护具，不是盔甲
- **必画**：两片琥珀镜片各一道斜高光；右镜片一道划痕（不对称）；鼻梁连接件；两侧硫化革绑带末端金属扣
- **禁画**：整圈发光镜片 · 科幻 HUD 刻度 · 潜水镜造型

```text
一张 Minecraft 模组装备的三视图设定稿，横向三格等距并排：左格为正视，中格为侧视，右格为俯视，三格是同一件护目镜的同一设计，同一缩放，正交投影，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一副用于沙尘环境的飞行护目镜，黄铜镜框里两片琥珀色镜片，一片镜片上有一道细划痕；中间一个窄鼻梁连接件；两侧是硫化革绑带，末端各一个金属扣。
气质：横向铺开、窄而宽的一副眼镜，读起来是野外作业护具而不是盔甲配件。
配色纪律：琥珀与黄铜的暖黄三阶是主色（框与镜片同族），硫化革压暗做绑带，镜片是画面最亮处但不整圈发光，高光只在左上角一点。
材质与风格：方块化工业硬表面设计，哑光材质，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍是护目镜。
```

**负向追加**：`glowing lenses, sci-fi HUD, diving mask, sunglasses, helmet, glowing rim, hologram`

**三格 caption（Layout 用，1024×512 时 bbox 按 §1.3 的换算规则自己缩）**
- 正视 `Front view: two amber lenses in brass frames, a narrow nose bridge between them, leather straps running to both sides with metal buckles at the ends, one thin scratch on one lens.`
- 侧视 `Side view: the depth of the brass frame, the strap leaving the frame horizontally, the buckle.`
- 俯视 `Top view: the splay angle of the two lenses and the gap at the nose bridge.`

#### B2. `portable_cooler` · 便携式冷却器 〔工具 · 冷却枪 · 不可堆叠〕

- **三格**：主视（侧面轮廓，喷头朝右）/ 俯视 / 后视
- **体量与气质**：**枪管长过罐体**的手持冷却枪（射流 12 格）；冷、干净、工程感，工具感大于武器感
- **必画**：侧面圆形压力表（指针指向一角）；半透明液位窗（内有液面线，与压力表**不在同一水平线**）；枪口多孔喷头；握把防滑纹；**罐接口 / 换弹卡口**（潜行右键装罐处）
- **禁画**：火焰色 · 整枪发光 · 科幻能量枪 · 把罐体做成枪身的大部头
- **机制依据**：`PortableCoolerItem` 的 `RANGE = 12.0`（12 格持续射流）、`TANK_CAPACITY = 1000` mB、每 tick 耗 5 mB；并且它**有** `isBarVisible` / `getBarWidth` → **物品栏会显示燃料条**，所以本体上的液位窗要和那条读数对得上（同一个量，别画成两套）

```text
一张 Minecraft 模组装备的三视图设定稿，
横向三格等距并排：左格为主视图（侧面轮廓，喷头朝右），中格为俯视图，右格为后视图，三格是同一件器械的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一支手持高压冷却枪，前段是一根明显伸展的枪管、枪口一个多孔喷头，中段并排两只小罐、罐底有换弹卡口；侧面一只圆形压力表，指针指向一角；枪身下方一扇窄长的半透明液位窗，窗内有液面线，位置与压力表错开；握把上有几道防滑纹。
气质：枪管长过罐体的手持冷却枪，冷、干净、工程感强，比武器更像维修设备。
配色纪律：赤红的三阶是机身主色（火星线），钢只做枪管与握把，压力表与液位窗用青与冷雾白这一对冷色（全枪唯一的冷色点缀），除此之外画面里没有别的冷色。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能看出表与液位窗。
```

**负向追加**：`fire, flame, warm orange, sci-fi blaster, energy weapon, glowing whole gun, water splash, frost everywhere`

**三格 caption（Layout 用）**
- 主视 `Side view of a handheld high-pressure cooling gun, nozzle to the right: a long nozzle section clearly longer than the tank section, two small tanks mounted alongside the mid body with a reload catch at their base, one round gauge with the needle at an angle, a narrow translucent level window set lower than the gauge, grip grooves.`
- 俯视 `Top view: the twin tanks read as two circles, the long barrel on the centre line, the nozzle holes.`
- 后视 `Rear view: the tank end caps and reload catch, the grip end face, the hose sockets.`

#### B3. `sulfur_backpack` · 硫火背负罐 〔金星 · 胸甲槽 · 2000 mB · 每颗硫磺晶体 +500 mB〕

> 这件是**硫火喷射器的燃料系统**，本身占胸甲槽 —— 文档 v1.3 之前完全漏掉了它（见 §8.2 #13）。

- **三格**：**背视（主）**——正对背部看双罐；侧视——罐体凸出与背带走向；正视——两条背带绕到胸前 + 软管从肩侧穿出
- **体量与气质**：**双罐并排 + 一个框架**的背负系统；笨重、贴合背部，罐身有包边与顶盖，右侧阀体带一只小手轮；比"背包"更像一套背在身上的燃料箱
- **必画（`SulfurBackpackArmorModel` 的 27 件）**：框架（背板 + 上下框）；**左右两只罐**（罐体 + 上下各一道包边 + 顶盖）；**阀体 + 手轮**（在一侧）；**两条背带**（上段 + 前段 + 金属扣）；**4 根软管**从罐侧引出；罐身一道液位带（贴图）
- **禁画**：单罐 / 手提罐 / 把罐挂到枪上 · 科幻氧气瓶（那是另一套语言）· 罐身大面积发光
- **模型实况**：27 个 `addBox` 全是几何（框架、双罐、包边、阀、背带、软管），贴图是 `sulfur_backpack_armor.png`（128×128，已有内容但 **97% 是灰**，见 §8.6）；**两张 64×32 的原版护甲层是全透明的**，所以穿上它不会出现原版甲面

```text
一张 Minecraft 模组装备的三视图设定稿，横向三格等距并排：左格为背视（正对背部），中格为侧视，右格为正视（从正面看背带绕到胸前），三格是同一件背负燃料罐的同一设计，同一缩放，共用一条隐形水平基线，正交投影，机位水平，没有透视缩短，纯色浅灰背景，棚拍均匀打光，主光来自左上，柔和环境补光，画面里没有任何文字、编号、字母、箭头、尺寸线、色卡、边框和水印，
主体：一套背在背上的双罐燃料系统，一个带上下边框的背板把两只并排的罐子固定住，每只罐上下各一道包边、顶部各有顶盖，罐身有一道横向液位带；背板一侧装着一只阀体、阀上带一个小手轮；两条背带从肩部绕到胸前，各有一个金属扣；四根软管从罐的侧下方引出、绕过腰侧。
气质：双罐并排的背负系统，体积压在背上而不外扩；工业、结实，读起来是给喷火器供燃料的装置，不是行囊。
配色纪律：硫黄绿的三阶是罐体的主色（同硫火系统），钢灰只做框架，阀与扣一点黄铜，软管压暗，全身不发光。
材质与风格：方块化工业硬表面设计，哑光材质，金属面至少三阶明度，高光只留在左上缘，2D 平涂三阶赛璐璐上色，边缘干净锐利，缩到四分之一大小仍能数出两只罐与四根软管。
```

**负向追加**：`single tank, handheld canister, tank on a gun, oxygen cylinder, sci-fi life support, rucksack, fabric backpack, glowing canister`

**三格 caption（Layout 用）**
- 背视 `Rear view of a twin-tank fuel backpack: a back frame with top and bottom rails holding two tanks side by side, each tank with an upper and lower band and a cap on top, a level band across the tank bodies, one valve body with a small hand wheel on one side, four hoses leaving the lower sides.`
- 侧视 `Side view: the depth the two tanks add behind the back, the straps running over the shoulder, the valve and wheel sticking out on one flank.`
- 正视 `Front view: two shoulder straps running down the chest with one metal buckle each, the hoses passing around the waist, no tank visible from the front.`

---

## 5. 一致性流水线（同一套甲 / 同一族武器怎么不跑偏）

### 5.1 三条硬办法

| 办法 | 做法 | 解决什么 |
|---|---|---|
| **基准件先行** | 每族先只出一件：火星族 = 融核巨剑，护甲族 = **启明星套**（需求案已定为样板） | 后面所有同族件都以它当"母版描述" |
| **seed 锁定** | 母版定稿后把 seed 记进交付回复；同族后续件**沿用同一 seed**，只改主体段 | 光照、笔触、背景灰度不漂 |
| **只改一格** | 三格里崩了一格时，**只改那一格的 caption / 那一句**，其余一个字不动 | 避免"改一处全盘重画" |

> 提示词里没有数字之后，**同族之间的一致性反而更好控**：模型只被"身份 + 气质"约束，不会因为换了一个
> 百分比就把体量关系整体改掉。

### 5.2 同一套护甲的四件怎么拆

- **一张三视图穿全套**（本文 §4 的写法）是母版；
- 四件单品的 16×16 图标与 64×32 穿戴层**不靠三视图直接降采样**，按需求案 §3 的像素规范重画；
- 单件需要单独一张设定稿时，把三格的内容换成"单件 + 45° + 背面"（这里允许偏离三视图版式，因为单件没有厚度问题）。

### 5.3 出图与留档

| 项 | 规定 |
|---|---|
| 存放 | `docs/previews/turnaround/<注册名>_3view_v1.png`（三格一张原图，不裁不拼） |
| 单格 | 需要单格时另存 `<注册名>_{front,side,back}_v1.png` |
| 记录 | 每张图在交付回复里写：seed、steps、cfg、sampler、画布尺寸、用的哪个模板（T2I / Layout） |
| 版本 | 设计改动就 `v2`，**不覆盖 v1**（建模对不上时要回头比） |

---

## 6. 验收清单

### 6.1 版式（不过不许进建模）

- [ ] 正好三格，等宽等高，格间留白一致
- [ ] 三格同一缩放，主体高度接近（差 ≤3%）
- [ ] 共用一条隐形基线（脚底 / 握把尾端在同一条线上）
- [ ] 正交投影，无透视缩短、无机位倾斜
- [ ] 纯色浅灰背景，无地面投影、无场景物件
- [ ] 三格光照方向一致（主光左上）
- [ ] **全图零文字**：无编号、无字母、无箭头、无尺寸线、无色卡、无边框、无水印
- [ ] 三格是同一件东西：零件数、宝石数、绑带数一致

### 6.2 结构（对着卡片逐条打勾）

- [ ] 卡片"必画"的每一项都能在三格里找到（缺一件就重出那一格）
- [ ] 该不对称的地方确实不对称（护手两端 / 两只表 / 护腕刻痕 / 冠角高低 / 头巾尾带）
- [ ] **背视不是主视的镜像复制**（有真实差异：反面裂纹、背面结构、流苏在反侧）
- [ ] 侧视/俯视能读出厚度（不是把正面压扁）
- [ ] 发光只出现在卡片指定的位置，没有大面积色块

### 6.3 可用性（建模视角）

- [ ] 能读出**体块关系**：哪一头重、哪一段粗、厚度感在哪 —— 够 Blockbench 起手掐体块
- [ ] 能判断对称：正/背两格并排可见左右差异
- [ ] 能吸色：色块是实的，没有渐变噪声（否则吸出来是脏灰）
- [ ] 与同族其它件并排时，**剪影不重复**（高 / 宽 / 展翼 / 带刺 / 带披风五条至少两条不同）

> **验收不再要求"能直接量出 62% 这类数字"**（v1.1）：三视图定结构不定尺寸，真尺寸在 Blockbench 里拉。
> 只要"哪头重、哪段长、哪里薄"这三件事读得出来，它就够用了。

### 6.4 复现

- [ ] seed、steps、cfg、sampler、画布尺寸、模板名都记了
- [ ] 用了 Layout 的，JSON 原文留档（含三个 bbox）
- [ ] `enable_prompt_enhancer` 的状态记了（开着的话实际送的文本会变）

---

## 7. 与现有文档的分工

| 文档 | 管什么 | 本文怎么用它 |
|---|---|---|
| [EQUIPMENT-ART-BRIEF.md](EQUIPMENT-ART-BRIEF.md) | **设计意图与数值**：命题、剪影、必画 / 禁画、配色、尺寸、UV 布局、验收 | 本文的结构清单与配色从它来；**它的比值数字本文不用**（v1.1），只在建模阶段当参考 |
| [AI-PROMPT-PACK.md](AI-PROMPT-PACK.md) | **给 MJ / SDXL 的提示词**（双视图、3-4 视角、`--ar`、`896×1152`） | 画风锚点沿用；**参数与取景框架不适用**于 MOSS-Image（§3.1、§3.3） |
| [APHRODITE-ART-BRIEF.md](APHRODITE-ART-BRIEF.md) / [BOSS-ART-BRIEF.md](BOSS-ART-BRIEF.md) | **Boss 的三视图**版式规范（灰底 `#6C7078`、正交、同基线、无文字） | 本文 §1.2 的版式硬指标是它的收紧版；Boss 归 Boss，装备归本文 |
| [MODELING-CONVENTION.md](MODELING-CONVENTION.md) | Blockbench 建模的坐标 / 单位 / 导出约定 | 三视图出完就进它 |

### 7.1 建议出图顺序（对齐需求案的批次）

| 批 | 内容 | 张数 | 说明 |
|---|---|---|---|
| T1 | 启明星套（基准件）+ 融核巨剑（火星族基准） | 2 | 先定画风与光照，后面全靠它们当母版 |
| T2 | 熔核套 + 星核炮 | 2 | 与 T1 同 seed 出，验证"同族不跑偏" |
| T3 | 酸蚀矛 / 压力锤 / 雷羽弩 / 高压钻 | 4 | 四把 RARE，先用模板 25 步挑，再 50 步定 |
| T4 | 硫火喷射器 / 云钩 | 2 | 结构较简单，可与 T3 并行（喷火器是长喷管 + 后挂罐，别画成短铳） |
| T5 | 钨钢 / 云行者 / 熔管重甲 | 3 | 三套甲的剪影必须一眼分开（§4.3 各卡的"剪影对照"） |
| T6 | 梦眠月斧 + 护目镜 + 冷却器 + 硫火背负罐 | 4 | 附录 A / B；背负罐与喷火器必须同批出（同一套燃料系统的外观） |

> 每批出完先过 §6 自检，再进 Blockbench。**不要**把三视图直接当贴图用 —— 它是量结构与配色的图纸，贴图仍走需求案的像素规范。

---

## 8. 审计记录（v1.3）

这一节回答一个问题：**凭什么相信前面的卡片？** 每条结论都能追到一个 `.java` 或 `.json` 的具体行号。

### 8.1 怎么审的

| 审什么 | 方法 | 产出 |
|---|---|---|
| 护甲几何 | 读五个 `*ArmorModel.java` 的全部 `addBox` 字面量（共 190 个），逐个换算到原版人形坐标系（y 越小越高、脚底 y=24） | 部件表 + 悬空判定 + 对称/不对称清单 |
| 武器形态 | 读 10 个 `*Item.java` 与注册表，抄距离/伤害/冷却/燃料/耐久常量；用 `player.pick(...)` 之类判定"远程还是接触" | 机制事实表 |
| 武器既有几何 | 解析 `models/item/*.json` 的 `elements`，取 `from`/`to` 求包围盒 | 六件的真实长度 |
| 护甲贴图状态 | 读 PNG 头取尺寸 + 看字节数 | 哪些是占位 |
| 数值 | `ModArmorMaterials` / `NMATiers` / `PressureDrillTier` 逐字段抄 | 护甲值与耐久 |

### 8.2 这次改掉的错误（我 v1.0–v1.2 写错的）

| # | 错在哪 | 依据 | 现在怎么写 |
|---|---|---|---|
| 1 | 硫火喷射器写成"罐与枪管对半的短器械" | `SulfurFlamethrowerItem.java:33` `RANGE = 4.5`；`item/handheld` 无几何 | 长喷管 + 后挂罐的长杆火器（v1.2 已修） |
| 2 | 熔核套肩部写成"双翼状肩背鳍" | `MoltenCoreArmorModel`：`plate_pauldron_*` + `spike_a/b/c` ×2，**无任何翼件** | 每肩三根朝上短刺 + 卷边；并注明"刺是方柱、尖端靠贴图" |
| 3 | 熔核套写成"只有装饰件、无主体甲壳" | 同文件 63 件里 **18 片是躯干/四肢主壳**（胸 10×10×7 等） | 18 壳 + 45 装饰，并给出眼窗（眉脊与下颌之间的开口） |
| 4 | 熔核套"两条眼缝是几何" | 几何只有 `plate_visor_brow` 与 `plate_helm_chin`，中间是空白窗口 | 一整条眼窗，两道缝**画在窗里**（贴图） |
| 5 | 熔管重甲"每肩前后各 3 根刺 + 加强座" | `TubeHeavyArmorModel`：`spike_1/2/3` 全挂 `body`、z ≈ −1…0.6（上胸），**没有 socket 件** | 上胸三根、一侧两根、无加强座；"短披风"其实是 11.7 u 长、垂到胯下 |
| 6 | 云行者"头巾两条尾带" | `bow_knot` / `bow_loop_l/r` / `ribbon_back_l/r` 全挂 `body`，z ≈ 3.4–4.2（背后），两条长度 10 / 8 | 背后蝴蝶结 + 两条不等长丝带；头侧是 `hood_flap` 垂片 |
| 7 | 云行者"放射状膜骨" | 膜是整块 18×13×1 薄板，`wing_spar1..4` 是四段短骨 + 远端 `wing_claw` | 整片薄膜 + 四段短膜骨 + 膜端小爪 |
| 8 | 钨钢"毛领改密封领圈、无视羽饰与角" | 11 件装饰里 `plume` / `plume_band` / `horn_l/r` / `horn_back` / `fur_collar(_tip)` 都是真几何 | 四件全画；要删毛领先改模型 |
| 9 | 云钩"钩头小、柄长" | `CloudHookItem.java:27` `RANGE = 24.0`，靠 24 格绳把玩家拽过去 | 短柄 + 一大圈绳（第二体量） |
| 10 | 便携式冷却器"短枪管" | `PortableCoolerItem.java:56` `RANGE = 12.0`，且有 `isBarVisible` | 枪管长过罐体；液位窗要与物品栏燃料条一致 |
| 11 | 需求案的 u 值当尺子 | 实测包围盒与需求案差 20%–70%（六件里五件） | §4.0 表格只认实测；提示词不写长度 |
| 12 | 巨剑"刃口要有喷火开口" | 火弧从玩家 `origin` 沿视线打出（`MoltenCoreSwordItem.java:109`、`:128-134`） | 刃身不做开口，裂纹只是材质语言 |
| 13 | 喷火器"燃料罐挂在枪身后下方" | 喷枪 `use()`/`onUseTick()` 全读 `SulfurBackpackItem.fuelOf(player)`（`SulfurFlamethrowerItem.java:48`、`:76`、`:81`）—— **燃料来自穿在胸甲槽的背负罐**，枪上只有一个软管接口 | 长喷管 + 前握把 + 软管接口，**枪上无罐**；罐/阀/背带/软管全归 `sulfur_backpack`（§4.6 B3） |
| 14 | 漏了一整套装备：`sulfur_backpack` | 有独立物品类（`SulfurBackpackItem.java`）、独立装饰模型（27 件，`SulfurBackpackArmorModel.java`）、独立护甲材质与两张全透明 layer | 补 §4.6 B3 卡；它是喷火器的燃料系统（2000 mB，每颗硫磺晶体 +500） |

### 8.3 模型缺陷：五条已修（v1.5）

五条全部在代码里改掉，`gradlew compileJava` **BUILD SUCCESSFUL**，并用脚本做了三项静态校验。
旧文件备份在 `.backup/armor-fix-20261124/`。

| # | 缺陷 | 位置（原） | 后果 | 怎么修的 | 修后位置 |
|---|---|---|---|---|---|
| 1 | 钨钢 `plume` / `plume_band` 悬空（头顶上方 8.3–13 u） | `TungstenArmorModel.java:76`、`:79` | 盔缨与头不相连 | 去掉重复的 `PartPose.offset(0,-8,0)` → `(0,0,0)`；羽饰盒子 y `-13` → `-12.7`，让基座**扎进头顶 1 u** | 绝对 y `-12.7 … -7.0` |
| 2 | 熔管 `plume` 悬空 7–13 u、`visor_slit_l/r` 悬空 3.6–4.4 u | `TubeHeavyArmorModel.java:80`、`:86`、`:89` | 羽饰飘在头顶、眼缝不在眼睛处 | 四件 `PartPose` 都改回 `(0,0,0)` | 羽饰 `-13…-7`；眼缝 `-4.4…-3.6`（眼位） |
| 3 | 启明星 `halo` / `halo_ring` / `crown_spike_l/r` 悬空 9.5–14.4 u | `PhosphorosArmorModel.java:92-95` | 光环与冠角浮在头顶上方 | `halo` / `halo_ring` 去偏移；`crown_spike_l/r` 盒子 y `-13.5` → `-4.0`（保留旋转 pivot 在头顶，所以外倾不变） | 光环 `-14…-13.43`（头顶上方约 5.5–6.4 u，光环本就该浮着）；冠角 `-12…-8`（**坐在盔顶**） |
| 4 | 熔核套 11 件冠 + 眉条被 `showChest` 门控 | `MoltenCoreArmorModel.java:399-446` | **只戴头盔时整顶冠不显示** | 头部块内这 12 个 `render` 的门控 `showChest` → `showHead` | 只戴头盔也能看见冠与眉脊 |
| 5 | 左右命名跨文件不统一 | 五个 `*ArmorModel.java` | 靠名字对不齐几何 | 统一为**原版约定：`_left` = 角色左 = +X**；把 33 组名实不符的部件全部改名（熔核 24 组 / 钨钢 2 / 熔管 1 / 启明星 3，云行者本来就对） | 五个文件 `_left` 全部在 +X |

**修完做的三项静态校验（可复跑）**：

| 校验 | 方法 | 结果 |
|---|---|---|
| 部件名定义 vs 取用 | 抓每个文件的 `addOrReplaceChild("x")` 与 `getChild("x")`，做集合差 | 五个文件：`getChild` 未定义 = 空（只余 `body`/`head`/`left_arm` 等原版骨），**定义未取用 = 空**，无重名 |
| 左右名 vs 实际坐标 | `body`/`head` 子件取 `addBox` 的 x 中心，`_left` 必须 >0 | 五个文件：**矛盾 0 处** |
| 左右名 vs 父骨 | 挂在 `left_arm`/`left_leg` 上的件名必须是 `_left` | 五个文件：**矛盾 0 处** |
| 编译 | `mc_gradle compileJava` | **BUILD SUCCESSFUL**（仅两条既有的 `EventBusSubscriber.Bus` 过时警告） |

> **还剩下的已知问题（不影响三视图，但要单独立项）**：启明星两层"环"在几何上是**实心平板**（8×8 / 10×10，没有挖孔），
> 环感只能靠贴图 alpha；熔核套的冠/眉脊现在受 `showHead` 控制，但 `setSlot(BODY)` 那个提前 return
> 仍然会让"全套"状态保留上一次的布尔值 —— 这条没动，因为改动会牵到 `ArmorDecoLayer` 的槽位逻辑。

### 8.4 防再犯的四条校验（每次出图/改模型都跑）

1. **件数对齐**：卡片里"必画"的件数 = 模型 `addBox` 件数（熔核 63 / 钨钢 13 / 云行者 79 / 熔管 15 / 启明星 20）。
2. **悬空检查**：任何 head 子件，把 `PartPose.offset` 与 `addBox` 的 y **只加一次**，看落点是否在 y −22…0 之间；超出就是叠错了。
3. **门控检查**：每个带 `show*` 判定的件，确认它是在"只戴该部位时"也会亮的那个分支里。
4. **贴图件清单**：模型没有壳的部位，必须在卡片的"贴图层还要画"里列出来，否则三视图会缺主面。

### 8.5 复核用的入口

| 想复核 | 打开 |
|---|---|
| 护甲部件与坐标 | `src/main/java/.../client/model/{MoltenCore,Tungsten,CloudWalker,TubeHeavy,Phosphoros}ArmorModel.java` |
| 武器机制常量 | `src/main/java/.../{mars,venus,moon}/item/*.java` + 对应 `registry/ModItems.java` / `NMAItems.java` |
| 武器既有几何与长度 | `assets/northstar_planet_addon/models/item/*.json` 的 `elements` |
| 护甲贴图状态 | `assets/northstar_planet_addon/textures/models/armor/*.png`（尺寸 + 字节数） |

### 8.6 色相体检（为什么整套看着像"废土"）

用 Pillow 把现有贴图去掉 alpha 后统计 HSL（`S < 0.15` 记为灰）：

| 资源 | 不透明像素 | 平均饱和 | **灰色占比** | 最高频色 |
|---|---|---|---|---|
| `molten_core_armor.png` | 32768 | 0.07 | **93%** | `#606060` 占 84% |
| `sulfur_backpack_armor.png` | 65536 | 0.06 | **97%** | `#808080` 占 95% |
| `tungsten_armor.png` | 1972 | 0.13 | 74% | `#202020` / `#404040` 各 24% |
| `tungsten_layer_1.png` | 1348 | 0.13 | **100%** | `#406060` 占 66% |
| `pressure_hammer.png` | 65536 | 0.10 | 82% | `#608080` 占 42% |
| `portable_cooler.png` | 87 | 0.22 | 83% | `#202020` 25% |
| `thunder_crossbow.png` | 65536 | 0.21 | 61% | `#606060` 占 21% |
| `sulfur_flamethrower.png` | 65536 | 0.19 | 64% | `#404040` 占 46% |
| `pressure_drill.png` | 2240 | 0.41 | 21% | `#c0a020` 占 23% |
| `phosphoros_armor.png` | 3465 | 0.68 | 0% | `#e0c060` 占 39% |
| `tube_heavy_armor.png` | 1215 | 0.79 | 2% | `#200000` 占 21% |
| `cloud_walker_armor.png` | 7332 | 0.25 | 23% | `#a0e0e0` 占 24% |
| `sandstorm_goggles.png` | 90 | 0.72 | 0% | `#202000` 32% |

**结论：这不是"色相选错了"，是"主色是中性灰"。** 三条原因叠在一起：

1. **调色板来源**：v1.3 之前本文全部配色沿需求案 §7A，那 17 个色族里 **11 个是金属/革**（火星钢、黑曜石、熔铁、硫金、钨钢、抛光钨、硫化革、云帆膜、硫晶……），能带色相的只有酸/雷/金/玫瑰/天青/宝石几个点缀色；
2. **每张卡的能量分配**：卡片一律写"主色占绝大多数 + 点缀 ≤10%"，主色一灰，整张就灰 —— 这是纪律导致的必然结果，不是执行偏差；
3. **现有贴图本身就这样**：上表里 `molten_core_armor` 93% 灰、`sulfur_backpack_armor` 97% 灰，只有启明星（金）与熔管（暗红）是真的有色。

**已定方案（v1.4）**：改"主色"，不动"点缀"的结构 —— 见 **§3.4 星球化配色总表**。17 张卡的主色
全部换成**高饱和材料色**（赤红 / 硫黄绿 / 电青 / 钛蓝 / 云青 / 熔渣紫 / 明金 / 月青），
发光件面积不变。改完后的预期效果：五条线并排能一眼分出谁是谁，而不是五种灰。
两条硬约束不变：① 主色必须能追到一种真实材料（阳极氧化钛、回火紫、铜绿、硫黄、赤铁）；② 点缀面积仍然受控。

---

*本文 v1.4 · 2026-11-24 · 覆盖火星 2 武器 + 熔核套、金星 6 武器 + 4 套甲、月球梦眠月斧、随身装备 3 件。
**v1.1 改动**：全部提示词删掉长度/宽度/百分比/比例倍数（原"比例"段改为"气质"段），卡片里"量化比例"改为
"体量与气质"；保留版式硬指标、可数结构件与配色纪律 —— 前者管画面，后两者管身份。
**v1.2 改动**：① 修正硫火喷射器的形态误判 —— 它先前被写成"罐与枪管对半的短器械"，
那是照 16×16 图标横排构图读的；改为**长喷管**；并补上点燃时长按代码
`igniteForSeconds(3.0F)` 更正（需求案写的 8s 不成立）；② 新增 §4.0 —— 标出哪些武器已有 3D 模型
（`elements` 非空）、哪些只有平面图标，后者才是"三视图即建模依据"。
**v1.3 改动**：逐件回读全部源码与模型（190 个 `addBox` + 10 个物品类 + 6 个武器几何 + 5 套贴图）后，
按 §8.2 改掉 12 处错误（肩部鳍片、眼缝几何、熔管刺位与披风长度、云行者丝带归属与膜骨、钨钢羽饰与角、
云钩柄长、冷却器管长……），并按 §8.3 列出 5 条**文档改不了的模型缺陷**（三套头部装饰悬空、熔核冠门控错、
左右命名不统一）。
**v1.4 改动**：① 修正喷火器的燃料来源 —— 罐**不在枪上**，是穿在胸甲槽的 `sulfur_backpack`（2000 mB），
枪上只有软管接口；② 补上被漏掉的第六件装备 `sulfur_backpack`（§4.6 B3）；③ 配色整体重做（§3.4）：
实测原主色是中性灰（熔核套 93% 灰、背负罐 97% 灰），改成**每族一个高饱和材料色**——赤红 / 硫黄绿 /
电青 / 钛蓝 / 云青 / 熔渣紫 / 明金 / 月青，17 张卡的配色纪律与提示词配色段全部重写。
**v1.5 改动**：① 配色并回 `EQUIPMENT-ART-BRIEF.md` §7A（该文升级 v1.1：7A-1 星球主色 / 7A-2 金属辅料），
两份文档不再打架；② §8.3 的五条模型缺陷**全部修好并编译验证**——三套护甲的悬空羽饰/眼缝/冠角归位、
熔核冠与眉脊改 `showHead` 门控（只戴头盔也看得见冠）、五个模型文件统一为"`_left` = +X"的原版命名约定
（共 33 组改名）；改前的文件备份在 `.backup/armor-fix-20261124/`。*
*MOSS-Image 侧的参数与格式依据：官方 [USERGUIDE](https://github.com/OpenMOSS/MOSS-Image/blob/main/USERGUIDE.md)
与 [ComfyUI 官方文档](https://github.com/comfy-org/docs/blob/main/zh/tutorials/image/moss-image/moss-image.mdx)。*
