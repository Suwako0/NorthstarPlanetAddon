# -*- coding: utf-8 -*-
"""生成《北极星行星附属 · 特殊建筑介绍》Word 文档。

数据全部来自本仓库源码与资源文件，不凭记忆填写：
  - venus/world/*Feature.java                     金星 7 座遗构的体量与材质
  - *_placed_feature.json                         稀有度与生成高度
  - *_worldgen/biome/*.json                       所属群系
  - loot_table/chests/*.json                      箱子战利品
  - docs/MOONSLEEP-TEMPLE-DESIGN.md + structure/  梦眠神殿体量与布局
  - moon/block/*.java / mars/block/AresAltarBlock 祭坛交互
  - mercury/boss/MercuryArenaBuilder.java         水星 Boss 场地
"""
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.section import WD_SECTION
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
import os
import sys

DEFAULT_OUT = r"D:\game\mod\NorthstarPlanetAddon\docs\北极星行星附属-特殊建筑介绍.docx"
# 允许指定输出路径：python tools/gen-structure-doc.py <out.docx>
OUT = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_OUT
IMG = r"D:\game\mod\NorthstarPlanetAddon\out"

CN_BODY = "等线"
CN_HEAD = "微软雅黑"
ACCENT = RGBColor(0x1F, 0x5F, 0x63)      # 青绿（琉璃瓦主色）
ACCENT2 = RGBColor(0x8A, 0x5A, 0x18)     # 硫晶琥珀
GREY = RGBColor(0x55, 0x5A, 0x60)

doc = Document()

# ---------------------------------------------------------------- 基础样式
def set_run_cn(run, font=CN_BODY):
    run.font.name = font
    run._element.rPr.rFonts.set(qn("w:eastAsia"), font)

normal = doc.styles["Normal"]
normal.font.name = CN_BODY
normal.font.size = Pt(10.5)
normal._element.rPr.rFonts.set(qn("w:eastAsia"), CN_BODY)
normal.paragraph_format.line_spacing_rule = WD_LINE_SPACING.MULTIPLE
normal.paragraph_format.line_spacing = 1.45
normal.paragraph_format.space_after = Pt(4)

sec = doc.sections[0]
sec.page_height, sec.page_width = Cm(29.7), Cm(21.0)
sec.top_margin = sec.bottom_margin = Cm(2.2)
sec.left_margin = sec.right_margin = Cm(2.4)

# 页脚页码
def add_page_number(section):
    p = section.footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    fld1 = OxmlElement("w:fldChar"); fld1.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText"); instr.set(qn("xml:space"), "preserve"); instr.text = " PAGE "
    fld2 = OxmlElement("w:fldChar"); fld2.set(qn("w:fldCharType"), "end")
    run._r.append(fld1); run._r.append(instr); run._r.append(fld2)
    run.font.size = Pt(9); run.font.color.rgb = GREY

add_page_number(sec)

# ---------------------------------------------------------------- 组件
def h1(text, num=""):
    doc.add_paragraph()
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(10)
    p.paragraph_format.space_after = Pt(8)
    if num:
        r0 = p.add_run(num + "  ")
        set_run_cn(r0, CN_HEAD); r0.font.size = Pt(19); r0.font.bold = True
        r0.font.color.rgb = ACCENT
    r = p.add_run(text)
    set_run_cn(r, CN_HEAD); r.font.size = Pt(19); r.font.bold = True
    r.font.color.rgb = ACCENT
    # 底部双线
    pPr = p._p.get_or_add_pPr()
    pbdr = OxmlElement("w:pBdr")
    for tag, sz, space in (("bottom", "18", "4"),):
        b = OxmlElement("w:" + tag)
        b.set(qn("w:val"), "single"); b.set(qn("w:sz"), sz)
        b.set(qn("w:space"), space); b.set(qn("w:color"), "1F5F63")
        pbdr.append(b)
    pPr.append(pbdr)
    return p

def h2(text, num=""):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(12)
    p.paragraph_format.space_after = Pt(5)
    if num:
        r0 = p.add_run(num + "  ")
        set_run_cn(r0, CN_HEAD); r0.font.size = Pt(14); r0.font.bold = True
        r0.font.color.rgb = ACCENT
    r = p.add_run(text)
    set_run_cn(r, CN_HEAD); r.font.size = Pt(14); r.font.bold = True
    r.font.color.rgb = ACCENT
    return p

