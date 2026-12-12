// gen.mjs — 梦眠神殿 / 月眠神殿（moon_sleep_temple）生成器（精修版）
//
// 按三张参考图（中式梦幻风格·梦眠神殿）完整重建：
//   - 尺寸 101×70×79（与参考图模数 101 呼应，安全落在 Minecraft 1.21.1 Jigsaw 128 格范围内）
//   - 多层石制台基 + 汉白玉（平滑石英/闪长岩墙）勾栏 + 宽阔中央主阶梯
//   - 二层重檐歇山顶主殿 + 抱厦前门小歇山 + 青白斗拱带 + 发光屋脊与鸱吻 + 悬浮梦境光环
//   - 左右对称 12 格长廊（东西连廊）+ 左右两座二层重檐配殿（东西角楼）
//   - 四座悬浮仙岛（发光垂柳岛 ×2 + 樱花仙岛 ×2 + 后台琉璃飞瀑）+ 缭绕云气
//   - 前庭园林：双弯月莲池（温泉水系 + 发光池底 + 睡莲月花）+ 双跨岸拱形月桥
//               + 东西八角凉亭 + 假山叠石 + 翠竹 + 盆景古松 + 暖光石灯笼
//   - 可探索室内：一层大殿供奉激活态「月灵石坛（moon_spirit_altar）」+ 月轮圣像 + 双侧木梯上二层
//                 + 东西连廊直通配殿书阁/丹房与二层观景台
//
// 用法：
//   node tools/moonsleep/gen.mjs [--out path.nbt] [--palette out.txt]
import fs from 'node:fs';
import { writeStructure, S } from './nbt.mjs';

/* ============================ §0 尺寸与核心参数 ============================ */

const SX = 101, SY = 70, SZ = 79;
const DATA_VERSION = 3955; // Minecraft 1.21.1
const CX = 50;             // 中轴 X（0..100 严格对称）

const Y_BASE = 0;          // 实心垫基
const Y_GARDEN = 1;        // 园面 / 水面（站立 y=2）
const Y_TER1_TOP = 4;      // 下层台基顶（y=2..4，站立 y=5）
const Y_TER2_TOP = 7;      // 上层主台基顶（y=5..7，站立 y=8）

const MAIN = {
  x0: 36, x1: 64,          // 29 宽（7 开间 × 4 格，柱位 36,40,44,48,52,56,60,64）
  z0: 17, z1: 33,          // 17 进深（中线 cz=25，柱位 17,21,25,29,33）
  cz: 25,
  f1y0: 8, f1y1: 16,       // 一层柱高 9（净高 8，完整露出青白斗拱带！）
  // 二层内收殿身
  u_x0: 40, u_x1: 60,      // 21 宽
  u_z0: 20, u_z1: 30,      // 11 进深
  f2floor: 21,             // 二层楼板 y=21（站立 y=22）
  f2y0: 22, f2y1: 26,      // 二层墙高 5
};

// 东西两座二层重檐配殿（与主殿间留出 12 格开阔连廊）
const WING_W = { cx: 12, cz: 25, x0: 8, x1: 16, z0: 21, z1: 29 };
const WING_E = { cx: 88, cz: 25, x0: 84, x1: 92, z0: 21, z1: 29 };

// 前庭东西八角凉亭
const GAZ_W = { cx: 11, cz: 59 };
const GAZ_E = { cx: 89, cz: 59 };

/* ============================ §1 体素容器与调色板 ============================ */

const M = 'minecraft:';
const NS = 'northstar:';
const N = 'northstar_planet_addon:';

const cells = new Map();
/**
 * 方块实体数据（key 与 cells 相同）。结构格式里它挂在同一个 block 条目的 `nbt` 字段上，
 * 目前只用来给宝箱挂战利品表；见 {@link setLootChest}。
 */
const blockEntities = new Map();
const key = (x, y, z) => `${x},${y},${z}`;
function set(x, y, z, b) {
  x = Math.round(x); y = Math.round(y); z = Math.round(z);
  if (typeof b !== 'string' || !b) {
    throw new Error(`set() 非法方块 @${x},${y},${z}: ${b}`);
  }
  if (x < 0 || y < 0 || z < 0 || x >= SX || y >= SY || z >= SZ) return;
  cells.set(key(x, y, z), b);
}
const get = (x, y, z) => cells.get(key(Math.round(x), Math.round(y), Math.round(z)));
const del = (x, y, z) => cells.delete(key(Math.round(x), Math.round(y), Math.round(z)));
const has = (x, y, z) => cells.has(key(Math.round(x), Math.round(y), Math.round(z)));
const setIfAir = (x, y, z, b) => { if (!has(x, y, z)) set(x, y, z, b); };

function fill(x0, y0, z0, x1, y1, z1, b) {
  const fn = typeof b === 'function' ? b : () => b;
  for (let y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
    for (let z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
      for (let x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, fn(x, y, z));
}
function clearBox(x0, y0, z0, x1, y1, z1) {
  for (let y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
    for (let z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
      for (let x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) del(x, y, z);
}

// 空间确定性哈希（保证对称体配色稳定）
function hash3(x, y, z) {
  let h = (x * 374761393 + y * 668265263 + z * 2147483647) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}

const stair = (id, facing, half = 'bottom', shape = 'straight') =>
  `${id}[facing=${facing},half=${half},shape=${shape},waterlogged=false]`;
const slab = (id, type = 'bottom') => `${id}[type=${type},waterlogged=false]`;
const wall = (id, up = true) =>
  `${id}[east=none,north=none,south=none,up=${up},waterlogged=false,west=none]`;
const fence = (id) =>
  `${id}[east=false,north=false,south=false,waterlogged=false,west=false]`;
const pane = (id) =>
  `${id}[east=false,north=false,south=false,waterlogged=false,west=false]`;
const trapdoor = (id, facing, half = 'top', open = false) =>
  `${id}[facing=${facing},half=${half},open=${open},powered=false,waterlogged=false]`;
const leaves = (id) => `${id}[distance=7,persistent=true,waterlogged=false]`;

const B = {
  /* ---- 青绿琉璃瓦（棱柱晶石 + 氧化铜 + 诡异木） ---- */
  roofFull: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.48) return `${M}prismarine_bricks`;
    if (h < 0.76) return `${M}oxidized_cut_copper`;
    if (h < 0.91) return `${M}prismarine`;
    return `${M}warped_planks`;
  },
  roofStair: (x, y, z, f, half = 'bottom', shape = 'straight') => {
    const h = hash3(x, y, z);
    const id = h < 0.58 ? `${M}prismarine_brick_stairs`
      : h < 0.88 ? `${M}oxidized_cut_copper_stairs` : `${M}warped_stairs`;
    return stair(id, f, half, shape);
  },
  roofSlab: (x, y, z, type = 'bottom') => {
    const h = hash3(x, y, z);
    const id = h < 0.58 ? `${M}prismarine_brick_slab`
      : h < 0.88 ? `${M}oxidized_cut_copper_slab` : `${M}warped_slab`;
    return slab(id, type);
  },
  darkRoof: `${M}dark_prismarine`,
  darkRoofStair: (f, half = 'bottom', shape = 'straight') => stair(`${M}dark_prismarine_stairs`, f, half, shape),
  darkRoofSlab: (type = 'bottom') => slab(`${M}dark_prismarine_slab`, type),
  warpedStair: (f, half = 'top', shape = 'straight') => stair(`${M}warped_stairs`, f, half, shape),
  warpedSlab: (type = 'top') => slab(`${M}warped_slab`, type),
  prismarineWall: wall(`${M}prismarine_wall`, true),
  prismarineSlab: (t = 'bottom') => slab(`${M}prismarine_brick_slab`, t),
  prismarineStair: (f, half = 'bottom', shape = 'straight') => stair(`${M}prismarine_brick_stairs`, f, half, shape),

  /* ---- 发光屋脊 / 梦境光环 / 纸灯笼 ---- */
  seaLantern: `${M}sea_lantern`,
  pearlLight: `${M}pearlescent_froglight[axis=y]`,
  ochreLight: `${M}ochre_froglight[axis=y]`,
  glowLamp: `${NS}glowstone_lamp`,
  endRod: (f = 'up') => `${M}end_rod[facing=${f}]`,
  lantern: `${M}lantern[hanging=false,waterlogged=false]`,
  lanternHang: `${M}lantern[hanging=true,waterlogged=false]`,
  nsLanternHang: `${NS}glowstone_lantern[hanging=true]`,
  chain: `${M}chain[axis=y,waterlogged=false]`,

  /* ---- 汉白玉 / 石英栏杆与望柱 ---- */
  quartz: `${M}smooth_quartz`,
  quartzPillar: (a = 'y') => `${M}quartz_pillar[axis=${a}]`,
  quartzChisel: `${M}chiseled_quartz_block`,
  quartzSlab: (t = 'bottom') => slab(`${M}smooth_quartz_slab`, t),
  quartzStair: (f, half = 'bottom', shape = 'straight') => stair(`${M}smooth_quartz_stairs`, f, half, shape),
  railWall: wall(`${M}diorite_wall`, false),
  railPost: wall(`${M}diorite_wall`, true),

  /* ---- 台基 / 石砖 / 园路 / 拱桥 / 假山 ---- */
  stoneMix: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.52) return `${M}stone_bricks`;
    if (h < 0.74) return `${M}andesite`;
    if (h < 0.87) return `${M}polished_andesite`;
    if (h < 0.94) return `${M}cracked_stone_bricks`;
    return `${M}mossy_stone_bricks`;
  },
  stoneBrick: `${M}stone_bricks`,
  stoneChisel: `${M}chiseled_stone_bricks`,
  stonePolished: `${M}polished_andesite`,
  stoneStair: (f, half = 'bottom', shape = 'straight') => stair(`${M}stone_brick_stairs`, f, half, shape),
  stoneSlab: (t = 'bottom') => slab(`${M}stone_brick_slab`, t),
  stoneWall: wall(`${M}stone_brick_wall`, true),
  deepslateBrick: `${M}deepslate_bricks`,
  deepslateWall: wall(`${M}deepslate_brick_wall`, true),
  moonBrick: `${NS}moon_stone_bricks`,
  rockMix: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.30) return `${M}stone`;
    if (h < 0.56) return `${M}cobblestone`;
    if (h < 0.74) return `${M}andesite`;
    if (h < 0.88) return `${M}tuff`;
    return `${M}mossy_cobblestone`;
  },
  islandRock: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.32) return `${M}deepslate[axis=y]`;
    if (h < 0.56) return `${M}cobbled_deepslate`;
    if (h < 0.76) return `${M}tuff`;
    if (h < 0.89) return `${M}stone`;
    return `${M}mossy_cobblestone`;
  },

  /* ---- 深色木构（柱 / 梁 / 格栅 / 栏杆 / 门） ---- */
  darkLog: (a = 'y') => `${M}dark_oak_log[axis=${a}]`,
  darkStrip: (a = 'y') => `${M}stripped_dark_oak_log[axis=${a}]`,
  darkPlank: `${M}dark_oak_planks`,
  spruceLog: (a = 'y') => `${M}spruce_log[axis=${a}]`,
  spruceStrip: (a = 'y') => `${M}stripped_spruce_log[axis=${a}]`,
  sprucePlank: `${M}spruce_planks`,
  spruceStair: (f, half = 'bottom', shape = 'straight') => stair(`${M}spruce_stairs`, f, half, shape),
  spruceSlab: (t = 'bottom') => slab(`${M}spruce_slab`, t),
  spruceFence: fence(`${M}spruce_fence`),
  spruceTrap: (f, half = 'top', open = false) => trapdoor(`${M}spruce_trapdoor`, f, half, open),
  oakTrap: (f, half = 'top', open = false) => trapdoor(`${M}oak_trapdoor`, f, half, open),

  /* ---- 匾额 / 琉璃瀑 / 仙云 ---- */
  lapis: `${M}lapis_block`,
  gold: `${M}gold_block`,
  sapphire: `${NS}lunar_sapphire_block`,
  sapphireCrystal: (f = 'up') => `${NS}lunar_sapphire_crystal[facing=${f},waterlogged=false]`,
  starCore: `${N}star_core`,
  whiteGlass: `${M}white_stained_glass`,
  whitePane: pane(`${M}white_stained_glass_pane`),
  blueGlass: `${M}light_blue_stained_glass`,

  /* ---- 园林植被与水系 ---- */
  water: `${N}hot_spring`,
  grass: `${N}dreamsleep_grass`,
  soil: `${N}moon_soil`,
  moss: `${M}moss_block`,
  mossCarpet: `${M}moss_carpet`,
  moonBloom: `${N}moon_bloom`,
  lilyPad: `${M}lily_pad`,
  bamboo: (l = 'none') => `${M}bamboo[age=1,leaves=${l},stage=0]`,
  spruceLeaves: leaves(`${M}spruce_leaves`),
  darkLeaves: leaves(`${M}dark_oak_leaves`),
  oakLeaves: leaves(`${M}oak_leaves`),
  azaleaLeaves: leaves(`${M}azalea_leaves`),
  flowerAzalea: leaves(`${M}flowering_azalea_leaves`),
  cherryLog: (a = 'y') => `${M}cherry_log[axis=${a}]`,
  cherryLeaves: leaves(`${M}cherry_leaves`),
  vineBody: (berries = true) => `${M}cave_vines_plant[berries=${berries}]`,
  vineTip: (berries = true) => `${M}cave_vines[age=25,berries=${berries}]`,

  /* ---- 内装与祭坛 ---- */
  altar: `${N}moon_spirit_altar[active=true]`,
  redCarpet: `${M}red_carpet`,
  purpleCarpet: `${M}purple_carpet`,
  cyanCarpet: `${M}cyan_carpet`,
  bookshelf: `${M}bookshelf`,
  lectern: (f) => `${M}lectern[facing=${f},has_book=true,powered=false]`,
  chest: (f) => `${M}chest[facing=${f},type=single,waterlogged=false]`,
  barrel: (f) => `${M}barrel[facing=${f},open=false]`,
  cauldron: `${M}cauldron`,
  craft: `${M}crafting_table`,
  pot: `${M}flower_pot`,
  ladder: (f) => `${M}ladder[facing=${f},waterlogged=false]`,
};

