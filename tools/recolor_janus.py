"""图1（昼面熔金）→ 夜面粉蓝：纯色彩映射，结构一个像素都不动。

规则（按顺序命中）：
  1) 背景（与四角中位色距离 < 14）原样保留；
  2) 高亮岩浆（橙、v>0.72、s>0.5）→ 冷白青；
  3) 熔金/琥珀（h 10–65°，s>0.18）→ 粉蓝 200–230°，略降饱和、略提亮；
  4) 剩下低饱和的石灰（s<=0.18）→ 加冷调 + 提亮（上霜）；
  5) 主体整体再轻微去饱和 6%，做成"被冻住"的感觉。
"""
import sys
import numpy as np
from PIL import Image

SRC = sys.argv[1]
DST = sys.argv[2]

img = Image.open(SRC).convert("RGB")
a = np.asarray(img).astype(np.float32) / 255.0
h_px, w_px, _ = a.shape
flat = a.reshape(-1, 3)

# --- 背景判定：四角一块区域的中位色
corners = np.concatenate([
    a[0:12, 0:12].reshape(-1, 3), a[0:12, -12:].reshape(-1, 3),
    a[-12:, 0:12].reshape(-1, 3), a[-12:, -12:].reshape(-1, 3),
])
bg = np.median(corners, axis=0)
dist_bg = np.linalg.norm(flat - bg, axis=1)
subject = dist_bg > 0.055


def rgb_to_hsv(x):
    r, g, b = x[:, 0], x[:, 1], x[:, 2]
    mx = x.max(axis=1)
    mn = x.min(axis=1)
    df = mx - mn
    safe_df = np.where(df < 1e-6, 1.0, df)
    safe_mx = np.where(mx < 1e-6, 1.0, mx)
    rc = (mx - r) / safe_df
    gc = (mx - g) / safe_df
    bc = (mx - b) / safe_df
    h = np.where(mx == r, bc - gc, np.where(mx == g, 2.0 + rc - bc, 4.0 + gc - rc))
    h = (h / 6.0) % 1.0
    s = np.where(mx > 1e-6, df / safe_mx, 0.0)
    v = mx
    return h, s, v


def hsv_to_rgb(h, s, v):
    h = h % 1.0
    i = np.floor(h * 6.0).astype(np.int32) % 6
    f = h * 6.0 - np.floor(h * 6.0)
    p = v * (1.0 - s)
    q = v * (1.0 - f * s)
    t = v * (1.0 - (1.0 - f) * s)
    vv = v
    r = np.choose(i, [vv, q, p, p, t, vv])
    g = np.choose(i, [t, vv, vv, q, p, p])
    b = np.choose(i, [p, p, t, vv, vv, q])
    return np.stack([r, g, b], axis=1)


h, s, v = rgb_to_hsv(flat)
out = flat.copy()

# 2) 岩浆（含暗红余烬）→ 冷白青：放宽到 s>0.30，不要求高亮度
lava = subject & (s > 0.30) & ((h < 0.075) | (h > 0.93)) & (v > 0.30)
if lava.any():
    out[lava] = hsv_to_rgb(np.full(lava.sum(), 0.53), np.full(lava.sum(), 0.26),
                           np.clip(v[lava] * 1.18, 0.0, 1.0))

# 3) 熔金 / 琥珀 → 粉蓝（更亮、更饱和一点，贴近 #8FB6E8）
gold = subject & ~lava & (s > 0.15) & (h >= 0.06) & (h <= 0.20)
if gold.any():
    t = (h[gold] - 0.06) / (0.20 - 0.06)            # 0(橙) → 1(黄)
    new_h = 0.550 + t * 0.075                        # 198° → 225°
    new_s = np.clip(s[gold] * 0.62, 0.14, 0.66)
    new_v = np.clip(v[gold] * 1.12, 0.0, 1.0)
    out[gold] = hsv_to_rgb(new_h, new_s, new_v)

# 4) 兜底：任何没被上面接住的暖色像素（暗红余烬、锈色阴影）也拉成冷蓝，
#    亮度沿用原值，避免出现红色残留
leftover = subject & ~lava & ~gold & (s > 0.15) & ((h < 0.20) | (h > 0.90))
if leftover.any():
    out[leftover] = hsv_to_rgb(np.full(leftover.sum(), 0.550),
                               np.clip(s[leftover] * 0.34, 0.06, 0.34),
                               np.clip(v[leftover] * 0.96, 0.0, 1.0))

# 5) 石灰 → 上霜（更冷更亮）
stone = subject & ~lava & ~gold & (s <= 0.15)
if stone.any():
    frost = np.array([0.60, 0.72, 0.88], dtype=np.float32)
    out[stone] = np.clip(out[stone] * 0.80 + frost * 0.26, 0.0, 1.0)
    out[stone] = np.clip(out[stone] * 1.10, 0.0, 1.0)

# 5) 主体极轻微去饱和（保留"冻住"感但不发闷）
h2, s2, v2 = rgb_to_hsv(out)
s2 = np.where(subject, s2 * 0.98, s2)
out = hsv_to_rgb(h2, s2, v2)

res = out.reshape(h_px, w_px, 3)
res = np.clip(res, 0.0, 1.0)
Image.fromarray((res * 255).round().astype(np.uint8)).save(DST)

print("src      :", SRC)
print("dst      :", DST)
print("size     :", w_px, "x", h_px)
print("bg       :", (bg * 255).round().astype(int).tolist())
print("subject  :", int(subject.sum()), "/", subject.size)
print("lava px  :", int(lava.sum()), " gold px:", int(gold.sum()), " stone px:", int(stone.sum()))