def h3(text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(9)
    p.paragraph_format.space_after = Pt(3)
    r = p.add_run(text)
    set_run_cn(r, CN_HEAD); r.font.size = Pt(11.5); r.font.bold = True
    r.font.color.rgb = ACCENT2
    return p

def para(text="", size=10.5, color=None, bold=False, align=None, indent=True, space_after=4):
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(space_after)
    if indent:
        p.paragraph_format.first_line_indent = Pt(21)
    if align == "center":
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    elif align == "right":
        p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    else:
        p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    r = p.add_run(text)
    set_run_cn(r); r.font.size = Pt(size); r.font.bold = bold
    if color is not None:
        r.font.color.rgb = color
    return p

def bullets(items, size=10.5, indent_cm=0.75):
    for it in items:
        p = doc.add_paragraph()
        p.paragraph_format.left_indent = Cm(indent_cm)
        p.paragraph_format.space_after = Pt(2)
        p.paragraph_format.line_spacing = 1.35
        r = p.add_run("· ")
        set_run_cn(r, CN_HEAD); r.font.size = Pt(size); r.font.color.rgb = ACCENT
        # 支持 "前缀：正文"
        if "：" in it:
            head, body = it.split("：", 1)
            r1 = p.add_run(head + "：")
            set_run_cn(r1); r1.font.size = Pt(size); r1.font.bold = True
            r2 = p.add_run(body)
            set_run_cn(r2); r2.font.size = Pt(size)
        else:
            r2 = p.add_run(it)
            set_run_cn(r2); r2.font.size = Pt(size)

def shade(cell, hexcolor):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear"); shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), hexcolor)
    tcPr.append(shd)

def table(headers, rows, widths=None, font_size=9.5, header_fill="1F5F63", first_col_bold=False):
    t = doc.add_table(rows=1, cols=len(headers))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = False
    hdr = t.rows[0].cells
    for i, htext in enumerate(headers):
        hdr[i].text = ""
        p = hdr[i].paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_after = Pt(2)
        r = p.add_run(htext)
        set_run_cn(r, CN_HEAD); r.font.size = Pt(font_size); r.font.bold = True
        r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
        shade(hdr[i], header_fill)
    for row in rows:
        cells = t.add_row().cells
        for i, val in enumerate(row):
            cells[i].text = ""
            p = cells[i].paragraphs[0]
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.2
            if i == 0 or len(str(val)) <= 8:
                p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            r = p.add_run(str(val))
            set_run_cn(r); r.font.size = Pt(font_size)
            if first_col_bold and i == 0:
                r.font.bold = True
    if widths:
        for i, w in enumerate(widths):
            for row in t.rows:
                row.cells[i].width = Cm(w)
    doc.add_paragraph().paragraph_format.space_after = Pt(0)
    return t

def caption(text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(10)
    r = p.add_run(text)
    set_run_cn(r); r.font.size = Pt(9); r.font.color.rgb = GREY

def figure(path, width_cm, cap):
    if not os.path.exists(path):
        return
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(6)
    p.add_run().add_picture(path, width=Cm(width_cm))
    caption(cap)

def callout(title, body, fill="EEF4F3"):
    t = doc.add_table(rows=1, cols=1)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    cell = t.rows[0].cells[0]
    shade(cell, fill)
    cell.text = ""
    p = cell.paragraphs[0]
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(2)
    r = p.add_run(title)
    set_run_cn(r, CN_HEAD); r.font.size = Pt(10); r.font.bold = True
    r.font.color.rgb = ACCENT
    p2 = cell.add_paragraph()
    p2.paragraph_format.space_after = Pt(4)
    r2 = p2.add_run(body)
    set_run_cn(r2); r2.font.size = Pt(9.5)
    doc.add_paragraph().paragraph_format.space_after = Pt(0)

def hr():
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(2)
    pPr = p._p.get_or_add_pPr()
    pbdr = OxmlElement("w:pBdr")
    b = OxmlElement("w:bottom")
    b.set(qn("w:val"), "dotted"); b.set(qn("w:sz"), "6")
    b.set(qn("w:space"), "1"); b.set(qn("w:color"), "B9C6C6")
    pbdr.append(b); pPr.append(pbdr)


# ================================================================ 封面
doc.add_paragraph().paragraph_format.space_after = Pt(40)
p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("北 极 星 行 星 附 属")
set_run_cn(r, CN_HEAD); r.font.size = Pt(15); r.font.color.rgb = GREY

p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(6)
r = p.add_run("特殊建筑介绍")
set_run_cn(r, CN_HEAD); r.font.size = Pt(38); r.font.bold = True
r.font.color.rgb = ACCENT

p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(2)
r = p.add_run("Special Structures of Northstar Planet Addon")
set_run_cn(r, "Times New Roman"); r.font.size = Pt(12); r.font.italic = True
r.font.color.rgb = GREY

doc.add_paragraph().paragraph_format.space_after = Pt(10)

p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("四颗行星 · 云海遗构、神殿与祭坛 · 一份可以照着找的清单")
set_run_cn(r, CN_HEAD); r.font.size = Pt(12); r.font.color.rgb = ACCENT2

doc.add_paragraph().paragraph_format.space_after = Pt(50)
figure(os.path.join(IMG, "front.png"), 14.0, "梦眠神殿 · 正视图（本仓库 tools/moonsleep/render.mjs 渲染）")

doc.add_paragraph().paragraph_format.space_after = Pt(20)
table(
    ["项目", "内容"],
    [
        ["模组名称", "Northstar Planet Addon（北极星行星附属）"],
        ["目标平台", "NeoForge · Minecraft 1.21.1"],
        ["内容线", "月球 moon / 水星 mercury / 火星 mars / 金星 venus"],
        ["文档范围", "世界生成遗迹、大型 NBT 结构、可放置祭坛、Boss 场地"],
        ["数据来源", "本仓库源码、数据包 JSON 与结构文件（逐项反查，不含设计草案数值）"],
    ],
    widths=[3.6, 12.0], font_size=9.5, first_col_bold=True,
)
caption("文档信息 · 全部尺寸与生成参数取自当前工程的代码与资源文件")

# ================================================================ 目录
doc.add_page_break()
h1("目录")
toc = [
    ("一", "总览：这些建筑在游戏里是什么", "分类方法与阅读顺序"),
    ("二", "金星 · 云海遗构（7 座）", "云港遗迹 / 酸泵站 / 高压观测塔 / 真菌苗圃 / 坠毁飞艇 / 熔管城市 / 启明星祭坛"),
    ("三", "月球 · 梦眠神殿与祭坛", "101×70×79 的中式神殿、可放置的梦眠祭坛、殿内月灵石坛"),
    ("四", "火星 · 阿瑞斯祭坛", "单方块召唤点"),
    ("五", "水星 · 两座 Boss 场地", "晨昏线竞技场与双面神殿"),
    ("六", "附录", "生成参数总表 / 战利品速查 / 召唤链 / 已知待修"),
]
for num, title, sub in toc:
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(6)
    p.paragraph_format.space_after = Pt(0)
    r = p.add_run(num + "、")
    set_run_cn(r, CN_HEAD); r.font.size = Pt(12); r.font.bold = True; r.font.color.rgb = ACCENT
    r = p.add_run(title)
    set_run_cn(r, CN_HEAD); r.font.size = Pt(12); r.font.bold = True
    p2 = doc.add_paragraph()
    p2.paragraph_format.left_indent = Cm(0.86)
    p2.paragraph_format.space_after = Pt(2)
    r = p2.add_run(sub)
    set_run_cn(r); r.font.size = Pt(9.5); r.font.color.rgb = GREY

# ================================================================ 一、总览
doc.add_page_break()
h1("总览：这些建筑在游戏里是什么", "一")

para("这个模组给北极星的四颗行星各加了一条内容线：月球、水星、火星、金星。"
     "每条线都有自己的群系、生物与 Boss，而「建筑」是这些内容落地的地方——"
     "玩家在哪找到关键材料、在哪召唤 Boss、在哪结束一段剧情，都靠这些构筑物指路。")

para("按照生成方式，这几处构筑可以分成四类。分类很重要，因为它们的「找法」完全不同："
     "第一、二类是进世界就能逛到的；第三类是方块级召唤点，位置由玩家自己决定；"
     "第四类目前要靠指令搭出来。")

table(
    ["类别", "生成方式", "出现在", "数量"],
    [
        ["世界生成遗迹", "自定义 Feature 逐格摆放", "金星（4 个群系）", "7 座"],
        ["大型 NBT 结构", "jigsaw 结构 + template_pool", "月球月林 / 露天温泉", "1 座（梦眠神殿）"],
        ["祭坛与召唤点", "单方块或小型 NBT 结构", "月球 / 火星 / 水星", "5 处"],
        ["Boss 场地", "建造助手，指令搭建", "水星", "2 处"],
    ],
    widths=[3.2, 5.2, 5.2, 2.0], font_size=9.5, first_col_bold=True,
)

para("合计 15 处：金星 7 座遗迹；月球 1 座神殿 + 2 处祭坛；火星 1 处祭坛；"
     "水星 2 座场地 + 2 处祭坛。", size=9.5, color=GREY, indent=False)

h2("1.1  阅读顺序建议", "")
bullets([
    "只想找东西：跳到第六章附录 A「生成参数总表」，按稀有度与高度直接去找。",
    "想看懂设计：从第二章开始，每座建筑都按「定位 → 生成条件 → 体量 → 结构解读 → 玩法与战利品」讲一遍。",
    "关心实现：附录 D 记录了当前代码里已知的缺陷与占位（比如熔管城市四角立柱悬空），这些不是笔误，是待修项。",
])

callout("一句话概括",
        "金星 7 座遗迹是「云海上的人类遗构」，负责物资；月球梦眠神殿是「玩家最终会找到的家」，"
        "负责氛围与仪式；火星、水星的祭坛与场地是「Boss 的开关」，负责战斗。三类建筑共用同一套材质语言，"
        "所以远远看到铜绿与硫晶，就知道自己走进了本模组的建筑群。")

# ================================================================ 二、金星
doc.add_page_break()
h1("金星 · 云海遗构（7 座）", "二")

para("金星是本模组自带维度 northstar_planet_addon:venus_clouds 的所在地："
     "从 y=0 一直到 y=384，环境光只有 0.35，脚下是无底的云海。七座遗构全部生成在云层之上的高空带（y 190–300），"
     "所以它们看起来像浮在云上的孤岛——这是整套建筑的第一视觉基调。")

h2("2.0  共同规则（看单座之前先读这段）", "")

h3("① 它们不是 NBT 模板，是代码逐格摆出来的")
para("七座遗迹都由 venus/world 下的 Feature 类配合 RuinBuilder 原语（平台 / 环形围墙 / 塔 / 清空 / 箱子）现场生成。"
     "好处是每座都能带程序化细节——四角锁链灯笼、玻璃带、铜格栅通风口、地面铜线，"
     "这些由 RuinPalette.detail() 统一收尾，每座遗迹都会自动获得同一套工艺件。")

h3("② 材质语言：三个色族互不混用")
table(
    ["色族", "出现在", "方块"],
    [
        ["冷灰（结构本体）", "平台 / 墙体 / 塔身", "平滑石（地面）、磨制安山岩（壳体）、磨制深板岩（暗部）、凿制石砖（塔身）"],
        ["琥珀（信标与祭仪）", "柱头 / 塔顶 / 核心", "硫晶块（northstar_planet_addon:sulfur_crystal_block），本模组唯一的暖光信标"],
        ["铜（工艺与机械）", "箍 / 梁 / 通风 / 镶线", "切制铜、风化切制铜、铜格栅、锁链、灯笼、染色玻璃、铁栏杆"],
    ],
    widths=[3.6, 4.4, 8.0], font_size=9.5, first_col_bold=True,
)
para("规则很简单：硫晶是琥珀金，绝不拿来当酸液（酸是硫磺液体的荧光绿）；"
     "铜只走横线（箍、梁、地面镶线），铜绿只出现在下风侧与底部；暖黄灯笼代表「有人住过」，"
     "冷青海晶灯代表「机械」，同屏最多两种光。")

h3("③ 生成位置：四个群系，不碰熔管长廊")
para("七座里有六座会出现在云岛群岛、酸潮滩、真菌森林、金属霜高地四个群系；"
     "熔管城市只在酸潮滩、真菌森林、金属霜高地三处；熔管长廊群系本身不生成任何结构。"
     "所有遗迹都用 rarity_filter 控制间距，没有 structure_set。")

hr()

# --- S1
h2("2.1  云港遗迹  cloud_harbor", "")
para("定位：云海上「曾经有人的地方」，也是弹道校准器的稳定获取点。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/120 · 高度 200–280。",
    "体量：21×15×21。21×21 平台（四角各切掉一格，厚 3 层）+ 高 6 的环形围墙 + 四角 2×2、高 9 的晶塔（塔顶 2 格硫晶）+ 中央 5×5 外壳、12 格高的主塔。",
    "结构解读：四角晶塔等距分布、中央塔高度约为围墙两倍、主塔南面开 3 宽 2 高门洞、塔顶铺云岩盖 1 颗硫晶；围墙每 5 格开窗，窗在第 3–5 层。地面有一条 1 格宽的切制铜镶线，从门口直通塔下——画面上唯一的「人工动线」。",
    "玩法与战利品：主塔内 2 只箱子。一只是普通遗物箱（耐酸合金板 / 史前合金 / 云帆膜 / 云图残页 / 弹道校准器 / 面包），另一只是保底「校准器箱」，必定开出弹道校准器。75% 概率在箱边生成 1 只黄铜执事看守。",
    "设计意图：剪影是「王冠」——方盘 + 四角短柱 + 中央高塔。远看到的第一个反应应该是「这里有人住过」。",
])

# --- S2
h2("2.2  酸泵站  acid_pump_station", "")
para("定位：酸潮滩上被遗弃的抽酸设施，全图最「工业」的一座。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/90（七座里最高频）· 高度 190–270。",
    "体量：13×9×13。13×13 平台（切角，厚 3）+ 半径 6、高 4 的环形围墙（每 5 格开窗）+ 中央 5×5、5 格高小塔（硫晶顶）+ 两组立式泵体：x=+3 处叠 2 格高，x=−3 处只有 1 格。",
    "结构解读：两台泵罐一高一低分居院子两侧；围墙只有 4 格高，看起来像护堤而不像城墙；中央小塔是「控制室」，明显比云港遗迹和观测塔矮。",
    "玩法与战利品：3 只箱子散在泵体两侧，内容是耐酸合金板、钨片、硫晶、酸囊这类工业材料。",
    "已知占位：泵体原本是 pressure_tank 方块，气动 / 压力机器体系整体移除后改用磨制深板岩表现，原本的「投入耐酸合金板修好泵站」玩法也随机器一起作废。现在它是一座纯粹的废墟。",
])

