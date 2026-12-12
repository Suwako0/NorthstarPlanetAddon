# palette.py - 从 mod jar 与工程资源里实测方块贴图的平均色与 L 明度。
# 用法: python .research/moonsleep/palette.py
import zipfile, io, os, json
from PIL import Image

NS_JAR = (r'C:\Users\55632\.gradle\caches\modules-2\files-2.1\maven.modrinth'
          r'\northstar-redux\0.6.5+1.21.1'
          r'\6c6683d3c631662d9d603c0be45d9d0e4002f772\northstar-redux-0.6.5+1.21.1.jar')
ADDON = r'D:\game\mod\NorthstarPlanetAddon\src\main\resources\assets\northstar_planet_addon\textures\block'

WANT_NS = """moon_stone moon_stone_bricks polished_moon_stone chiseled_moon_stone
moon_stone_pillar moon_stone_pillar_top moon_deep_stone moon_sand moon_stone_lamp
glowstone_lamp glowstone_lantern lunar_sapphire_block lunar_sapphire_crystal
wilter_log wilter_log_top stripped_wilter_log wilter_planks wilter_leaves
argyre_planks argyre_log argyre_leaves calorian_planks calorian_log
coiler_planks coiler_leaves
titanium_plating titanium_sheetmetal titanium_grate titanium_trapdoor titanium_pillar
frost icicle volcanic_rock moon_glowstone_ore""".split()

WANT_ADD = """moonlight_planks moonlight_log moonlight_log_top stripped_moonlight_log
moonlight_leaves moon_bloom moon_soil dreamsleep_grass_top hot_spring_still
moon_spirit_altar_top moon_spirit_altar_side star_core sulfur_crystal_block
cloud_stone cosmic_alloy_block""".split()


def avg_png(data):
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    px = [p for p in im.getdata() if p[3] > 8]
    if not px:
        return None
    n = len(px)
    c = tuple(sum(p[i] for p in px) // n for i in range(3))
    L = 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]
    return c, L


z = zipfile.ZipFile(NS_JAR)
rows = []
for name in WANT_NS:
    got = None
    for kind in ('block', 'blocks'):
        p = f'assets/northstar/textures/{kind}/{name}.png'
        try:
            got = avg_png(z.read(p))
            break
        except KeyError:
            continue
    if got:
        c, L = got
        rows.append((f'northstar:{name}', c, L))
    else:
        rows.append((f'northstar:{name}', None, None))

for name in WANT_ADD:
    p = os.path.join(ADDON, name + '.png')
    if os.path.exists(p):
        with open(p, 'rb') as f:
            got = avg_png(f.read())
        if got:
            c, L = got
            rows.append((f'addon:{name}', c, L))
            continue
    rows.append((f'addon:{name}', None, None))

rows_sorted = sorted([r for r in rows if r[1]], key=lambda r: r[2])
print(f'{"block":44s} {"hex":8s}  L')
for b, c, L in rows_sorted:
    print(f'{b:44s} #{c[0]:02x}{c[1]:02x}{c[2]:02x}  {L:5.1f}')
missing = [r[0] for r in rows if not r[1]]
if missing:
    print('\nMISSING:', ', '.join(missing))
