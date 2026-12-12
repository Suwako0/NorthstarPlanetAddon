// render.mjs — 把结构 nbt 渲成 PNG，供和参考图并排看。
//   node render.mjs <nbt> <out.png> --view front|east|north|top|iso --tile 10 --x a..b --y a..b --z a..b
// 正投影视图用"远→近覆盖绘制"，不需要排序：斜 45° 用画家算法。
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { readNbtFile } from './nbt.mjs';

const TAG_INT = 3, TAG_STRING = 8, TAG_LIST = 9, TAG_COMPOUND = 10;

export function loadStructure(file) {
  const root = readNbtFile(file).v;
  const size = root.size.v.map((e) => e.v);
  const pal = root.palette.v.map((p) => {
    const name = p.v.Name.v;
    const props = p.v.Properties;
    if (!props) return name;
    const kv = Object.entries(props.v).map(([k, v]) => `${k}=${v.v}`).join(',');
    return `${name}[${kv}]`;
  });
  const cells = new Map();
  for (const b of root.blocks.v) {
    const [x, y, z] = b.v.pos.v.map((e) => e.v);
    cells.set(`${x},${y},${z}`, b.v.state.v);
  }
  return { size, palette: pal, cells };
}

/* ---------- 颜色 ---------- */
// 原版块色一律走 skill 的 block-colors.csv（1002 块实测）；这里只补 CSV 里没有的
// 北极星 / 北极星附属方块 —— 数值来自 tools/moonsleep/palette.py 对贴图的实测平均色。
const HEX = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const OVERRIDE = {
  // 北极星 · 月球族（石作 / 屋面以外的骨架，全部实测）
  'northstar:moon_stone': [HEX('#645f66'), HEX('#5d585f')],
  'northstar:moon_stone_bricks': [HEX('#676269'), HEX('#605b62')],
  'northstar:moon_stone_brick': [HEX('#676269'), HEX('#605b62')],     // 楼梯 / 半砖 / 墙的基名
  'northstar:chiseled_moon_stone': [HEX('#656067'), HEX('#5e595f')],
  'northstar:polished_moon_stone': [HEX('#6a656c'), HEX('#635e65')],
  'northstar:moon_stone_pillar': [HEX('#625d64'), HEX('#5b565d')],
  'northstar:moon_deep_stone': [HEX('#34333b'), HEX('#2f2e35')],
  'northstar:moon_sand': [HEX('#7a7a85'), HEX('#72727c')],
  'northstar:glowstone_lamp': [HEX('#ffe0a8'), HEX('#f0c88a')],
  'northstar:glowstone_lantern': [HEX('#ffd9a0'), HEX('#e8bc82')],
  'northstar:lunar_sapphire_block': [HEX('#34317f'), HEX('#2e2b72')],
  'northstar:lunar_sapphire_crystal': [HEX('#8d93c8'), HEX('#767cae')],
  'northstar:wilter_log': [HEX('#2a2833'), HEX('#221f28')],
  'northstar:wilter_planks': [HEX('#4d4c5d'), HEX('#464554')],
  'northstar:stripped_wilter_log': [HEX('#545566'), HEX('#4d4e5e')],
  'northstar:wilter_leaves': [HEX('#3a3352'), HEX('#312b46')],
  'northstar:argyre_leaves': [HEX('#694533'), HEX('#5e3d2d')],
  'northstar:coiler_leaves': [HEX('#755d87'), HEX('#685277')],
  'northstar:argyre_planks': [HEX('#924545'), HEX('#853e3e')],
  'northstar:coiler_vines': [HEX('#4a8a6a'), HEX('#417a5e')],
  // 北极星附属 · 月华族
  'northstar_planet_addon:moonlight_planks': [HEX('#9292a5'), HEX('#87879a')],
  'northstar_planet_addon:moonlight_log': [HEX('#84889f'), HEX('#797d94')],
  'northstar_planet_addon:stripped_moonlight_log': [HEX('#a7a6ba'), HEX('#9c9baf')],
  'northstar_planet_addon:moonlight_leaves': [HEX('#66ae9e'), HEX('#5b9c8e')],
  'northstar_planet_addon:moon_soil': [HEX('#787291'), HEX('#6d6885')],
  'northstar_planet_addon:dreamsleep_grass': [HEX('#588f67'), HEX('#4f805c')],
  'northstar_planet_addon:moon_bloom': [HEX('#a9a454'), HEX('#98934b')],
  'northstar_planet_addon:hot_spring': [HEX('#6dc5b5'), HEX('#61afa1')],
  'northstar_planet_addon:moon_spirit_altar': [HEX('#77859f'), HEX('#6b7890')],
  'northstar_planet_addon:sulfur_crystal_block': [HEX('#8d6f21'), HEX('#7f641d')],
  'northstar_planet_addon:star_core': [HEX('#7b561d'), HEX('#6e4d1a')],
  // 派生件基色（楼梯/半砖/墙会按后缀回退到这里）
  'minecraft:deepslate_tile': [HEX('#373737'), HEX('#313131')],
  'minecraft:deepslate_bricks': [HEX('#464648'), HEX('#3f3f41')],
  'minecraft:deepslate_brick': [HEX('#464648'), HEX('#3f3f41')],
  'minecraft:deepslate': [HEX('#505054'), HEX('#46464a')],
  'minecraft:cobbled_deepslate': [HEX('#4d4d51'), HEX('#444448')],
  // 青绿琉璃瓦（棱柱晶石 / 氧化铜 / 诡异木）
  'minecraft:prismarine': [HEX('#5d9b8f'), HEX('#528b80')],
  'minecraft:prismarine_bricks': [HEX('#61ab9c'), HEX('#55998b')],
  'minecraft:prismarine_brick': [HEX('#61ab9c'), HEX('#55998b')],
  'minecraft:dark_prismarine': [HEX('#2e5c52'), HEX('#274e46')],
  'minecraft:oxidized_copper': [HEX('#52a384'), HEX('#489175')],
  'minecraft:oxidized_cut_copper': [HEX('#4f9e81'), HEX('#458c72')],
  'minecraft:weathered_cut_copper': [HEX('#6ca07b'), HEX('#608e6d')],
  'minecraft:warped_planks': [HEX('#2b6863'), HEX('#245a55')],
  'minecraft:warped': [HEX('#2b6863'), HEX('#245a55')],
  'minecraft:warped_stem': [HEX('#3a3b4e'), HEX('#2e5e5a')],
  'minecraft:stripped_warped_stem': [HEX('#398382'), HEX('#317271')],
  'minecraft:cyan_terracotta': [HEX('#565b5b'), HEX('#4c5151')],
  'minecraft:cyan_concrete': [HEX('#157788'), HEX('#126877')],
  // 汉白玉 / 石英 / 闪长岩（栏杆、望柱、斗拱白饰）
  'minecraft:smooth_quartz': [HEX('#ebe6df'), HEX('#dfd9d1')],
  'minecraft:quartz_block': [HEX('#ebe6df'), HEX('#dfd9d1')],
  'minecraft:quartz_pillar': [HEX('#e8e3dc'), HEX('#dad4cc')],
  'minecraft:chiseled_quartz_block': [HEX('#e6e0d8'), HEX('#d9d3cb')],
  'minecraft:diorite': [HEX('#c4c4c6'), HEX('#b6b6b8')],
  'minecraft:polished_diorite': [HEX('#cdcdcf'), HEX('#bfbfC2')],
  'minecraft:calcite': [HEX('#e0e1dc'), HEX('#d3d4cf')],
  // 石砖 / 安山岩（台基、园路、假山、拱桥）
  'minecraft:stone_bricks': [HEX('#7a7a7c'), HEX('#6e6e70')],
  'minecraft:stone_brick': [HEX('#7a7a7c'), HEX('#6e6e70')],
  'minecraft:cracked_stone_bricks': [HEX('#747476'), HEX('#68686a')],
  'minecraft:mossy_stone_bricks': [HEX('#707c6b'), HEX('#647060')],
  'minecraft:chiseled_stone_bricks': [HEX('#78787a'), HEX('#6c6c6e')],
  'minecraft:stone': [HEX('#7d7d80'), HEX('#717174')],
  'minecraft:cobblestone': [HEX('#7b7b7d'), HEX('#6e6e70')],
  'minecraft:mossy_cobblestone': [HEX('#6b7a62'), HEX('#5f6d57')],
  'minecraft:andesite': [HEX('#88888b'), HEX('#7b7b7e')],
  'minecraft:polished_andesite': [HEX('#868789'), HEX('#7a7b7d')],
  'minecraft:tuff': [HEX('#6c6d67'), HEX('#61625c')],
  'minecraft:tuff_bricks': [HEX('#656760'), HEX('#5a5c56')],
  'minecraft:gravel': [HEX('#83807e'), HEX('#777472')],
  // 深色木构（深色橡木 / 云杉 / 樱花 / 白桦）
  'minecraft:dark_oak_log': [HEX('#3d2e1e'), HEX('#362819')],
  'minecraft:stripped_dark_oak_log': [HEX('#4d3924'), HEX('#43311f')],
  'minecraft:dark_oak_planks': [HEX('#422b15'), HEX('#392411')],
  'minecraft:dark_oak': [HEX('#422b15'), HEX('#392411')],
  'minecraft:spruce_log': [HEX('#3b2511'), HEX('#33200e')],
  'minecraft:stripped_spruce_log': [HEX('#735531'), HEX('#664b2b')],
  'minecraft:spruce_planks': [HEX('#725430'), HEX('#664b2a')],
  'minecraft:spruce': [HEX('#725430'), HEX('#664b2a')],
  'minecraft:birch_planks': [HEX('#c4b27c'), HEX('#b3a16e')],
  'minecraft:birch': [HEX('#c4b27c'), HEX('#b3a16e')],
  'minecraft:oak_planks': [HEX('#a2824e'), HEX('#927445')],
  'minecraft:oak': [HEX('#a2824e'), HEX('#927445')],
  'minecraft:cherry_log': [HEX('#3a222b'), HEX('#321d25')],
  'minecraft:cherry_planks': [HEX('#e2b2ac'), HEX('#d1a29c')],
  'minecraft:cherry': [HEX('#e2b2ac'), HEX('#d1a29c')],
  // 发光与梦幻元素（海晶灯 / 蛙明灯 / 末地烛 / 琉璃云瀑 / 匾额）
  'minecraft:sea_lantern': [HEX('#b8f2ea'), HEX('#9ee5dc')],
  'minecraft:pearlescent_froglight': [HEX('#f5e6f4'), HEX('#e8d4e8')],
  'minecraft:ochre_froglight': [HEX('#fae8b4'), HEX('#ebd69c')],
  'minecraft:verdant_froglight': [HEX('#d4f5dc'), HEX('#bfe8c9')],
  'minecraft:shroomlight': [HEX('#f29c52'), HEX('#de8b44')],
  'minecraft:end_rod': [HEX('#f7f2e8'), HEX('#ebe4d8')],
  'minecraft:white_stained_glass': [HEX('#eef2f6'), HEX('#dde3ea')],
  'minecraft:white_stained_glass_pane': [HEX('#eef2f6'), HEX('#dde3ea')],
  'minecraft:light_blue_stained_glass': [HEX('#7dc4e8'), HEX('#6cb3d8')],
  'minecraft:light_blue_stained_glass_pane': [HEX('#7dc4e8'), HEX('#6cb3d8')],
  'minecraft:cyan_stained_glass': [HEX('#4fa8b8'), HEX('#4296a6')],
  'minecraft:cyan_stained_glass_pane': [HEX('#4fa8b8'), HEX('#4296a6')],
  'minecraft:lapis_block': [HEX('#23468f'), HEX('#1c3a7a')],
  'minecraft:gold_block': [HEX('#f5cf42'), HEX('#e0b931')],
  'minecraft:water': [HEX('#4698b8'), HEX('#3b86a4')],
  // 植被与庭园
  'minecraft:moss_block': [HEX('#5a752e'), HEX('#4f6828')],
  'minecraft:moss_carpet': [HEX('#5f7c31'), HEX('#526c2a')],
  'minecraft:grass_block': [HEX('#608f3d'), HEX('#557f36')],
  'minecraft:spruce_leaves': [HEX('#2e4b36'), HEX('#263f2d')],
  'minecraft:dark_oak_leaves': [HEX('#35562b'), HEX('#2d4924')],
  'minecraft:oak_leaves': [HEX('#4c7530'), HEX('#426629')],
  'minecraft:azalea_leaves': [HEX('#5a7d34'), HEX('#4f6e2d')],
  'minecraft:flowering_azalea_leaves': [HEX('#758a48'), HEX('#667a3e')],
  'minecraft:cherry_leaves': [HEX('#e8a3c1'), HEX('#d990b0')],
  'minecraft:pink_petals': [HEX('#f0b2ce'), HEX('#e0a0bd')],
  'minecraft:bamboo': [HEX('#6a9932'), HEX('#5d872b')],
  'minecraft:cave_vines': [HEX('#7eb346'), HEX('#a8c958')],
  'minecraft:cave_vines_plant': [HEX('#7eb346'), HEX('#a8c958')],
  'minecraft:lily_pad': [HEX('#3a7a36'), HEX('#326a2e')],
  'minecraft:red_carpet': [HEX('#a12822'), HEX('#8e221d')],
  'minecraft:purple_carpet': [HEX('#792aac'), HEX('#6a2496')],
  'minecraft:cyan_carpet': [HEX('#167c8a'), HEX('#126b78')],
  'minecraft:bookshelf': [HEX('#8a6842'), HEX('#785938')],
  'minecraft:chain': [HEX('#484e58'), HEX('#3e434c')],
  'minecraft:iron_bars': [HEX('#767b82'), HEX('#686d74')],
  // 原版里需要强调"发光"的几块
  'minecraft:lantern': [HEX('#ffce7a'), HEX('#e8b768')],
  'minecraft:soul_lantern': [HEX('#72e6e8'), HEX('#5cd0d4')],
  'minecraft:glowstone': [HEX('#ffd48a'), HEX('#e8bf78')],
  'minecraft:wall_torch': [HEX('#ffd478'), HEX('#e8bf6a')],
  'minecraft:torch': [HEX('#ffd478'), HEX('#e8bf6a')],
};
const H = (s) => { let h = 0; for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0; return h; };

