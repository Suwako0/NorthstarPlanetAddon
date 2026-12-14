// render_janus.mjs — 双面神殿（mercury_janus_temple）多角度 3D 渲染与分层拆解验收工具
// 用法：
//   node tools/mercury/render_janus.mjs [nbt] [outDir]
// 输出：front_persp.png, iso_left.png, iso_right.png, back_persp.png, top.png, sheet.png
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { readNbtFile } from '../moonsleep/nbt.mjs';

function loadStructure(file) {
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
  // 本模组方块
  'northstar_planet_addon:janus_temple_brick': pair('#3b3c44', '#313239'),
  'northstar_planet_addon:janus_altar': pair('#f2d054', '#b868e8'),
  'northstar_planet_addon:messenger_arena_tile': pair('#c56d4f', '#b25d41'),
  'northstar_planet_addon:sulfur_crystal_block': pair('#ff8c28', '#eb6c18'),
  'northstar_planet_addon:red_ironstone': pair('#9e382c', '#852d22'),
  'northstar_planet_addon:cloud_stone': pair('#7a8693', '#6b7784'),
  'northstar_planet_addon:mars_ice': pair('#60b4e8', '#4898d0'),
  'northstar_planet_addon:vacuum_pump': pair('#3d4c52', '#303e44'),
  'northstar_planet_addon:titanium_centrifuge': pair('#485b62', '#394a50'),

  // 深色砖石与钨/钛金属
  'create:cut_deepslate_bricks': pair('#47474f', '#3c3c44'),
  'create:small_deepslate_bricks': pair('#404048', '#35353d'),
  'create:polished_cut_deepslate': pair('#4f4f58', '#44444c'),
  'create:layered_deepslate': pair('#4a4a52', '#3f3f47'),
  'create:deepslate_pillar': pair('#45454d', '#3a3a42'),
  'northstar:mercury_deep_stone': pair('#3c3537', '#322b2d'),
  'northstar:tungsten_plating': pair('#39383d', '#302f34'),
  'northstar:tungsten_pillar': pair('#3b3b3d', '#313133'),
  'northstar:tungsten_grate': pair('#4a4b52', '#3e3f46'),
  'northstar:titanium_plating': pair('#c2c8d0', '#acb3bc'),
  'northstar:titanium_pillar': pair('#b6bcc4', '#a0a6ae'),
  'create:industrial_iron_block': pair('#525054', '#464448'),
  'create:weathered_iron_block': pair('#5a5046', '#4d443b'),

  // 水星石材与棋盘白砖/红砖/蓝石
  'northstar:polished_mercury_stone': pair('#7b6e70', '#6d6062'),
  'northstar:mercury_stone_bricks': pair('#847476', '#746466'),
  'northstar:chiseled_mercury_stone': pair('#8a787a', '#7a686a'),
  'create:polished_cut_calcite': pair('#e6e6ed', '#d4d4dc'),
  'create:cut_limestone_bricks': pair('#bab5a8', '#a8a396'),
  'create:cut_crimsite_bricks': pair('#962d36', '#7d222a'),
  'create:cut_asurine_bricks': pair('#3d7ea8', '#30698e'),
  'northstar:lunar_sapphire_block': pair('#2d62b8', '#224f9c'),
  'create:cut_veridium_bricks': pair('#206758', '#185447'),

  // 暖铜
  'create:waxed_copper_tiles': pair('#d47550', '#bf6340'),
  'create:waxed_copper_shingles': pair('#c96b47', '#b45a38'),
  'create:waxed_exposed_copper_tiles': pair('#a88068', '#956f58'),
  'create:copper_casing': pair('#8e6353', '#7c5446'),

  // 氧化青绿铜（守护面具）
  'create:waxed_oxidized_copper_tiles': pair('#58b594', '#49a383'),
  'create:waxed_oxidized_copper_shingles': pair('#50a888', '#429678'),
  'create:waxed_weathered_copper_tiles': pair('#6ea67c', '#5e936b'),
  'create:waxed_weathered_copper_shingles': pair('#669b74', '#568863'),

  // 金赭石与黄铜（看台、浮雕、大齿轮、管道、引桥）
  'create:cut_ochrum_bricks': pair('#b38754', '#9e7444'),
  'create:polished_cut_ochrum': pair('#bf935c', '#aa804c'),
  'create:layered_ochrum': pair('#a87e4d', '#946c3e'),
  'create:brass_block': pair('#dfb25c', '#c99c48'),
  'create:brass_casing': pair('#866036', '#73502b'),
  'create:andesite_casing': pair('#73654e', '#625642'),

  // 桁架、脚手架、栏杆、梯子、链条
  'create:metal_girder': pair('#505259', '#43454c'),
  'create:andesite_scaffolding': pair('#7a7d84', '#686b72'),
  'create:copper_scaffolding': pair('#d4754a', '#bd633b'),
  'create:brass_scaffolding': pair('#d6a856', '#bf9245'),
  'create:andesite_bars': pair('#6d7078', '#5b5e66'),
  'create:copper_bars': pair('#c26e50', '#ad5d41'),
  'create:brass_bars': pair('#d4a758', '#be9347'),
  'create:brass_ladder': pair('#d4a854', '#be9442'),
  'minecraft:chain': pair('#636a75', '#505661'),

  // 机械动力与照明
  'create:shaft': pair('#8b8d92', '#797b80'),
  'create:cogwheel': pair('#b08a58', '#9a7648'),
  'create:large_cogwheel': pair('#b08a58', '#9a7648'),
  'northstar:iron_large_cogwheel': pair('#898c92', '#777a80'),
  'create:gearbox': pair('#736755', '#625747'),
  'create:flywheel': pair('#d8ad5c', '#c29848'),
  'create:elevator_pulley': pair('#8a6842', '#755736'),
  'create:fluid_pipe': pair('#d4a44e', '#bd903d'),
  'create:fluid_tank': pair('#bf7452', '#a86242'),
  'create:steam_whistle': pair('#dfb25c', '#c89b48'),
  'create:lit_blaze_burner': pair('#ff9c2a', '#e86814'),
  'create:rose_quartz_lamp': pair('#ff5a36', '#e64222'),
  'northstar:glowstone_lamp': pair('#ffda74', '#f0c450'),
  'northstar:mercury_stone_lamp': pair('#ffd980', '#e8be60'),
  'northstar:martian_steel_blue_lamp': pair('#5ef0ff', '#3cd4ea'),
  'minecraft:sea_lantern': pair('#a8ffff', '#7cf2f4'),
  'northstar:glowstone_lantern': pair('#ffe082', '#f2c858'),
  'northstar:vent': pair('#6e7075', '#5d5f64'),
  'northstar:oxygen_sealer': pair('#5a6a70', '#49585e'),
  'northstar:temperature_regulator': pair('#7c6e62', '#695c51'),
  'northstar:computer_rack': pair('#4c6066', '#3e4f54'),
  'northstar:combustion_engine': pair('#666a70', '#54585e'),
};

