# dump_states.py - 打印指定方块的 blockstate 属性集合与合法值（mod jar + 本工程 assets）。
# 用法: python tools/moonsleep/dump_states.py [block ...]
import zipfile, json, os, sys, glob

NS_JAR = (r'C:\Users\55632\.gradle\caches\modules-2\files-2.1\maven.modrinth'
          r'\northstar-redux\0.6.5+1.21.1'
          r'\6c6683d3c631662d9d603c0be45d9d0e4002f772\northstar-redux-0.6.5+1.21.1.jar')
ROOT = r'D:\game\mod\NorthstarPlanetAddon'
ADDON_BS = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'northstar_planet_addon', 'blockstates')

z = zipfile.ZipFile(NS_JAR)


def load_bs(block):
    ns, name = block.split(':')
    if ns == 'northstar':
        try:
            return json.loads(z.read(f'assets/northstar/blockstates/{name}.json'))
        except KeyError:
            return None
    if ns == 'northstar_planet_addon':
        p = os.path.join(ADDON_BS, name + '.json')
        if os.path.exists(p):
            with open(p, encoding='utf8') as f:
                return json.load(f)
        return None
    return None


def props_of(d):
    """从 variants / multipart 里收集 属性 -> 值集合"""
    props = {}

    def walk(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if k in ('OR', 'AND'):
                    walk(v)
                elif k in ('when', 'conditions'):
                    walk(v)
                elif isinstance(v, str) and k not in ('model', 'type', 'facing_model'):
                    props.setdefault(k, [v])
                elif isinstance(v, list):
                    for e in v:
                        if isinstance(e, str):
                            props.setdefault(k, [e])
                        else:
                            walk(e)

    if 'variants' in d:
        for key in d['variants']:
            if not key:
                continue
            for kv in key.split(','):
                k, _, v = kv.partition('=')
                props.setdefault(k, [])
                if v not in props[k]:
                    props[k].append(v)
    for part in d.get('multipart', []):
        walk(part.get('when', {}))
    return {k: sorted(set(v)) for k, v in sorted(props.items())}


targets = sys.argv[1:] or [
    'northstar:moon_stone', 'northstar:moon_stone_bricks', 'northstar:moon_stone_brick_stairs',
    'northstar:moon_stone_brick_slab', 'northstar:moon_stone_brick_wall', 'northstar:moon_stone_pillar',
    'northstar:moon_stone_lamp', 'northstar:chiseled_moon_stone', 'northstar:polished_moon_stone',
    'northstar:moon_deep_stone', 'northstar:moon_sand', 'northstar:glowstone_lamp',
    'northstar:glowstone_lantern', 'northstar:glowstone_torch', 'northstar:calorian_log',
    'northstar:calorian_planks', 'northstar:calorian_stairs', 'northstar:calorian_slab',
    'northstar:wilter_log', 'northstar:wilter_planks', 'northstar:wilter_stairs', 'northstar:wilter_slab',
    'northstar:stripped_wilter_log', 'northstar:argyre_planks', 'northstar:argyre_stairs',
    'northstar:wilter_leaves', 'northstar:argyre_leaves', 'northstar:coiler_leaves',
    'northstar:lunar_sapphire_block', 'northstar:lunar_sapphire_crystal', 'northstar:frost',
    'northstar:icicle', 'northstar:titanium_trapdoor', 'northstar:titanium_grate',
    'northstar_planet_addon:moonlight_planks', 'northstar_planet_addon:moonlight_log',
    'northstar_planet_addon:stripped_moonlight_log', 'northstar_planet_addon:moonlight_leaves',
    'northstar_planet_addon:moon_soil', 'northstar_planet_addon:dreamsleep_grass',
    'northstar_planet_addon:moon_bloom', 'northstar_planet_addon:hot_spring',
    'northstar_planet_addon:moon_spirit_altar', 'northstar_planet_addon:sulfur_crystal_block',
    'northstar_planet_addon:star_core', 'northstar_planet_addon:cloud_stone',
    'northstar_planet_addon:cosmic_alloy_block',
]

for t in targets:
    d = load_bs(t)
    if d is None:
        print(f'{t:52s} MISSING BLOCKSTATE')
        continue
    p = props_of(d)
    kind = 'variants' if 'variants' in d else 'multipart'
    print(f'{t:52s} {kind} props=' + (json.dumps(p) if p else '{}'))
