"""把与 Northstar Redux 重复的物品/方块统一改为北极星原版。

重复清单（按中文名比对得出）：
    mars_strawberry       火星草莓  -> northstar:martian_strawberry
    sulfuric_acid_bucket  硫酸桶    -> northstar:sulfuric_acid_bucket
    tungsten_plate        钨板      -> northstar:tungsten_sheet
    tungsten_block        钨块      -> northstar:tungsten_block   (方块 + BlockItem)
    sulfuric_acid         硫酸      -> northstar:sulfuric_acid    (流体 + 液体方块)

用法：
    python tools/merge_duplicates.py           只扫描并打印
    python tools/merge_duplicates.py --apply   执行改写与删除
"""

import json
import os
import sys

ROOT = r"D:\game\mod\NorthstarPlanetAddon"
RES = os.path.join(ROOT, r"src\main\resources")
ASSETS = os.path.join(RES, r"assets\northstar_planet_addon")
DATA = os.path.join(RES, r"data\northstar_planet_addon")
APPLY = "--apply" in sys.argv

# 我们 id -> 北极星 id（同一张表同时用于 item / block / fluid 引用）
MAP = {
    "northstar_planet_addon:mars_strawberry": "northstar:martian_strawberry",
    "northstar_planet_addon:sulfuric_acid_bucket": "northstar:sulfuric_acid_bucket",
    "northstar_planet_addon:tungsten_plate": "northstar:tungsten_sheet",
    "northstar_planet_addon:tungsten_block": "northstar:tungsten_block",
    "northstar_planet_addon:sulfuric_acid": "northstar:sulfuric_acid",
}

# 要删掉的资产（路径相对 assets/northstar_planet_addon）
KILL_ASSETS = [
    "models/item/tungsten_plate.json",
    "textures/item/tungsten_plate.png",
    "models/item/tungsten_block.json",
    "models/block/tungsten_block.json",
    "blockstates/tungsten_block.json",
    "textures/block/tungsten_block.png",
    "models/item/mars_strawberry.json",
    "textures/item/mars_strawberry.png",
    "models/item/sulfuric_acid_bucket.json",
    "textures/item/sulfuric_acid_bucket.png",
    "blockstates/sulfuric_acid.json",
    "models/block/sulfuric_acid.json",
    "textures/block/sulfuric_acid_still.png",
    "textures/block/sulfuric_acid_flow.png",
    "textures/block/sulfuric_acid_still.png.mcmeta",
    "textures/block/sulfuric_acid_flow.png.mcmeta",
]

# 数据文件里要删掉的配方（产物是我们自己的重复物品，改完后会变成「用A造A」的循环配方）
KILL_RECIPES = [
    "recipe/tungsten_block.json",            # 9 northstar 锭 -> 我们的块（块已删）
    "recipe/tungsten_ingot_from_block.json",  # 我们的块 -> 9 锭（块已删）
    "loot_table/blocks/tungsten_block.json",  # 方块没了，掉落表悬空
]

# 改完引用后会变成「我们命名空间里重复声明北极星流体/方块」的标签文件，一并删
KILL_TAGS = [
    "tags/block/needs_tungsten_tool.json",
]


def rewrite_refs():
    changed = {}
    for base in (RES,):
        for dirpath, _dirnames, filenames in os.walk(base):
            for name in filenames:
                if not name.endswith(".json"):
                    continue
                path = os.path.join(dirpath, name)
                try:
                    with open(path, encoding="utf-8") as fh:
                        text = fh.read()
                except UnicodeDecodeError:
                    continue
                original = text
                for old, new in MAP.items():
                    text = text.replace(old, new)
                if text != original:
                    changed[os.path.relpath(path, base)] = sum(
                        1 for old in MAP if old in original)
                    if APPLY:
                        with open(path, "w", encoding="utf-8") as fh:
                            fh.write(text)
    return changed


def kill_files():
    removed = []
    for rel in KILL_ASSETS:
        path = os.path.join(ASSETS, rel)
        if os.path.exists(path):
            if APPLY:
                os.remove(path)
            removed.append(rel)
    for rel in KILL_RECIPES:
        path = os.path.join(DATA, rel)
        if os.path.exists(path):
            if APPLY:
                os.remove(path)
            removed.append("data/" + rel)
    for rel in KILL_TAGS:
        path = os.path.join(DATA, rel)
        if os.path.exists(path):
            if APPLY:
                os.remove(path)
            removed.append("data/" + rel)
    return removed


def scan_java():
    hits = []
    for dirpath, _d, files in os.walk(os.path.join(ROOT, r"src\main\java")):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as fh:
                for lineno, line in enumerate(fh, 1):
                    if any(token in line for token in (
                            "MARS_STRAWBERRY", "SULFURIC_ACID", "sulfuric_acid",
                            "TUNGSTEN_BLOCK", "TUNGSTEN_PLATE", "tungsten_plate",
                            "mars_strawberry", "tungsten_block")):
                        hits.append("%s:%d  %s" % (os.path.relpath(path, ROOT), lineno, line.strip()[:110]))
    return hits


refs = rewrite_refs()
removed = kill_files()
java_hits = scan_java()

print("=== JSON 引用改动 (%s) ===" % ("已写入" if APPLY else "仅预览"))
for path in sorted(refs):
    print("  ", path)
print("共 %d 个文件" % len(refs))
print()
print("=== 删除文件 (%s) ===" % ("已删除" if APPLY else "仅预览"))
for path in removed:
    print("  ", path)
print("共 %d 个" % len(removed))
print()
print("=== 需要手工改的 Java (%d 处) ===" % len(java_hits))
for hit in java_hits:
    print("  ", hit)