# --- S3
h2("2.3  高压观测塔  observation_tower", "")
para("定位：金属霜高地上孤零零的观测塔，赫菲斯托斯的剧情召唤点就在塔底。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/140 · 高度 200–240（七座里高度带最窄）。",
    "体量：11×32×11。11×11 底座（半径 5，厚 3）+ 7×7 塔身、30 格高 + 顶层 9×9 平台（向外悬挑 1 格）+ 塔顶 1 颗硫晶。",
    "结构解读：细长比约 1 : 4.3（7 宽 / 30 高），是全模组最高的竖向构筑；铜箍每 4 格贴一圈、共约 7 道；顶部平盘比塔身宽，从三个方向看都是一个「T」字；塔底并排 4 只箱子。",
    "玩法与战利品：4 只箱子，其中 1 只是校准器箱（必出弹道校准器），其余走观测塔表：气压计、压力阀、钨片、面包。压力阀正是召唤赫菲斯托斯的关键道具——玩家在塔底用它开战。",
    "构图提示：这是一座「竖着才成立」的建筑，16:9 横向构图会把它压成一根细线。",
])

# --- S4
h2("2.4  真菌苗圃  fungal_nursery", "")
para("定位：真菌森林里的温室 / 苗圃，农业材料的产出点。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/100 · 高度 200–270。",
    "体量：11×5×11。11×11 平台（切角，厚 2）+ 8 个 2×2 苔藓床 + 每床一株巨型蘑菇 + 中央 1 格硫晶，总高只有 5 格。",
    "结构解读：八块菌床按 3×3 网格去中心排布，俯视就是一个棋盘；蘑菇红 / 棕交替（偶数床棕、奇数床红），颜色成对出现；全场最低最扁，和人视线齐平。",
    "玩法与战利品：2 只箱子，开出菌丝、孢子糖浆、烤巨菇、真菌剪这类农业材料。",
    "氛围：这是七座里最「温」的一座，背景是巨型蘑菇林与孢子雾——但孢子不许糊住台面，这是美术上的硬要求。",
])

