# sheet.py — 把参考件与本次渲染并排拼一张对比图（2 行 × 2 列）
#   上排：参考件正立面 / 侧立面（.research/moonsleep/zoom_*.png）
#   下排：本作 front.png / east.png
#   python tools/moonsleep/sheet.py
from PIL import Image, ImageDraw

ROOT = r'D:\game\mod\NorthstarPlanetAddon'
PAIRS = [
    (rf'{ROOT}\.research\moonsleep\zoom_front_hall.png', rf'{ROOT}\out\front.png'),
    (rf'{ROOT}\.research\moonsleep\zoom_side.png', rf'{ROOT}\out\east.png'),
]
CELL_H = 420
LABELS = [('参考件 · 正立面', '本作 · front（61x54x25, 45°, 挑檐 6）'),
          ('参考件 · 侧立面（山面）', '本作 · east（切妻山面 + 妻壁气窗 + 破风板）')]


def fit(im, h):
    w = round(im.width * h / im.height)
    return im.resize((w, h), Image.LANCZOS)


cells = []
for (ref_p, mine_p), (lr, lm) in zip(PAIRS, LABELS):
    ref = fit(Image.open(ref_p).convert('RGB'), CELL_H)
    mine = fit(Image.open(mine_p).convert('RGB'), CELL_H)
    cells.append((ref, mine, lr, lm))

W = max(c[0].width + c[1].width for c in cells) + 30
H = (CELL_H + 26) * len(cells) + 10
sheet = Image.new('RGB', (W, H), (238, 238, 242))
d = ImageDraw.Draw(sheet)
y = 8
for ref, mine, lr, lm in cells:
    d.text((10, y), lr, fill=(60, 60, 70))
    sheet.paste(ref, (10, y + 18))
    x2 = 20 + ref.width
    d.text((x2, y), lm, fill=(60, 60, 70))
    sheet.paste(mine, (x2, y + 18))
    y += CELL_H + 26
out = rf'{ROOT}\out\compare.png'
sheet.save(out)
print('wrote', out, sheet.size)
