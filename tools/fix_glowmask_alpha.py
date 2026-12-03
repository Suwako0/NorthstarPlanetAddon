"""修正 GeckoLib 发光遮罩的 alpha 通道。

GeckoLib 4 的 AutoGlowingTexture 会去找 `<贴图>_glowmask.png`，并用它的 **alpha** 裁剪
自发光层（createImageMask + SRC_ALPHA 混合）。如果遮罩是「不透明黑底」，裁剪不生效，
整个模型会被当成发光层重绘 —— 开光影时 emissive bloom 直接把画面糊白。

规则：亮度 > 阈值 的像素 alpha=255（发光），其余 alpha=0 且 RGB 归零（不发光）。
RGB 也清零是为了兼容按 RGB 取值的实现分支。

用法：python tools/fix_glowmask_alpha.py [--apply]
"""

import os
import sys

from PIL import Image

TEXTURE_DIR = r"D:\game\mod\NorthstarPlanetAddon\src\main\resources\assets\northstar_planet_addon\textures\entity"
THRESHOLD = 32
APPLY = "--apply" in sys.argv


def normalize(path):
    image = Image.open(path).convert("RGBA")
    pixels = []
    lit = 0
    for r, g, b, _a in image.get_flattened_data() if hasattr(image, "get_flattened_data") else image.getdata():
        if max(r, g, b) > THRESHOLD:
            pixels.append((r, g, b, 255))
            lit += 1
        else:
            pixels.append((0, 0, 0, 0))
    out = Image.new("RGBA", image.size)
    out.putdata(pixels)
    total = image.width * image.height
    if APPLY:
        out.save(path)
    return lit, total


for name in sorted(os.listdir(TEXTURE_DIR)):
    if not name.endswith("_glowmask.png"):
        continue
    path = os.path.join(TEXTURE_DIR, name)
    lit, total = normalize(path)
    print("%-28s 发光像素 %5.2f%%  (%d/%d)  %s" % (
        name, 100.0 * lit / total, lit, total, "已写入" if APPLY else "仅预览"))