// 基础色表：直接用 skill 里 1002 个 1.20.1 方块的实测面颜色（含楼梯/半砖基色）
const SKILL_CSV = 'D:/work/mod/minecraft-pack-preset/skills/minecraft-architecture-generation/references/block-colors.csv';
let CSV = null;
function csvColors() {
  if (CSV !== null) return CSV;
  CSV = new Map();
  try {
    const txt = fs.readFileSync(SKILL_CSV, 'utf8').trim().split(/\r?\n/);
    for (let i = 1; i < txt.length; i++) {
      const [name, up, side] = txt[i].split(',');
      CSV.set(name, [HEX(up), HEX(side)]);
    }
  } catch { /* 没表就全靠 override + 哈希 */ }
  return CSV;
}

export function colorOf(block) {
  const id = block.slice(0, block.indexOf('[') >= 0 ? block.indexOf('[') : undefined);
  if (OVERRIDE[id]) return OVERRIDE[id];
  const ns = id.includes(':') ? id.slice(0, id.indexOf(':') + 1) : 'minecraft:';
  const bare = id.replace(/^[a-z_]+:/, '');
  const csv = csvColors();
  if (csv.has(bare)) return csv.get(bare);
  for (const suf of ['_stairs', '_slab', '_wall', '_fence', '_fence_gate', '_trapdoor', '_door', '_pane',
    '_button', '_pressure_plate', '_carpet', '_sign', '_bars', '_chain', '_glass_pane', '_crystal', '_bud']) {
    if (bare.endsWith(suf)) {
      const base = bare.slice(0, -suf.length);
      if (OVERRIDE[ns + base]) return OVERRIDE[ns + base];
      if (OVERRIDE['minecraft:' + base]) return OVERRIDE['minecraft:' + base];
      if (csv.has(base)) return csv.get(base);
      if (OVERRIDE[ns + base + '_planks']) return OVERRIDE[ns + base + '_planks'];
      if (csv.has(base + '_planks')) return csv.get(base + '_planks');
    }
  }
  if (bare.includes('leaves')) return OVERRIDE['minecraft:azalea_leaves'];
  if (bare.includes('water') || bare.includes('spring')) return OVERRIDE['northstar_planet_addon:hot_spring'];
  const h = H(bare);
  const c = [140 + (h % 60) - 30, 140 + ((h >> 8) % 60) - 30, 140 + ((h >> 16) % 60) - 30];
  return [c, c];
}

