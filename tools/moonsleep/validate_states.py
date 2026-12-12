# validate_states.py — 校验 gen.mjs 写出的 palette（每行 "ns:block[prop=value,...]"）：
#   ① 方块 id 是否存在（northstar = mod jar 的 blockstates / 附属 = 本工程 assets / minecraft = skill 的 1.20.1 实测表）
#   ② 每个属性名与取值是否在 blockstate JSON 里真实存在（mod 块直接从 JSON 反推；
#      原版块按 vanilla 家族属性表核对）
#   python tools/moonsleep/validate_states.py out/palette.txt
import zipfile, json, os, sys, re

ROOT = r'D:\game\mod\NorthstarPlanetAddon'
NS_JAR = (r'C:\Users\55632\.gradle\caches\modules-2\files-2.1\maven.modrinth'
          r'\northstar-redux\0.6.5+1.21.1'
          r'\6c6683d3c631662d9d603c0be45d9d0e4002f772\northstar-redux-0.6.5+1.21.1.jar')
ADDON_BS = os.path.join(ROOT, 'src', 'main', 'resources', 'assets',
                        'northstar_planet_addon', 'blockstates')
VANILLA_IDS = (r'D:\work\mod\minecraft-pack-preset\skills\minecraft-architecture-generation'
               r'\references\measured\block-ids-1.20.1.txt')

jar = zipfile.ZipFile(NS_JAR)
vanilla = set(x.strip() for x in open(VANILLA_IDS, encoding='utf8') if x.strip())
vanilla = {v if ':' in v else 'minecraft:' + v for v in vanilla}

# 原版方块家族的属性表（1.13+ 扁平化后稳定；值集合是枚举）
FAM = {
    'stairs': {'facing': {'north', 'south', 'east', 'west'}, 'half': {'top', 'bottom'},
               'shape': {'straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right'},
               'waterlogged': {'true', 'false'}},
    'slab': {'type': {'top', 'bottom', 'double'}, 'waterlogged': {'true', 'false'}},
    'wall': {'up': {'true', 'false'}, 'north': {'none', 'low', 'tall'}, 'south': {'none', 'low', 'tall'},
             'east': {'none', 'low', 'tall'}, 'west': {'none', 'low', 'tall'}, 'waterlogged': {'true', 'false'}},
    'fence': {'north': {'true', 'false'}, 'south': {'true', 'false'}, 'east': {'true', 'false'},
              'west': {'true', 'false'}, 'waterlogged': {'true', 'false'}},
    'fence_gate': {'facing': {'north', 'south', 'east', 'west'}, 'in_wall': {'true', 'false'},
                   'open': {'true', 'false'}, 'powered': {'true', 'false'}},
    'trapdoor': {'facing': {'north', 'south', 'east', 'west'}, 'half': {'top', 'bottom'},
                 'open': {'true', 'false'}, 'powered': {'true', 'false'}, 'waterlogged': {'true', 'false'}},
    'door': {'facing': {'north', 'south', 'east', 'west'}, 'half': {'upper', 'lower'},
             'hinge': {'left', 'right'}, 'open': {'true', 'false'}, 'powered': {'true', 'false'}},
    'button': {'face': {'floor', 'wall', 'ceiling'}, 'facing': {'north', 'south', 'east', 'west'},
               'powered': {'true', 'false'}},
    'chain': {'axis': {'x', 'y', 'z'}, 'waterlogged': {'true', 'false'}},
    'lantern': {'hanging': {'true', 'false'}, 'waterlogged': {'true', 'false'}},
    'torch': {},
    'wall_torch': {'facing': {'north', 'south', 'east', 'west'}},
    'chest': {'facing': {'north', 'south', 'east', 'west'}, 'type': {'single', 'left', 'right'},
              'waterlogged': {'true', 'false'}},
    'barrel': {'facing': {'north', 'south', 'east', 'west', 'up', 'down'}, 'open': {'true', 'false'}},
    'lectern': {'facing': {'north', 'south', 'east', 'west'}, 'has_book': {'true', 'false'},
                'powered': {'true', 'false'}},
    'anvil': {'facing': {'north', 'south', 'east', 'west'}},
    'bell': {'attachment': {'floor', 'ceiling', 'single_wall', 'double_wall'},
             'facing': {'north', 'south', 'east', 'west'}, 'powered': {'true', 'false'}},
    'ladder': {'facing': {'north', 'south', 'east', 'west'}, 'waterlogged': {'true', 'false'}},
    'lily_pad': {},
    'carpet': {},
    'bookshelf': {},
    'crafting_table': {},
    'cauldron': {},
    'flower_pot': {},
}

PROP_NAME_OK = set()
for v in FAM.values():
    PROP_NAME_OK |= set(v)