# --- S5
h2("2.5  坠毁飞艇  crashed_airship", "")
para("定位：云海 / 雷暴带里的失事飞艇，气囊核心的获取点，故事感最强的一座。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/110 · 高度 210–290。",
    "体量：19×4×5。船体长 15 格（x −7…+7）、宽 5、高 4，两端收窄成 1 宽，整体是横向胶囊；每 3 格一根钨块肋骨横跨船腹；右侧断尾 x +8…+11 逐格下沉，4 格掉 2 格，内部已清空；船身右侧中部有一处 2×2 破口。",
    "结构解读：横躺的胶囊加上断裂下沉的尾段，构成一个「逗号」剪影；外露的钨钢肋骨每 3 格一根，从破口可以数；外壳是风化切制铜的铜绿，不是橙铜；破口是画面唯一的暗斑。",
    "玩法与战利品：3 只箱子。其中一只是核心箱——75% 概率出气囊核心，25% 空；另两只走飞艇表：云帆膜、钨片、云图残页、云钩。",
])

# --- S6
h2("2.6  熔管城市  lava_tube_city", "")
para("定位：阿佛洛狄忒的战场，也是全模组最大的人工构筑。", indent=False, bold=True)
bullets([
    "生成条件：3 个群系（酸潮滩 / 真菌森林 / 金属霜高地）· 稀有度 1/500 · 高度 190–240。这是全模组最低频的建筑之一。",
    "体量：41×16×41。三层同心圆台，半径 20（y0）→ 14（y6）→ 8（y12）；每层外环墙高 2、每 6 格开口；四角立柱位于 (±18, ±18)、高 14 格、顶端 1 格硫晶；第二层环上均布 8 根 3 格高的硫晶柱（半径 10）；第二层中央是 7×7 菱形硫晶铺底（酸池）；第三层中央是 3 格高祭台。",
    "结构解读：三层之间每层缩进 6 格、抬高 6 格，是典型的「婚礼蛋糕」式递收，俯视一眼就能读出主次；四角立柱比任何一层都高，而且站在圆台之外（到中心 25.5 格 > 外台半径 20），像一个框把建筑框住；硫晶是全场唯一暖光。",
    "玩法与战利品：12 只箱子，每层 4 只。第三层的 4 只走 Boss 表：硫心、阿佛洛狄忒之泪、史前合金、启明星核。硫心是召唤阿佛洛狄忒的道具——建筑与 Boss 就这么扣上了。",
    "已知待修：① 世界生成是露天的，「熔管」只是设计草案里的意象，代码里没有顶盖；② 四角立柱与圆台之间有 5 格空隙、底下是空气，实际生成出来是悬空的四根柱子，需要在代码里补「根」。",
])