/* ---------- PNG ---------- */
function crc32(buf) {
  let table = crc32.table;
  if (!table) {
    table = crc32.table = [];
    for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; table[n] = c >>> 0; }
  }
  let crc = 0xffffffff;
  for (let i = 0; i < buf.length; i++) crc = table[(crc ^ buf[i]) & 0xff] ^ (crc >>> 8);
  return (crc ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const t = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(Buffer.concat([t, data])));
  return Buffer.concat([len, t, data, crc]);
}
function encodePng(W, Hh, img, out) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(Hh, 4); ihdr[8] = 8; ihdr[9] = 6;
  const raw = Buffer.alloc((W * 4 + 1) * Hh);
  for (let y = 0; y < Hh; y++) { raw[y * (W * 4 + 1)] = 0; img.copy(raw, y * (W * 4 + 1) + 1, y * W * 4, (y + 1) * W * 4); }
  fs.mkdirSync(path.dirname(out), { recursive: true });
  fs.writeFileSync(out, Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0)),
  ]));
}

/* ---------- 三个正投影 + 一张等轴测 ---------- */
function rect(img, W, Hh, x0, y0, w, h, c) {
  for (let y = y0; y < y0 + h; y++) {
    if (y < 0 || y >= Hh) continue;
    for (let x = x0; x < x0 + w; x++) { if (x < 0 || x >= W) continue; const i = (y * W + x) * 4; img[i] = c[0]; img[i + 1] = c[1]; img[i + 2] = c[2]; img[i + 3] = 255; }
  }
}

