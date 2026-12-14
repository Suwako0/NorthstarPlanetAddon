// render.mjs — 晨昏线竞技场多角度 3D / 正交渲染器（含高空正前俯瞰视角，直接对照参考图 1、2、3）
// 用法：
//   node tools/mercury/render.mjs <nbt> <outDir>
// 输出：front.png, back.png, top.png, iso_sw.png, iso_se.png, hero_high.png, hero_low.png, sheet.png
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { readNbtFile } from '../moonsleep/nbt.mjs';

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

const HEX = (h) => [
  parseInt(h.slice(1, 3), 16),
  parseInt(h.slice(3, 5), 16),
  parseInt(h.slice(5, 7), 16),
];
const pair = (top, side = top) => [HEX(top), HEX(side)];

const COLORS = {
  // 深色砖石与钨钢
  'create:cut_deepslate_bricks': pair('#45454c', '#3a3a41'),
  'create:small_deepslate_bricks': pair('#3f3f46', '#35353c'),
  'create:polished_cut_deepslate': pair('#4d4d54', '#424249'),
  'create:layered_deepslate': pair('#484850', '#3d3d45'),
  'create:deepslate_pillar': pair('#44444b', '#393940'),
  'create:cut_scorchia_bricks': pair('#383432', '#2f2b29'),
  'northstar:mercury_deep_stone': pair('#3a3335', '#312a2c'),
  'northstar:tungsten_plating': pair('#39383d', '#302f34'),
  'northstar:tungsten_sheetmetal': pair('#424147', '#37363c'),
  'northstar:tungsten_pillar': pair('#3b3b3d', '#313133'),
  'northstar:tungsten_grate': pair('#37373c', '#2e2e33'),
  'northstar:martian_steel_plating': pair('#4b534e', '#404743'),
  'create:industrial_iron_block': pair('#4f4e52', '#444347'),
  'create:weathered_iron_block': pair('#5a5046', '#4d443b'),
  'create:railway_casing': pair('#55504a', '#48433e'),

  // 水星浅石地坪
  'northstar:polished_mercury_stone': pair('#76696a', '#685b5c'),
  'northstar:mercury_stone_bricks': pair('#806f70', '#706061'),
  'northstar:chiseled_mercury_stone': pair('#867475', '#766465'),
  'northstar:mercury_stone_pillar': pair('#827071', '#726061'),
  'create:cut_andesite_bricks': pair('#848689', '#747679'),
  'northstar_planet_addon:cloud_stone': pair('#7a8693', '#6b7784'),

  // 暖铜与本模组不可破坏晨昏线场地砖（切铜纹理）
  'northstar_planet_addon:messenger_arena_tile': pair('#c56d4f', '#b25d41'),
  'northstar_planet_addon:mercurius_altar': pair('#f2cc52', '#d9ae34'),
  'create:waxed_copper_tiles': pair('#cc7352', '#b86242'),
  'create:waxed_copper_shingles': pair('#c26a4b', '#ad593c'),
  'create:waxed_exposed_copper_tiles': pair('#a37f6a', '#916e5a'),
  'create:copper_casing': pair('#8e6353', '#7c5446'),
  'create:brass_casing': pair('#8a653a', '#76552f'),
  'create:brass_block': pair('#d4a65a', '#bf9249'),
  'create:andesite_casing': pair('#73654e', '#625642'),

  // 氧化青绿铜（冠顶、塔帽、前置角塔、大齿轮辐条）
  'create:waxed_oxidized_copper_tiles': pair('#56ae8f', '#4a9d7f'),
  'create:waxed_oxidized_copper_shingles': pair('#50a587', '#449477'),
  'create:waxed_weathered_copper_tiles': pair('#6ea378', '#5e9067'),
  'create:waxed_weathered_copper_shingles': pair('#699a71', '#5a8862'),

  // 脚手架、桁架、栏杆、链条
  'create:copper_scaffolding': pair('#d4754a', '#bd633b'),
  'create:brass_scaffolding': pair('#d6a856', '#bf9245'),
  'create:andesite_scaffolding': pair('#787a7e', '#67696d'),
  'create:metal_girder': pair('#48494f', '#3d3e44'),
  'create:copper_bars': pair('#c26e50', '#ad5d41'),
  'create:brass_bars': pair('#d4a758', '#be9347'),
  'create:copper_ladder': pair('#c67050', '#b05f41'),
  'create:ornate_iron_window': pair('#6e828c', '#5c6f78'),
  'minecraft:chain': pair('#5c636e', '#4b515c'),

  // 机械动力与红石配件
  'create:shaft': pair('#8b8d92', '#797b80'),
  'create:cogwheel': pair('#a88658', '#94744a'),
  'create:large_cogwheel': pair('#a88658', '#94744a'),
  'northstar:iron_cogwheel': pair('#898c92', '#777a80'),
  'northstar:iron_large_cogwheel': pair('#898c92', '#777a80'),
  'create:gearbox': pair('#736755', '#625747'),
  'create:flywheel': pair('#d4a858', '#be9346'),
  'create:rope_pulley': pair('#8f6d4a', '#7a5c3d'),
  'create:fluid_pipe': pair('#c6744c', '#b0623d'),
  'create:fluid_tank': pair('#bf7452', '#a86242'),
  'create:steam_whistle': pair('#d9ad58', '#c29746'),
  'create:copper_valve_handle': pair('#db7d56', '#c26b46'),
  'create:redstone_link': pair('#c44638', '#a8382c'),
  'create:rose_quartz_lamp': pair('#ff4b58', '#e33544'),
  'create:red_nixie_tube': pair('#ff4a3d', '#e03528'),
  'create:display_board': pair('#2c3238', '#22282d'),
  'create:stressometer': pair('#c99c52', '#b38840'),

  // 光源与北极星/本模组设备
  'northstar:glowstone_lamp': pair('#ffda7a', '#f0c458'),
  'northstar:mercury_stone_lamp': pair('#ffd980', '#e8be60'),
  'northstar:martian_steel_lamp': pair('#ffe6a4', '#f2cf7c'),
  'northstar:martian_steel_blue_lamp': pair('#84f2ff', '#62daee'),
  'minecraft:sea_lantern': pair('#d8ffff', '#b2f7f4'),
  'northstar:glowstone_lantern': pair('#ffde82', '#f2c558'),
  'northstar:vent': pair('#6e7075', '#5d5f64'),
  'northstar:computer_rack': pair('#4c6066', '#3e4f54'),
  'northstar:temperature_regulator': pair('#7c6e62', '#695c51'),
  'northstar:combustion_engine': pair('#666a70', '#54585e'),
  'northstar_planet_addon:red_ironstone': pair('#9e382c', '#852d22'),
  'northstar_planet_addon:sulfur_crystal_block': pair('#f2cc44', '#d9b22e'),
  'northstar_planet_addon:tungsten_heater_plate': pair('#e8682c', '#cc541e'),
  'northstar_planet_addon:vacuum_pump': pair('#3d4c52', '#303e44'),
  'northstar_planet_addon:vacuum_sensor': pair('#32525c', '#26414a'),
  'northstar_planet_addon:titanium_centrifuge': pair('#485b62', '#394a50'),
};

