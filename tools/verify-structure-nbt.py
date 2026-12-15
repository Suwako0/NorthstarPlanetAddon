#!/usr/bin/env python3
"""structure NBT 静态校验器 —— 不开游戏就能查出 80% 的结构问题。

用法：
    python tools/verify-structure-nbt.py <file.nbt> [--open BOX ...]

检查项：
  1  解析完整性（DataVersion / size / palette / blocks / entities）
  2  坐标越界、palette 索引越界
  3  方块 id 格式；模组方块必须能在 NMABlocks.java 的注册里找到
  4  必填属性（门 / 台阶 / 栅栏 / 墙 / 树叶 / 灯笼 / 水）
  5  门：每扇 half=lower 上方必须是同一扇 half=upper
  6  灯笼：hanging=true 上方要有支撑，hanging=false 下方要有支撑
  7  水：每块水下方必须有实块（否则放置后往下漏）
  8  树叶：结构里必须 persistent=true（否则会 decay）
  9  空腔：--open 指定的包围盒必须是空气块（没写 air = 落地后保留原地形）
 10  底板：y=0 的覆盖率（防止结构悬空）

--open 写法：x0,y0,z0,x1,y1,z1
"""
import gzip
import re
import struct
import sys
from pathlib import Path

MOD = "northstar_planet_addon"

REQUIRED_PROPS = {
    "minecraft:spruce_door": {"facing", "half", "hinge", "open", "powered"},
    "minecraft:deepslate_tile_stairs": {"facing", "half", "shape", "waterlogged"},
    "minecraft:polished_diorite_stairs": {"facing", "half", "shape", "waterlogged"},
    "minecraft:polished_andesite_stairs": {"facing", "half", "shape", "waterlogged"},
    "minecraft:spruce_fence": {"north", "east", "south", "west"},
    "minecraft:polished_deepslate_wall": {"north", "east", "south", "west", "up",
                                          "waterlogged"},
    "minecraft:lantern": {"hanging", "waterlogged"},
    "northstar_planet_addon:moonlight_leaves": {"persistent", "distance", "waterlogged"},
    "minecraft:water": {"level"},
}

AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}


def read_nbt(path):
    d = gzip.open(path, "rb").read()
    i = 0

    def rd(f):
        nonlocal i
        v = struct.unpack_from(f, d, i)
        i += struct.calcsize(f)
        return v[0]

    def rs():
        nonlocal i
        n = struct.unpack_from(">H", d, i)[0]
        i += 2
        s = d[i:i + n].decode()
        i += n
        return s

    def rp(t):
        nonlocal i
        if t == 1:
            return rd(">b")
        if t == 2:
            return rd(">h")
        if t == 3:
            return rd(">i")
        if t == 4:
            return rd(">q")
        if t == 5:
            return rd(">f")
        if t == 6:
            return rd(">d")
        if t == 7:
            n = rd(">i")
            v = d[i:i + n]
            i += n
            return v
        if t == 8:
            return rs()
        if t == 9:
            et = d[i]
            i += 1
            n = rd(">i")
            return [rp(et) for _ in range(n)]
        if t == 10:
            o = {}
            while True:
                tt = d[i]
                i += 1
                if tt == 0:
                    break
                k = rs()
                o[k] = rp(tt)
            return o
        if t == 11:
            n = rd(">i")
            v = struct.unpack_from(">%di" % n, d, i)
            i += 4 * n
            return list(v)
        raise ValueError(t)

    t = d[i]
    i += 1
    rs()
    return rp(t)


def mod_block_registry(repo: Path):
    """从 NMABlocks.java 抽出模组已注册的方块名。"""
    names = set()
    for java in repo.glob("src/main/java/**/NMABlocks.java"):
        text = java.read_text(encoding="utf-8")
        for m in re.finditer(r'\.register\w*\(\s*"([a-z0-9_]+)"', text):
            names.add(m.group(1))
    return names