/** 月眠神殿宝箱共用的一张战利品表（月灵丹药、月饼、月明珠、月蓝宝石）。 */
const TEMPLE_CHEST_LOOT = `${N}chests/moon_sleep_temple`;

/**
 * 放一个有战利品表的箱子：方块本身照常进 cells，同时登记方块实体 NBT
 * （`id` + `LootTable`）。结构方块模板读到带 id 的 nbt 就会在放置时创建方块实体，
 * 于是箱子第一次被打开时才按表生成战利品——和原版地牢箱子完全一致的行为。
 */
function setLootChest(x, y, z, facing, lootTable) {
  set(x, y, z, B.chest(facing));
  blockEntities.set(key(x, y, z), {
    id: S('minecraft:chest'),
    LootTable: S(lootTable),
  });
}

/* ============================ §2 通用中式构件工具 ============================ */

function buildChineseRoof(cfg) {
  const {
    cx, cz, rx0 = cx, rx1 = cx,
    halfW, halfD, baseY, height,
    cornerLift = 2.2, eaveLift = 0.4,
    octagonal = false, glowRidge = true,
    chiwenStyle = 'none', // 'none' | 'small' | 'grand'
    finial = false, hipGlow = true,
  } = cfg;

  const xMin = Math.floor(cx - halfW);
  const xMax = Math.ceil(cx + halfW);
  const zMin = Math.floor(cz - halfD);
  const zMax = Math.ceil(cz + halfD);

  const hMap = new Map();
  const ridgeHalfW = (rx1 - rx0) / 2;
  const sideSpanX = Math.max(1, halfW - ridgeHalfW);

  function evalH(x, z) {
    const adx = Math.abs(x - cx);
    const adz = Math.abs(z - cz);
    if (octagonal) {
      const oct = Math.max(adx / halfW, adz / halfD, (adx / halfW + adz / halfD) * 0.72);
      if (oct > 1.03) return null;
      const t = Math.min(1, oct);
      let h = baseY + height * Math.pow(1 - t, 1.48);
      const ang = Math.atan2(adz, adx);
      const octAngle = Math.abs(((ang + Math.PI / 8) % (Math.PI / 4)) - Math.PI / 8) / (Math.PI / 8);
      const tipBoost = Math.pow(Math.max(0, (t - 0.52) / 0.48), 1.7) * (0.42 + 0.58 * (1 - octAngle));
      h += cornerLift * tipBoost;
      return h;
    }

    if (adx > halfW + 0.25 || adz > halfD + 0.25) return null;
    const dxRidge = Math.max(0, adx - ridgeHalfW);
    const tx = dxRidge / sideSpanX;
    const tz = adz / halfD;
    const t = Math.min(1, Math.max(tx, tz));
    let h = baseY + height * Math.pow(1 - t, 1.50);

    // 飞檐翘角
    const u = adx / halfW;
    const v = adz / halfD;
    const cornerT = Math.max(0, (u + v - 1.28) / 0.72);
    const edgeT = Math.max(0, (Math.max(u, v) - 0.78) / 0.22);
    h += cornerLift * Math.pow(cornerT, 1.75) + eaveLift * Math.pow(edgeT, 1.6);

    if (dxRidge > 0.5 && adz > 0.5) {
      const hipErr = Math.abs(tx - tz);
      if (hipErr < 0.14) h += 0.35 * (1 - hipErr / 0.14);
    }
    return h;
  }

  for (let z = zMin; z <= zMax; z++) {
    for (let x = xMin; x <= xMax; x++) {
      const h = evalH(x, z);
      if (h !== null) hMap.set(`${x},${z}`, h);
    }
  }
  const getH = (x, z) => hMap.get(`${x},${z}`) ?? null;

  for (let z = zMin; z <= zMax; z++) {
    for (let x = xMin; x <= xMax; x++) {
      const h = getH(x, z);
      if (h === null) continue;
      const y = Math.floor(h);
      const frac = h - y;

      const hN = getH(x, z - 1), hS = getH(x, z + 1);
      const hW = getH(x - 1, z), hE = getH(x + 1, z);
      const isEdge = hN === null || hS === null || hW === null || hE === null;

      const gradN = (hN ?? h - 1.5) - h;
      const gradS = (hS ?? h - 1.5) - h;
      const gradW = (hW ?? h - 1.5) - h;
      const gradE = (hE ?? h - 1.5) - h;
      const maxGrad = Math.max(gradN, gradS, gradW, gradE);
      let uphill = null;
      if (maxGrad > 0.18) {
        if (gradN === maxGrad) uphill = 'north';
        else if (gradS === maxGrad) uphill = 'south';
        else if (gradW === maxGrad) uphill = 'west';
        else uphill = 'east';
      }

      const onMainRidge = !octagonal && Math.abs(z - cz) === 0 && x >= rx0 && x <= rx1;
      const adx = Math.abs(x - cx), adz = Math.abs(z - cz);
      const dxRidge = Math.max(0, adx - ridgeHalfW);
      const tx = dxRidge / sideSpanX, tz = adz / halfD;
      const onHip = !octagonal && dxRidge >= 1 && adz >= 1 && Math.abs(tx - tz) < 0.11;
      const isCornerTip = !octagonal && adx >= halfW - 1 && adz >= halfD - 1;

      const minNb = Math.min(hN ?? h, hS ?? h, hW ?? h, hE ?? h);
      const underY = Math.floor(minNb);
      for (let yy = underY; yy < y; yy++) set(x, yy, z, B.darkRoof);

      if (isEdge && !isCornerTip) {
        if (hS === null) setIfAir(x, y - 1, z, B.darkRoofStair('north', 'top'));
        else if (hN === null) setIfAir(x, y - 1, z, B.darkRoofStair('south', 'top'));
        else if (hE === null) setIfAir(x, y - 1, z, B.darkRoofStair('west', 'top'));
        else if (hW === null) setIfAir(x, y - 1, z, B.darkRoofStair('east', 'top'));
      }

      if (onMainRidge) {
        set(x, y, z, glowRidge ? B.seaLantern : B.darkRoof);
        set(x, y + 1, z, B.prismarineSlab('bottom'));
      } else if (isCornerTip) {
        set(x, y, z, glowRidge ? B.seaLantern : B.darkRoof);
        set(x, y + 1, z, B.prismarineSlab('bottom'));
      } else if (onHip && hipGlow) {
        set(x, y, z, (x + z) % 2 === 0 ? B.seaLantern : B.darkRoof);
        if (frac >= 0.45) set(x, y + 1, z, B.prismarineSlab('bottom'));
      } else if (isEdge) {
        if (frac < 0.45) set(x, y, z, B.darkRoofSlab('bottom'));
        else if (uphill) set(x, y, z, B.darkRoofStair(uphill, 'bottom'));
        else set(x, y, z, B.darkRoof);
      } else {
        if (frac < 0.35) set(x, y, z, B.roofSlab(x, y, z, 'bottom'));
        else if (frac < 0.78 && uphill) set(x, y, z, B.roofStair(x, y, z, uphill, 'bottom'));
        else set(x, y, z, B.roofFull(x, y, z));
      }
    }
  }

  // 歇山顶正脊装饰（grand = 主殿宏伟鸱吻；small = 配殿精致小吻兽）
  if (chiwenStyle !== 'none' && rx1 > rx0) {
    const ry = Math.floor(baseY + height);
    for (let x = rx0; x <= rx1; x++) {
      set(x, ry, cz, B.darkRoof);
      set(x, ry + 1, cz, glowRidge ? B.seaLantern : B.darkRoof);
      set(x, ry + 2, cz, B.prismarineSlab('bottom'));
    }
    if (chiwenStyle === 'grand') {
      set(cx, ry + 2, cz, B.seaLantern);
      set(cx, ry + 3, cz, B.endRod('up'));
      for (const dir of [-1, 1]) {
        const ex = dir < 0 ? rx0 : rx1;
        const faceOut = dir < 0 ? 'west' : 'east';
        const faceIn = dir < 0 ? 'east' : 'west';
        set(ex, ry + 1, cz, B.seaLantern);
        set(ex, ry + 2, cz, B.prismarineStair(faceIn, 'bottom'));
        set(ex + dir, ry + 2, cz, B.seaLantern);
        set(ex + dir, ry + 3, cz, B.prismarineStair(faceOut, 'bottom'));
      }
    } else {
      // 配殿轻盈弧翘吻兽（不显突兀尖刺）
      set(cx, ry + 2, cz, B.prismarineSlab('bottom'));
      for (const dir of [-1, 1]) {
        const ex = dir < 0 ? rx0 : rx1;
        const faceIn = dir < 0 ? 'east' : 'west';
        set(ex, ry + 2, cz, B.seaLantern);
        set(ex + dir, ry + 2, cz, B.prismarineStair(faceIn, 'bottom'));
      }
    }
  }

  if (finial) {
    const ry = Math.floor(baseY + height);
    set(cx, ry, cz, B.seaLantern);
    set(cx, ry + 1, cz, B.prismarineWall);
    set(cx, ry + 2, cz, B.seaLantern);
    set(cx, ry + 3, cz, B.endRod('up'));
  }
}