function colorOf(state) {
  const id = state.split('[')[0];
  if (COLORS[id]) return COLORS[id];
  const base = id.replace(/_(stairs|slab|wall)$/, '');
  if (COLORS[base]) return COLORS[base];
  if (COLORS[base + 's']) return COLORS[base + 's'];
  if (base.endsWith('_brick') && COLORS[base + 's']) return COLORS[base + 's'];
  if (base.endsWith('_tile') && COLORS[base + 's']) return COLORS[base + 's'];
  if (base.endsWith('_shingle') && COLORS[base + 's']) return COLORS[base + 's'];
  return pair('#7a7a80', '#6a6a70');
}

/* ---------- 最小 PNG 编码器 ---------- */
const CRC_TBL = new Uint32Array(256);
for (let i = 0; i < 256; i++) {
  let c = i;
  for (let k = 0; k < 8; k++) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
  CRC_TBL[i] = c >>> 0;
}
function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TBL[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length, 0);
  const t = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(Buffer.concat([t, data])), 0);
  return Buffer.concat([len, t, data, crc]);
}
function encodePng(w, h, rgba, outPath) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const png = Buffer.concat([sig, chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 6 })), chunk('IEND', Buffer.alloc(0))]);
  fs.mkdirSync(path.dirname(outPath), { recursive: true });
  fs.writeFileSync(outPath, png);
}

function createCanvas(w, h, bg) {
  const img = Buffer.alloc(w * h * 4);
  for (let i = 0; i < w * h; i++) {
    img[i * 4] = bg[0]; img[i * 4 + 1] = bg[1]; img[i * 4 + 2] = bg[2]; img[i * 4 + 3] = 255;
  }
  return { w, h, img };
}

