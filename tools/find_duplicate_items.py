"""找出本模组与 Northstar Redux 重复注册的物品。

判定依据：两个 jar 的 zh_cn 语言文件里，同一条中文名对应两个不同 id → 重复。
（只按 basename 比对会误伤，比如两边的 tungsten_block 可能一个是方块一个是装饰。）

用法：python tools/find_duplicate_items.py
"""

import json
import os
import zipfile

ROOT = r"D:\game\mod\NorthstarPlanetAddon"
NS_JAR = os.path.join(ROOT, r"libs\northstar-0.6.5+1.21.1.jar")
OURS = [p for p in [
    os.path.join(ROOT, "build", "libs", "northstar_planet_addon-1.0.0.jar")
] if os.path.exists(p)]

NS_LANG = "assets/northstar/lang/zh_cn.json"
OUR_LANG = "assets/northstar_planet_addon/lang/zh_cn.json"


def load_lang(jar_path, entry):
    with zipfile.ZipFile(jar_path) as zf:
        if entry not in zf.namelist():
            return {}
        return json.loads(zf.read(entry).decode("utf-8"))


def items(lang, namespace):
    out = {}
    for key, value in lang.items():
        if key.startswith("item." + namespace + "."):
            out[key.split(".", 2)[2]] = value
    return out


ours_lang = load_lang(OURS[0], OUR_LANG)
ns_lang = load_lang(NS_JAR, NS_LANG)

ours_items = items(ours_lang, "northstar_planet_addon")
ns_items = items(ns_lang, "northstar")
ns_by_name = {}
for item_id, name in ns_items.items():
    ns_by_name.setdefault(name, []).append(item_id)

print("本模组物品 %d 个 / Northstar 物品 %d 个" % (len(ours_items), len(ns_items)))
print()
print("%-34s %-18s %-22s" % ("本模组 id", "中文名", "北极星对应 id"))
print("-" * 80)
dupes = []
for item_id, name in sorted(ours_items.items()):
    if name in ns_by_name:
        ns_ids = ns_by_name[name]
        dupes.append((item_id, name, ns_ids))
        print("%-34s %-18s %-22s" % (item_id, name, ", ".join(ns_ids)))
if not dupes:
    print("(无同名重复)")
print()
print("合计重复 %d 项" % len(dupes))