/** 抱厦前门歇山小顶（主殿一层檐正中） */
function buildFrontDormer(cx, zBase, zTip, yBase, halfW, riseH) {
  for (let dz = 0; dz <= zTip - zBase; dz++) {
    const z = zBase + dz;
    const isFront = dz === zTip - zBase;
    for (let dx = -halfW; dx <= halfW; dx++) {
      const adx = Math.abs(dx);
      const t = adx / halfW;
      const yF = yBase + riseH * Math.pow(1 - t, 1.25) + (isFront ? 0.45 : 0);
      const y = Math.floor(yF);
      if (isFront) {
        if (adx === 0) {
          set(cx, y, z, B.seaLantern);
          set(cx, y + 1, z, B.prismarineWall);
          set(cx, y + 2, z, B.seaLantern);
        } else if (adx === halfW) {
          set(cx + dx, y + 1, z, B.seaLantern);
          set(cx + dx, y, z, B.darkRoof);
        } else {
          set(cx + dx, y, z, adx % 2 === 1 ? B.seaLantern : B.darkRoof);
          set(cx + dx, y + 1, z, B.prismarineSlab('bottom'));
        }
        for (let yy = yBase; yy < y; yy++) {
          if (adx <= halfW - 1) {
            if (yy === yBase) set(cx + dx, yy, z - 1, B.darkStrip('x'));
            else if (adx === 0 && yy === y - 1) set(cx, yy, z - 1, B.seaLantern);
            else set(cx + dx, yy, z - 1, (adx + yy) % 2 === 0 ? B.quartz : B.darkRoof);
          }
        }
      } else {
        if (adx === 0) {
          set(cx, y, z, B.seaLantern);
          set(cx, y + 1, z, B.prismarineSlab('bottom'));
        } else {
          const face = dx < 0 ? 'east' : 'west';
          set(cx + dx, y, z, B.roofStair(cx + dx, y, z, face, 'bottom'));
          set(cx + dx, y - 1, z, B.darkRoof);
        }
      }
    }
  }
}

function placeBalustrade(x, y, z, isPost = false) {
  if (isPost) {
    set(x, y, z, B.quartzPillar('y'));
    set(x, y + 1, z, B.quartzSlab('bottom'));
  } else {
    set(x, y, z, B.railWall);
    set(x, y + 1, z, B.quartzSlab('bottom'));
  }
}

function hangPaperLantern(x, yTop, z, chainLen = 1, big = false) {
  for (let i = 0; i < chainLen; i++) set(x, yTop - i, z, B.chain);
  const ly = yTop - chainLen;
  if (big) {
    set(x, ly, z, B.ochreLight);
    set(x, ly - 1, z, B.lanternHang);
  } else {
    set(x, ly, z, B.lanternHang);
  }
}

/** 汉白玉石灯笼（无棕木遮挡，呈现参考图 2 的通透暖白石灯笼效果） */
function placeStoneLantern(x, yBase, z) {
  set(x, yBase, z, B.stoneChisel);
  set(x, yBase + 1, z, B.railPost);
  set(x, yBase + 2, z, B.ochreLight);
  set(x, yBase + 3, z, B.quartzSlab('bottom'));
}

/* ============================ §3 场地、双弯月莲池与园路 ============================ */

const SITE_CH = 7;
function inSite(x, z, inset = 0) {
  const x0 = inset, x1 = SX - 1 - inset, z0 = inset, z1 = SZ - 1 - inset;
  if (x < x0 || x > x1 || z < z0 || z > z1) return false;
  if ((x - x0) + (z - z0) < SITE_CH) return false;
  if ((x1 - x) + (z - z0) < SITE_CH) return false;
  if ((x - x0) + (z1 - z) < SITE_CH) return false;
  if ((x1 - x) + (z1 - z) < SITE_CH) return false;
  return true;
}

/**
 * 双弯月莲池：横卧在左右前庭（ax=7..33, z=53..67），
 * 在 ax=20（即 x=30 与 x=70）处收腰至宽约 9 格（z=56..64），
 * 方便南北向拱形月桥两端牢牢落脚在南北石砌园路上！
 */
function inPond(x, z) {
  const ax = Math.abs(x - CX);
  if (ax < 7 || ax > 34 || z < 50 || z > 71) return false;
  if (Math.hypot(x - GAZ_W.cx, z - GAZ_W.cz) < 7.2) return false;
  if (Math.hypot(x - GAZ_E.cx, z - GAZ_E.cz) < 7.2) return false;

  // 弯月脊线：内侧靠南、外侧略北弯，形成柔和曲线
  const spineZ = 60.5 - 2.6 * Math.sin(((ax - 8) / 26) * Math.PI);
  // 池宽在两端更丰满，在桥位 ax=20 处自然束腰
  const endBulge = Math.sin(Math.min(1, Math.max(0, (ax - 7) / 26)) * Math.PI);
  const waistPinch = 1 - 0.30 * Math.exp(-(((ax - 20) / 4.2) ** 2));
  const halfWidthZ = (6.8 * Math.pow(endBulge, 0.55) + 0.6) * waistPinch;
  const wobble = 0.65 * Math.sin(ax * 0.42 + 0.5);
  return Math.abs(z - (spineZ + wobble)) <= halfWidthZ;
}

function distToSeg(px, pz, ax, az, bx, bz) {
  const vx = bx - ax, vz = bz - az;
  const t = Math.max(0, Math.min(1, ((px - ax) * vx + (pz - az) * vz) / (vx * vx + vz * vz || 1)));
  return Math.hypot(px - (ax + t * vx), pz - (az + t * vz));
}

const GARDEN_PATHS = [
  // 北岸横道（连通中央广场、月桥北端与东西凉亭）
  [[CX, 48], [CX - 12, 48], [CX - 20, 50], [20, 52], [11, 54]],
  [[CX, 48], [CX + 12, 48], [CX + 20, 50], [80, 52], [89, 54]],
  // 南岸弯道（连通东西凉亭、月桥南端与南大门参道）
  [[11, 64], [19, 69], [CX - 20, 70], [CX - 10, 72], [CX, 72]],
  [[89, 64], [81, 69], [CX + 20, 70], [CX + 10, 72], [CX, 72]],
  // 桥头引道（南北直穿桥位 ax=20）
  [[CX - 20, 49], [CX - 20, 54]],
  [[CX - 20, 64], [CX - 20, 70]],
  [[CX + 20, 49], [CX + 20, 54]],
  [[CX + 20, 64], [CX + 20, 70]],
];

function onPath(x, z) {
  if (Math.abs(x - CX) <= 8 && z >= 44 && z <= 51) return true;
  if (Math.abs(x - CX) <= 4 && z >= 51 && z <= 77) return true;
  for (const line of GARDEN_PATHS) {
    for (let i = 0; i + 1 < line.length; i++) {
      if (distToSeg(x, z, line[i][0], line[i][1], line[i + 1][0], line[i + 1][1]) <= 2.0) return true;
    }
  }
  return false;
}

function buildTerrain() {
  for (let z = 0; z < SZ; z++) {
    for (let x = 0; x < SX; x++) {
      if (!inSite(x, z, 0)) continue;
      set(x, Y_BASE, z, hash3(x, 0, z) < 0.35 ? B.deepslateBrick : B.moonBrick);

      if (!inSite(x, z, 1)) continue;
      if (inPond(x, z)) {
        const glow = hash3(x, 11, z) < 0.14;
        set(x, Y_BASE, z, glow ? B.seaLantern : (hash3(x, 3, z) < 0.5 ? `${M}prismarine` : `${M}dark_prismarine`));
        set(x, Y_GARDEN, z, B.water);
        continue;
      }
      if (onPath(x, z)) {
        const border = Math.abs(x - CX) === 4 && z >= 52;
        set(x, Y_GARDEN, z, border ? B.stonePolished : B.stoneMix(x, Y_GARDEN, z));
        continue;
      }
      const h = hash3(x, 7, z);
      set(x, Y_GARDEN, z, h < 0.55 ? B.grass : h < 0.88 ? B.moss : B.soil);
    }
  }

  // 池岸石砌驳岸
  for (let z = 49; z <= 73; z++) {
    for (let x = 4; x < SX - 4; x++) {
      if (inPond(x, z)) continue;
      let adjWater = false;
      for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        if (inPond(x + dx, z + dz)) { adjWater = true; break; }
      }
      if (adjWater && !onPath(x, z)) set(x, Y_GARDEN, z, B.rockMix(x, Y_GARDEN, z));
    }
  }

  // 场地外缘石砌低矮花坛收边
  for (let z = 0; z < SZ; z++) {
    for (let x = 0; x < SX; x++) {
      if (!inSite(x, z, 1)) continue;
      const edge = !inSite(x + 1, z, 1) || !inSite(x - 1, z, 1) || !inSite(x, z + 1, 1) || !inSite(x, z - 1, 1);
      if (!edge) continue;
      if (z >= SZ - 3 && Math.abs(x - CX) <= 4) continue;
      set(x, 1, z, B.stoneMix(x, 1, z));
      set(x, 2, z, B.stoneSlab('bottom'));
    }
  }
}

/* ============================ §4 多层石制台基、汉白玉栏杆与中央主阶梯 ============================ */

