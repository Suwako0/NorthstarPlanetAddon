"""查清重复项的具体差别：id、贴图、以及北极星那边到底有没有对应流体/方块。"""

import json
import os
import zipfile

ROOT = r"D:\game\mod\NorthstarPlanetAddon"
NS_JAR = os.path.join(ROOT, r"libs\northstar-0.6.5+1.21.1.jar")
OUR_JAR = os.path.join(ROOT, r"build", "libs", "northstar_planet_addon-1.0.0.jar")

KEYWORDS = ["tungsten", "acid", "strawberr"]


def names(zf):
    return zf.namelist()


with zipfile.ZipFile(NS_JAR) as ns, zipfile.ZipFile(OUR_JAR) as ours:
    for kw in KEYWORDS:
        print("=" * 70)
        print("关键词:", kw)
        print("-- Northstar (item model / block model / fluid) --")
        for n in names(ns):
            if kw in n and n.endswith(".json") and (
                    "models/item" in n or "models/block" in n or "blockstates" in n):
                print("  ", n)
        print("-- Northstar 流体 --")
        for n in names(ns):
            if kw in n and ("fluid" in n.lower()):
                print("  ", n)
        print("-- 本模组 --")
        for n in names(ours):
            if kw in n and n.endswith(".json") and (
                    "models/item" in n or "models/block" in n or "blockstates" in n):
                print("  ", n)