# --- S7
h2("2.7  启明星祭坛  phosphoros_altar", "")
para("定位：结局点。全模组最空旷、最亮、最仪式化的构筑。", indent=False, bold=True)
bullets([
    "生成条件：4 个群系 · 稀有度 1/400 · 高度 270–300（云海最高层，密度最低的带）。",
    "体量：9×6×9。9×9 平台（切角，厚 2）+ 三级阶梯（直径 9 / 7 / 5，第 2、3 级用切制铜）+ 四角 4 格高硫晶柱 + 中央 3 格核心（硫晶 / 切制铜 / 硫晶，自下而上）+ 1 只结局箱。",
    "结构解读：纯正的同心方台阶，四根等长晶柱比台阶高、围出一口「井」；中央三格竖塔是唯一竖立的亮点，也是「启明星核」的方块形态；背景只有天与云，没有地面——它悬在最高处。",
    "玩法与战利品：1 只结局箱，2 次掷。启明星核、史前合金、阿佛洛狄忒之泪。结局的多方块触发逻辑目前还没有接上，箱子是现阶段的主要回报。",
])

# ================================================================ 三、月球
doc.add_page_break()
h1("月球 · 梦眠神殿与祭坛", "三")
para("月球内容线的建筑重心只有一个：梦眠神殿。它和金星那七座手摆遗迹完全不同——"
     "这是一座 101×70×79、四万两千多个方块的完整建筑，走的是 jigsaw 结构 + NBT 模板的正规流程。")