function inUpperTerrace(x, z) {
  if (x >= 32 && x <= 68 && z >= 14 && z <= 38) return true;
  if (((x >= 18 && x <= 32) || (x >= 68 && x <= 82)) && z >= 20 && z <= 30) return true;
  if (((x >= 4 && x <= 20) || (x >= 80 && x <= 96)) && z >= 17 && z <= 33) return true;
  return false;
}

function inLowerTerrace(x, z) {
  if (inUpperTerrace(x, z)) return true;
  if (x >= 27 && x <= 73 && z >= 35 && z <= 43) return true;
  if (x >= 3 && x <= 97 && z >= 14 && z <= 35) return true;
  return false;
}

function buildTerraces() {
  for (let z = 12; z <= 44; z++) {
    for (let x = 2; x <= SX - 3; x++) {
      if (!inLowerTerrace(x, z)) continue;
      const isEdge = !inLowerTerrace(x + 1, z) || !inLowerTerrace(x - 1, z)
        || !inLowerTerrace(x, z + 1) || !inLowerTerrace(x, z - 1);
      for (let y = 2; y <= Y_TER1_TOP; y++) {
        if (y === 2 && isEdge) set(x, y, z, B.deepslateBrick);
        else if (y === Y_TER1_TOP) set(x, y, z, isEdge ? B.stonePolished : B.stoneMix(x, y, z));
        else set(x, y, z, B.stoneMix(x, y, z));
      }
      if (isEdge && !inUpperTerrace(x, z)) {
        if (z === 43 && Math.abs(x - CX) <= 5) continue;
        const corner = (!inLowerTerrace(x + 1, z) || !inLowerTerrace(x - 1, z))
          && (!inLowerTerrace(x, z + 1) || !inLowerTerrace(x, z - 1));
        const post = corner || ((x + z) % 4 === 0);
        placeBalustrade(x, Y_TER1_TOP + 1, z, post);
      }
    }
  }

  for (let z = 13; z <= 39; z++) {
    for (let x = 3; x <= SX - 4; x++) {
      if (!inUpperTerrace(x, z)) continue;
      const isEdge = !inUpperTerrace(x + 1, z) || !inUpperTerrace(x - 1, z)
        || !inUpperTerrace(x, z + 1) || !inUpperTerrace(x, z - 1);
      for (let y = 5; y <= Y_TER2_TOP; y++) {
        if (y === 5 && isEdge) set(x, y, z, B.stoneChisel);
        else if (y === Y_TER2_TOP) set(x, y, z, isEdge ? B.quartz : B.stonePolished);
        else set(x, y, z, B.stoneMix(x, y, z));
      }
      if (isEdge) {
        if (z === 38 && Math.abs(x - CX) <= 5) continue;
        const corner = (!inUpperTerrace(x + 1, z) || !inUpperTerrace(x - 1, z))
          && (!inUpperTerrace(x, z + 1) || !inUpperTerrace(x, z - 1));
        const post = corner || ((x + z) % 4 === 0);
        placeBalustrade(x, Y_TER2_TOP + 1, z, post);
      }
    }
  }

  // 东西配殿前方下台阶
  for (const scx of [WING_W.cx, WING_E.cx]) {
    for (let step = 0; step < 3; step++) {
      const z = 36 - step;
      const y = 2 + step;
      for (let x = scx - 2; x <= scx + 2; x++) {
        fill(x, 2, z, x, y, z, B.stoneBrick);
        set(x, y, z, B.stoneStair('north', 'bottom'));
        clearBox(x, y + 1, z, x, y + 4, z);
      }
    }
  }

  // 中央主阶梯：z=44 (y=2) -> z=39 (y=7)，连续 6 级，宽 9 格 + 平滑石英阶梯栏板
  for (let step = 0; step < 6; step++) {
    const z = 44 - step;
    const y = 2 + step;
    for (let x = CX - 4; x <= CX + 4; x++) {
      fill(x, 2, z, x, y - 1, z, B.stoneBrick);
      set(x, y, z, B.stoneStair('north', 'bottom'));
      clearBox(x, y + 1, z, x, y + 5, z);
    }
    for (const sx of [CX - 5, CX + 5]) {
      fill(sx, 2, z, sx, y, z, B.quartz);
      set(sx, y + 1, z, B.quartzStair('north', 'bottom'));
      clearBox(sx, y + 2, z, sx, y + 5, z);
    }
  }
  for (const sx of [CX - 5, CX + 5]) {
    set(sx, 2, 45, B.quartzPillar('y'));
    set(sx, 3, 45, B.quartzPillar('y'));
    set(sx, 4, 45, B.seaLantern);
    set(sx, 5, 45, B.quartzSlab('bottom'));

    set(sx, 8, 38, B.quartzPillar('y'));
    set(sx, 9, 38, B.seaLantern);
    set(sx, 10, 38, B.quartzSlab('bottom'));
  }
}

/* ============================ §5 中央二层重檐主殿 + 青白斗拱带 + 屋顶 ============================ */

