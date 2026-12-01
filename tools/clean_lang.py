"""清掉已删除物品/方块/流体的语言键（JSON 解析后重写，避免手工删行删出语法错误）。"""

import json
import os

ROOT = r"D:\game\mod\NorthstarPlanetAddon"
LANG_DIR = os.path.join(ROOT, r"src\main\resources\assets\northstar_planet_addon\lang")

DEAD = [
    "item.northstar_planet_addon.tungsten_plate",
    "item.northstar_planet_addon.tungsten_block",
    "block.northstar_planet_addon.tungsten_block",
    "item.northstar_planet_addon.mars_strawberry",
    "item.northstar_planet_addon.mars_strawberry.tooltip",
    "item.northstar_planet_addon.sulfuric_acid_bucket",
    "block.northstar_planet_addon.sulfuric_acid",
    "fluid_type.northstar_planet_addon.sulfuric_acid",
    "fluid.northstar_planet_addon.sulfuric_acid",
    "fluid.northstar_planet_addon.flowing_sulfuric_acid",
]

for name in ("zh_cn.json", "en_us.json"):
    path = os.path.join(LANG_DIR, name)
    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
    removed = [key for key in DEAD if key in data]
    for key in removed:
        del data[key]
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    print("%s: 删除 %d 条 -> %s" % (name, len(removed), ", ".join(k.split(".")[-1] for k in removed)))
