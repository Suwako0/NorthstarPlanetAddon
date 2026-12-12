import zipfile, io
from PIL import Image
jar = r'C:\Users\55632\.gradle\caches\modules-2\files-2.1\maven.modrinth\northstar-redux\0.6.5+1.21.1\6c6683d3c631662d9d603c0be45d9d0e4002f772\northstar-redux-0.6.5+1.21.1.jar'
want_top = ['moon_stone','moon_stone_bricks','chiseled_moon_stone','polished_moon_stone','moon_stone_pillar','moon_stone_lamp','moon_deep_stone','moon_sand','lunar_sapphire_block','lunar_sapphire_crystal','argyre_planks','argyre_log','calorian_planks','coiler_planks','wilter_planks','glowstone_lamp','frost','amethyst_crystal']
z = zipfile.ZipFile(jar)
def avg(name, kind='block'):
    p = f'assets/northstar/textures/{kind}/{name}.png'
    try: data = z.read(p)
    except KeyError: return None
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    px = [p for p in im.getdata() if p[3] > 8]
    if not px: return None
    n = len(px)
    return tuple(sum(c[i] for c in px)//n for i in range(3))
for n in want_top:
    c = avg(n) or avg(n, 'block')
    if c: print(f'{n:28s} #{c[0]:02x}{c[1]:02x}{c[2]:02x}  L={(0.299*c[0]+0.587*c[1]+0.114*c[2]):.0f}')
    else: print(f'{n:28s} (no texture)')