function buildMainHall() {
  const { x0, x1, z0, z1, cz, f1y0, f1y1, u_x0, u_x1, u_z0, u_z1, f2floor, f2y0, f2y1 } = MAIN;

  for (let z = z0; z <= z1; z++) {
    for (let x = x0; x <= x1; x++) {
      const border = x === x0 || x === x1 || z === z0 || z === z1;
      const centerStrip = Math.abs(x - CX) <= 2;
      set(x, Y_TER2_TOP, z, border ? B.darkPlank : centerStrip ? B.quartz : ((x + z) % 2 === 0 ? B.sprucePlank : B.darkPlank));
    }
  }
  clearBox(x0 + 1, f1y0, z0 + 1, x1 - 1, f2floor - 1, z1 - 1);

  const colsX = [36, 40, 44, 48, 52, 56, 60, 64];
  const colsZ = [17, 21, 25, 29, 33];

  for (const x of colsX) for (const z of [z0, z1]) {
    set(x, f1y0, z, B.quartzChisel);
    fill(x, f1y0 + 1, z, x, f1y1, z, B.darkLog('y'));
  }
  for (const z of colsZ) for (const x of [x0, x1]) {
    set(x, f1y0, z, B.quartzChisel);
    fill(x, f1y0 + 1, z, x, f1y1, z, B.darkLog('y'));
  }
  for (const x of [44, 56]) for (const z of [21, 29]) {
    set(x, f1y0, z, B.quartzChisel);
    fill(x, f1y0 + 1, z, x, f2floor, z, B.darkLog('y'));
  }

  // 一层南北外墙（7 开间暖光木格栅窗 + 中央敞开大门 + 青白斗拱檐带）
  for (let i = 0; i < colsX.length - 1; i++) {
    const ax = colsX[i] + 1, bx = colsX[i + 1] - 1;
    const isCenterBay = (ax <= CX && bx >= CX);
    for (const z of [z0, z1]) {
      const isSouth = z === z1;
      const outDir = isSouth ? 'south' : 'north';
      for (let x = ax; x <= bx; x++) {
        if (isCenterBay && isSouth) {
          clearBox(x, f1y0, z, x, f1y0 + 3, z);
          set(x, f1y0 + 4, z, B.darkStrip('x'));
          set(x, f1y0 + 5, z, x === CX ? B.lapis : B.gold);
          set(x, f1y0 + 6, z, B.darkStrip('x'));
          set(x, f1y0 + 7, z, B.quartz);
          set(x, f1y1, z, B.darkRoof);
          continue;
        }
        set(x, f1y0, z, B.darkPlank);
        set(x, f1y0 + 1, z, B.sprucePlank);
        for (let y = f1y0 + 2; y <= f1y0 + 4; y++) {
          const isMid = x === Math.floor((ax + bx) / 2);
          if (isMid) {
            set(x, y, z, B.ochreLight);
            setIfAir(x, y, z + (isSouth ? 1 : -1), B.spruceTrap(outDir, 'bottom', true));
          } else {
            set(x, y, z, B.spruceFence);
          }
        }
        set(x, f1y0 + 5, z, B.spruceStrip('x'));
        // 墙顶显眼的青白拱眼装饰带（y=14..16）
        set(x, f1y0 + 6, z, B.quartz);
        set(x, f1y0 + 7, z, x === Math.floor((ax + bx) / 2) ? B.seaLantern : B.quartz);
        set(x, f1y1, z, B.darkRoof);
      }
    }
  }

  // 一层东西山墙（中间开间连通东西长廊）
  for (let i = 0; i < colsZ.length - 1; i++) {
    const az = colsZ[i] + 1, bz = colsZ[i + 1] - 1;
    for (const x of [x0, x1]) {
      const isEast = x === x1;
      const outDir = isEast ? 'east' : 'west';
      for (let z = az; z <= bz; z++) {
        if (z >= 23 && z <= 27) {
          clearBox(x, f1y0, z, x, f1y0 + 3, z);
          set(x, f1y0 + 4, z, B.darkStrip('z'));
          set(x, f1y0 + 5, z, B.spruceStrip('z'));
          set(x, f1y0 + 6, z, B.quartz);
          set(x, f1y0 + 7, z, B.quartz);
          set(x, f1y1, z, B.darkRoof);
          continue;
        }
        set(x, f1y0, z, B.darkPlank);
        set(x, f1y0 + 1, z, B.sprucePlank);
        for (let y = f1y0 + 2; y <= f1y0 + 4; y++) {
          const isMid = z === Math.floor((az + bz) / 2);
          if (isMid) {
            set(x, y, z, B.ochreLight);
            setIfAir(x + (isEast ? 1 : -1), y, z, B.spruceTrap(outDir, 'bottom', true));
          } else {
            set(x, y, z, B.spruceFence);
          }
        }
        set(x, f1y0 + 5, z, B.spruceStrip('z'));
        set(x, f1y0 + 6, z, B.quartz);
        set(x, f1y0 + 7, z, B.quartz);
        set(x, f1y1, z, B.darkRoof);
      }
    }
  }

  // 一层外挑青白斗拱带（y=14..16，在正面清晰可见！）
  for (let x = x0 - 1; x <= x1 + 1; x++) {
    for (const [z, fOut, fIn] of [[z1 + 1, 'south', 'north'], [z0 - 1, 'north', 'south']]) {
      const m = Math.abs(x - CX) % 4;
      const dzOut = fOut === 'south' ? 1 : -1;
      if (m === 2) {
        // 柱头大斗拱（青色倒挂楼梯两级外挑）
        set(x, f1y1 - 2, z, B.darkRoofStair(fIn, 'top'));
        set(x, f1y1 - 1, z, B.warpedStair(fIn, 'top'));
        set(x, f1y1, z, B.prismarineStair(fIn, 'top'));
        set(x, f1y1, z + dzOut, B.prismarineStair(fIn, 'top'));
      } else if (m === 0) {
        // 拱眼白玉 + 微光
        set(x, f1y1 - 1, z, B.quartzStair(fIn, 'top'));
        set(x, f1y1, z, B.quartz);
      } else {
        set(x, f1y1 - 1, z, B.quartzSlab('top'));
        set(x, f1y1, z, B.quartzStair(fIn, 'top'));
      }
    }
  }
  for (let z = z0 - 1; z <= z1 + 1; z++) {
    for (const [x, fOut, fIn] of [[x1 + 1, 'east', 'west'], [x0 - 1, 'west', 'east']]) {
      const m = Math.abs(z - cz) % 4;
      const dxOut = fOut === 'east' ? 1 : -1;
      if (m === 0) {
        set(x, f1y1 - 2, z, B.darkRoofStair(fIn, 'top'));
        set(x, f1y1 - 1, z, B.warpedStair(fIn, 'top'));
        set(x, f1y1, z, B.prismarineStair(fIn, 'top'));
        set(x + dxOut, f1y1, z, B.prismarineStair(fIn, 'top'));
      } else {
        set(x, f1y1 - 1, z, B.quartzSlab('top'));
        set(x, f1y1, z, B.quartz);
      }
    }
  }

  // 一层重檐大屋顶（baseY=17，出檐紧凑干练，给两侧长廊留足展示空间）
  buildChineseRoof({
    cx: CX, cz,
    rx0: 39, rx1: 61,
    halfW: 19, halfD: 14,   // 外沿 x=31..69, z=11..39
    baseY: 17, height: 6.2,
    cornerLift: 2.9, eaveLift: 0.45,
    glowRidge: true, chiwenStyle: 'none', hipGlow: true,
  });

  // 正中抱厦歇山小顶（参考图 2 & 3 正门上方）
  buildFrontDormer(CX, 35, 41, 18, 6, 4.6);

  // 二层殿身
  fill(u_x0, f2floor, u_z0, u_x1, f2floor, u_z1, (x, y, z) =>
    (x === u_x0 || x === u_x1 || z === u_z0 || z === u_z1) ? B.darkPlank : B.sprucePlank);
  clearBox(u_x0 + 1, f2y0, u_z0 + 1, u_x1 - 1, f2y1 + 5, u_z1 - 1);

  for (let x = u_x0 - 1; x <= u_x1 + 1; x++) {
    set(x, f2floor, u_z0 - 1, B.darkPlank); set(x, f2y0, u_z0 - 1, B.spruceFence);
    set(x, f2floor, u_z1 + 1, B.darkPlank); set(x, f2y0, u_z1 + 1, B.spruceFence);
  }
  for (let z = u_z0 - 1; z <= u_z1 + 1; z++) {
    set(u_x0 - 1, f2floor, z, B.darkPlank); set(u_x0 - 1, f2y0, z, B.spruceFence);
    set(u_x1 + 1, f2floor, z, B.darkPlank); set(u_x1 + 1, f2y0, z, B.spruceFence);
  }

  const uColsX = [40, 44, 48, 52, 56, 60];
  const uColsZ = [20, 25, 30];
  for (const x of uColsX) for (const z of [u_z0, u_z1]) fill(x, f2y0, z, x, f2y1, z, B.darkLog('y'));
  for (const z of uColsZ) for (const x of [u_x0, u_x1]) fill(x, f2y0, z, x, f2y1, z, B.darkLog('y'));

  for (let x = u_x0 + 1; x <= u_x1 - 1; x++) {
    if (uColsX.includes(x)) continue;
    for (const z of [u_z0, u_z1]) {
      const isSouth = z === u_z1;
      const outDir = isSouth ? 'south' : 'north';
      if (isSouth && Math.abs(x - CX) <= 1) {
        set(x, f2y0, z, B.darkPlank);
        set(x, f2y0 + 1, z, x === CX ? B.lapis : B.gold);
        set(x, f2y0 + 2, z, x === CX ? B.lapis : B.gold);
        set(x, f2y0 + 3, z, B.gold);
        set(x, f2y1, z, B.darkStrip('x'));
        continue;
      }
      set(x, f2y0, z, B.sprucePlank);
      set(x, f2y0 + 1, z, B.ochreLight);
      set(x, f2y0 + 2, z, B.ochreLight);
      setIfAir(x, f2y0 + 1, z + (isSouth ? 1 : -1), B.oakTrap(outDir, 'bottom', true));
      set(x, f2y0 + 3, z, (x % 2 === 0) ? B.quartz : B.darkRoof);
      set(x, f2y1, z, B.darkStrip('x'));
    }
  }
  for (let z = u_z0 + 1; z <= u_z1 - 1; z++) {
    if (uColsZ.includes(z)) continue;
    for (const x of [u_x0, u_x1]) {
      set(x, f2y0, z, B.sprucePlank);
      set(x, f2y0 + 1, z, B.ochreLight);
      set(x, f2y0 + 2, z, B.spruceFence);
      set(x, f2y0 + 3, z, (z % 2 === 0) ? B.quartz : B.darkRoof);
      set(x, f2y1, z, B.darkStrip('z'));
    }
  }

  // 二层青白斗拱带（y=26）
  for (let x = u_x0 - 1; x <= u_x1 + 1; x++) {
    for (const [z, fIn] of [[u_z1 + 1, 'north'], [u_z0 - 1, 'south']]) {
      set(x, f2y1, z, (x % 2 === 0) ? B.warpedStair(fIn, 'top') : B.quartzStair(fIn, 'top'));
    }
  }
  for (let z = u_z0 - 1; z <= u_z1 + 1; z++) {
    for (const [x, fIn] of [[u_x1 + 1, 'west'], [u_x0 - 1, 'east']]) {
      set(x, f2y1, z, (z % 2 === 0) ? B.warpedStair(fIn, 'top') : B.quartzStair(fIn, 'top'));
    }
  }

  // 上层重檐歇山大屋顶（baseY=27，脊顶 y=36..39）
  buildChineseRoof({
    cx: CX, cz,
    rx0: 42, rx1: 58,
    halfW: 17, halfD: 12,
    baseY: 27, height: 9.2,
    cornerLift: 3.1, eaveLift: 0.5,
    glowRidge: true, chiwenStyle: 'grand', hipGlow: true,
  });

  // 檐角悬吊白玉纸灯笼
  for (const [x, y, z] of [
    [32, 18, 38], [68, 18, 38], [32, 18, 12], [68, 18, 12],
    [34, 28, 36], [66, 28, 36], [34, 28, 14], [66, 28, 14],
  ]) {
    hangPaperLantern(x, y, z, 2, true);
  }
  for (const x of [38, 44, 56, 62]) {
    hangPaperLantern(x, 16, 36, 1, false);
  }
}

/* ============================ §6 东西开阔长廊与二层重檐配殿 ============================ */

function buildCorridorsAndWings() {
  // 东西长廊：x=17..35（西）与 x=65..83（东），z=22..28（中线 z=25），露出 12 格开阔柱廊！
  for (const [xa, xb] of [[17, 35], [65, 83]]) {
    fill(xa, Y_TER2_TOP, 22, xb, Y_TER2_TOP, 28, (x, y, z) =>
      (z === 22 || z === 28) ? B.quartz : ((x + z) % 2 === 0 ? B.sprucePlank : B.stonePolished));
    clearBox(xa, 8, 23, xb, 12, 27);

    for (let x = xa; x <= xb; x++) {
      const isCol = (x - xa) % 3 === 0 || x === xb;
      for (const z of [22, 28]) {
        if (isCol) {
          set(x, 8, z, B.quartzChisel);
          fill(x, 9, z, x, 12, z, B.darkLog('y'));
        } else {
          set(x, 8, z, B.railWall);
          set(x, 9, z, B.quartzSlab('bottom'));
          set(x, 12, z, B.spruceStrip('x'));
        }
        if (!isCol && (x - xa) % 3 === 1 && z === 28) {
          set(x, 11, z, B.lanternHang);
        }
      }
      // 廊顶青绿坡屋顶（z=21..29，发光脊 z=25）
      for (let dz = -4; dz <= 4; dz++) {
        const adz = Math.abs(dz);
        const y = 13 + (adz === 0 ? 3 : adz === 1 ? 2 : adz === 2 ? 1 : 0);
        const z = 25 + dz;
        if (adz === 0) {
          set(x, y, z, B.seaLantern);
          set(x, y + 1, z, B.prismarineSlab('bottom'));
        } else if (adz === 4) {
          set(x, y, z, B.darkRoofSlab('bottom'));
        } else {
          const face = dz < 0 ? 'south' : 'north';
          set(x, y, z, B.roofStair(x, y, z, face, 'bottom'));
          set(x, y - 1, z, B.darkRoof);
        }
      }
      if ((x - xa) % 4 === 2) {
        set(x, 14, 25, B.chain);
        set(x, 13, 25, B.lanternHang);
      }
    }
  }

  // 东西两座二层重檐配殿（9×9 柱网，精巧挺拔）
  for (const [wing, isEast] of [[WING_W, false], [WING_E, true]]) {
    const { cx, cz, x0, x1, z0, z1 } = wing;
    const innerX = isEast ? x0 : x1;

    fill(x0, Y_TER2_TOP, z0, x1, Y_TER2_TOP, z1, (x, y, z) =>
      (x === x0 || x === x1 || z === z0 || z === z1) ? B.darkPlank : B.sprucePlank);
    clearBox(x0 + 1, 8, z0 + 1, x1 - 1, 16, z1 - 1);

    const pColsX = [x0, x0 + 2, x1 - 2, x1];
    const pColsZ = [z0, z0 + 2, z1 - 2, z1];
    for (const x of pColsX) for (const z of [z0, z1]) {
      set(x, 8, z, B.quartzChisel);
      fill(x, 9, z, x, 13, z, B.darkLog('y'));
    }
    for (const z of pColsZ) for (const x of [x0, x1]) {
      set(x, 8, z, B.quartzChisel);
      fill(x, 9, z, x, 13, z, B.darkLog('y'));
    }

    for (let x = x0 + 1; x <= x1 - 1; x++) {
      if (pColsX.includes(x)) continue;
      for (const z of [z0, z1]) {
        const isSouth = z === z1;
        if (isSouth && Math.abs(x - cx) <= 1) {
          clearBox(x, 8, z, x, 10, z);
          set(x, 11, z, B.darkStrip('x'));
          set(x, 12, z, B.quartz);
          set(x, 13, z, B.darkStrip('x'));
          continue;
        }
        set(x, 8, z, B.darkPlank);
        set(x, 9, z, B.sprucePlank);
        set(x, 10, z, B.ochreLight);
        set(x, 11, z, B.spruceFence);
        set(x, 12, z, B.quartz);
        set(x, 13, z, B.darkStrip('x'));
      }
    }
    for (let z = z0 + 1; z <= z1 - 1; z++) {
      if (pColsZ.includes(z)) continue;
      for (const x of [x0, x1]) {
        if (x === innerX && Math.abs(z - cz) <= 1) {
          clearBox(x, 8, z, x, 10, z);
          set(x, 11, z, B.darkStrip('z'));
          set(x, 12, z, B.quartz);
          set(x, 13, z, B.darkStrip('z'));
          continue;
        }
        set(x, 8, z, B.darkPlank);
        set(x, 9, z, B.sprucePlank);
        set(x, 10, z, B.ochreLight);
        set(x, 11, z, B.spruceFence);
        set(x, 12, z, B.quartz);
        set(x, 13, z, B.darkStrip('z'));
      }
    }

    // 配殿一层重檐
    buildChineseRoof({
      cx, cz,
      rx0: cx - 2, rx1: cx + 2,
      halfW: 7.6, halfD: 7.6,
      baseY: 14, height: 4.3,
      cornerLift: 2.2, eaveLift: 0.35,
      glowRidge: true, chiwenStyle: 'none', hipGlow: true,
    });

    // 配殿二层阁身（7×7 + 平座栏杆）
    const ux0 = cx - 3, ux1 = cx + 3, uz0 = cz - 3, uz1 = cz + 3;
    fill(ux0, 17, uz0, ux1, 17, uz1, B.sprucePlank);
    clearBox(ux0 + 1, 18, uz0 + 1, ux1 - 1, 24, uz1 - 1);
    for (let x = ux0 - 1; x <= ux1 + 1; x++) {
      set(x, 17, uz0 - 1, B.darkPlank); set(x, 18, uz0 - 1, B.spruceFence);
      set(x, 17, uz1 + 1, B.darkPlank); set(x, 18, uz1 + 1, B.spruceFence);
    }
    for (let z = uz0 - 1; z <= uz1 + 1; z++) {
      set(ux0 - 1, 17, z, B.darkPlank); set(ux0 - 1, 18, z, B.spruceFence);
      set(ux1 + 1, 17, z, B.darkPlank); set(ux1 + 1, 18, z, B.spruceFence);
    }
    for (const x of [ux0, ux1]) for (const z of [uz0, uz1]) fill(x, 18, z, x, 21, z, B.darkLog('y'));
    for (let x = ux0 + 1; x <= ux1 - 1; x++) {
      for (const z of [uz0, uz1]) {
        set(x, 18, z, B.sprucePlank);
        set(x, 19, z, B.ochreLight);
        set(x, 20, z, B.spruceFence);
        set(x, 21, z, (x % 2 === 0) ? B.quartz : B.darkRoof);
      }
    }
    for (let z = uz0 + 1; z <= uz1 - 1; z++) {
      for (const x of [ux0, ux1]) {
        set(x, 18, z, B.sprucePlank);
        set(x, 19, z, B.ochreLight);
        set(x, 20, z, B.spruceFence);
        set(x, 21, z, (z % 2 === 0) ? B.quartz : B.darkRoof);
      }
    }

    // 配殿上层重檐歇山顶（精致吻兽）
    buildChineseRoof({
      cx, cz,
      rx0: cx - 2, rx1: cx + 2,
      halfW: 7.2, halfD: 7.2,
      baseY: 22, height: 5.8,
      cornerLift: 2.3, eaveLift: 0.4,
      glowRidge: true, chiwenStyle: 'small', hipGlow: true,
    });

    for (const dx of [-6, 6]) for (const dz of [-6, 6]) {
      hangPaperLantern(cx + dx, 14, cz + dz, 1, false);
      hangPaperLantern(cx + Math.round(dx * 0.9), 22, cz + Math.round(dz * 0.9), 2, true);
    }

    // 配殿内梯
    clearBox(cx - 2, 8, cz - 2, cx - 2, 18, cz - 2);
    for (let y = 8; y <= 17; y++) {
      set(cx - 2, y, cz - 3, B.darkPlank);
      set(cx - 2, y, cz - 2, B.ladder('south'));
    }
  }
}