def mod_states(name):
    ns, bare = name.split(':')
    if ns == 'northstar':
        try:
            d = json.loads(jar.read(f'assets/northstar/blockstates/{bare}.json'))
        except KeyError:
            return None
    elif ns == 'northstar_planet_addon':
        p = os.path.join(ADDON_BS, bare + '.json')
        if not os.path.exists(p):
            return None
        d = json.load(open(p, encoding='utf8'))
    else:
        return None
    allowed = {}

    def add(k, v):
        allowed.setdefault(k, set()).add(v)

    def walk(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if k in ('OR', 'AND'):
                    walk(v)
                elif k in ('when', 'conditions'):
                    walk(v)
                elif k in ('model', 'type', 'facing_model', 'uvlock', 'x', 'y', 'weight'):
                    continue
                elif isinstance(v, str):
                    add(k, v)
                elif isinstance(v, list):
                    for e in v:
                        if isinstance(e, str):
                            add(k, e)
                        else:
                            walk(e)
    for key in d.get('variants', {}):
        if not key:
            continue
        for kv in key.split(','):
            k, _, v = kv.partition('=')
            add(k, v)
    for part in d.get('multipart', []):
        walk(part.get('when', {}))
    return allowed


def vanilla_family(bare):
    for suf, fam in (('_stairs', 'stairs'), ('_slab', 'slab'), ('_wall', 'wall'), ('_fence_gate', 'fence_gate'),
                     ('_fence', 'fence'), ('_trapdoor', 'trapdoor'), ('_door', 'door'),
                     ('_button', 'button'), ('_carpet', 'carpet')):
        if bare.endswith(suf):
            return FAM[fam]
    if bare == 'lily_pad':
        return FAM['lily_pad']
    if bare == 'bookshelf':
        return FAM['bookshelf']
    if bare == 'crafting_table':
        return FAM['crafting_table']
    if bare == 'cauldron':
        return FAM['cauldron']
    if bare == 'flower_pot':
        return FAM['flower_pot']
    if bare in ('chain',):
        return FAM['chain']
    if bare in ('lantern', 'soul_lantern'):
        return FAM['lantern']
    if bare == 'torch':
        return FAM['torch']
    if bare in ('wall_torch', 'soul_wall_torch'):
        return FAM['wall_torch']
    if bare in ('chest', 'trapped_chest', 'ender_chest'):
        return FAM['chest']
    if bare == 'barrel':
        return FAM['barrel']
    if bare == 'lectern':
        return FAM['lectern']
    if bare in ('anvil', 'chipped_anvil', 'damaged_anvil'):
        return FAM['anvil']
    if bare == 'bell':
        return FAM['bell']
    if bare == 'ladder':
        return FAM['ladder']
    return {}


def main(path):
    lines = [x.strip() for x in open(path, encoding='utf8') if x.strip()]
    bad = 0
    seen = set()
    for line in lines:
        m = re.match(r'^([a-z0-9_.\-]+:[a-z0-9_./\-]+)(?:\[(.*)\])?$', line)
        if not m:
            print('BAD SYNTAX:', line); bad += 1; continue
        name, propstr = m.group(1), m.group(2) or ''
        props = {}
        if propstr:
            for kv in propstr.split(','):
                k, _, v = kv.partition('=')
                props[k] = v
        ns, bare = name.split(':')
        if ns == 'minecraft':
            if name not in vanilla:
                print('UNKNOWN ID:', name); bad += 1; continue
            fam = vanilla_family(bare)
            for k, v in props.items():
                if k not in fam:
                    print(f'UNKNOWN PROP: {name} [{k}={v}]（原版该家族没有这个属性）'); bad += 1
                elif v not in fam[k]:
                    print(f'BAD VALUE: {name} [{k}={v}] 合法值={sorted(fam[k])}'); bad += 1
            # 原版块如果家族属性表是空的，就别写任何属性
            if not fam and props:
                print(f'UNEXPECTED PROPS: {name} {props}'); bad += 1
        else:
            allowed = mod_states(name)
            if allowed is None:
                print('UNKNOWN ID:', name); bad += 1; continue
            for side in ('north','south','east','west'):
                if side in allowed: allowed[side].add('none')   # wall 类：none 不出现条件里但仍然合法
            for k, v in props.items():
                if k not in allowed:
                    print(f'UNKNOWN PROP: {name} [{k}={v}]（blockstate 里没有 {k}）'); bad += 1
                elif v not in allowed[k]:
                    print(f'BAD VALUE: {name} [{k}={v}] 合法值={sorted(allowed[k])}'); bad += 1
        seen.add(name)
    print(f'\n{len(lines)} 个 palette 条目 / {len(seen)} 种方块；问题 {bad} 个')
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else 'out/palette.txt'))
