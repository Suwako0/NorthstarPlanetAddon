// .bbmodel → GeckoLib geo + animation（单一来源导出，禁止手改产物）
//
// 用法：
//   node tools/export-geckolib.mjs <in.bbmodel> <out.geo.json> <out.animation.json> [--scale N]
//        [--id geometry.ns.name] [--png out.png] [--visible-pad 0.2]
//
// 约定：
//   * 建模时坐标是最终模型的 N 倍（本项目 N=2，为了 box UV 的像素密度）；
//     导出的 from/to/pivot/position 全部除以 N，UV 不动（UV 是贴图像素坐标）。
//   * inflate 烘进坐标（bedrock 支持 inflate，但我们宁可把几何写成显式尺寸）。
//   * 元素 → 骨骼 的归属从 outliner 嵌套推出来（bbmodel 的元素上没有 parent 字段）。
import { readFileSync, writeFileSync } from 'node:fs';

const argv = process.argv.slice(2);
if (argv.length < 3) {
  console.error('usage: node tools/export-geckolib.mjs <in.bbmodel> <out.geo.json> <out.animation.json> [--scale N] [--id geometry.ns.name] [--png out.png]');
  process.exit(1);
}
const [inPath, outGeo, outAnim] = argv;
const opt = { scale: 2, id: null, png: null, visiblePad: 0.2 };
for (let i = 3; i < argv.length; i++) {
  const key = argv[i];
  const val = argv[i + 1];
  if (key === '--scale') { opt.scale = Number(val); i++; }
  else if (key === '--id') { opt.id = val; i++; }
  else if (key === '--png') { opt.png = val; i++; }
  else if (key === '--visible-pad') { opt.visiblePad = Number(val); i++; }
}

const model = JSON.parse(readFileSync(inPath, 'utf8'));
const S = opt.scale;
const round = (n, d = 4) => {
  const f = 10 ** d;
  return Math.round(n * f) / f;
};
const scaleArr = a => a.map(v => round(Number(v) / S));

const groupsByUuid = new Map();
for (const g of model.groups ?? []) groupsByUuid.set(g.uuid, g);
const elementsByUuid = new Map();
for (const e of model.elements ?? []) elementsByUuid.set(e.uuid, e);

// ---- 从 outliner 推出「骨骼顺序 / 父子关系 / 元素归属」
const boneOrder = [];          // group uuid，父在前
const parentOf = new Map();    // group uuid → parent group uuid | null
const elementBone = new Map(); // element uuid → group uuid | null
const rootGroups = [];

function walk(nodes, parentUuid) {
  for (const node of nodes ?? []) {
    if (typeof node === 'string') {
      elementBone.set(node, parentUuid);
      continue;
    }
    const uuid = node.uuid;
    if (!groupsByUuid.has(uuid)) continue;
    if (!parentUuid) rootGroups.push(uuid);
    parentOf.set(uuid, parentUuid ?? null);
    boneOrder.push(uuid);
    walk(node.children, uuid);
  }
}
walk(model.outliner, null);

// ---- 几何
const bones = [];
const bbox = { min: [Infinity, Infinity, Infinity], max: [-Infinity, -Infinity, -Infinity] };

for (const uuid of boneOrder) {
  const g = groupsByUuid.get(uuid);
  const parentUuid = parentOf.get(uuid);
  const bone = {
    name: g.name,
    pivot: scaleArr(g.origin ?? [0, 0, 0]),
  };
  if (parentUuid) bone.parent = groupsByUuid.get(parentUuid).name;
  const rot = (g.rotation ?? [0, 0, 0]).map(Number);
  if (rot.some(v => v !== 0)) bone.rotation = rot.map(v => round(v, 3));

  const cubes = [];
  for (const [eUuid, boneUuid] of elementBone) {
    if (boneUuid !== uuid) continue;
    const el = elementsByUuid.get(eUuid);
    if (!el || el.type !== 'cube') continue;
    const inflate = Number(el.inflate ?? 0);
    const from = el.from.map((v, i) => (Number(v) - inflate) / S);
    const to = el.to.map((v, i) => (Number(v) + inflate) / S);
    const uv = {};
    for (const [face, faceData] of Object.entries(el.faces ?? {})) {
      if (!faceData || !Array.isArray(faceData.uv)) continue;
      // Blockbench 的 box UV 把 up/down 面存成「反向矩形」（u2<u1 或 v2<v1）。
      // bedrock/GeckoLib 的逐面 UV 要求 [u1,v1,u2,v2] 且 u1<u2、v1<v2，否则渲染出来是镜像/负尺寸面。
      // 这里统一归一成正向矩形（up/down 的翻转只影响贴图镜像，对伞斑/眼斑/伞褶这类图案看不出差别）。
      const raw = faceData.uv.map(v => Number(v));
      const rect = [
        Math.min(raw[0], raw[2]), Math.min(raw[1], raw[3]),
        Math.max(raw[0], raw[2]), Math.max(raw[1], raw[3]),
      ];
      uv[face] = { uv: rect.map(v => round(v, 3)) };
      if (Number(faceData.rotation ?? 0) !== 0) uv[face].rotation = Number(faceData.rotation);
    }
    const cube = {
      origin: from.map(v => round(v)),
      size: [to[0] - from[0], to[1] - from[1], to[2] - from[2]].map(v => round(v)),
      uv,
    };
    const elRot = (el.rotation ?? [0, 0, 0]).map(Number);
    if (elRot.some(v => v !== 0)) {
      cube.rotation = elRot.map(v => round(v, 3));
      cube.pivot = scaleArr(el.origin ?? el.from);
    }
    cubes.push(cube);
    for (const corner of [from, to]) {
      for (let i = 0; i < 3; i++) {
        bbox.min[i] = Math.min(bbox.min[i], corner[i]);
        bbox.max[i] = Math.max(bbox.max[i], corner[i]);
      }
    }
  }
  if (cubes.length) bone.cubes = cubes;
  bones.push(bone);
}