/* ============================ §7 室内家具、月灵石坛与二层楼梯 ============================ */

function buildInterior() {
  const { x0, x1, z0, z1, cz, f1y0, f2floor, f2y0 } = MAIN;

  for (let z = z0 + 5; z <= z1 - 1; z++) {
    set(CX, f1y0, z, B.redCarpet);
    set(CX - 1, f1y0, z, B.purpleCarpet);
    set(CX + 1, f1y0, z, B.purpleCarpet);
  }

  for (let z = z0 + 1; z <= z0 + 4; z++) {
    for (let x = CX - 4; x <= CX + 4; x++) {
      set(x, f1y0, z, B.quartz);
      if (z <= z0 + 3 && Math.abs(x - CX) <= 2) set(x, f1y0 + 1, z, B.quartzPillar('y'));
    }
  }
  for (let x = CX - 4; x <= CX + 4; x++) set(x, f1y0, z0 + 5, B.quartzStair('north', 'bottom'));

  // 激活态「月灵石坛（moon_spirit_altar）」
  set(CX, f1y0 + 2, z0 + 3, B.altar);

  // 内殿背景月轮圣像
  for (let dy = -2; dy <= 2; dy++) {
    for (let dx = -2; dx <= 2; dx++) {
      const r2 = dx * dx + dy * dy;
      const px = CX + dx, py = f1y0 + 5 + dy, pz = z0 + 1;
      if (r2 <= 1) set(px, py, pz, r2 === 0 ? B.starCore : B.sapphire);
      else if (r2 <= 5) set(px, py, pz, B.gold);
    }
  }
  for (const dx of [-3, 3]) {
    set(CX + dx, f1y0 + 1, z0 + 3, B.seaLantern);
    set(CX + dx, f1y0 + 2, z0 + 3, B.sapphireCrystal('up'));
  }

  set(CX - 3, f1y0, z0 + 7, B.lectern('east'));
  set(CX + 3, f1y0, z0 + 7, B.lectern('west'));
  set(CX - 3, f1y0, z0 + 10, B.cauldron);
  set(CX + 3, f1y0, z0 + 10, B.cauldron);
  for (const dx of [-6, 6]) {
    setLootChest(CX + dx, f1y0, z0 + 2, 'south', TEMPLE_CHEST_LOOT);
    set(CX + dx, f1y0, z0 + 3, B.barrel('up'));
    set(CX + dx, f1y0 + 1, z0 + 3, B.pot);
  }
  for (const sx of [x0 + 1, x1 - 1]) {
    for (let z = z0 + 2; z <= z0 + 5; z++) {
      set(sx, f1y0, z, B.bookshelf);
      set(sx, f1y0 + 1, z, B.bookshelf);
      set(sx, f1y0 + 2, z, B.bookshelf);
    }
  }
  for (const x of [CX - 6, CX, CX + 6]) {
    for (const z of [cz - 3, cz + 3]) {
      set(x, f2floor - 1, z, B.chain);
      set(x, f2floor - 2, z, B.chain);
      set(x, f2floor - 3, z, B.nsLanternHang);
    }
  }

  // 对称双侧木楼梯（通往二层）
  for (const dir of [-1, 1]) {
    const stairX = CX + dir * 9; // x=41 和 x=59
    for (let i = 0; i < 13; i++) {
      const y = f1y0 + i;
      const z = 31 - i;
      if (z < z0 + 2) break;
      set(stairX, y, z, B.spruceStair('north', 'bottom'));
      set(stairX, y - 1, z, B.sprucePlank);
      clearBox(stairX, y + 1, z, stairX, y + 4, z);
    }
    clearBox(stairX, f2floor, 20, stairX, f2floor + 3, 23);
  }

  // 二层观星冥想室
  for (let x = CX - 5; x <= CX + 5; x++) set(x, f2y0, cz, B.cyanCarpet);
  set(CX, f2y0, cz, B.lectern('south'));
  set(CX - 4, f2y0, cz - 3, B.bookshelf);
  set(CX + 4, f2y0, cz - 3, B.bookshelf);
  set(CX - 4, f2y0 + 1, cz - 3, B.lantern);
  set(CX + 4, f2y0 + 1, cz - 3, B.lantern);
  set(CX - 7, f2y0, cz, B.chest('east'));
  set(CX + 7, f2y0, cz, B.chest('west'));

  // 西配殿：月华藏书阁
  for (let z = WING_W.z0 + 2; z <= WING_W.z1 - 2; z++) {
    set(WING_W.x0 + 1, 8, z, B.bookshelf);
    set(WING_W.x0 + 1, 9, z, B.bookshelf);
  }
  set(WING_W.cx, 8, WING_W.cz, B.lectern('south'));
  set(WING_W.cx, 12, WING_W.cz, B.lanternHang);
  set(WING_W.cx, 18, WING_W.cz, B.purpleCarpet);
  set(WING_W.cx + 1, 18, WING_W.cz, B.lantern);

  // 东配殿：炼丹与月华宝库
  set(WING_E.x1 - 1, 8, WING_E.cz - 1, B.craft);
  set(WING_E.x1 - 1, 8, WING_E.cz, B.cauldron);
  set(WING_E.x1 - 1, 8, WING_E.cz + 1, B.barrel('west'));
  set(WING_E.x1 - 1, 9, WING_E.cz + 1, B.pot);
  setLootChest(WING_E.cx, 8, WING_E.z0 + 1, 'south', TEMPLE_CHEST_LOOT);
  set(WING_E.cx, 12, WING_E.cz, B.lanternHang);
  set(WING_E.cx, 18, WING_E.cz, B.cyanCarpet);
  set(WING_E.cx - 1, 18, WING_E.cz, B.lantern);
}

/* ============================ §8 悬浮梦境光环、四座仙岛、后台飞瀑与仙云 ============================ */

/** 精致清透的垂直发光圆环（彼此分离留白，复刻三张参考图） */
function buildHaloRing(cx, cy, cz, r, thick = 0.48) {
  const n = Math.ceil(r + 1);
  for (let dy = -n; dy <= n; dy++) {
    for (let dx = -n; dx <= n; dx++) {
      const d = Math.hypot(dx, dy);
      if (Math.abs(d - r) <= thick) {
        const b = ((dx + dy) & 1) === 0 ? B.pearlLight : B.seaLantern;
        set(cx + dx, cy + dy, cz, b);
      }
    }
  }
}