function createTwilightCanvas(w, h) {
  const img = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) {
    const ty = y / Math.max(1, h - 1);
    for (let x = 0; x < w; x++) {
      const tx = x / Math.max(1, w - 1);
      // 模拟晨昏线天空：左晨曦暖金、右夜空深靛蓝
      const r = Math.round((1 - tx) * (155 * (1 - ty * 0.45)) + tx * (28 + 18 * ty));
      const g = Math.round((1 - tx) * (112 * (1 - ty * 0.45)) + tx * (34 + 16 * ty));
      const b = Math.round((1 - tx) * (96 * (1 - ty * 0.35)) + tx * (58 + 20 * ty));
      const i = (y * w + x) * 4;
      img[i] = Math.min(255, r); img[i + 1] = Math.min(255, g); img[i + 2] = Math.min(255, b); img[i + 3] = 255;
    }
  }
  return { w, h, img };
}

function drawRect(cv, x, y, w, h, c) {
  const x0 = Math.max(0, Math.floor(x)), y0 = Math.max(0, Math.floor(y));
  const x1 = Math.min(cv.w, Math.ceil(x + w)), y1 = Math.min(cv.h, Math.ceil(y + h));
  for (let py = y0; py < y1; py++) {
    for (let px = x0; px < x1; px++) {
      const i = (py * cv.w + px) * 4;
      cv.img[i] = c[0]; cv.img[i + 1] = c[1]; cv.img[i + 2] = c[2]; cv.img[i + 3] = 255;
    }
  }
}

function renderOrtho(vox, view, tile = 5, bg = [38, 44, 58]) {
  const [SX, SY, SZ] = vox.size;
  const get = (x, y, z) => {
    const idx = vox.cells.get(`${x},${y},${z}`);
    return idx === undefined ? null : vox.palette[idx];
  };
  let sw, sh;
  if (view === 'top') { sw = SX; sh = SZ; }
  else if (view === 'front' || view === 'back') { sw = SX; sh = SY; }
  else { sw = SZ; sh = SY; }
  const cv = createCanvas(sw * tile, sh * tile, bg);
  const shade = (c, f) => [Math.min(255, (c[0] * f) | 0), Math.min(255, (c[1] * f) | 0), Math.min(255, (c[2] * f) | 0)];

  if (view === 'front') {
    for (let z = 0; z < SZ; z++) {
      const depthF = 0.68 + 0.32 * (z / Math.max(1, SZ - 1));
      for (let y = 0; y < SY; y++) for (let x = 0; x < SX; x++) {
        const b = get(x, y, z); if (!b) continue;
        const [, side] = colorOf(b);
        drawRect(cv, x * tile, (SY - 1 - y) * tile, tile, tile, shade(side, depthF));
      }
    }
  } else if (view === 'back') {
    for (let z = SZ - 1; z >= 0; z--) {
      const depthF = 0.68 + 0.32 * ((SZ - 1 - z) / Math.max(1, SZ - 1));
      for (let y = 0; y < SY; y++) for (let x = 0; x < SX; x++) {
        const b = get(x, y, z); if (!b) continue;
        const [, side] = colorOf(b);
        drawRect(cv, (SX - 1 - x) * tile, (SY - 1 - y) * tile, tile, tile, shade(side, depthF));
      }
    }
  } else if (view === 'top') {
    for (let y = 0; y < SY; y++) {
      const hF = 0.68 + 0.32 * (y / Math.max(1, SY - 1));
      for (let z = 0; z < SZ; z++) for (let x = 0; x < SX; x++) {
        const b = get(x, y, z); if (!b) continue;
        const [up] = colorOf(b);
        drawRect(cv, x * tile, z * tile, tile, tile, shade(up, hF));
      }
    }
  }
  return cv;
}