export function render(vox, out, opts = {}) {
  const view = opts.view || 'front';
  const tile = opts.tile || 8;
  const [W0, H0, D0] = vox.size;
  const band = opts.band || {};
  const xa = band.x ? band.x[0] : 0, xb = band.x ? band.x[1] : W0 - 1;
  const ya = band.y ? band.y[0] : 0, yb = band.y ? band.y[1] : H0 - 1;
  const za = band.z ? band.z[0] : 0, zb = band.z ? band.z[1] : D0 - 1;
  const get = (x, y, z) => {
    const s = vox.cells.get(`${x},${y},${z}`);
    return s === undefined ? null : vox.palette[s];
  };

  const bg = opts.bg === 'dark' ? [34, 38, 54] : [205, 205, 210];
  if (view === 'iso') return renderIso(vox, out, opts, { xa, xb, ya, yb, za, zb, tile, bg });
  if (view === 'quarter' || view === 'quarter_back') {
    // 斜二测：正面 + 一点侧面，最接近参考图的读法
    const kx = view === 'quarter' ? 0.46 : -0.46, ky = 0.24;
    const sw = Math.round((xb - xa + 1) + Math.abs(kx) * (zb - za + 1)) + 2;
    const sh = Math.round((yb - ya + 1) + ky * (zb - za + 1)) + 2;
    const W = sw * tile, Hh = sh * tile;
    const img = Buffer.alloc(W * Hh * 4);
    for (let i = 0; i < W * Hh; i++) { img[i * 4] = bg[0]; img[i * 4 + 1] = bg[1]; img[i * 4 + 2] = bg[2]; img[i * 4 + 3] = 255; }
    const paint = (sx, sy, blk, face) => {
      const [up, side] = colorOf(blk);
      let c = face === 'up' ? up : side.map((v) => (v * 0.94) | 0);
      rect(img, W, Hh, Math.round(sx * tile), Math.round(sy * tile), tile, tile, c);
    };
    for (let z = za; z <= zb; z++) {
      const d = view === 'quarter' ? (zb - z) : (z - za);
      for (let y = ya; y <= yb; y++) {
        for (let x = xa; x <= xb; x++) {
          const b = get(x, y, z); if (!b) continue;
          const sx = (x - xa) + kx * d;
          const sy = (yb - y) + ky * d;
          paint(sx, sy, b, 'side');
        }
      }
    }
    encodePng(W, Hh, img, out);
    return { out, W, H: Hh, view };
  }

  // 正投影：屏幕尺寸
  let sw, sh;
  if (view === 'top') { sw = (xb - xa + 1); sh = (zb - za + 1); }
  else if (view === 'front' || view === 'north') { sw = (xb - xa + 1); sh = (yb - ya + 1); }
  else { sw = (zb - za + 1); sh = (yb - ya + 1); }
  const W = sw * tile, Hh = sh * tile;
  const img = Buffer.alloc(W * Hh * 4);
  for (let i = 0; i < W * Hh; i++) { img[i * 4] = bg[0]; img[i * 4 + 1] = bg[1]; img[i * 4 + 2] = bg[2]; img[i * 4 + 3] = 255; }

  const paint = (sx, sy, blk, face) => {
    const [up, side] = colorOf(blk);
    let c = face === 'up' ? up : side;
    if (face === 'side') c = c.map((v) => (v * 0.92) | 0);
    rect(img, W, Hh, sx * tile, sy * tile, tile, tile, c);
  };

  if (view === 'top') {
    for (let y = ya; y <= yb; y++)
      for (let z = za; z <= zb; z++)
        for (let x = xa; x <= xb; x++) {
          const b = get(x, y, z); if (!b) continue;
          paint(x - xa, z - za, b, 'up');
        }
  } else if (view === 'front') {
    for (let z = za; z <= zb; z++)
      for (let y = ya; y <= yb; y++)
        for (let x = xa; x <= xb; x++) {
          const b = get(x, y, z); if (!b) continue;
          paint(x - xa, (yb - y), b, 'side');
        }
  } else if (view === 'north') {
    for (let z = zb; z >= za; z--)
      for (let y = ya; y <= yb; y++)
        for (let x = xb; x >= xa; x--) {
          const b = get(x, y, z); if (!b) continue;
          paint(xb - x, (yb - y), b, 'side');
        }
  } else if (view === 'east') {
    for (let x = xa; x <= xb; x++)
      for (let y = ya; y <= yb; y++)
        for (let z = za; z <= zb; z++) {
          const b = get(x, y, z); if (!b) continue;
          paint(z - za, (yb - y), b, 'side');
        }
  }
  encodePng(W, Hh, img, out);
  return { out, W, H: Hh, view };
}