function colorOf(state) {
  const id = state.split('[')[0];
  if (COLORS[id]) return COLORS[id];
  const base = id.replace(/_(stairs|slab|wall)$/, '');
  if (COLORS[base]) return COLORS[base];
  if (COLORS[base + 's']) return COLORS[base + 's'];
  return pair('#7a7a80', '#6a6a70');
}

/* ---------- PNG 编码 ---------- */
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
  ihdr[8] = 8; ihdr[9] = 6;
  const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const png = Buffer.concat([sig, chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 6 })), chunk('IEND', Buffer.alloc(0))]);
  fs.mkdirSync(path.dirname(outPath), { recursive: true });
  fs.writeFileSync(outPath, png);
}

function createSkyCanvas(w, h) {
  const img = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) {
    const ty = y / Math.max(1, h - 1);
    const r = Math.round(135 + 65 * ty);
    const g = Math.round(168 + 52 * ty);
    const b = Math.round(215 + 28 * ty);
    for (let x = 0; x < w; x++) {
      const i = (y * w + x) * 4;
      img[i] = r; img[i + 1] = g; img[i + 2] = b; img[i + 3] = 255;
    }
  }
  return { w, h, img };
}

function createCanvas(w, h, bg) {
  const img = Buffer.alloc(w * h * 4);
  for (let i = 0; i < w * h; i++) {
    img[i * 4] = bg[0]; img[i * 4 + 1] = bg[1]; img[i * 4 + 2] = bg[2]; img[i * 4 + 3] = 255;
  }
  return { w, h, img };
}