// 真实 3D 透视相机渲染（快速体素光线步进/Z-Buffer 投影，完美复刻参考图 1 的高空正前俯瞰与参考图 3 的低角度正面透视！）
function renderPerspective(vox, camPos, lookAt, width = 960, height = 540, fovDeg = 50) {
  const [SX, SY, SZ] = vox.size;
  const cv = createTwilightCanvas(width, height);
  const zbuf = new Float32Array(width * height).fill(1e9);

  // 相机基向量
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
  const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const norm = (v) => { const l = Math.hypot(v[0], v[1], v[2]) || 1; return [v[0] / l, v[1] / l, v[2] / l]; };

  const fwd = norm(sub(lookAt, camPos));
  const right = norm(cross(fwd, [0, 1, 0]));
  const up = cross(right, fwd);
  const focal = (height * 0.5) / Math.tan((fovDeg * Math.PI) / 360);

  // 太阳晨曦方向（左前上方，还原参考图左侧暖光、右侧冷阴影）
  const sunDir = norm([-0.65, 0.72, 0.35]);

  // 预计算每个体素的可见性（跳过全封闭内部块，极大提速）
  const hasCell = (x, y, z) => vox.cells.has(`${x},${y},${z}`);
  const faces = [
    { n: [0, 1, 0], off: [0, 1, 0], quad: [[0,1,0],[1,1,0],[1,1,1],[0,1,1]], isTop: true },
    { n: [0, 0, 1], off: [0, 0, 1], quad: [[0,0,1],[1,0,1],[1,1,1],[0,1,1]], isTop: false },
    { n: [0, 0, -1], off: [0, 0, -1], quad: [[1,0,0],[0,0,0],[0,1,0],[1,1,0]], isTop: false },
    { n: [1, 0, 0], off: [1, 0, 0], quad: [[1,0,1],[1,0,0],[1,1,0],[1,1,1]], isTop: false },
    { n: [-1, 0, 0], off: [-1, 0, 0], quad: [[0,0,0],[0,0,1],[0,1,1],[0,1,0]], isTop: false },
  ];

  const proj = (wx, wy, wz) => {
    const rx = wx - camPos[0], ry = wy - camPos[1], rz = wz - camPos[2];
    const cz = rx * fwd[0] + ry * fwd[1] + rz * fwd[2];
    if (cz <= 0.5) return null;
    const cx = rx * right[0] + ry * right[1] + rz * right[2];
    const cy = rx * up[0] + ry * up[1] + rz * up[2];
    return [width * 0.5 + (cx * focal) / cz, height * 0.5 - (cy * focal) / cz, cz];
  };

  const rasterTri = (p0, p1, p2, col) => {
    const minX = Math.max(0, Math.floor(Math.min(p0[0], p1[0], p2[0])));
    const maxX = Math.min(width - 1, Math.ceil(Math.max(p0[0], p1[0], p2[0])));
    const minY = Math.max(0, Math.floor(Math.min(p0[1], p1[1], p2[1])));
    const maxY = Math.min(height - 1, Math.ceil(Math.max(p0[1], p1[1], p2[1])));
    const denom = (p1[1] - p2[1]) * (p0[0] - p2[0]) + (p2[0] - p1[0]) * (p0[1] - p2[1]);
    if (Math.abs(denom) < 1e-4) return;
    const invD = 1 / denom;
    for (let py = minY; py <= maxY; py++) {
      for (let px = minX; px <= maxX; px++) {
        const w0 = ((p1[1] - p2[1]) * (px - p2[0]) + (p2[0] - p1[0]) * (py - p2[1])) * invD;
        if (w0 < -1e-4) continue;
        const w1 = ((p2[1] - p0[1]) * (px - p2[0]) + (p0[0] - p2[0]) * (py - p2[1])) * invD;
        if (w1 < -1e-4) continue;
        const w2 = 1 - w0 - w1;
        if (w2 < -1e-4) continue;
        const depth = w0 * p0[2] + w1 * p1[2] + w2 * p2[2];
        const idx = py * width + px;
        if (depth < zbuf[idx]) {
          zbuf[idx] = depth;
          const ci = idx * 4;
          cv.img[ci] = col[0]; cv.img[ci + 1] = col[1]; cv.img[ci + 2] = col[2]; cv.img[ci + 3] = 255;
        }
      }
    }
  };

  for (const [k, stateIdx] of vox.cells.entries()) {
    const [x, y, z] = k.split(',').map(Number);
    const blk = vox.palette[stateIdx];
    const [topCol, sideCol] = colorOf(blk);
    const isGlow = blk.includes('lamp') || blk.includes('lantern') || blk.includes('sulfur') || blk.includes('altar');

    for (const f of faces) {
      if (hasCell(x + f.off[0], y + f.off[1], z + f.off[2])) continue;
      // 背面剔除
      const toCam = [camPos[0] - (x + 0.5), camPos[1] - (y + 0.5), camPos[2] - (z + 0.5)];
      if (dot(f.n, toCam) <= 0) continue;

      const pts = [];
      let ok = true;
      for (const q of f.quad) {
        const p = proj(x + q[0], y + q[1], z + q[2]);
        if (!p) { ok = false; break; }
        pts.push(p);
      }
      if (!ok) continue;

      const base = f.isTop ? topCol : sideCol;
      let lit;
      if (isGlow) {
        lit = base;
      } else {
        const ndl = Math.max(0, dot(f.n, sunDir));
        const shade = 0.56 + 0.48 * ndl;
        // 轻微暖冷晨昏环境光染色
        const warmTint = f.n[0] < 0 ? 1.08 : 0.96;
        const coolTint = f.n[0] > 0 ? 1.07 : 0.97;
        lit = [
          Math.min(255, Math.round(base[0] * shade * warmTint)),
          Math.min(255, Math.round(base[1] * shade)),
          Math.min(255, Math.round(base[2] * shade * coolTint)),
        ];
      }
      rasterTri(pts[0], pts[1], pts[2], lit);
      rasterTri(pts[0], pts[2], pts[3], lit);
    }
  }
  return cv;
}