function buildFloatingIsland(cx, topY, cz, rx, rz, depth, treeType, waterfall = null) {
  for (let dy = 0; dy <= depth; dy++) {
    const t = dy / depth;
    const y = topY - dy;
    const radScale = Math.pow(1 - t, 0.72);
    const curRx = rx * radScale;
    const curRz = rz * radScale;
    const bx = Math.ceil(curRx + 1), bz = Math.ceil(curRz + 1);
    for (let dz = -bz; dz <= bz; dz++) {
      for (let dx = -bx; dx <= bx; dx++) {
        const ang = Math.atan2(dz, dx);
        const wobble = 1 + 0.16 * Math.sin(ang * 3 + dy * 0.45) + 0.10 * Math.cos(ang * 5 - dy * 0.3);
        const norm = (dx / Math.max(0.6, curRx * wobble)) ** 2 + (dz / Math.max(0.6, curRz * wobble)) ** 2;
        if (norm <= 1.0) {
          set(cx + dx, y, cz + dz, dy === 0
            ? (hash3(cx + dx, y, cz + dz) < 0.6 ? B.moss : B.grass)
            : B.islandRock(cx + dx, y, cz + dz));
        }
      }
    }
  }
  set(cx, topY - depth - 1, cz, B.deepslateWall);

  if (treeType === 'willow') {
    const trunkH = 7;
    for (let i = 1; i <= trunkH; i++) {
      const leanX = i > 4 ? Math.round((i - 4) * 0.5) : 0;
      set(cx + leanX, topY + i, cz, B.darkLog('y'));
      if (i <= 2) {
        set(cx + 1, topY + i, cz, B.darkLog('y'));
        set(cx, topY + i, cz + 1, B.darkLog('y'));
      }
    }
    const crownY = topY + trunkH + 1;
    const crownR = Math.max(4.4, rx + 0.4);
    for (let dy = -1; dy <= 4; dy++) {
      const rr = crownR * (dy < 0 ? 0.92 : Math.sqrt(Math.max(0.05, 1 - (dy / 4.4) ** 2)));
      const n = Math.ceil(rr);
      for (let dz = -n; dz <= n; dz++) {
        for (let dx = -n; dx <= n; dx++) {
          const d = Math.hypot(dx, dz);
          if (d <= rr + 0.35 * Math.sin(dx * 1.1 + dz * 0.9)) {
            const x = cx + dx, y = crownY + dy, z = cz + dz;
            if (d < 1.6 && dy === 1) set(x, y, z, B.ochreLight);
            else setIfAir(x, y, z, hash3(x, y, z) < 0.55 ? B.azaleaLeaves : hash3(x, y, z) < 0.85 ? B.oakLeaves : B.flowerAzalea);
          }
        }
      }
    }
    for (let a = 0; a < 22; a++) {
      const ang = (a / 22) * Math.PI * 2;
      const r = crownR * (0.78 + 0.22 * (a % 2));
      const vx = Math.round(cx + Math.cos(ang) * r);
      const vz = Math.round(cz + Math.sin(ang) * r);
      const dropLen = 4 + (a * 3) % 5;
      setIfAir(vx, crownY, vz, B.azaleaLeaves);
      for (let k = 1; k <= dropLen; k++) {
        const vy = crownY - k;
        if (has(vx, vy, vz)) break;
        const glow = (k === dropLen) || (k % 2 === 1);
        set(vx, vy, vz, k === dropLen ? B.vineTip(glow) : B.vineBody(glow));
      }
    }
  } else {
    const trunkH = 5;
    for (let i = 1; i <= trunkH; i++) set(cx, topY + i, cz, B.cherryLog('y'));
    const crownY = topY + trunkH + 1;
    const crownR = Math.max(4.0, rx + 0.5);
    for (let dy = -1; dy <= 3; dy++) {
      const rr = crownR * (dy < 0 ? 0.88 : Math.sqrt(Math.max(0.08, 1 - (dy / 3.6) ** 2)));
      const n = Math.ceil(rr);
      for (let dz = -n; dz <= n; dz++) {
        for (let dx = -n; dx <= n; dx++) {
          const d = Math.hypot(dx, dz);
          if (d <= rr + 0.35 * Math.cos(dx * 1.2 - dz * 1.1)) {
            const x = cx + dx, y = crownY + dy, z = cz + dz;
            if (d < 1.3 && dy === 0) set(x, y, z, B.pearlLight);
            else setIfAir(x, y, z, B.cherryLeaves);
          }
        }
      }
    }
    for (let a = 0; a < 12; a++) {
      const ang = (a / 12) * Math.PI * 2;
      const vx = Math.round(cx + Math.cos(ang) * (crownR * 0.85));
      const vz = Math.round(cz + Math.sin(ang) * (crownR * 0.85));
      setIfAir(vx, crownY - 2, vz, B.cherryLeaves);
      if (a % 2 === 0) setIfAir(vx, crownY - 3, vz, B.endRod('down'));
    }
  }

  // 垂落至后台清池的琉璃飞瀑（绝不穿插屋顶！）
  if (waterfall) {
    const wx = cx + waterfall.dx;
    const wz = cz + waterfall.dz;
    const yEnd = waterfall.yEnd;
    set(wx, topY, wz, B.water);
    for (let y = topY - 1; y >= yEnd; y--) {
      set(wx, y, wz, y % 4 === 0 ? B.whiteGlass : B.blueGlass);
    }
    // 水雾落点小水潭
    for (let dz = -1; dz <= 1; dz++) {
      for (let dx = -1; dx <= 1; dx++) {
        if (Math.abs(dx) + Math.abs(dz) <= 1) {
          set(wx + dx, yEnd, wz + dz, B.whitePane);
        }
      }
    }
  }
}

function buildCloud(cx, cy, cz, rx, rz) {
  for (let dz = -rz; dz <= rz; dz++) {
    for (let dx = -rx; dx <= rx; dx++) {
      const d = (dx / rx) ** 2 + (dz / rz) ** 2;
      if (d <= 1.0) {
        setIfAir(cx + dx, cy, cz + dz, d < 0.45 ? B.whiteGlass : B.whitePane);
        if (d < 0.35) setIfAir(cx + dx, cy + 1, cz + dz, B.whitePane);
      }
    }
  }
}

function buildSkyElements() {
  // 1) 主殿屋顶正上方的悬浮梦境光环（连续无缝圆环，与四座仙岛留出呼吸空间！）
  buildHaloRing(CX, 49, MAIN.cz, 4.2, 0.52);          // 中央主光环（完美无缝平滑圆）
  buildHaloRing(CX - 9, 46, MAIN.cz, 2.2, 0.50);      // 左侧中环
  buildHaloRing(CX + 9, 50, MAIN.cz, 1.4, 0.46);      // 右上小环
  buildHaloRing(CX - 13, 51, MAIN.cz + 1, 1.0, 0.45); // 左上星环

  // 2) 四座悬浮仙岛（左右拉开，后台垂瀑落入台基后侧园面，完全不挡光环、不穿屋顶！）
  buildFloatingIsland(23, 36, 11, 4.7, 4.0, 9, 'willow', { dx: 0, dz: 1, yEnd: 2 });
  buildFloatingIsland(33, 39, 7, 3.6, 3.2, 7, 'cherry', null);
  buildFloatingIsland(68, 43, 9, 4.7, 4.0, 10, 'willow', { dx: 0, dz: 1, yEnd: 2 });
  buildFloatingIsland(79, 36, 12, 4.0, 3.6, 8, 'cherry', { dx: 0, dz: 1, yEnd: 2 });

  // 3) 缭绕仙云
  buildCloud(34, 29, 35, 4, 2);
  buildCloud(65, 34, 30, 4, 2);
  buildCloud(20, 32, 16, 3, 2);
  buildCloud(80, 33, 17, 3, 2);
}

/* ============================ §9 南北跨岸双月桥、东西八角凉亭与前庭园林 ============================ */

/**
 * 跨岸弧形石拱月桥（南北向，从北岸园路 z=cz-halfLen 优雅拱跨莲池落到南岸园路 z=cz+halfLen！）
 */
function buildMoonBridgeNS(cx, cz, halfLen = 6) {
  for (let dz = -halfLen; dz <= halfLen; dz++) {
    const z = cz + dz;
    const t = Math.abs(dz) / halfLen;
    const archY = 1.6 + 2.3 * (1 - t * t);
    const y = Math.floor(archY);
    const frac = archY - y;

    for (let dx = -2; dx <= 2; dx++) {
      const x = cx + dx;
      const isRail = Math.abs(dx) === 2;
      if (Math.abs(dz) >= halfLen - 1) {
        fill(x, 0, z, x, y - 1, z, B.stoneBrick);
      } else {
        set(x, y - 1, z, B.stoneSlab('top'));
      }

      if (isRail) {
        set(x, y, z, B.stoneBrick);
        set(x, y + 1, z, Math.abs(dz) === halfLen || dz === 0 ? B.quartzPillar('y') : B.railWall);
        if (dz === 0) set(x, y + 2, z, B.lantern);
        else if (Math.abs(dz) === halfLen) set(x, y + 2, z, B.quartzSlab('bottom'));
      } else {
        if (dz < 0 && frac > 0.35 && Math.abs(dz) >= 2) {
          set(x, y, z, B.stoneStair('south', 'bottom'));
        } else if (dz > 0 && frac > 0.35 && Math.abs(dz) >= 2) {
          set(x, y, z, B.stoneStair('north', 'bottom'));
        } else if (frac < 0.45) {
          set(x, y, z, B.stoneSlab('bottom'));
        } else {
          set(x, y, z, dx === 0 ? B.stonePolished : B.stoneBrick);
        }
        clearBox(x, y + 1, z, x, y + 4, z);
      }
    }
  }
}

function buildGazebo(cx, cz) {
  for (let dz = -4; dz <= 4; dz++) {
    for (let dx = -4; dx <= 4; dx++) {
      if (Math.abs(dx) + Math.abs(dz) > 6) continue;
      set(cx + dx, 1, cz + dz, B.stoneBrick);
      set(cx + dx, 2, cz + dz, (Math.abs(dx) + Math.abs(dz) === 6 || Math.abs(dx) === 4 || Math.abs(dz) === 4)
        ? B.stonePolished : B.sprucePlank);
      clearBox(cx + dx, 3, cz + dz, cx + dx, 8, cz + dz);
    }
  }
  for (const [dx, dz, f] of [[0, 4, 'north'], [0, -4, 'south'], [4, 0, 'west'], [-4, 0, 'east']]) {
    set(cx + dx, 2, cz + dz, B.stoneStair(f, 'bottom'));
  }

  const pillars = [
    [-3, -2], [-2, -3], [2, -3], [3, -2],
    [3, 2], [2, 3], [-2, 3], [-3, 2],
  ];
  for (const [dx, dz] of pillars) {
    set(cx + dx, 3, cz + dz, B.quartzChisel);
    fill(cx + dx, 4, cz + dz, cx + dx, 7, cz + dz, B.darkLog('y'));
  }
  for (let dz = -3; dz <= 3; dz++) {
    for (let dx = -3; dx <= 3; dx++) {
      if (Math.abs(dx) + Math.abs(dz) === 5) {
        set(cx + dx, 7, cz + dz, B.darkPlank);
        set(cx + dx, 3, cz + dz, B.spruceSlab('top'));
      }
    }
  }
  set(cx, 7, cz, B.darkPlank);
  set(cx, 6, cz, B.chain);
  set(cx, 5, cz, B.lanternHang);

  // 飘逸外展八角飞檐攒尖顶
  buildChineseRoof({
    cx, cz,
    halfW: 6.2, halfD: 6.2,
    baseY: 8, height: 5.0,
    cornerLift: 1.9, eaveLift: 0.35,
    octagonal: true, glowRidge: true, finial: true, hipGlow: false,
  });
}

