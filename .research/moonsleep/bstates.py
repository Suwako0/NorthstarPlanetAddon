import zipfile, json, re
z = zipfile.ZipFile(r'C:\Users\55632\.gradle\caches\modules-2\files-2.1\maven.modrinth\northstar-redux\0.6.5+1.21.1\6c6683d3c631662d9d603c0be45d9d0e4002f772\northstar-redux-0.6.5+1.21.1.jar')
want = ['moon_stone','moon_stone_bricks','moon_stone_brick_stairs','moon_stone_brick_slab','moon_stone_brick_wall','moon_stone_pillar','moon_stone_lamp','chiseled_moon_stone','polished_moon_stone','moon_deep_stone','moon_sand','lunar_sapphire_block','lunar_sapphire_crystal','glowstone_lamp','glowstone_lantern','hot_spring','frost','icicle']
for n in want:
    p = f'assets/northstar/blockstates/{n}.json'
    try: d = json.loads(z.read(p))
    except KeyError:
        print(f'{n:26s} MISSING'); continue
    if 'variants' in d:
        keys = list(d['variants'].keys())
        props = set()
        for k in keys:
            if k == '': continue
            for kv in k.split(','):
                props.add(kv.split('=')[0])
        print(f'{n:26s} variants={len(keys)} props={sorted(props)} sample={keys[0][:70]}')
    else:
        parts = d.get('multipart', [])
        props = set()
        for part in parts:
            when = part.get('when', {})
            def walk(o):
                if isinstance(o, dict):
                    for k, v in o.items():
                        if k in ('OR','AND'): walk(v)
                        else: props.add(k)
            walk(when)
        print(f'{n:26s} MULTIPART parts={len(parts)} props={sorted(props)}')