function renderIso(vox, out, opts, b) {
  const tile = b.tile || 8;
  const PX = Math.max(1, Math.round(tile / 2)), PY = Math.max(1, Math.round(tile / 4)), PH = Math.max(2, tile);
  const front = (opts.view || 'iso') === 'iso' && opts.angle !== 'back';
  const cells = [];
  for (let y = b.ya; y <= b.yb; y++)
    for (let z = b.za; z <= b.zb; z++)
      for (let x = b.xa; x <= b.xb; x++) {
        const blk = vox.cells.get(`${x},${y},${z}`);
        if (blk !== undefined) cells.push([x, y, z, vox.palette[blk]]);
      }
  const u = front ? (x, z) => x + z : (x, z) => x - z;
  const v = front ? (x, z) => x - z : (x, z) => x + z;
  const depth = front ? (x, z) => x - z : (x, z) => x + z;
  let uMin = 1e9, uMax = -1e9, vMin = 1e9, vMax = -1e9;
  for (const [x, y, z] of cells) {
    const uu = u(x - b.xa, z - b.za) * PX, vv = v(x - b.xa, z - b.za) * PY - y * PH;
    if (uu < uMin) uMin = uu; if (uu > uMax) uMax = uu;
    if (vv < vMin) vMin = vv; if (vv > vMax) vMax = vv;
  }
  const PAD = 2 * PX + 12;
  const W = Math.round(uMax - uMin) + 2 * PX + PAD;
  const Hh = Math.round(vMax - vMin) + 2 * PY + PH + PAD;
  const ox = -uMin + PX + Math.round(PAD / 2);
  const oy = -vMin + 2 * PY + Math.round(PAD / 2);
  const img = Buffer.alloc(W * Hh * 4);
  const bg = b.bg || [34, 38, 54];
  for (let i = 0; i < W * Hh; i++) { img[i * 4] = bg[0]; img[i * 4 + 1] = bg[1]; img[i * 4 + 2] = bg[2]; img[i * 4 + 3] = 255; }
  const poly = (pts, c) => {
    let mn = Infinity, mx = -Infinity;
    for (const p of pts) { if (p[1] < mn) mn = p[1]; if (p[1] > mx) mx = p[1]; }
    for (let y = Math.floor(mn); y <= Math.ceil(mx); y++) {
      const xs = [];
      for (let i = 0; i < pts.length; i++) {
        const a = pts[i], bb = pts[(i + 1) % pts.length];
        if ((a[1] <= y && bb[1] > y) || (bb[1] <= y && a[1] > y)) xs.push(a[0] + ((y - a[1]) / (bb[1] - a[1])) * (bb[0] - a[0]));
      }
      xs.sort((p, q) => p - q);
      for (let k = 0; k + 1 < xs.length; k += 2)
        for (let x = Math.round(xs[k]); x <= Math.round(xs[k + 1]); x++) {
          if (x < 0 || x >= W || y < 0 || y >= Hh) continue;
          const i = (y * W + x) * 4; img[i] = c[0]; img[i + 1] = c[1]; img[i + 2] = c[2]; img[i + 3] = 255;
        }
    }
  };
  cells.sort((a, bb) => (depth(a[0] - b.xa, a[2] - b.za) - depth(bb[0] - b.xa, bb[2] - b.za)) || (a[1] - bb[1]));
  for (const [x, y, z, blk] of cells) {
    const [up, side] = colorOf(blk);
    const sx = ox + u(x - b.xa, z - b.za) * PX;
    const sy = oy + v(x - b.xa, z - b.za) * PY - y * PH;
    poly([[sx, sy - PY], [sx + PX, sy], [sx, sy + PY], [sx - PX, sy]], up);
    poly([[sx - PX, sy], [sx, sy + PY], [sx, sy + PY + PH], [sx - PX, sy + PH]], side.map((c) => (c * 0.74) | 0));
    poly([[sx + PX, sy], [sx, sy + PY], [sx, sy + PY + PH], [sx + PX, sy + PH]], side.map((c) => (c * 0.88) | 0));
  }
  encodePng(W, Hh, img, out);
  return { out, W, H: Hh, view: 'iso' };
}

/* ---------- CLI ---------- */
function main() {
  const argv = process.argv.slice(2);
  const file = argv[0], out = argv[1];
  if (!file || !out) { console.error('usage: render.mjs <nbt> <out.png> [--view front|east|north|top|iso] [--tile N] [--x a..b] [--y a..b] [--z a..b]'); process.exit(2); }
  const get = (k) => { const i = argv.indexOf(k); return i >= 0 ? argv[i + 1] : undefined; };
  const band = (k) => { const s = get(k); if (!s) return null; const m = /^(-?\d+)\.\.(-?\d+)$/.exec(s); return m ? [+m[1], +m[2]] : null; };
  const vox = loadStructure(file);
  const r = render(vox, out, {
    view: get('--view') || 'front',
    tile: parseInt(get('--tile') || '8', 10),
    angle: get('--angle'),
    bg: get('--bg') || 'dark',
    band: { x: band('--x'), y: band('--y'), z: band('--z') },
  });
  console.log(JSON.stringify(r));
}
if (process.argv[1] && process.argv[1].endsWith('render.mjs')) main();