def parse_boxes(argv):
    boxes = []
    for i, a in enumerate(argv):
        if a == "--open" and i + 1 < len(argv):
            boxes.append(tuple(int(v) for v in argv[i + 1].split(",")))
    return boxes


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    path = Path(sys.argv[1])
    boxes = parse_boxes(sys.argv)
    repo = Path(__file__).resolve().parent.parent
    problems, warns = [], []

    root = read_nbt(path)
    for key in ("DataVersion", "size", "palette", "blocks", "entities"):
        if key not in root:
            problems.append(f"根节点缺 {key}")
    if problems:
        print("\n".join(problems))
        return 1

    sx, sy, sz = root["size"]
    pal = root["palette"]
    blocks = root["blocks"]
    cells = {}
    for b in blocks:
        x, y, z = b["pos"]
        cells[(x, y, z)] = b["state"]

    print(f"文件      {path}")
    print(f"尺寸      {sx} × {sy} × {sz}（{sx * sy * sz:,} 格）")
    print(f"方块      {len(blocks):,} 块 · palette {len(pal)} 项 · "
          f"{len({p['Name'] for p in pal})} 种 id · DataVersion {root['DataVersion']}")
    print(f"填充率    {len(blocks) / (sx * sy * sz) * 100:.1f}%\n")

    # 2 越界与索引
    for b in blocks:
        x, y, z = b["pos"]
        if not (0 <= x < sx and 0 <= y < sy and 0 <= z < sz):
            problems.append(f"坐标越界 {b['pos']}")
        if not (0 <= b["state"] < len(pal)):
            problems.append(f"palette 索引越界 state={b['state']}")

    # 3 id 合法性
    registry = mod_block_registry(repo)
    ids = {p["Name"] for p in pal}
    for n in ids:
        if not re.match(r"^[a-z0-9_]+:[a-z0-9_/]+$", n):
            problems.append(f"方块 id 格式非法：{n}")
        if n.startswith(MOD + ":"):
            short = n.split(":", 1)[1]
            if registry and short not in registry:
                problems.append(f"模组方块未在 NMABlocks 注册：{n}")
    print(f"模组方块  {sorted(n for n in ids if n.startswith(MOD + ':'))}")

    # 4 必填属性
    for p in pal:
        need = REQUIRED_PROPS.get(p["Name"])
        if need:
            have = set((p.get("Properties") or {}).keys())
            miss = need - have
            if miss:
                problems.append(f"{p['Name']} 缺属性 {sorted(miss)}")

    # 5 门配对 / 6 灯笼支撑 / 7 水下方 / 8 树叶
    for p in pal:
        props = p.get("Properties") or {}
        name = p["Name"]
        if name.endswith("_door") and props.get("half") == "lower":
            positions = [k for k, s in cells.items() if pal[s]["Name"] == name
                         and (pal[s].get("Properties") or {}) == props]
            for (x, y, z) in positions:
                above = cells.get((x, y + 1, z))
                if above is None:
                    problems.append(f"门缺上半扇 @({x},{y},{z})")
                elif pal[above]["Name"] != name or \
                        (pal[above].get("Properties") or {}).get("half") != "upper":
                    problems.append(f"门上半扇不是同一扇 @({x},{y},{z})")
        if name == "minecraft:lantern":
            positions = [k for k, s in cells.items() if pal[s]["Name"] == name
                         and (pal[s].get("Properties") or {}) == props]
            for (x, y, z) in positions:
                if props.get("hanging") == "true":
                    if (x, y + 1, z) not in cells:
                        problems.append(f"悬挂灯笼上方无支撑 @({x},{y},{z})")
                else:
                    if (x, y - 1, z) not in cells:
                        problems.append(f"落地灯笼下方无支撑 @({x},{y},{z})")
        if name == "minecraft:water":
            positions = [k for k, s in cells.items() if pal[s]["Name"] == name]
            for (x, y, z) in positions:
                if y == 0:
                    continue
                if (x, y - 1, z) not in cells:
                    problems.append(f"水下方空洞（会往下漏）@({x},{y},{z})")
        if name.endswith("_leaves"):
            if props.get("persistent") != "true":
                problems.append(f"树叶未设 persistent=true（会 decay）")

    # 9 空腔
    for (x0, y0, z0, x1, y1, z1) in boxes:
        filled = []
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    st = cells.get((x, y, z))
                    if st is not None and pal[st]["Name"] not in AIR:
                        filled.append((x, y, z, pal[st]["Name"]))
        tag = f"[{x0},{y0},{z0}..{x1},{y1},{z1}]"
        if filled:
            problems.append(f"空腔 {tag} 内有 {len(filled)} 块非空气（落地会保留地形，"
                            f"例如 {filled[0][3]} @{filled[0][:3]}）")
        else:
            print(f"空腔 {tag} 为空 ✓")

    # 10 底板覆盖率
    base = sum(1 for (x, y, z) in cells if y == 0)
    cov = base / (sx * sz) * 100
    print(f"y=0 底板 . {base:,} 块 / {sx * sz:,} 格 = {cov:.1f}%")
    if cov < 95:
        warns.append(f"y=0 底板覆盖 {cov:.1f}%，落地处可能露空或悬空")

    air_count = sum(1 for _, s in cells.items() if pal[s]["Name"] in AIR)
    print(f"空气块    {air_count:,}（用于清空结构内部）\n")

    for w in warns:
        print(f"WARN  {w}")
    if problems:
        print(f"\nFAIL  {len(problems)} 项：")
        for p in problems[:40]:
            print("  -", p)
        if len(problems) > 40:
            print(f"  … 另有 {len(problems) - 40} 项")
        return 1
    print("PASS  全部检查通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
