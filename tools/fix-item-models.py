"""Repair Java item models that Minecraft refuses to parse.

Two defects are fixed:

1. Element rotation angles outside the legal set. A vanilla block model only
   accepts -45, -22.5, 0, 22.5 and 45 degrees; anything else makes the whole
   model fail to parse (the item then renders as a missing model). Each illegal
   element is replaced by a staircase of axis-aligned slices that follows the
   same rotated centre line, so the silhouette survives without rotation.

2. Element coordinates outside [-16, 32]. The whole model is scaled uniformly
   about its centre to fit, and every display scale is multiplied by the
   inverse factor so the in-game size stays the same.

Usage: python tools/fix-item-models.py [--dry-run]
"""
import json
import math
import pathlib
import sys

ROOT = pathlib.Path(r"D:\game\mod\NorthstarPlanetAddon")
ITEMS = ROOT / "src" / "main" / "resources" / "assets" / "northstar_planet_addon" / "models" / "item"

ALLOWED = {-45.0, -22.5, 0.0, 22.5, 45.0}
TARGETS = ["acidic_spear.json", "molten_core_sword.json", "starcore_cannon.json", "thunder_crossbow.json"]

AXIS = {"x": 0, "y": 1, "z": 2}


def rnd(v):
    v = round(float(v), 4)
    return int(v) if abs(v - round(v)) < 1e-9 else v


def rotate(p, origin, axis, deg):
    """Rotate point p about origin around the given axis (Minecraft's right-hand rule)."""
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    d = [p[i] - origin[i] for i in range(3)]
    if axis == 0:      # X
        d = [d[0], d[1] * c - d[2] * s, d[1] * s + d[2] * c]
    elif axis == 1:    # Y
        d = [d[0] * c + d[2] * s, d[1], -d[0] * s + d[2] * c]
    else:              # Z
        d = [d[0] * c - d[1] * s, d[0] * s + d[1] * c, d[2]]
    return [origin[i] + d[i] for i in range(3)]


def staircase(el):
    """Replace one illegally rotated element by axis-aligned slices along its long axis."""
    rot = el["rotation"]
    axis = AXIS[rot["axis"]]
    ang = float(rot["angle"])
    origin = [float(v) for v in rot.get("origin", [8, 8, 8])]
    f = [float(v) for v in el["from"]]
    t = [float(v) for v in el["to"]]

    # slice along the LARGER of the two axes that lie in the rotation plane
    in_plane = [k for k in range(3) if k != axis]
    perp = max(in_plane, key=lambda k: t[k] - f[k])
    length = t[perp] - f[perp]
    n = max(3, int(round(abs(ang) / 12.0)) + 2)
    n = min(n, 12)
    step = length / n
    out = []
    for i in range(n):
        s0 = f[perp] + i * step
        s1 = s0 + step
        centre = [(f[k] + t[k]) / 2 for k in range(3)]
        centre[perp] = (s0 + s1) / 2
        moved = rotate(centre, origin, axis, ang)
        size = [t[k] - f[k] for k in range(3)]
        size[perp] = step
        lo = [moved[k] - size[k] / 2 for k in range(3)]
        hi = [moved[k] + size[k] / 2 for k in range(3)]
        # keep at least 0.1 in every axis so the face never collapses
        for k in range(3):
            if hi[k] - lo[k] < 0.1:
                m = (hi[k] + lo[k]) / 2
                lo[k], hi[k] = m - 0.05, m + 0.05
        new = {
            "name": f'{el.get("name", "part")}_s{i}',
            "from": [rnd(v) for v in lo],
            "to": [rnd(v) for v in hi],
            "faces": el.get("faces", {}),
        }
        out.append(new)
    return out


def bounds(elements):
    lo = [min(float(e["from"][i]) for e in elements) for i in range(3)]
    hi = [max(float(e["to"][i]) for e in elements) for i in range(3)]
    return lo, hi


def fix(path: pathlib.Path, dry: bool) -> bool:
    data = json.loads(path.read_text(encoding="utf-8-sig"))
    elements = data.get("elements") or []
    if not elements:
        return False

    changed = False

    # 1) illegal rotations -> staircase
    rebuilt = []
    fixed_rot = 0
    for el in elements:
        rot = el.get("rotation")
        if rot and float(rot.get("angle", 0)) not in ALLOWED:
            rebuilt.extend(staircase(el))
            fixed_rot += 1
            changed = True
        else:
            rebuilt.append(el)
    elements = rebuilt

    # 2) out of bounds -> scale to fit, then shift the box into [-16, 32]
    lo, hi = bounds(elements)
    fit = 1.0
    if lo[0] < -16 or lo[1] < -16 or lo[2] < -16 or hi[0] > 32 or hi[1] > 32 or hi[2] > 32:
        span = max(hi[i] - lo[i] for i in range(3))
        fit = min(1.0, 48.0 / span) * 0.98
        centre = [(lo[i] + hi[i]) / 2 for i in range(3)]
        for el in elements:
            el["from"] = [rnd(centre[i] + (float(el["from"][i]) - centre[i]) * fit) for i in range(3)]
            el["to"] = [rnd(centre[i] + (float(el["to"][i]) - centre[i]) * fit) for i in range(3)]
        # after scaling it may still sit off-centre; move it back inside the legal box
        lo2, hi2 = bounds(elements)
        shift = [0.0, 0.0, 0.0]
        for i in range(3):
            if lo2[i] < -16:
                shift[i] = -16 - lo2[i]
            elif hi2[i] > 32:
                shift[i] = 32 - hi2[i]
        if any(abs(s) > 1e-9 for s in shift):
            for el in elements:
                el["from"] = [rnd(float(el["from"][i]) + shift[i]) for i in range(3)]
                el["to"] = [rnd(float(el["to"][i]) + shift[i]) for i in range(3)]
        for disp in (data.get("display") or {}).values():
            if "scale" in disp:
                disp["scale"] = [rnd(v / fit) for v in disp["scale"]]
        changed = True

    data["elements"] = elements
    lo2, hi2 = bounds(elements)
    print(f"{path.name}: {len(elements)} elements, rotation fixed {fixed_rot}, fit x{fit:.3f}, "
          f"bounds {[rnd(v) for v in lo2]} .. {[rnd(v) for v in hi2]}")
    if changed and not dry:
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return changed


def main() -> int:
    dry = "--dry-run" in sys.argv
    for name in TARGETS:
        p = ITEMS / name
        if not p.exists():
            print(f"missing: {p}")
            continue
        fix(p, dry)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