function blit(dst, src, dx, dy) {
  for (let y = 0; y < src.h; y++) {
    const ty = dy + y;
    if (ty < 0 || ty >= dst.h) continue;
    for (let x = 0; x < src.w; x++) {
      const tx = dx + x;
      if (tx < 0 || tx >= dst.w) continue;
      const si = (y * src.w + x) * 4;
      const di = (ty * dst.w + tx) * 4;
      dst.img[di] = src.img[si];
      dst.img[di + 1] = src.img[si + 1];
      dst.img[di + 2] = src.img[si + 2];
      dst.img[di + 3] = 255;
    }
  }
}

function main() {
  const nbtFile = process.argv[2] || 'src/main/resources/data/northstar_planet_addon/structure/mercury_messenger_arena.nbt';
  const outDir = process.argv[3] || 'out/mercury';
  const vox = loadStructure(nbtFile);
  const [SX, SY, SZ] = vox.size;
  console.log(`Loaded ${nbtFile}: size=${SX}x${SY}x${SZ}, blocks=${vox.cells.size}, palette=${vox.palette.length}`);

  const cx = SX * 0.5, cz = SZ * 0.5;
  // 视角 1：高空 3/4 正前俯瞰（严格对标参考图 1）
  const heroHigh = renderPerspective(vox, [cx, 54, SZ + 52], [cx, 12, cz - 4], 960, 540, 48);
  // 视角 2：低角度正前仰俯（严格对标参考图 3）
  const heroLow = renderPerspective(vox, [cx + 4, 24, SZ + 46], [cx, 15, cz - 2], 960, 540, 50);
  // 视角 3：侧后 3/4 透视（检查背面双齿轮与后壁）
  const heroBack = renderPerspective(vox, [cx + 48, 42, -38], [cx, 14, cz], 800, 480, 48);
  const front = renderOrtho(vox, 'front', 5);
  const top = renderOrtho(vox, 'top', 5);

  encodePng(heroHigh.w, heroHigh.h, heroHigh.img, path.join(outDir, 'hero_high.png'));
  encodePng(heroLow.w, heroLow.h, heroLow.img, path.join(outDir, 'hero_low.png'));
  encodePng(heroBack.w, heroBack.h, heroBack.img, path.join(outDir, 'hero_back.png'));
  encodePng(front.w, front.h, front.img, path.join(outDir, 'front.png'));
  encodePng(top.w, top.h, top.img, path.join(outDir, 'top.png'));

  const pad = 12;
  const W = heroHigh.w + heroLow.w + pad * 3;
  const H = heroHigh.h + Math.max(top.h, heroBack.h) + pad * 3;
  const sheet = createCanvas(W, H, [20, 24, 34]);
  blit(sheet, heroHigh, pad, pad);
  blit(sheet, heroLow, pad * 2 + heroHigh.w, pad);
  blit(sheet, top, pad, pad * 2 + heroHigh.h);
  blit(sheet, heroBack, pad * 2 + top.w, pad * 2 + heroHigh.h);
  encodePng(sheet.w, sheet.h, sheet.img, path.join(outDir, 'sheet.png'));
  console.log(`Rendered views to ${outDir}`);
}

main();