function buildPineTree(tx, baseY, tz, height, radius, bonsai = false) {
  for (let i = 0; i < height; i++) {
    const ox = bonsai ? Math.round(Math.sin(i * 0.7) * 1.1) : 0;
    set(tx + ox, baseY + i, tz, B.spruceLog('y'));
  }
  if (bonsai) {
    const pads = [
      { dx: -2, dy: Math.floor(height * 0.55), dz: 1, r: 2.3 },
      { dx: 2, dy: Math.floor(height * 0.75), dz: -1, r: 2.2 },
      { dx: 0, dy: height, dz: 0, r: 2.6 },
    ];
    for (const p of pads) {
      const n = Math.ceil(p.r);
      for (let dz = -n; dz <= n; dz++) {
        for (let dx = -n; dx <= n; dx++) {
          const d = Math.hypot(dx, dz);
          if (d <= p.r) {
            setIfAir(tx + p.dx + dx, baseY + p.dy, tz + p.dz + dz,
              hash3(tx + dx, p.dy, tz + dz) < 0.65 ? B.spruceLeaves : B.darkLeaves);
            if (d <= p.r * 0.6) setIfAir(tx + p.dx + dx, baseY + p.dy + 1, tz + p.dz + dz, B.spruceLeaves);
          }
        }
      }
    }
    return;
  }

  const layers = Math.max(3, Math.floor((height - 1) / 2));
  for (let l = 0; l < layers; l++) {
    const y = baseY + 2 + l * 2;
    const r = radius * (1 - l / (layers + 0.6));
    const n = Math.ceil(r);
    for (let dz = -n; dz <= n; dz++) {
      for (let dx = -n; dx <= n; dx++) {
        const d = Math.hypot(dx, dz);
        if (d <= r + 0.25) {
          setIfAir(tx + dx, y, tz + dz, (dx + dz) % 2 === 0 ? B.spruceLeaves : B.darkLeaves);
          if (d <= r * 0.65) setIfAir(tx + dx, y + 1, tz + dz, B.spruceLeaves);
        }
      }
    }
  }
  setIfAir(tx, baseY + height, tz, B.spruceLeaves);
  setIfAir(tx, baseY + height + 1, tz, B.spruceLeaves);
}

function buildRockery(cx, cz, h, r) {
  for (let dy = 0; dy < h; dy++) {
    const cr = r * (1 - dy / (h + 0.8));
    const n = Math.ceil(cr);
    for (let dz = -n; dz <= n; dz++) {
      for (let dx = -n; dx <= n; dx++) {
        if (Math.hypot(dx, dz) <= cr + 0.25 * Math.sin(dx + dz)) {
          const x = cx + dx, z = cz + dz;
          if (onPath(x, z)) continue;
          set(x, 2 + dy, z, B.rockMix(x, 2 + dy, z));
        }
      }
    }
  }
  setIfAir(cx, 2 + h, cz, B.mossCarpet);
}

function buildBambooClump(cx, cz) {
  const offsets = [[0, 0, 8], [1, 1, 7], [-1, 1, 6], [1, -1, 9], [-1, 0, 5]];
  for (const [dx, dz, h] of offsets) {
    const x = cx + dx, z = cz + dz;
    if (inPond(x, z) || onPath(x, z)) continue;
    set(x, 1, z, B.moss);
    for (let y = 2; y < 2 + h; y++) {
      const lv = y >= 2 + h - 2 ? 'large' : y >= 2 + h - 4 ? 'small' : 'none';
      set(x, y, z, B.bamboo(lv));
    }
  }
}

function buildGarden() {
  // 1) 南北跨岸双月桥（x=30 与 x=70，z=53..65 两端稳稳接上南北石砌园路！）
  buildMoonBridgeNS(CX - 20, 59, 6);
  buildMoonBridgeNS(CX + 20, 59, 6);

  // 2) 东西前庭八角凉亭
  buildGazebo(GAZ_W.cx, GAZ_W.cz);
  buildGazebo(GAZ_E.cx, GAZ_E.cz);

  // 3) 下层台基迎客盆景古松
  buildPineTree(37, Y_TER1_TOP + 1, 40, 5, 2.5, true);
  buildPineTree(63, Y_TER1_TOP + 1, 40, 5, 2.5, true);

  // 4) 假山叠石与翠竹丛
  buildRockery(39, 52, 3, 2.2);
  buildRockery(61, 52, 3, 2.2);
  buildRockery(23, 68, 2, 1.8);
  buildRockery(77, 68, 2, 1.8);
  buildBambooClump(34, 48);
  buildBambooClump(66, 48);

  // 5) 环绕庭园古松
  const pines = [
    [6, 43, 8, 3.2], [94, 43, 8, 3.2],
    [7, 69, 7, 3.0], [93, 69, 7, 3.0],
    [22, 44, 6, 2.6], [78, 44, 6, 2.6],
    [16, 73, 6, 2.6], [84, 73, 6, 2.6],
    [37, 74, 5, 2.3], [63, 74, 5, 2.3],
  ];
  for (const [x, z, h, r] of pines) {
    if (!inPond(x, z) && !onPath(x, z)) buildPineTree(x, 2, z, h, r, false);
  }

  // 6) 中央参道与桥头白玉石灯笼
  const lanterns = [
    [CX - 6, 47], [CX + 6, 47],
    [CX - 5, 55], [CX + 5, 55],
    [CX - 5, 63], [CX + 5, 63],
    [CX - 5, 71], [CX + 5, 71],
    [CX - 23, 52], [CX + 23, 52],
    [CX - 23, 67], [CX + 23, 67],
  ];
  for (const [x, z] of lanterns) {
    if (!inPond(x, z)) placeStoneLantern(x, 2, z);
  }

  // 7) 池中睡莲、发光荷花与月之花
  for (let z = 49; z <= 73; z++) {
    for (let x = 4; x < SX - 4; x++) {
      if (inPond(x, z)) {
        if (has(x, 2, z)) continue;
        const h = hash3(x, 23, z);
        if (h < 0.085) set(x, 2, z, B.lilyPad);
        else if (h < 0.105) {
          set(x, 1, z, B.seaLantern);
          set(x, 2, z, B.moonBloom);
        }
      } else if (inSite(x, z, 2) && !onPath(x, z) && !inLowerTerrace(x, z) && !has(x, 2, z)) {
        const h = hash3(x, 29, z);
        if (h < 0.035) set(x, 2, z, B.moonBloom);
        else if (h < 0.065) set(x, 2, z, B.mossCarpet);
      }
    }
  }
}

/* ============================ §10 栏杆/墙/玻璃板自动连接后处理 ============================ */

function isConnectableSolid(b) {
  if (!b) return false;
  if (b.includes('air') || b.includes('water') || b.includes('hot_spring')
    || b.includes('carpet') || b.includes('lily_pad') || b.includes('moon_bloom')
    || b.includes('vine') || b.includes('bamboo') || b.includes('lantern')
    || b.includes('end_rod') || b.includes('chain') || b.includes('ladder')
    || b.includes('trapdoor') || b.includes('slab[type=bottom]') || b.includes('slab[type=top]')
    || b.includes('leaves')) return false;
  return true;
}

function connectAllTrim() {
  const updates = [];
  for (const [k, b] of cells) {
    const isWall = b.includes('_wall[');
    const isFence = b.includes('_fence[');
    const isPane = b.includes('_pane[');
    if (!isWall && !isFence && !isPane) continue;

    const [x, y, z] = k.split(',').map(Number);
    const id = b.slice(0, b.indexOf('['));
    const nb = (dx, dz) => get(x + dx, y, z + dz);
    const conn = (dx, dz) => {
      const o = nb(dx, dz);
      if (!o) return false;
      if (isWall) return o.includes('_wall[') || isConnectableSolid(o);
      if (isFence) return o.includes('_fence[') || o.includes('_fence_gate[') || isConnectableSolid(o);
      return o.includes('_pane[') || o.includes('_glass') || isConnectableSolid(o);
    };

    const n = conn(0, -1), s = conn(0, 1), e = conn(1, 0), w = conn(-1, 0);
    if (isWall) {
      const above = get(x, y + 1, z);
      const straightNS = n && s && !e && !w;
      const straightEW = e && w && !n && !s;
      const up = b.includes('up=true') || Boolean(above) || (!straightNS && !straightEW);
      const ns = (v) => (v ? 'low' : 'none');
      updates.push([k, `${id}[east=${ns(e)},north=${ns(n)},south=${ns(s)},up=${up},waterlogged=false,west=${ns(w)}]`]);
    } else {
      updates.push([k, `${id}[east=${e},north=${n},south=${s},waterlogged=false,west=${w}]`]);
    }
  }
  for (const [k, b] of updates) cells.set(k, b);
}

/* ============================ §11 构建与输出 ============================ */

function build() {
  buildTerrain();
  buildTerraces();
  buildMainHall();
  buildCorridorsAndWings();
  buildInterior();
  buildSkyElements();
  buildGarden();
  connectAllTrim();
}

function output(outPath, palPath) {
  const palette = [];
  const index = new Map();
  const out = new Map();
  for (const [k, b] of cells) {
    if (!index.has(b)) { index.set(b, palette.length); palette.push(b); }
    out.set(k, index.get(b));
  }
  // 方块实体只保留最终确实还是箱子的格子：后面的 set()/clearBox() 可能已经把某个位置盖成别的东西，
  // 悬空的 nbt 会被结构模板忽略，但留在文件里就是垃圾数据。
  const outBlockEntities = new Map();
  for (const [k, nbt] of blockEntities) {
    if ((cells.get(k) ?? '').includes('chest')) outBlockEntities.set(k, nbt);
  }
  const r = writeStructure(outPath, {
    size: [SX, SY, SZ],
    palette,
    cells: out,
    dataVersion: DATA_VERSION,
    blockEntities: outBlockEntities,
  });
  console.log(`wrote ${outPath}: ${r.blocks} blocks, ${r.palette} states, `
    + `${r.blockEntities} block entities, size ${SX}x${SY}x${SZ}`);
  if (palPath) {
    fs.writeFileSync(palPath, palette.join('\n'));
    console.log(`wrote ${palPath}: ${palette.length} states`);
  }
}

build();
const outPath = (() => {
  const i = process.argv.indexOf('--out');
  return i >= 0 ? process.argv[i + 1] : 'src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt';
})();
const palPath = (() => {
  const i = process.argv.indexOf('--palette');
  return i >= 0 ? process.argv[i + 1] : null;
})();
output(outPath, palPath);