h2("3.1  梦眠神殿  moon_sleep_temple", "")
para("定位：中式梦幻风格的神殿，玩家在月林里会遇到的最大地标，内殿供奉月灵石坛。", indent=False, bold=True)
bullets([
    "生成条件：jigsaw 结构，群系 #northstar:moon_biomes，random_spread（spacing 64 / separation 24），max_distance_from_center 112，terrain_adaptation 为 beard_thin，投影贴合世界表面。",
    "体量：包围盒 101 (X) × 70 (Y) × 79 (Z)，共 42,430 个方块、253 条调色板状态、15 个方块实体；严格关于主轴 CX = 50 对称，面向正南。",
    "照明：檐下与廊下共 66 盏荧石灯笼（northstar:glowstone_lantern，其中 58 盏吊挂），是神殿的人造光源；屋脊、光环与莲池底另有海晶灯与蛙明灯。",
])

h3("四层结构（由低到高）")
table(
    ["层", "高度", "内容"],
    [
        ["园面与水系", "y 0–2", "切角八边台地；双弯月形温泉莲池（northstar_planet_addon:hot_spring，永不结冰，池底嵌海晶灯与海晶石）；南北跨岸双月桥；东西两座八角飞檐凉亭；中央石砖参道；暖白汉白玉石灯笼；假山叠石与翠竹丛。"],
        ["双层石制台基", "y 2–7", "下层台基（前庭两侧植盆景古松）与上层主台基；外沿通长配平滑石英 + 闪长岩墙的汉白玉勾栏；中央宽 9 格、6 级主阶梯，配平滑石英垂带石与发光望柱。"],
        ["主殿与配殿", "y 8–29", "7 开间 29×17 一层大殿（深色橡木立柱、暖光花格窗、正中 3 格大门与蓝金匾额、外挑青白斗拱带）+ 一层重檐大屋顶与抱厦歇山小顶；二层内收 21×11 殿身（平座木栏、御匾、暖光花窗）+ 上层重檐歇山（反宇曲线、飞檐翘角、发光正脊与鸱吻、檐角白玉纸灯笼）；东西各 12 格长廊；东西各一座 9×9 重檐二层角楼，内梯直通二层观景阁。"],
        ["天象与仙岛", "y 26–58", "主殿正脊上方悬浮 1 大 1 中 2 小发光梦境光环（珠光蛙明灯 + 海晶灯）；后侧错落悬浮 4 座倒锥岩体仙岛（2 座发光垂柳岛 + 2 座樱花仙岛），配琉璃飞瀑与缭绕云气。"],
    ],
    widths=[3.2, 2.6, 10.0], font_size=9.5, first_col_bold=True,
)

h3("材料配比")
table(
    ["部位", "主要方块"],
    [
        ["青绿琉璃瓦（反宇飞檐）", "海晶砖 / 氧化切制铜 / 海晶 / 诡异木板，及对应楼梯与半砖；檐口与暗檐底用暗海晶石"],
        ["发光屋脊与光环", "海晶灯 / 珠光蛙明灯 / 末地烛 / 海晶墙"],
        ["檐下与廊下灯笼", "荧石灯笼 northstar:glowstone_lantern（吊挂 58 + 落地 8）"],
        ["台基 / 拱桥 / 假山 / 园路", "石砖 / 安山岩 / 磨制安山岩 / 裂纹石砖 / 苔藓石砖 / 深板岩砖 / northstar:moon_stone_bricks"],
        ["汉白玉栏杆与斗拱白饰", "平滑石英 / 石英柱 / 錾制石英 / 闪长岩墙"],
        ["深色木构与格栅暖窗", "深色橡木原木 / 深色橡木木板 / 云杉木板 / 云杉栅栏 / 云杉活板门 / 赭黄蛙明灯"],
        ["园林植被", "梦眠之草 / 月之花 / 温泉 / 苔藓块 / 云杉树叶 / 杜鹃树叶 / 垂滴藤 / 樱花树叶 / 竹子 / 睡莲"],
    ],
    widths=[4.6, 11.2], font_size=9.5, first_col_bold=True,
)

figure(os.path.join(IMG, "iso.png"), 9.5, "梦眠神殿 · 四分之三视图：三层台基 → 重檐主殿 → 东西角楼 → 悬浮仙岛与梦境光环")
figure(os.path.join(IMG, "front.png"), 14.0, "梦眠神殿 · 正视图：对称主轴、飞檐翘角与顶部四座悬浮仙岛")

para("核心交互：内殿正中高台供奉激活态的 moon_spirit_altar[active=true]，配月轮圣像"
     "（星核 / 月蓝宝石块 / 金块 / 月蓝宝石晶体）。也就是说，玩家搬回家的不是一堆好看的方块，"
     "而是一台能重新分配「月灵丹」服用次数的机器。")