function renderPerspective(vox, camPos, lookAt, width = 900, height = 560, fovDeg = 46) {
  const cv = createSkyCanvas(width, height);
  const zbuf = new Float32Array(width * height).fill(1e9);

  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
  const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const norm = (v) => { const l = Math.hypot(v[0], v[1], v[2]) || 1; return [v[0] / l, v[1] / l, v[2] / l]; };

  const fwd = norm(sub(lookAt, camPos));
  const right = norm(cross(fwd, [0, 1, 0]));
  const up = cross(right, fwd);
  const focal = (height * 0.5) / Math.tan((fovDeg * Math.PI) / 360);
  const sunDir = norm([-0.55, 0.78, 0.45]);

  const hasCell = (x, y, z) => vox.cells.has(`${x},${y},${z}`);
  const faces = [
    { n: [0, 1, 0], off: [0, 1, 0], quad: [[0,1,0],[1,1,0],[1,1,1],[0,1,1]], isTop: true },
    { n: [0, -1, 0], off: [0, -1, 0], quad: [[0,0,1],[1,0,1],[1,0,0],[0,0,0]], isTop: false },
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

  const blockBox = (blk) => {
    const id = blk.split('[')[0];
    if (id.includes('chain')) return [0.38, 0.0, 0.38, 0.62, 1.0, 0.62];
    if (id.includes('shaft') || id.includes('bars')) return [0.32, 0.0, 0.32, 0.68, 1.0, 0.68];
    if (id.includes('metal_girder')) return [0.18, 0.18, 0.18, 0.82, 0.82, 0.82];
    if (id.includes('glowstone_lantern')) return [0.28, 0.12, 0.28, 0.72, 0.78, 0.72];
    if (id.includes('_slab')) {
      return blk.includes('type=top') ? [0, 0.5, 0, 1, 1, 1] : [0, 0, 0, 1, 0.5, 1];
    }
    return [0, 0, 0, 1, 1, 1];
  };

  for (const [k, stateIdx] of vox.cells.entries()) {
    const [x, y, z] = k.split(',').map(Number);
    const blk = vox.palette[stateIdx];
    const [topCol, sideCol] = colorOf(blk);
    const isGlow = blk.includes('lamp') || blk.includes('lantern') || blk.includes('sulfur') || blk.includes('blaze') || blk.includes('altar');
    const [x0, y0, z0, x1, y1, z1] = blockBox(blk);
    const isFull = x0 === 0 && y0 === 0 && z0 === 0 && x1 === 1 && y1 === 1 && z1 === 1;

    for (const f of faces) {
      if (isFull && hasCell(x + f.off[0], y + f.off[1], z + f.off[2])) {
        const nb = vox.palette[vox.cells.get(`${x + f.off[0]},${y + f.off[1]},${z + f.off[2]}`)];
        const nbBox = blockBox(nb);
        if (nbBox[0] === 0 && nbBox[1] === 0 && nbBox[2] === 0 && nbBox[3] === 1 && nbBox[4] === 1 && nbBox[5] === 1) continue;
      }
      const toCam = [camPos[0] - (x + 0.5), camPos[1] - (y + 0.5), camPos[2] - (z + 0.5)];
      if (dot(f.n, toCam) <= 0) continue;

      const pts = [];
      let ok = true;
      for (const q of f.quad) {
        const vx = x + (q[0] ? x1 : x0);
        const vy = y + (q[1] ? y1 : y0);
        const vz = z + (q[2] ? z1 : z0);
        const p = proj(vx, vy, vz);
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
        const shade = 0.58 + 0.46 * ndl;
        lit = [
          Math.min(255, Math.round(base[0] * shade)),
          Math.min(255, Math.round(base[1] * shade)),
          Math.min(255, Math.round(base[2] * shade)),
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
  const nbtFile = process.argv[2] || 'src/main/resources/data/northstar_planet_addon/structure/mercury_janus_temple.nbt';
  const outDir = process.argv[3] || 'out/janus';
  const vox = loadStructure(nbtFile);
  const [SX, SY, SZ] = vox.size;
  console.log(`Loaded ${nbtFile}: size=${SX}x${SY}x${SZ}, blocks=${vox.cells.size}, palette=${vox.palette.length}`);

  const cx = 36, cz = 36;
  // 1) 正立面透视（对标参考图 2，完整框出底层水火槽、引桥与顶层天穹齿轮环）
  const frontPersp = renderPerspective(vox, [cx, 26, cz + 104], [cx, 26, cz], 960, 600, 44);
  // 2) 左前高空 3/4 俯瞰（对标参考图 4）
  const isoLeft = renderPerspective(vox, [cx - 56, 70, cz + 78], [cx, 24, cz], 960, 600, 46);
  // 3) 右前高空 3/4 俯瞰（对标参考图 5）
  const isoRight = renderPerspective(vox, [cx + 56, 70, cz + 78], [cx, 24, cz], 960, 600, 46);
  // 4) 背面 3/4 俯瞰（检验夜面双生浮雕、北看台与后壁）
  const backPersp = renderPerspective(vox, [cx + 46, 52, cz - 82], [cx, 24, cz], 960, 600, 46);

  encodePng(frontPersp.w, frontPersp.h, frontPersp.img, path.join(outDir, 'front_persp.png'));
  encodePng(isoLeft.w, isoLeft.h, isoLeft.img, path.join(outDir, 'iso_left.png'));
  encodePng(isoRight.w, isoRight.h, isoRight.img, path.join(outDir, 'iso_right.png'));
  encodePng(backPersp.w, backPersp.h, backPersp.img, path.join(outDir, 'back_persp.png'));

  const pad = 12;
  const sheet = createCanvas(960 * 2 + pad * 3, 600 * 2 + pad * 3, [22, 26, 36]);
  blit(sheet, frontPersp, pad, pad);
  blit(sheet, isoLeft, pad * 2 + 960, pad);
  blit(sheet, isoRight, pad, pad * 2 + 600);
  blit(sheet, backPersp, pad * 2 + 960, pad * 2 + 600);
  encodePng(sheet.w, sheet.h, sheet.img, path.join(outDir, 'sheet.png'));
  console.log(`Rendered Janus Temple previews to ${outDir}`);
}

main();
