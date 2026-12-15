#!/usr/bin/env python3
"""把 structure NBT 渲染成等轴测预览图（不依赖 Minecraft）。

用法：
    python tools/render-structure-preview.py <in.nbt> <out.png> [--scale 6]

只做 painter's algorithm 三面着色，够判断体量、层次与配色是否对得上参考图。
"""
import gzip
import struct
import sys
from PIL import Image, ImageDraw

COLORS = {
    "minecraft:stone": (122, 122, 122),
    "minecraft:polished_diorite": (188, 184, 192),
    "minecraft:polished_andesite": (150, 150, 156),
    "minecraft:stone_bricks": (140, 140, 140),
    "minecraft:smooth_quartz": (233, 229, 221),
    "minecraft:deepslate_tiles": (67, 67, 76),
    "minecraft:deepslate_tile": (67, 67, 76),
    "minecraft:deepslate_bricks": (84, 84, 94),
    "minecraft:deepslate_tile_stairs": (67, 67, 76),
    "minecraft:polished_deepslate": (48, 48, 56),
    "minecraft:polished_deepslate_wall": (48, 48, 56),
    "minecraft:polished_diorite_stairs": (188, 184, 192),
    "minecraft:polished_andesite_stairs": (150, 150, 156),
    "minecraft:stripped_spruce_log": (200, 168, 116),
    "minecraft:spruce_planks": (150, 112, 63),
    "minecraft:spruce_fence": (150, 112, 63),
    "minecraft:spruce_door": (122, 90, 52),
    "minecraft:sea_lantern": (191, 238, 230),
    "minecraft:light_blue_stained_glass": (143, 215, 234),
    "minecraft:lantern": (255, 217, 138),
    "minecraft:white_concrete": (232, 232, 232),
    "minecraft:grass_block": (111, 170, 79),
    "minecraft:moss_block": (90, 122, 58),
    "minecraft:water": (63, 111, 168),
    "minecraft:mossy_cobblestone": (122, 138, 106),
    "minecraft:cobblestone": (138, 138, 138),
    "minecraft:short_grass": (111, 170, 79),
    "minecraft:poppy": (216, 74, 74),
    "northstar_planet_addon:moonlight_log": (176, 168, 192),
    "northstar_planet_addon:moonlight_leaves": (72, 200, 160),
    "northstar_planet_addon:dreamsleep_altar": (58, 48, 80),
    "northstar_planet_addon:moon_bloom": (224, 168, 58),
    "minecraft:smooth_stone": (168, 168, 168),
    "minecraft:oxeye_daisy": (232, 232, 224),
}
FALLBACK = (150, 150, 150)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def color_of(name):
    """未知方块退到母方块的颜色（_stairs / _wall / _slab / _fence / _door 去掉后缀再查）。"""
    if name in COLORS:
        return COLORS[name]
    for suf in ("_stairs", "_slab", "_wall", "_fence", "_door", "_trapdoor"):
        if name.endswith(suf) and name[: -len(suf)] in COLORS:
            return COLORS[name[: -len(suf)]]
    return FALLBACK


def read_nbt(path):
    d = gzip.open(path, "rb").read()
    i = 0

    def rd(fmt):
        nonlocal i
        v = struct.unpack_from(fmt, d, i)
        i += struct.calcsize(fmt)
        return v[0]

    def rstr():
        nonlocal i
        n = struct.unpack_from(">H", d, i)[0]
        i += 2
        s = d[i:i + n].decode("utf-8")
        i += n
        return s

    def rpay(t):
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
            return rstr()
        if t == 9:
            et = d[i]
            i += 1
            n = rd(">i")
            return [rpay(et) for _ in range(n)]
        if t == 10:
            out = {}
            while True:
                tt = d[i]
                i += 1
                if tt == 0:
                    break
                nm = rstr()
                out[nm] = rpay(tt)
            return out
        if t == 11:
            n = rd(">i")
            v = struct.unpack_from(">%di" % n, d, i)
            i += 4 * n
            return list(v)
        raise ValueError(t)

    t = d[i]
    i += 1
    rstr()
    return rpay(t)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    scale = 6
    if "--scale" in sys.argv:
        scale = int(sys.argv[sys.argv.index("--scale") + 1])
    root = read_nbt(src)
    size = root["size"]
    pal = root["palette"]
    cells = {}
    flip = "--front" in sys.argv
    D_TMP = size[2]
    for b in root["blocks"]:
        x, y, z = b["pos"]
        name = pal[b["state"]]["Name"]
        if name in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
            continue          # 空气不画，否则整块场地被灰块填满
        cells[(x, y, D_TMP - 1 - z if flip else z)] = name
    print(f"size={size} blocks={len(cells)} flip_z={flip}")

    ts = scale
    th = scale + 1  # 垂直方向略高，读起来更像方块

    if "--elevation" in sys.argv:
        # 正交立面（从 -Z 看）：只做深度着色，用来核对坡度与比例
        img = Image.new("RGB", (size[0] * ts, size[1] * th + 8), (26, 30, 44))
        drw = ImageDraw.Draw(img)
        zmax = size[2]
        for (x, y, z) in sorted(cells.keys(), key=lambda p: -p[2]):
            col = color_of(cells[(x, y, z)])
            f = 0.45 + 0.55 * (z / zmax)          # 越靠前越亮
            px = x * ts
            py = (size[1] - 1 - y) * th
            drw.rectangle([px, py, px + ts - 1, py + th - 1], fill=shade(col, f))
        img.save(dst)
        print(f"wrote {dst} ({img.width}x{img.height}) elevation=front")
        return

    def P(x, y, z):
        return ((x - z) * ts, (x + z) * ts // 2 - y * th)

    pts = [P(x, y, z) for (x, y, z) in cells]
    minx = min(p[0] for p in pts) - ts * 2
    maxx = max(p[0] for p in pts) + ts * 2
    miny = min(p[1] for p in pts) - th * 3
    maxy = max(p[1] for p in pts) + th * 2
    img = Image.new("RGB", (maxx - minx, maxy - miny), (26, 30, 44))
    drw = ImageDraw.Draw(img)

    order = sorted(cells.keys(), key=lambda p: (p[0] + p[2], p[1]))
    for (x, y, z) in order:
        name = cells[(x, y, z)]
        col = color_of(name)
        ox, oy = -minx, -miny
        def Q(a, b, c):
            p = P(a, b, c)
            return (p[0] + ox, p[1] + oy)
        top = [Q(x, y + 1, z), Q(x + 1, y + 1, z), Q(x + 1, y + 1, z + 1), Q(x, y + 1, z + 1)]
        right = [Q(x + 1, y, z), Q(x + 1, y, z + 1), Q(x + 1, y + 1, z + 1), Q(x + 1, y + 1, z)]
        front = [Q(x, y, z + 1), Q(x + 1, y, z + 1), Q(x + 1, y + 1, z + 1), Q(x, y + 1, z + 1)]
        drw.polygon(front, fill=shade(col, 0.72))
        drw.polygon(right, fill=shade(col, 0.55))
        drw.polygon(top, fill=shade(col, 1.0))
    img.save(dst)
    print(f"wrote {dst} ({img.width}x{img.height})")


if __name__ == "__main__":
    main()