h2("3.2  梦眠祭坛  dreamsleep_altar", "")
para("定位：玩家自己造的小神龛，7×3×7，供奉月明珠召来梦眠月鹿。", indent=False, bold=True)
bullets([
    "获取方式：手持月明珠对梦眠之草右键，现场放下 NBT 结构（17 格去皮月华原木 + 12 格月华木板 + 8 格月华树叶 + 1 格梦眠祭坛），消耗 1 颗月明珠，月明珠变成破损明珠。不参与世界生成。",
    "使用规则：手持月明珠右键祭坛 → 消耗 1 颗、生成梦眠月鹿。只在天黑后可用（固定时间维度按 13000–23000 判定）；128 格内已有存活的月鹿则拒绝召唤，所以不会叠 Boss。",
    "仪式收尾：祭坛放光 40 tick 后自毁，且不掉落自身——一次性消耗品。",
    "氛围：末地烛与女巫粒子构成的月光从祭坛升起，青色符文是画面唯一发光体。",
])

h2("3.3  月灵石坛  moon_spirit_altar", "")
para("定位：神殿内殿供奉的方块，负责把「月灵丹」的服用次数还给你。", indent=False, bold=True)
bullets([
    "状态：单方块 + active 布尔属性（激活 / 失活两套模型），放置时永远是激活态。",
    "交互规则（全部服务端判定）：失活 → 提示「已失去灵力」；已吃满 5 次 → 提示「容纳不下」且祭坛不消耗；此刻本来就能服（还没吃或被赐福过）→ 提示「先服一枚再来」；刚吃过、正被挡住 → 赐福：重新允许服用，祭坛随即失活。",
    "设计取舍：做成一个方块 + 布尔属性而不是像蜂箱那样拆成两个方块，是为了避免多余的物品、掉落与存档迁移问题；blockstates 里按 active 指向两套模型即可。",
])

# ================================================================ 四、火星
doc.add_page_break()
h1("火星 · 阿瑞斯祭坛", "四")
para("定位：单方块召唤物，火星 Boss「熔核巨像 · 阿瑞斯」的开关。", indent=False, bold=True)
bullets([
    "形态：一个方块（ares_altar），3.5 硬度、需要正确工具、非完整方块（noOcclusion），贴图为 ares_altar_side / ares_altar_top。",
    "用法：手持熔岩桶右键 → 消耗熔岩（手上变回空桶），祭坛上方生成阿瑞斯。祭坛位置就是 Boss 的领域中心，领域半径 48 格；48 格内已有阿瑞斯时不再重复召唤。",
    "材质：黑曜质基底（#181010 / #201818 / #483038），三条余烬裂纹（#783818 / #c07838）只在凹槽周围，顶面最暗、裂纹最亮，其余全哑光。",
    "美术语言：它要表达的是「喂进去的岩浆去哪了」——顶面一格凹槽是倒岩浆的地方，所以顶面必须比侧面更暗，裂纹必须比周围更亮。",
])
callout("与建筑的关系",
        "阿瑞斯祭坛是单方块，不是建筑。列在这里是因为它在玩法上是「Boss 场地」的最小形态——"
        "玩家把它放在哪儿，48 格领域就在哪儿展开，等于自己划了一块战场。")

# ================================================================ 五、水星
doc.add_page_break()
h1("水星 · 两座 Boss 场地", "五")
para("水星目前的两处 Boss 场地由指令建造助手（MercuryArenaBuilder）当场搭出来，不是世界生成。"
     "这是过渡方案：设计案要求的结构本该走结构 JSON，但那两套布局要先定稿，"
     "所以先用指令把形状搭出来，让战斗能测、方块能验收；结构定稿后把同一套形状搬进正式流程，玩法代码不用改。")

h2("5.1  晨昏线竞技场  messenger_arena", "")
bullets([
    "形态：半径 24 的圆形硬地面 + 外圈 3 格高围墙；地面方块是 messenger_arena_tile，不可破坏（强度 -1）。",
    "细节：场地正上方 4 格会被清空，防止树木或地形把冲刺路线堵死；围墙高度刻意只有 3 格——够撞，不够挡视线，因为「撞墙硬直」是墨丘利乌斯战的核心机制。",
    "入口：中央祭坛 mercurius_altar（BossAltarBlock），64 格内已有 Boss 时拒绝召唤。",
])

h2("5.2  双面神殿  janus_temple", "")
bullets([
    "形态：24×24×20 的两层建筑。下层封闭（8 格高、四面墙、南面 2×3 门洞，安全但没有窗），上层露天（只有 3 格高女儿墙，直接受昼夜与太阳风暴影响）。",
    "分层逻辑：这是雅努斯「双面」设定的建筑表达——下层是庇护所，上层是赌命场。甲板中间留 6×6 的洞作为上下通道。",
    "材料：janus_temple_brick，同样不可破坏，并挂在 boss_arena 方块标签上。",
])

# ================================================================ 六、附录
doc.add_page_break()
h1("附录", "六")