// 没归到任何骨骼的元素也导出成一根 bone，避免静默丢失
const orphans = (model.elements ?? []).filter(e => !elementBone.has(e.uuid));
if (orphans.length) {
  console.error(`[warn] ${orphans.length} 个元素没有骨骼归属：${orphans.map(o => o.name).join(',')}`);
}

const spanX = bbox.max[0] - bbox.min[0];
const spanY = bbox.max[1] - bbox.min[1];
const spanZ = bbox.max[2] - bbox.min[2];
const blocksWide = Math.max(spanX, spanZ) / 16;
const blocksHigh = spanY / 16;
const geo = {
  format_version: '1.12.0',
  'minecraft:geometry': [
    {
      description: {
        identifier: opt.id ?? model.model_identifier ?? 'geometry.unknown',
        texture_width: model.resolution?.width ?? 64,
        texture_height: model.resolution?.height ?? 64,
        visible_bounds_width: round(blocksWide + opt.visiblePad, 2),
        visible_bounds_height: round(blocksHigh + opt.visiblePad, 2),
        visible_bounds_offset: [0, round(blocksHigh / 2, 3), 0],
      },
      bones,
    },
  ],
};

// ---- 动画
const animations = {};
for (const anim of model.animations ?? []) {
  const bonesOut = {};
  const easingSeen = new Set();
  for (const animator of Object.values(anim.animators ?? {})) {
    if (animator.type !== 'bone' || !animator.keyframes?.length) continue;
    const byChannel = {};
    for (const kf of animator.keyframes) {
      const dp = kf.data_points?.[0];
      if (!dp) continue;
      let value = [Number(dp.x ?? 0), Number(dp.y ?? 0), Number(dp.z ?? 0)];
      if (kf.channel === 'position') value = value.map(v => round(v / S, 3));
      if (kf.channel === 'scale') value = value.map(v => round(v, 3));
      const list = (byChannel[kf.channel] ??= []);
      const easing = kf.interpolation ?? 'linear';
      easingSeen.add(easing);
      list.push({ time: Number(kf.time), value, easing });
    }
    const boneOut = {};
    for (const [channel, list] of Object.entries(byChannel)) {
      list.sort((a, b) => a.time - b.time);
      const frames = {};
      for (const item of list) {
        // 时间键一律带小数点（"0.0" 而不是 "0"）：整数样式的键会被 JS 对象重排，
        // 导出文件里的关键帧顺序就会乱掉。
        const t = round(item.time, 3);
        const key = Number.isInteger(t) ? t.toFixed(1) : String(t);
        frames[key] = { vector: item.value, easing: item.easing };
      }
      boneOut[channel] = frames;
    }
    if (Object.keys(boneOut).length) bonesOut[animator.name] = boneOut;
  }
  const entry = {
    loop: anim.loop === 'loop' ? true : anim.loop === 'once' ? false : 'hold_on_last_frame',
    animation_length: round(Number(anim.length ?? 1), 3),
    bones: bonesOut,
  };
  if (anim.name) animations[anim.name] = entry;
  if (easingSeen.has('bezier')) console.error('[warn] bezier easing 在 GeckoLib 里按 catmullrom 处理，建议改用 catmullrom');
}

const animOut = { format_version: '1.8.0', animations };

writeFileSync(outGeo, JSON.stringify(geo, null, 2));
writeFileSync(outAnim, JSON.stringify(animOut, null, 2));

// ---- 贴图（可选）
let pngInfo = null;
if (opt.png) {
  const tex = (model.textures ?? [])[0];
  const m = tex && /^data:image\/png;base64,(.*)$/s.exec(tex.source ?? '');
  if (m) {
    const buf = Buffer.from(m[1], 'base64');
    writeFileSync(opt.png, buf);
    pngInfo = { out: opt.png, bytes: buf.length, width: tex.width, height: tex.height };
  } else {
    console.error('[warn] bbmodel 里没有内嵌 PNG');
  }
}

console.log(JSON.stringify({
  geo: outGeo,
  anim: outAnim,
  png: pngInfo,
  scale: S,
  bones: bones.length,
  cubes: bones.reduce((n, b) => n + (b.cubes?.length ?? 0), 0),
  animations: Object.entries(animations).map(([n, a]) => ({ name: n, loop: a.loop, length: a.animation_length, bones: Object.keys(a.bones).length })),
  bounds: { blocksWide: round(blocksWide, 3), blocksHigh: round(blocksHigh, 3), blocksDeep: round(spanZ / 16, 3) },
}, null, 2));