h2("A  生成参数总表", "")
table(
    ["建筑", "群系", "稀有度", "高度区间", "体量"],
    [
        ["云港遗迹", "4 个金星群系", "1/120", "200–280", "21×15×21"],
        ["酸泵站", "4 个金星群系", "1/90", "190–270", "13×9×13"],
        ["高压观测塔", "4 个金星群系", "1/140", "200–240", "11×32×11"],
        ["真菌苗圃", "4 个金星群系", "1/100", "200–270", "11×5×11"],
        ["坠毁飞艇", "4 个金星群系", "1/110", "210–290", "19×4×5"],
        ["熔管城市", "酸潮滩 / 真菌森林 / 金属霜高地", "1/500", "190–240", "41×16×41"],
        ["启明星祭坛", "4 个金星群系", "1/400", "270–300", "9×6×9"],
        ["梦眠神殿", "月球：#northstar:moon_biomes", "spacing 64", "地表", "101×70×79"],
    ],
    widths=[3.3, 5.5, 2.2, 2.3, 2.5], font_size=9.5, first_col_bold=True,
)
para("注：「4 个金星群系」指云岛群岛 cloud_archipelago、酸潮滩 acid_flats、真菌森林 fungal_forest、"
     "金属霜高地 metal_frost_highlands。熔管长廊 lava_tube_galleries 不生成任何结构。", size=9, color=GREY)

h2("B  战利品速查（11 张箱子表）", "")
table(
    ["箱子表", "关键产出"],
    [
        ["cloud_harbor", "耐酸合金板 20 / 史前合金 10 / 云帆膜 15 / 云图残页 8 / 弹道校准器 5 / 面包 25"],
        ["cloud_harbor_calibrator", "弹道校准器 ×1（保底）+ 钨片 / 硫晶 / 面包"],
        ["acid_pump_station", "耐酸合金板 15 / 钨片 25 / 硫晶 20 / 酸囊 15"],
        ["observation_tower", "气压计 8 / 压力阀 6 / 钨片 25 / 面包 25"],
        ["observation_tower_calibrator", "弹道校准器 ×1（保底）"],
        ["fungal_nursery", "菌丝 25 / 孢子糖浆 20 / 烤巨菇 20 / 真菌剪 8"],
        ["crashed_airship", "云帆膜 25 / 钨片 20 / 云图残页 12 / 云钩 6"],
        ["crashed_airship_core", "气囊核心 75% / 空 25%"],
        ["lava_tube_city", "耐酸合金板 20 / 熔腺 18 / 核心碎片 12 / 硫晶 20 / 面包 20"],
        ["lava_tube_city_boss", "硫心 10 / 阿佛洛狄忒之泪 12 / 史前合金 25 / 启明星核 6"],
        ["phosphoros_altar", "启明星核 15 / 史前合金 25 / 阿佛洛狄忒之泪 10"],
    ],
    widths=[5.2, 10.6], font_size=9, first_col_bold=True,
)

h2("C  召唤链：建筑在哪一步", "")
table(
    ["Boss", "召唤道具", "开关 / 场地", "关联建筑"],
    [
        ["涅斐勒", "鲸骨号角 whale_bone_horn", "道具直接使用", "云港遗迹 / 坠毁飞艇（材料来源）"],
        ["赫菲斯托斯", "压力阀 pressure_valve", "塔底使用", "高压观测塔"],
        ["阿佛洛狄忒", "硫心 sulfur_heart", "特定位置使用", "熔管城市（Boss 表 + 战场）"],
        ["梦眠月鹿", "月明珠 moon_pearl", "梦眠祭坛", "月球 · 梦眠祭坛"],
        ["阿瑞斯", "熔岩桶（右键祭坛）", "阿瑞斯祭坛", "火星 · 阿瑞斯祭坛（单方块）"],
        ["墨丘利乌斯 / 雅努斯", "各自主祭坛", "晨昏线竞技场 / 双面神殿", "水星 · 两座场地"],
    ],
    widths=[3.2, 4.2, 4.0, 4.2], font_size=9, first_col_bold=True,
)

h2("D  已知待修与占位（阅读时请留意）", "")
bullets([
    "金星七座结构：全部是 Feature 手摆，没有 NBT 模板、没有 structure_set，实际尺寸小于最初设计草案。",
    "熔管城市：四角立柱与圆台之间有 5 格空隙、底下是空气，会生成悬空的柱子；另外世界生成是露天的，没有「熔管」顶盖。",
    "酸泵站：泵体是磨制深板岩占位，原本的「投入材料修复泵站」玩法随压力机器体系一起移除。",
    "启明星祭坛：结局的多方块触发逻辑尚未接入，目前只有箱子回报。",
    "梦眠祭坛：一次性、召唤后 40 tick 自毁且不掉落；只在夜间可用。",
    "水星两座场地：由建造助手指令搭建，不是世界生成；结构 JSON 定稿后会迁移。",
], size=10)

hr()
para("本文档由工程内的 tools/gen-structure-doc.py 生成。若建筑体量或生成参数有改动，"
     "改源码后重跑该脚本即可保持一致。", size=9, color=GREY, indent=False)

doc.save(OUT)
print("saved:", OUT)
print("paragraphs:", len(doc.paragraphs), "tables:", len(doc.tables))
