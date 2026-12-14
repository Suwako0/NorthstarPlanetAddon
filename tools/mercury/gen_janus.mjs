// gen_janus.mjs — 双面神殿（mercury_janus_temple）机械动力风格四层神殿生成器
//
// 严格对照 5 张参考图（四层建筑结构拆解图、正立面实景图、低角度斜视实景图、左/右高空 3/4 俯瞰实景图）构建四大核心层级：
//   LAYER 1 (y=0..13)  下层：庇护所要塞（封闭式）
//     - 53×53 重型方形要塞底座 + 四向铜质垂直扶壁墩（每面 4 根铜柱分隔三联深板岩壁龛）+ 铜质垛口女墙与四角双排气烟囱
//     - 正门重型防爆闸门 + 上方黄铜蒸汽管网 + 9 格宽正门引桥（配青蓝灯柱）
//     - 正面双侧水火对称引流槽（熔岩金焰 / 冰蓝冷却流）+ 墙面双齿轮装饰 + 右前弯曲黄铜输液管
//     - 东西两侧巨型室外立式水车 + 蓝冰/流水瀑布 + 黄铜管网 + 外侧登台阶梯
//     - 封闭式室内庇护所（完全遮蔽天空，躲避水星太阳风暴）+ 中央机械轴心大厅 + 四角水力/北极星科技动力室
//   LAYER 2 (y=13..25) 中层：机械动力核心与升降梯
//     - 圆形重型深板岩/钨钢柱廊圆鼓（r=23.2），通透拱廊直接透视内部巨型齿轮群
//     - 正南（+Z，昼面熔金）与正北（-Z，夜面银金冷瞳）双面立体黄金浮雕（双面神殿核心意象！）
//     - 内部巨型立式齿轮组（13 格直径）+ 中央水平主齿轮（19 格直径）+ 飞轮与传动轴
//     - 东西双弧形金赭石旋转阶梯 + 四座垂直机械升降梯井（连通 L1 庇护所 ↔ L2 动力层 ↔ L3 竞技场）
//   LAYER 3 (y=26..38) 上层：赌命竞技场（露天）
//     - 悬挑圆形斗兽场碗体（外径 ~55 格），底层全覆盖不可破坏 janus_temple_brick 防陨石击穿
//     - 东西两侧突出式巨型氧化青绿铜「雅努斯守护面具」（暖铜冠顶 + 立体青绿氧化铜雕像面容）
//     - 约 270° 环绕式 6 层金赭石阶梯观赛看台 + 顶环古典深板岩柱廊
//     - 南侧前置黑白棋盘观景廊道 + 绯红 VIP 主入口台（进入主程）配双青蓝信标灯
//     - 中央露天生死决斗台（直径 31 格）：水星石外圈 + 黑白棋盘核心 + 中央火焰圣坛底座 + janus_altar（正上方露天净空）
//       （决斗台严格不含 TemperatureField 判定方块，避免误触发雅努斯破防）
//   LAYER 4 (y=38..54) 天穹机械齿轮组（顶层）
//     - 8 根高挑纤细金属桁架立柱（±22.5° 错位排布，精准夹持 VIP 台与东西面具而不遮挡正中视野）
//     - 顶层圆形金属齿轮传动框架 + 中层张力环 + 十字交叉高空桁架梁
//     - 中央 15 格巨型镂空水平主齿轮 + 8 组高低错落卫星齿轮群（镂空辐条保证下层露天采光）
//     - 16 条垂悬锁链与青蓝/暖金灯笼
//
// 材质策略：99%+ 使用 机械动力（Create）+ 机械动力：北极星（Northstar）+ 本模组（NorthstarPlanetAddon）方块，
// 仅吊链（minecraft:chain）与极少数高亮灯核（minecraft:sea_lantern）使用原版方块。
//
// 尺寸：73 × 56 × 77（X: 0..72 东西，Y: 0..55 高度，Z: 0..76 南北；正门引桥与昼面黄金浮雕朝南 +Z）
// 用法：
//   node tools/mercury/gen_janus.mjs [--out path.nbt]
import fs from 'node:fs';
import path from 'node:path';
import { writeStructure } from '../moonsleep/nbt.mjs';

export const SX = 73;
export const SY = 56;
export const SZ = 77;
const DATA_VERSION = 3955; // Minecraft 1.21.1

export const CX = 36;
export const CZ = 36;

export const Y_BASE = 0;
export const Y_L1_FLOOR = 2;
export const Y_L1_CEIL = 12;
export const Y_L2_TOP = 25;
export const Y_L3_SUB = 26;
export const Y_L3_FLOOR = 27;
export const Y_L3_ALTAR = 28;
export const Y_L4_MID = 43;
export const Y_L4_RING = 51;

const M = 'minecraft:';
const C = 'create:';
const NS = 'northstar:';
const N = 'northstar_planet_addon:';

/* ============================ §1 体素容器与几何辅助 ============================ */

const cells = new Map();
const key = (x, y, z) => `${x},${y},${z}`;

function inBounds(x, y, z) {
  return x >= 0 && y >= 0 && z >= 0 && x < SX && y < SY && z < SZ;
}
function set(x, y, z, b) {
  x = Math.round(x); y = Math.round(y); z = Math.round(z);
  if (!inBounds(x, y, z)) return;
  if (typeof b !== 'string' || !b) throw new Error(`Invalid block at ${x},${y},${z}: ${b}`);
  cells.set(key(x, y, z), b);
}
function has(x, y, z) { return cells.has(key(Math.round(x), Math.round(y), Math.round(z))); }
function get(x, y, z) { return cells.get(key(Math.round(x), Math.round(y), Math.round(z))); }
function del(x, y, z) { cells.delete(key(Math.round(x), Math.round(y), Math.round(z))); }

function fill(x0, y0, z0, x1, y1, z1, b) {
  const fn = typeof b === 'function' ? b : () => b;
  const xa = Math.min(x0, x1), xb = Math.max(x0, x1);
  const ya = Math.min(y0, y1), yb = Math.max(y0, y1);
  const za = Math.min(z0, z1), zb = Math.max(z0, z1);
  for (let y = ya; y <= yb; y++)
    for (let z = za; z <= zb; z++)
      for (let x = xa; x <= xb; x++) {
        const val = fn(x, y, z);
        if (val) set(x, y, z, val);
      }
}

function clearBox(x0, y0, z0, x1, y1, z1) {
  const xa = Math.min(x0, x1), xb = Math.max(x0, x1);
  const ya = Math.min(y0, y1), yb = Math.max(y0, y1);
  const za = Math.min(z0, z1), zb = Math.max(z0, z1);
  for (let y = ya; y <= yb; y++)
    for (let z = za; z <= zb; z++)
      for (let x = xa; x <= xb; x++) del(x, y, z);
}

function hash3(x, y, z) {
  let h = (Math.round(x) * 374761393 + Math.round(y) * 668265263 + Math.round(z) * 2147483647) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}
function hash2(x, z) { return hash3(x, 19, z); }

function outwardFacing(dx, dz) {
  if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? 'east' : 'west';
  return dz >= 0 ? 'south' : 'north';
}
function inwardFacing(dx, dz) {
  if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? 'west' : 'east';
  return dz >= 0 ? 'north' : 'south';
}

/* ============================ §2 调色板（Create + Northstar + Addon） ============================ */

const B = {
  // 1) 本模组核心结构方块（不可破坏双面神殿砖与召唤祭坛）
  templeBrick: `${N}janus_temple_brick`,
  altar: `${N}janus_altar`,
  arenaTile: `${N}messenger_arena_tile`,
  sulfur: `${N}sulfur_crystal_block`,
  redIron: `${N}red_ironstone`,
  cloudStone: `${N}cloud_stone`,
  marsIce: `${N}mars_ice`,
  vacPump: (facing) => `${N}vacuum_pump[facing=${facing},powered=false]`,
  vacSensor: (facing) => `${N}vacuum_sensor[facing=${facing},powered=false]`,
  centrifuge: (facing) => `${N}titanium_centrifuge[facing=${facing}]`,
  refuelDock: `${N}refueling_dock`,

  // 2) 深色工业石材与钨钢骨架
  darkWall: (x, y, z) => {
    const h = hash3(x, y, z);
    if (y % 4 === 0) return `${C}layered_deepslate`;
    if (h < 0.50) return `${C}cut_deepslate_bricks`;
    if (h < 0.78) return `${C}small_deepslate_bricks`;
    if (h < 0.92) return `${C}polished_cut_deepslate`;
    return `${NS}mercury_deep_stone`;
  },
  dsBrick: `${C}cut_deepslate_bricks`,
  dsSmall: `${C}small_deepslate_bricks`,
  dsPolished: `${C}polished_cut_deepslate`,
  dsLayered: `${C}layered_deepslate`,
  dsPillar: (axis = 'y') => `${C}deepslate_pillar[axis=${axis}]`,
  dsStair: (facing, half = 'bottom') => `${C}cut_deepslate_brick_stairs[facing=${facing},half=${half},shape=straight]`,
  dsSlab: (type = 'bottom') => `${C}cut_deepslate_brick_slab[type=${type}]`,

  mercPolished: `${NS}polished_mercury_stone`,
  mercBrick: `${NS}mercury_stone_bricks`,
  mercChiseled: `${NS}chiseled_mercury_stone`,
  mercDeep: `${NS}mercury_deep_stone`,
  mercStair: (facing, half = 'bottom') => `${NS}mercury_stone_brick_stairs[facing=${facing},half=${half},shape=straight]`,
  mercSlab: (type = 'bottom') => `${NS}mercury_stone_brick_slab[type=${type}]`,
  mercLamp: `${NS}mercury_stone_lamp`,

  tuPlate: `${NS}tungsten_plating`,
  tuPillar: (axis = 'y') => `${NS}tungsten_pillar[axis=${axis}]`,
  tuGrate: `${NS}tungsten_grate`,
  tuStair: (facing, half = 'bottom') => `${NS}tungsten_plating_stairs[facing=${facing},half=${half},shape=straight]`,
  tuSlab: (type = 'bottom') => `${NS}tungsten_plating_slab[type=${type}]`,
  tiPlate: `${NS}titanium_plating`,
  tiPillar: (axis = 'y') => `${NS}titanium_pillar[axis=${axis}]`,
  tiGrate: `${NS}titanium_grate`,
  ironInd: `${C}industrial_iron_block`,
  ironWea: `${C}weathered_iron_block`,

  // 3) 暖铜（要塞扶壁、冠檐、面具头冠、斗兽场镶边）
  warmCopper: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.56) return `${C}waxed_copper_tiles`;
    if (h < 0.88) return `${C}waxed_copper_shingles`;
    return `${C}waxed_exposed_copper_tiles`;
  },
  cuTile: `${C}waxed_copper_tiles`,
  cuShingle: `${C}waxed_copper_shingles`,
  exCuTile: `${C}waxed_exposed_copper_tiles`,
  cuStair: (facing, half = 'bottom') => `${C}waxed_copper_tile_stairs[facing=${facing},half=${half},shape=straight]`,
  cuSlab: (type = 'bottom') => `${C}waxed_copper_tile_slab[type=${type}]`,
  cuCasing: `${C}copper_casing`,

  // 4) 氧化青绿铜（东西巨型雅努斯守护面具）
  oxCopper: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.48) return `${C}waxed_oxidized_copper_tiles`;
    if (h < 0.76) return `${C}waxed_oxidized_copper_shingles`;
    if (h < 0.92) return `${C}waxed_weathered_copper_tiles`;
    return `${C}waxed_weathered_copper_shingles`;
  },
  oxTile: `${C}waxed_oxidized_copper_tiles`,
  oxShingle: `${C}waxed_oxidized_copper_shingles`,
  weaTile: `${C}waxed_weathered_copper_tiles`,
  oxStair: (facing, half = 'bottom') => `${C}waxed_oxidized_copper_tile_stairs[facing=${facing},half=${half},shape=straight]`,
  oxSlab: (type = 'bottom') => `${C}waxed_oxidized_copper_tile_slab[type=${type}]`,
  veridium: `${C}cut_veridium_bricks`,

  // 5) 金赭石与黄铜（观赛木质/金石看台、正门引桥、旋转阶梯、双面黄金浮雕、巨型齿轮、输液管网）
  ochrum: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.55) return `${C}cut_ochrum_bricks`;
    if (h < 0.85) return `${C}polished_cut_ochrum`;
    return `${C}layered_ochrum`;
  },
  ochBrick: `${C}cut_ochrum_bricks`,
  ochPolished: `${C}polished_cut_ochrum`,
  ochStair: (facing, half = 'bottom') => `${C}cut_ochrum_brick_stairs[facing=${facing},half=${half},shape=straight]`,
  ochSlab: (type = 'bottom') => `${C}cut_ochrum_brick_slab[type=${type}]`,
  brassBlock: `${C}brass_block`,
  brassCasing: `${C}brass_casing`,
  andesiteCasing: `${C}andesite_casing`,

  // 6) 棋盘白砖、绯红 VIP、冰蓝水系
  calcite: `${C}polished_cut_calcite`,
  limestone: `${C}cut_limestone_bricks`,
  crimsite: `${C}cut_crimsite_bricks`,
  asurine: `${C}cut_asurine_bricks`,
  sapphire: `${NS}lunar_sapphire_block`,

  // 7) 桁架、脚手架、栏杆、梯子、链条、灯火
  girder: `${C}metal_girder`,
  scafA: (bottom = false) => `${C}andesite_scaffolding[bottom=${bottom}]`,
  scafC: (bottom = false) => `${C}copper_scaffolding[bottom=${bottom}]`,
  scafB: (bottom = false) => `${C}brass_scaffolding[bottom=${bottom}]`,
  barsA: `${C}andesite_bars`,
  barsC: `${C}copper_bars`,
  barsB: `${C}brass_bars`,
  ladderB: (facing) => `${C}brass_ladder[facing=${facing},waterlogged=false]`,
  ladderC: (facing) => `${C}copper_ladder[facing=${facing},waterlogged=false]`,
  ironWin: `${C}ornate_iron_window`,
  chain: (axis = 'y') => `${M}chain[axis=${axis},waterlogged=false]`,

  // 8) Create 动力与北极星设备
  shaft: (axis = 'y') => `${C}shaft[axis=${axis}]`,
  cog: (axis = 'y') => `${C}cogwheel[axis=${axis}]`,
  largeCog: (axis = 'y') => `${C}large_cogwheel[axis=${axis}]`,
  ironLargeCog: (axis = 'y') => `${NS}iron_large_cogwheel[axis=${axis}]`,
  gearbox: (axis = 'y') => `${C}gearbox[axis=${axis}]`,
  flywheel: (axis = 'z') => `${C}flywheel[axis=${axis}]`,
  waterWheel: (axis = 'x') => `${C}large_water_wheel[axis=${axis},extension=false]`,
  elevPulley: (facing = 'south') => `${C}elevator_pulley[facing=${facing}]`,
  ropePulley: (axis = 'z') => `${C}rope_pulley[axis=${axis}]`,
  gantryShaft: (facing = 'up') => `${C}gantry_shaft[facing=${facing},part=middle,powered=false]`,
  pipe: `${C}fluid_pipe`,
  tank: (top = false, bottom = false, shape = 'window') => `${C}fluid_tank[bottom=${bottom},shape=${shape},top=${top}]`,
  whistle: (facing = 'south', size = 'large', wall = false) => `${C}steam_whistle[facing=${facing},powered=false,size=${size},wall=${wall}]`,
  blazeFire: `${C}lit_blaze_burner[flame_type=regular]`,
  blazeSoul: `${C}lit_blaze_burner[flame_type=soul]`,
  roseLampOn: `${C}rose_quartz_lamp[activate=true,powered=true,powering=false]`,
  roseTile: `${C}rose_quartz_tiles`,

  glowLamp: `${NS}glowstone_lamp`,
  warmLamp: `${NS}martian_steel_lamp`,
  blueLamp: `${NS}martian_steel_blue_lamp`,
  seaLantern: `${M}sea_lantern`,
  lantern: (hanging = false) => `${NS}glowstone_lantern[hanging=${hanging}]`,
  vent: `${NS}vent`,
  oxySealer: (facing) => `${NS}oxygen_sealer[facing=${facing},capped=false]`,
  tempReg: (facing) => `${NS}temperature_regulator[facing=${facing}]`,
  computer: (facing) => `${NS}computer_rack[facing=${facing}]`,
  combEngine: (facing) => `${NS}combustion_engine[facing=${facing}]`,
};

/* ============================ §3 通用雕塑齿轮生成器 ============================ */

/**
 * 在三维空间中绘制一个实体体素机械齿轮（支持水平 XZ 平面或垂直 XY / YZ 平面）。
 * 镂空辐条结构既还原真实机械动力齿轮轮廓，又保证高空天穹齿轮不遮蔽露天战斗区采光。
 */
function buildVoxelGear({ cx, cy, cz, plane, radius, innerR, teeth, spokes, thickness = 1, rimBlk, spokeBlk, hubBlk, axleBlk }) {
  const rMax = Math.ceil(radius + 1.6);
  const halfT = Math.floor((thickness - 1) / 2);

  for (let u = -rMax; u <= rMax; u++) {
    for (let v = -rMax; v <= rMax; v++) {
      const r = Math.hypot(u, v);
      if (r > radius + 1.35) continue;
      const ang = Math.atan2(v, u);
      const normAng = ((ang % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI);

      let blk = null;
      if (r <= 1.25) {
        blk = r < 0.6 && axleBlk ? axleBlk : hubBlk;
      } else if (r >= radius - 1.15 && r <= radius + 0.15) {
        blk = rimBlk;
      } else if (r > radius + 0.15 && r <= radius + 1.25) {
        // 外齿圈：按 teeth 等分角度形成清晰齿牙
        const step = (2 * Math.PI) / teeth;
        const phase = (normAng % step) / step;
        if (phase < 0.48) blk = rimBlk;
      } else if (r > 1.25 && r < radius - 1.15) {
        if (innerR && Math.abs(r - innerR) < 0.65) {
          blk = spokeBlk;
        } else if (spokes > 0) {
          const sStep = (2 * Math.PI) / spokes;
          const distAng = Math.min(normAng % sStep, sStep - (normAng % sStep));
          if (distAng * r < 0.62) blk = spokeBlk;
        }
      }

      if (!blk) continue;
      for (let t = -halfT; t <= thickness - 1 - halfT; t++) {
        if (plane === 'xz') set(cx + u, cy + t, cz + v, blk);
        else if (plane === 'xy') set(cx + u, cy + v, cz + t, blk);
        else if (plane === 'yz') set(cx + t, cy + v, cz + u, blk);
      }
    }
  }
}

/* ============================ §4 LAYER 1：下层庇护所要塞（封闭式） ============================ */

function buildLayer1Fortress() {
  const HALF = 26; // 要塞外墙 dx, dz ∈ [-26, +26]（53×53 主体，含扶壁 55×55）

  // 1) 基底地基与浅水/冷却基座槽（y=0..2）
  fill(CX - HALF - 1, 0, CZ - HALF - 1, CX + HALF + 1, 1, CZ + HALF + 1, (x, y, z) => {
    const adx = Math.abs(x - CX), adz = Math.abs(z - CZ);
    if (adx > HALF || adz > HALF) return y === 0 ? B.dsBrick : B.mercDeep;
    return y === 0 ? B.mercDeep : B.templeBrick;
  });
  // 外围前沿/侧沿薄水池装饰基台（防止高坡悬空，也承接水车与水火流槽）
  fill(CX - HALF - 3, 0, CZ - HALF - 2, CX + HALF + 3, 0, CZ + HALF + 4, (x, y, z) => {
    const adx = Math.abs(x - CX), adz = Math.abs(z - CZ);
    if (adx <= HALF && adz <= HALF) return null;
    if (adx > HALF + 2 || adz > HALF + 3) return B.dsBrick;
    return ((x + z) & 1) === 0 ? B.asurine : B.mercDeep;
  });

  // Layer 1 室内地坪（y=2）与全封闭不可破坏顶部天花板（y=12）
  for (let dz = -HALF; dz <= HALF; dz++) {
    for (let dx = -HALF; dx <= HALF; dx++) {
      const x = CX + dx, z = CZ + dz;
      const adx = Math.abs(dx), adz = Math.abs(dz);
      // 室内地板：水星石 + 钨钢工业网格
      const isGrid = (adx % 6 === 0) || (adz % 6 === 0);
      set(x, Y_L1_FLOOR, z, isGrid ? B.tuPlate : (((dx + dz) & 1) === 0 ? B.mercPolished : B.mercBrick));
      // 顶部全封闭庇护所天板（y=12，使用不可破坏双面神殿砖作内层，外露广场铺沉稳深灰水星石+铜镶边）
      set(x, Y_L1_CEIL - 1, z, B.templeBrick);
      const r = Math.hypot(dx, dz);
      const isEdgeTrim = adx === HALF - 1 || adz === HALF - 1;
      const h2 = hash2(x, z);
      set(x, Y_L1_CEIL, z, isEdgeTrim ? B.cuCasing : (r < 23.5 ? B.dsPolished : (h2 < 0.72 ? B.dsBrick : B.mercDeep)));
    }
  }

  // 2) 四面重型要塞外墙（深板岩壁龛 + 4 根醒目暖铜大扶壁墩 + 暖铜冠檐与垛口）
  const buttressCenters = [-25, -9, 9, 25];
  const isOnButtress = (t) => buttressCenters.some((c) => Math.abs(t - c) <= 2);
  const isButtressCenter = (t) => buttressCenters.some((c) => t === c);

  const buildFortressFace = (axis, sign) => {
    for (let t = -HALF; t <= HALF; t++) {
      const butt = isOnButtress(t);
      const bCenter = isButtressCenter(t);
      for (let y = 1; y <= 13; y++) {
        // 主体深板岩墙（内层厚 2 格：d = HALF-1, HALF）
        for (let depth = 0; depth <= 1; depth++) {
          const d = HALF - depth;
          const x = axis === 'z' ? CX + t : CX + sign * d;
          const z = axis === 'z' ? CZ + sign * d : CZ + t;

          if (y === 13) {
            // 顶层铜质垛口女墙
            if (depth === 0) {
              const merlon = butt || (Math.abs(t) % 3 !== 1);
              set(x, y, z, merlon ? B.warmCopper(x, y, z) : B.cuSlab('bottom'));
            }
            continue;
          }
          if (y >= 11) {
            // 顶部两格高通长暖铜冠檐带
            set(x, y, z, y === 12 ? B.cuTile : B.warmCopper(x, y, z));
            continue;
          }
          if (butt) {
            // 铜质大扶壁墩主干
            if (depth === 0 && bCenter && y >= 3 && y <= 9) {
              set(x, y, z, B.dsPillar('y')); // 铜墩中央深色竖槽，还原参考图立体层次
            } else {
              set(x, y, z, B.warmCopper(x, y, z));
            }
          } else {
            // 凹陷深板岩要塞墙面
            if (y === 10) set(x, y, z, B.cuCasing);
            else if (y === 1) set(x, y, z, B.dsPolished);
            else set(x, y, z, depth === 0 ? B.darkWall(x, y, z) : B.templeBrick);
          }
        }

        // 铜扶壁墩外凸 1 格（d = HALF + 1）形成强烈的阶梯纵深
        if (butt && y >= 1 && y <= 12) {
          const dOut = HALF + 1;
          const x = axis === 'z' ? CX + t : CX + sign * dOut;
          const z = axis === 'z' ? CZ + sign * dOut : CZ + t;
          const edgeOfButt = buttressCenters.some((c) => Math.abs(t - c) === 2);
          if (y === 12) {
            set(x, y, z, B.cuTile);
          } else if (bCenter && y >= 3 && y <= 9) {
            set(x, y, z, y % 3 === 0 ? B.tuPlate : B.barsA); // 扶壁中缝工业铁栅槽
          } else if (edgeOfButt && y === 1) {
            set(x, y, z, B.cuTile);
          } else {
            set(x, y, z, B.warmCopper(x, y, z));
          }
        }
      }

      // 墙面小射口窗与青蓝指示灯（仅非扶壁、非中央门区）
      if (!butt && Math.abs(t) > 11 && Math.abs(t) < 23) {
        const x = axis === 'z' ? CX + t : CX + sign * HALF;
        const z = axis === 'z' ? CZ + sign * HALF : CZ + t;
        if (Math.abs(t) === 13 || Math.abs(t) === 21) {
          set(x, 8, z, B.barsA);
          set(x, 9, z, B.blueLamp);
        }
      }
    }
  };

  buildFortressFace('z', +1); // 南正面 (+Z)
  buildFortressFace('z', -1); // 北背面 (-Z)
  buildFortressFace('x', -1); // 西侧面 (-X)
  buildFortressFace('x', +1); // 东侧面 (+X)

  // 3) 正面（+Z）重型防爆闸门（重型防爆闸门 + 上方黄铜管网 + 正门引桥）
  const frontZ = CZ + HALF;
  // 挖通中央 5×5 宏伟门廊通道
  clearBox(CX - 2, Y_L1_FLOOR + 1, frontZ - 2, CX + 2, Y_L1_FLOOR + 5, frontZ + 2);
  // 门框铜石拱券与深铁闸门饰边（保留 3 格宽 × 4 格高畅通入口）
  for (let dx = -4; dx <= 4; dx++) {
    for (let y = Y_L1_FLOOR + 1; y <= 8; y++) {
      const adx = Math.abs(dx);
      if (adx >= 2 && adx <= 4 && y <= 7) {
        set(CX + dx, y, frontZ, adx === 2 ? B.ironInd : (adx === 3 ? B.cuCasing : B.dsPolished));
      }
      if (adx <= 3 && y === 7) set(CX + dx, y, frontZ, B.cuTile);
      if (adx <= 2 && y === 8) set(CX + dx, y, frontZ, B.warmCopper(CX + dx, y, frontZ));
    }
  }
  // 门洞两侧重型工业铁闸门扇（半开造型，既有重型防爆闸门气势又不卡玩家进出）
  for (let y = Y_L1_FLOOR + 1; y <= Y_L1_FLOOR + 4; y++) {
    set(CX - 2, y, frontZ, B.ironInd);
    set(CX + 2, y, frontZ, B.ironInd);
    set(CX - 2, y, frontZ - 1, B.tuPlate);
    set(CX + 2, y, frontZ - 1, B.tuPlate);
  }
  set(CX, 7, frontZ + 1, B.glowLamp); // 门楣暖灯
  // 门上方标志性横跨黄铜管道总成（对照参考图 2、3、4、5）
  for (let dx = -5; dx <= 5; dx++) {
    set(CX + dx, 9, frontZ + 1, Math.abs(dx) === 5 || dx === 0 ? B.brassBlock : B.pipe);
  }
  set(CX - 5, 8, frontZ + 1, B.brassBlock);
  set(CX + 5, 8, frontZ + 1, B.brassBlock);
  set(CX - 5, 7, frontZ + 1, B.pipe);
  set(CX + 5, 7, frontZ + 1, B.pipe);

  // 正门引桥（z = frontZ+1 .. frontZ+13，宽 9 格，金赭石木栈桥面 + 深板岩护栏 + 青蓝灯柱）
  for (let z = frontZ + 1; z <= frontZ + 13; z++) {
    const stepDown = z >= frontZ + 11 ? (z - (frontZ + 10)) : 0; // 末端两格缓坡接地
    const deckY = Math.max(0, Y_L1_FLOOR - stepDown);
    for (let dx = -4; dx <= 4; dx++) {
      const adx = Math.abs(dx);
      const x = CX + dx;
      // 桥墩基础
      for (let y = 0; y <= deckY; y++) {
        if (adx <= 2) {
          set(x, y, z, y === deckY ? (stepDown > 0 ? B.ochStair('north') : B.ochrum(x, y, z)) : B.dsBrick);
        } else if (adx === 3) {
          set(x, y, z, y === deckY ? B.brassCasing : B.dsPolished);
        } else if (z <= frontZ + 10) {
          set(x, y, z, B.dsBrick);
        }
      }
      // 桥侧铜/黄铜护栏与青蓝灯笼柱
      if (adx === 3 && z <= frontZ + 10) {
        const isPost = z === frontZ + 2 || z === frontZ + 6 || z === frontZ + 10;
        set(x, deckY + 1, z, isPost ? B.brassCasing : B.ochSlab('bottom'));
        if (isPost) {
          set(x, deckY + 2, z, z === frontZ + 6 ? B.cuSlab('bottom') : B.blueLamp);
          if (z !== frontZ + 6) set(x, deckY + 3, z, B.dsSlab('bottom'));
        }
      }
    }
  }

  // 4) 正面（+Z）左右双侧壁龛：清晰分离的双齿轮装饰 + 醒目水火对称引流槽 + 右前外伸黄铜立管
  for (const side of [-1, +1]) {
    const bayCx = CX + side * 17;
    // 上外侧精致小齿轮（带发光青蓝轴心，清晰独立不重叠！）
    const smCx = bayCx + side * 3;
    for (let dy = -1; dy <= 1; dy++) {
      for (let dx = -1; dx <= 1; dx++) {
        if (dx === 0 && dy === 0) set(smCx, 9, frontZ + 1, B.blueLamp);
        else set(smCx + dx, 9 + dy, frontZ + 1, (Math.abs(dx) + Math.abs(dy) === 1) ? B.brassBlock : B.ochBrick);
      }
    }
    set(smCx, 11, frontZ + 1, B.ochSlab('bottom'));
    set(smCx, 7, frontZ + 1, B.ochSlab('top'));

    // 下内侧经典壁挂齿轮（清晰 5×5 八角齿廓，不与小齿轮粘连）
    const lgCx = bayCx - side * 2;
    const lgCy = 5;
    for (let dy = -2; dy <= 2; dy++) {
      for (let dx = -2; dx <= 2; dx++) {
        const d = Math.hypot(dx, dy);
        if (d > 2.35) continue;
        if (dx === 0 && dy === 0) set(lgCx, lgCy, frontZ + 1, B.brassBlock);
        else if (d <= 1.2) set(lgCx + dx, lgCy + dy, frontZ + 1, B.brassCasing);
        else set(lgCx + dx, lgCy + dy, frontZ + 1, (Math.abs(dx) === 2 || Math.abs(dy) === 2) ? B.ochBrick : B.ochPolished);
      }
    }

    // 底部水火双色对称引流槽（离上层雅努斯场地 24 格，使用发光固体防止水星世界生成乱流！）
    // 左槽外火内水，右槽内水外火（与参考图 2、3、4、5 完美一致！）
    const fireDx = side === -1 ? bayCx - 3 : bayCx + 2;
    const iceDx = side === -1 ? bayCx : bayCx - 1;
    for (let y = 0; y <= 3; y++) {
      const zStep = y === 3 ? 1 : (y === 2 ? 2 : (y === 1 ? 3 : 4));
      const zOff = frontZ + zStep;
      for (let zf = frontZ + 1; zf <= zOff; zf++) {
        // 火焰熔岩槽（宽 2 格：硫晶 + 暖灯 + 玫瑰石英灯模拟流动熔岩）
        for (let ox = 0; ox <= 1; ox++) {
          set(fireDx + ox, y, zf, ((y + zf) & 1) === 0 ? B.sulfur : B.glowLamp);
        }
        // 极寒蓝水/液氧槽（宽 2 格：蓝宝石块 + 苍青砖 + 蓝灯）
        for (let ox = 0; ox <= 1; ox++) {
          set(iceDx + ox, y, zf, ((y + zf) & 1) === 0 ? B.sapphire : B.asurine);
        }
      }
      // 槽侧石质导水护墙
      set(Math.min(fireDx, iceDx) - 1, y, zOff, B.dsBrick);
      set(Math.max(fireDx, iceDx) + 2, y, zOff, B.dsBrick);
    }
  }
  // 右前标志性外伸折角黄铜大立管（参考图 2、3、4、5 前景右侧那根金色大管！）
  const pipeX = CX + 20;
  for (let z = frontZ + 1; z <= frontZ + 5; z++) set(pipeX, 9, z, z === frontZ + 5 ? B.brassBlock : B.pipe);
  for (let y = 0; y <= 8; y++) set(pipeX, y, frontZ + 5, y % 3 === 0 ? B.brassBlock : B.brassCasing);

  // 5) 东西两侧巨型室外立式水车（水力齿轮动力室）、蓝色水瀑与黄铜输液管网
  for (const side of [-1, +1]) {
    const wallX = CX + side * HALF;
    // 前侧（dz = +16）与后侧（dz = -16）各安装一台巨型立式木/铜水车！
    for (const wz of [CZ + 16, CZ - 16]) {
      // 水车轮体（YZ 平面，半径 4.5，厚 3 格，外凸于侧墙）
      for (let t = 1; t <= 3; t++) {
        const wx = wallX + side * t;
        const isRimSlice = t === 1 || t === 3;
        buildVoxelGear({
          cx: wx, cy: 5, cz: wz, plane: 'yz',
          radius: 4.3, teeth: 12, spokes: isRimSlice ? 4 : 0, thickness: 1,
          rimBlk: isRimSlice ? B.brassCasing : B.ochBrick,
          spokeBlk: B.ochPolished,
          hubBlk: B.brassBlock,
          axleBlk: B.shaft('x'),
        });
      }
      // 贯穿墙体的真实 Create 传动轴（将室外水车动力引入室内水力动力室）
      for (let t = -2; t <= 4; t++) set(wallX + side * t, 5, wz, B.shaft('x'));
      set(wallX + side * 4, 5, wz, B.brassBlock);
      // 倾泻在水车外缘的蓝色水流槽
      for (let y = 0; y <= 6; y++) {
        set(wallX + side * 2, y, wz + (wz > CZ ? 4 : -4), y % 2 === 0 ? B.sapphire : B.asurine);
        set(wallX + side * 2, y, wz + (wz > CZ ? 5 : -5), B.blueLamp);
      }
    }
    // 侧墙中上部巨型「中」字/曲折金色黄铜管网（对照参考图 3、4、5 侧墙管道）
    const px = wallX + side * 1;
    for (let y = 6; y <= 10; y++) set(px, y, CZ, y % 2 === 0 ? B.brassBlock : B.pipe);
    for (let dz = -4; dz <= 4; dz++) {
      set(px, 8, CZ + dz, Math.abs(dz) === 4 ? B.brassBlock : B.pipe);
      if (Math.abs(dz) === 4) {
        set(px, 7, CZ + dz, B.pipe);
        set(px, 9, CZ + dz, B.pipe);
      }
    }
    // 侧墙后方贴墙实心登顶金赭石阶梯（实心石墩接地，绝不悬空！）
    for (let step = 0; step <= 8; step++) {
      const sy = Y_L1_FLOOR + step;
      const sx = wallX + side * (9 - step);
      if (sx < 1 || sx >= SX - 1) continue;
      for (let dz = -1; dz <= 1; dz++) {
        set(sx, sy, CZ - 3 + dz, B.ochStair(side === 1 ? 'west' : 'east'));
        for (let fy = 0; fy < sy; fy++) {
          set(sx, fy, CZ - 3 + dz, fy === 0 ? B.dsPolished : B.dsBrick);
        }
      }
    }
  }

  // 6) 北背面（-Z）次要防爆侧门与壁挂齿轮对称装饰
  const backZ = CZ - HALF;
  clearBox(CX - 1, Y_L1_FLOOR + 1, backZ - 1, CX + 1, Y_L1_FLOOR + 4, backZ + 1);
  for (let dx = -2; dx <= 2; dx++) set(CX + dx, Y_L1_FLOOR + 5, backZ, B.cuTile);
  for (const side of [-1, +1]) {
    buildVoxelGear({
      cx: CX + side * 17, cy: 6, cz: backZ - 1, plane: 'xy',
      radius: 3.0, teeth: 8, spokes: 4, thickness: 1,
      rimBlk: B.ochBrick, spokeBlk: B.brassCasing, hubBlk: B.brassBlock, axleBlk: B.blueLamp,
    });
  }

  // 7) Layer 1 四角双联黄铜蒸汽排气烟囱（y=13..17，精准还原参考图 2、3、4、5 四角烟囱！）
  for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    const baseX = CX + sx * 23;
    const baseZ = CZ + sz * 23;
    for (const off of [0, -2 * sx]) {
      const cx = baseX + off;
      const cz = baseZ;
      set(cx, 13, cz, B.cuCasing);
      set(cx, 14, cz, B.brassBlock);
      set(cx, 15, cz, B.brassBlock);
      set(cx, 16, cz, B.vent);
      set(cx, 17, cz, B.whistle(sz > 0 ? 'south' : 'north', 'medium', false));
    }
  }

  // 8) Layer 1 封闭式室内庇护所要塞（中央机械柱厅 + 四角防空/水力动力室 + 北极星生态保障设备）
  // 先清空室内空间（保留墙体与地板/天花板）
  clearBox(CX - HALF + 2, Y_L1_FLOOR + 1, CZ - HALF + 2, CX + HALF - 2, Y_L1_CEIL - 2, CZ + HALF - 2);

  // 中央重型机械动力立柱（r <= 3，垂直传输动力到 Layer 2）
  for (let y = Y_L1_FLOOR + 1; y <= Y_L1_CEIL; y++) {
    for (let dz = -2; dz <= 2; dz++) {
      for (let dx = -2; dx <= 2; dx++) {
        if (Math.abs(dx) === 2 && Math.abs(dz) === 2) continue;
        if (dx === 0 && dz === 0) {
          set(CX, y, CZ, y % 3 === 0 ? B.gearbox('y') : B.shaft('y'));
        } else if (Math.abs(dx) + Math.abs(dz) === 1) {
          set(CX + dx, y, CZ + dz, y % 2 === 0 ? B.brassCasing : B.tuGrate);
        } else {
          set(CX + dx, y, CZ + dz, (y === Y_L1_FLOOR + 1 || y === Y_L1_CEIL - 2) ? B.cuTile : B.dsPillar('y'));
        }
      }
    }
  }

  // 四向室内防护隔墙（划分四个庇护机械室，均留 5 格宽 × 5 格高畅通拱门，玩家躲太阳风暴畅通无阻）
  for (let d = 5; d <= HALF - 2; d++) {
    const isArch = d >= 9 && d <= 14;
    for (let y = Y_L1_FLOOR + 1; y <= Y_L1_CEIL - 2; y++) {
      if (isArch && y <= Y_L1_FLOOR + 5) continue;
      // 东西隔墙与南北隔墙
      set(CX + d, y, CZ, y === Y_L1_FLOOR + 6 ? B.cuTile : B.dsBrick);
      set(CX - d, y, CZ, y === Y_L1_FLOOR + 6 ? B.cuTile : B.dsBrick);
      set(CX, y, CZ + d, y === Y_L1_FLOOR + 6 ? B.cuTile : B.dsBrick);
      set(CX, y, CZ - d, y === Y_L1_FLOOR + 6 ? B.cuTile : B.dsBrick);
    }
  }

  // 四个象限水力动力室 & 北极星庇护设施布置
  for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    const rx = CX + sx * 14;
    const rz = CZ + sz * 14;
    // 室内大型飞轮与齿轮机组
    set(rx, Y_L1_FLOOR + 1, rz, B.brassCasing);
    set(rx, Y_L1_FLOOR + 2, rz, B.flywheel('x'));
    set(rx + sx * 2, Y_L1_FLOOR + 2, rz, B.largeCog('x'));
    set(rx + sx * 3, Y_L1_FLOOR + 2, rz, B.gearbox('x'));
    set(rx, Y_L1_FLOOR + 2, rz + sz * 2, B.ironLargeCog('z'));
    // 铜制流体储罐塔（高 4 格）
    for (let dy = 1; dy <= 4; dy++) {
      set(rx + sx * 5, Y_L1_FLOOR + dy, rz + sz * 5, B.tank(dy === 4, dy === 1, 'window'));
    }
    // 水星庇护所生命维持科技（北极星氧气密封机、温控器、电脑机柜 + 本模组离心机/真空泵）
    const inDir = sz > 0 ? 'north' : 'south';
    set(rx - sx * 4, Y_L1_FLOOR + 1, rz + sz * 6, B.oxySealer(inDir));
    set(rx - sx * 2, Y_L1_FLOOR + 1, rz + sz * 6, B.tempReg(inDir));
    set(rx, Y_L1_FLOOR + 1, rz + sz * 6, B.computer(inDir));
    set(rx + sx * 2, Y_L1_FLOOR + 1, rz + sz * 6, sx > 0 ? B.centrifuge(inDir) : B.vacPump(inDir));
    set(rx + sx * 4, Y_L1_FLOOR + 1, rz + sz * 6, B.combEngine(inDir));
    // 室内顶部明亮照明（吊灯 + 嵌顶水星石灯）
    set(rx, Y_L1_CEIL - 2, rz, B.lantern(true));
    set(rx - sx * 5, Y_L1_CEIL - 2, rz - sz * 5, B.glowLamp);
    set(rx + sx * 5, Y_L1_CEIL - 2, rz - sz * 5, B.mercLamp);
  }
  // 十字主通道灯带
  for (let d = 6; d <= 22; d += 4) {
    set(CX + d, Y_L1_CEIL - 2, CZ + 3, B.glowLamp);
    set(CX - d, Y_L1_CEIL - 2, CZ - 3, B.glowLamp);
    set(CX + 3, Y_L1_CEIL - 2, CZ + d, B.glowLamp);
    set(CX - 3, Y_L1_CEIL - 2, CZ - d, B.glowLamp);
  }
}

/* ============================ §5 LAYER 2：中层机械动力核心与双面黄金浮雕 ============================ */

function buildLayer2EngineCore() {
  const R_DRUM = 23.0; // 中层柱廊半径

  // 1) 中央巨型机械动力立柱（y=13..25）
  for (let y = Y_L1_CEIL + 1; y <= Y_L2_TOP; y++) {
    for (let dz = -2; dz <= 2; dz++) {
      for (let dx = -2; dx <= 2; dx++) {
        const r = Math.hypot(dx, dz);
        if (r > 2.3) continue;
        if (dx === 0 && dz === 0) set(CX, y, CZ, B.shaft('y'));
        else if (r <= 1.2) set(CX + dx, y, CZ + dz, y % 3 === 0 ? B.brassBlock : B.brassCasing);
        else set(CX + dx, y, CZ + dz, y % 4 === 0 ? B.cuTile : B.dsPillar('y'));
      }
    }
  }

  // 2) 中层圆形重型深板岩/钨钢柱廊（12 根宏伟石柱，精准避开南北正中双面浮雕龛！）
  // 柱子角度：24°, 54°, 84°, 114°, 144°, 156°... 更佳：南北对称放置 12 根柱子
  const pillarDegs = [
    18, 45, 72, 108, 135, 162, // 南半圈 + 东西（+Z 方向为 90°？注意 atan2(dz, dx)：+X=0°, +Z=90°, -X=180°, -Z=270°）
    198, 225, 252, 288, 315, 342,
  ];
  for (const deg of pillarDegs) {
    const rad = (deg * Math.PI) / 180;
    const px = Math.round(CX + Math.cos(rad) * R_DRUM);
    const pz = Math.round(CZ + Math.sin(rad) * R_DRUM);
    for (let y = Y_L1_CEIL + 1; y <= Y_L2_TOP; y++) {
      for (let oz = -1; oz <= 1; oz++) {
        for (let ox = -1; ox <= 1; ox++) {
          const isCorner = Math.abs(ox) === 1 && Math.abs(oz) === 1;
          if (isCorner && y > Y_L1_CEIL + 2 && y < Y_L2_TOP - 1) continue; // 柱身十字收分，柱基与柱头宽厚！
          let blk;
          if (y === Y_L1_CEIL + 1 || y === Y_L2_TOP) blk = B.tuPlate;
          else if (y === Y_L1_CEIL + 2 || y === Y_L2_TOP - 1) blk = B.dsPolished;
          else blk = (ox === 0 && oz === 0) ? B.tuPillar('y') : B.dsPillar('y');
          set(px + ox, y, pz + oz, blk);
        }
      }
    }
  }

  // 3) 巨型联动机械动力齿轮组（透过中层柱廊一眼可见的震撼机械心脏！）
  // 3a) 中央巨型水平主齿轮（y=20..21，半径 9.2，直径 ~20 格，对照拆解图 Layer 2 顶心巨齿！）
  buildVoxelGear({
    cx: CX, cy: 20, cz: CZ, plane: 'xz',
    radius: 9.2, innerR: 5.0, teeth: 16, spokes: 8, thickness: 2,
    rimBlk: B.ochBrick, spokeBlk: B.brassCasing, hubBlk: B.brassBlock, axleBlk: B.shaft('y'),
  });
  // 3b) 四座巨型立式啮合主齿轮（前移至 cz=CZ±15，正立面透过柱廊一眼看到两座 11 格巨轮！）
  const vertGears = [
    { cx: CX - 10, cy: 19, cz: CZ + 15, plane: 'xy', r: 5.2, teeth: 12 },
    { cx: CX + 10, cy: 19, cz: CZ + 15, plane: 'xy', r: 5.2, teeth: 12 },
    { cx: CX - 10, cy: 19, cz: CZ - 15, plane: 'xy', r: 5.2, teeth: 12 },
    { cx: CX + 10, cy: 19, cz: CZ - 15, plane: 'xy', r: 5.2, teeth: 12 },
    // 东西两侧垂直副齿轮（从侧面仰视同样饱满！）
    { cx: CX - 15, cy: 19, cz: CZ, plane: 'yz', r: 5.0, teeth: 12 },
    { cx: CX + 15, cy: 19, cz: CZ, plane: 'yz', r: 5.0, teeth: 12 },
  ];
  for (const g of vertGears) {
    buildVoxelGear({
      cx: g.cx, cy: g.cy, cz: g.cz, plane: g.plane,
      radius: g.r, innerR: g.r * 0.52, teeth: g.teeth, spokes: 6, thickness: 2,
      rimBlk: B.ochBrick, spokeBlk: B.brassCasing, hubBlk: B.brassBlock, axleBlk: B.flywheel(g.plane === 'xy' ? 'z' : 'x'),
    });
    // 齿轮轴心暖光壁灯，点亮深邃的中层机械腔体
    set(g.cx, g.cy - 4, g.cz, B.glowLamp);
  }
  // 水平机械传动轴与铜质蒸汽管连接中心立柱与外圈齿轮
  for (let d = 3; d <= 13; d++) {
    set(CX + d, 19, CZ, d % 3 === 0 ? B.cog('x') : B.shaft('x'));
    set(CX - d, 19, CZ, d % 3 === 0 ? B.cog('x') : B.shaft('x'));
    set(CX, 19, CZ + d, d % 3 === 0 ? B.cog('z') : B.shaft('z'));
    set(CX, 19, CZ - d, d % 3 === 0 ? B.cog('z') : B.shaft('z'));
  }

  // 4) 双面黄金浮雕（南面 +Z：昼面太阳金颜；北面 -Z：夜面双生霜金颜）
  const buildJanusGoldenRelief = (signZ) => {
    const baseZ = CZ + signZ * 23;
    const isDay = signZ > 0;
    const goldHi = isDay ? B.brassBlock : B.tiPlate;
    const goldMid = isDay ? B.ochPolished : B.brassBlock;
    const goldLow = isDay ? B.ochBrick : B.calcite;
    const eyeGlow = isDay ? B.dsPolished : B.blueLamp;
    const trimAccent = isDay ? B.sulfur : B.sapphire;

    // 4a) 外围厚重暖铜神龛门框（宽 11 格，高 13 格：y=13..25）
    for (let y = Y_L1_CEIL + 1; y <= Y_L2_TOP; y++) {
      for (let dx = -5; dx <= 5; dx++) {
        const adx = Math.abs(dx);
        // 后背实心深板岩承托壁
        set(CX + dx, y, baseZ - signZ * 1, B.dsBrick);
        set(CX + dx, y, baseZ, adx >= 4 || y === Y_L1_CEIL + 1 || y === Y_L2_TOP ? B.warmCopper(CX + dx, y, baseZ) : B.dsPolished);
        // 左右暖铜壁柱与顶楣微凸
        if (adx === 5 || y === Y_L2_TOP) {
          set(CX + dx, y, baseZ + signZ * 1, B.warmCopper(CX + dx, y, baseZ + signZ));
        }
      }
    }

    // 4b) 立体 3D 雕刻双面人像浮雕（宽 9 格 dx=-4..+4，高 11 格 y=14..24，深度分层 +1..+2 格！）
    // 层位图（自上而下 row 0 = y=24 冠顶 .. row 10 = y=14 下巴）：
    // '.'=深色凹槽  'L'=浅浮雕(+1)  'M'=中浮雕(+1.5/+2)  'H'=高光主脊(+2)  'E'=深陷眼窝  'A'=点缀光纹
    const maskRows = [
      '..LHMHL..', // y=24 太阳王冠顶
      '.LMHHMML.', // y=23 冠额与眉冠
      '.LHHHHHL.', // y=22 威严浓眉弓（通宽横凸！）
      'LMHEMEHML', // y=21 深陷双目 + 高挺鼻梁起脊
      'LMMHHHMML', // y=20 高耸颧骨与鼻梁
      '.LMHHMML.', // y=19 鼻翼与面部主雕
      '.LLHHHLL.', // y=18 鼻尖与人中
      '..LEMEL..', // y=17 肃穆嘴部阴影线
      '..LMHML..', // y=16 下唇与胡须轮廓
      '...LHL...', // y=15 雕像下颌
      '...ALA...', // y=14 底座徽记
    ];
    for (let row = 0; row < maskRows.length; row++) {
      const y = 24 - row;
      const line = maskRows[row];
      for (let col = 0; col < line.length; col++) {
        const dx = col - 4;
        const ch = line[col];
        const x = CX + dx;
        if (ch === '.') continue;
        if (ch === 'E') {
          set(x, y, baseZ, eyeGlow);
          del(x, y, baseZ + signZ * 1);
          del(x, y, baseZ + signZ * 2);
        } else if (ch === 'L') {
          set(x, y, baseZ + signZ * 1, goldLow);
        } else if (ch === 'M') {
          set(x, y, baseZ + signZ * 1, goldMid);
        } else if (ch === 'H') {
          set(x, y, baseZ + signZ * 1, goldMid);
          set(x, y, baseZ + signZ * 2, goldHi);
        } else if (ch === 'A') {
          set(x, y, baseZ + signZ * 1, trimAccent);
        }
      }
    }
    // 脸颊两侧浮雕光环小颗粒与底座暖灯
    for (const dy of [15, 19, 23]) {
      set(CX - 4, dy, baseZ + signZ * 1, B.brassBlock);
      set(CX + 4, dy, baseZ + signZ * 1, B.brassBlock);
    }
    set(CX - 3, 13, baseZ + signZ * 1, B.glowLamp);
    set(CX + 3, 13, baseZ + signZ * 1, B.glowLamp);
  };

  buildJanusGoldenRelief(+1); // 南面 (+Z)：雅努斯昼面黄金浮雕
  buildJanusGoldenRelief(-1); // 北面 (-Z)：雅努斯夜面银金浮雕

  // 5) 连通升降梯与东西双弧形金赭石旋转阶梯（连通 L1 庇护所 ↔ L2 动力层 ↔ L3 竞技场！）
  // 5a) 4 座垂直工业升降梯井（NW/NE/SW/SE 位于半径 17 处，贯穿 y=3..28，配脚手架/黄铜梯/升降滑轮）
  const liftCoords = [
    { x: CX - 13, z: CZ - 13, ladFace: 'south' },
    { x: CX + 13, z: CZ - 13, ladFace: 'south' },
    { x: CX - 13, z: CZ + 13, ladFace: 'north' },
    { x: CX + 13, z: CZ + 13, ladFace: 'north' },
  ];
  for (const lf of liftCoords) {
    for (let y = Y_L1_FLOOR + 1; y <= Y_L3_FLOOR; y++) {
      // 3×3 轻质升降框架（留空 1×2 可直接攀爬与快速上下）
      for (let oz = -1; oz <= 1; oz++) {
        for (let ox = -1; ox <= 1; ox++) {
          const isCorner = Math.abs(ox) === 1 && Math.abs(oz) === 1;
          if (isCorner) {
            set(lf.x + ox, y, lf.z + oz, y % 4 === 0 ? B.cuCasing : B.scafA(false));
          } else {
            del(lf.x + ox, y, lf.z + oz);
          }
        }
      }
      // 垂直黄铜梯子贴背柱（玩家遇太阳风暴可直接跳下或快速攀爬）
      const backDz = lf.ladFace === 'south' ? -1 : 1;
      set(lf.x, y, lf.z + backDz, B.tuPlate);
      set(lf.x, y, lf.z, B.ladderB(lf.ladFace));
    }
    // 顶部电梯滑轮与脚手架井口
    set(lf.x, Y_L2_TOP, lf.z + (lf.ladFace === 'south' ? -1 : 1), B.elevPulley(lf.ladFace));
  }

  // 5b) 东西双侧外露式优雅弧形金赭石阶梯（对照参考图 2、3、4、5 中层左右可见的斜向金色楼梯！）
  // 沿着半径 r=19.5..21.5 从 y=13（L1 平台）盘旋上升至 y=27（L3 观赛环廊）
  for (const side of [-1, +1]) {
    const startDeg = side === -1 ? 130 : 50; // 从前侧下方起坡，向东西外侧优雅攀升
    const dir = side === -1 ? 1 : -1;        // 西侧逆时针升向正西/西北，东侧顺时针升向正东/东北
    const steps = 15;
    for (let i = 0; i <= steps; i++) {
      const y = Y_L1_CEIL + 1 + i;
      const deg = startDeg + dir * (i * 5.8);
      const rad = (deg * Math.PI) / 180;
      const stepFace = side === -1 ? 'north' : 'north';
      for (let dr = -1; dr <= 1; dr++) {
        const rr = 20.0 + dr;
        const sx = Math.round(CX + Math.cos(rad) * rr);
        const sz = Math.round(CZ + Math.sin(rad) * rr);
        set(sx, y, sz, dr === 0 ? B.ochPolished : B.ochBrick);
        set(sx, y - 1, sz, B.brassCasing);
        // 清空楼梯上方 3 格净空便于通行
        for (let cy = 1; cy <= 3; cy++) {
          if (y + cy <= Y_L2_TOP) del(sx, y + cy, sz);
        }
      }
    }
  }
}

/* ============================ §6 LAYER 3：上层露天赌命竞技场与雅努斯守护面具 ============================ */

function buildLayer3ArenaAndMasks() {
  const R_OUT = 26.6;      // 上层圆形斗兽场外缘半径（直径 ~55 格）
  const R_BLEACH_IN = 16.4;// 观赛看台内缘半径
  const R_ARENA = 15.2;    // 内圈决斗台平地半径（直径 31 格）

  // 1) 圆形悬挑斗兽场托盘底板（y=25 阶梯牛腿挑檐 + y=26 不可破坏双面神殿砖承重板 + y=27 地面）
  for (let dz = -28; dz <= 28; dz++) {
    for (let dx = -28; dx <= 28; dx++) {
      const r = Math.hypot(dx, dz);
      if (r > R_OUT + 0.4) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx); // +Z = +PI/2, +X = 0, -Z = -PI/2, -X = PI

      // y=25 悬挑牛腿托环（r=21.5..25.6）
      if (r >= 21.5 && r <= R_OUT - 0.8) {
        set(x, Y_L2_TOP, z, r > 24.4 ? B.dsPolished : B.dsBrick);
      }
      // y=26 全范围不可破坏双面神殿砖结构层（彻底防止雅努斯陨石把场地砸穿到下层！）
      if (r <= R_OUT) {
        set(x, Y_L3_SUB, z, r > R_OUT - 1.1 ? B.dsBrick : B.templeBrick);
      }
      // y=27 竞技场基准地面与外环走道
      if (r <= R_OUT) {
        if (r > R_OUT - 1.0) {
          set(x, Y_L3_FLOOR, z, B.dsPolished);
        } else {
          set(x, Y_L3_FLOOR, z, B.mercPolished);
        }
      }
    }
  }

  // 2) 中央「生死决斗台」（y=27，r <= 15.3）
  // 严格不含 TemperatureField 里的任何冰/岩浆/点燃钨加热板，保护雅努斯温度错配机制！
  for (let dz = -16; dz <= 16; dz++) {
    for (let dx = -16; dx <= 16; dx++) {
      const r = Math.hypot(dx, dz);
      if (r > R_ARENA + 0.3) continue;
      const x = CX + dx, z = CZ + dz;
      const adx = Math.abs(dx), adz = Math.abs(dz);
      let blk;

      // 2a) 外圈水星石决斗环（r = 10.6..15.3）+ 暖铜镶边
      if (r >= 14.2) {
        blk = B.warmCopper(x, Y_L3_FLOOR, z);
      } else if (adx <= 10 && adz <= 10) {
        // 2b) 核心方形黑白大棋盘（21×21，红铜镶边 + 2×2 黑白棋盘格，严格对照拆解图 1！）
        if (adx === 10 || adz === 10) {
          blk = ((adx + adz) & 1) === 0 ? B.cuTile : B.redIron;
        } else if (adx === 9 || adz === 9) {
          blk = B.dsPolished;
        } else {
          // 2×2 清晰黑白棋盘格（不可破坏神殿深砖 + 抛光方解石白砖）
          const cx2 = Math.floor((dx + 100) / 2);
          const cz2 = Math.floor((dz + 100) / 2);
          blk = ((cx2 + cz2) & 1) === 0 ? B.templeBrick : B.calcite;
        }
      } else {
        // 棋盘与围墙之间的平滑水星石过渡坪
        const h = hash2(x, z);
        blk = h < 0.72 ? B.mercPolished : (h < 0.90 ? B.mercBrick : B.cloudStone);
      }

      // 2c) 中央火焰仪式祭坛八角地台（r <= 4.6）
      if (r <= 4.8) {
        if (r >= 3.8) {
          blk = (adx <= 1 || adz <= 1) ? B.cuTile : B.dsBrick;
        } else if (r >= 2.2) {
          // 炽烈熔金装饰光环（硫晶 + 萤石灯 + 烈焰人燃烧室，非热源判定方块但烈焰视觉极强！）
          blk = ((dx + dz) & 1) === 0 ? B.sulfur : B.glowLamp;
        } else if (r >= 1.1) {
          blk = B.brassBlock;
        } else {
          blk = B.cuTile;
        }
      }
      set(x, Y_L3_FLOOR, z, blk);
    }
  }

  // 中央低矮八角仪式坛石栏（y=28，留出四向宽敞步入通道）+ 正中央 janus_altar！
  for (let dz = -5; dz <= 5; dz++) {
    for (let dx = -5; dx <= 5; dx++) {
      const r = Math.hypot(dx, dz);
      const adx = Math.abs(dx), adz = Math.abs(dz);
      if (r >= 4.0 && r <= 4.9 && adx > 1 && adz > 1) {
        set(CX + dx, Y_L3_ALTAR, CZ + dz, (adx === 3 && adz === 3) ? B.blazeFire : B.dsSlab('bottom'));
      }
    }
  }
  // 四个对角小烈焰火盆（装饰氛围，不挡中心祭坛召唤净空）
  for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    set(CX + sx * 3, Y_L3_ALTAR, CZ + sz * 3, B.blazeFire);
  }
  // ★ 核心召唤祭坛：northstar_planet_addon:janus_altar 坐落正中 (CX, 28, CZ)！
  set(CX, Y_L3_ALTAR, CZ, B.altar);

  // 3) 内圈决斗台围墙（r = 15.2..16.5, y = 28..30）与四向拱门
  for (let dz = -18; dz <= 18; dz++) {
    for (let dx = -18; dx <= 18; dx++) {
      const r = Math.hypot(dx, dz);
      if (r < R_ARENA + 0.1 || r > R_BLEACH_IN + 0.2) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx);
      const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;
      const isPillar = (deg % 30) < 4 || (deg % 30) > 26;
      // 南面 (+Z, deg≈90°) 对着前观景廊道，围墙降矮为精致护栏以便俯瞰全域！
      const isFrontOpen = dz > 0 && Math.abs(dx) < 11;
      if (isFrontOpen) {
        set(x, Y_L3_ALTAR, z, Math.abs(dx) <= 2 ? B.mercSlab('bottom') : B.cuSlab('bottom'));
        continue;
      }
      for (let y = Y_L3_ALTAR; y <= Y_L3_ALTAR + 2; y++) {
        if (isPillar) {
          set(x, y, z, y === Y_L3_ALTAR + 2 ? B.cuTile : B.dsPillar('y'));
        } else {
          set(x, y, z, y === Y_L3_ALTAR + 2 ? B.warmCopper(x, y, z) : B.templeBrick);
        }
      }
      if ((deg % 45) < 3.5 && r < R_ARENA + 1.0) {
        set(x, Y_L3_ALTAR + 1, z, B.mercLamp);
      }
    }
  }
  // 东、西、北三个内墙拱门（通往看台下方廊道与升降梯井！）
  for (const [axis, sign] of [['x', -1], ['x', +1], ['z', -1]]) {
    for (let t = -2; t <= 2; t++) {
      for (let dist = 14; dist <= 18; dist++) {
        const x = axis === 'z' ? CX + t : CX + sign * dist;
        const z = axis === 'z' ? CZ + sign * dist : CZ + t;
        const at = Math.abs(t);
        if (at <= 1) {
          for (let y = Y_L3_ALTAR; y <= Y_L3_ALTAR + 2; y++) del(x, y, z);
          set(x, Y_L3_ALTAR + 3, z, B.cuTile);
        } else if (dist === 16) {
          set(x, Y_L3_ALTAR + 1, z, B.glowLamp);
        }
      }
    }
  }

  // 4) 环绕式 6 层金赭石观赛看台（r = 16.5..24.6，绕西-北-东约 270°）+ 南侧前置黑白棋盘观景台 & VIP 绯红主台！
  for (let dz = -27; dz <= 27; dz++) {
    for (let dx = -27; dx <= 27; dx++) {
      const r = Math.hypot(dx, dz);
      if (r <= R_BLEACH_IN || r > R_OUT) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx); // +Z = +PI/2
      const frontAngle = Math.atan2(dx, dz); // 0 = 正南 +Z
      const isSouthDeck = dz > 0 && Math.abs(frontAngle) < 0.72; // 南侧约 ±41° 为开阔黑白棋盘观景廊与 VIP 主台！

      if (isSouthDeck) {
        // 对照参考图 4、5 前景标志性的黑白棋盘弧形观景台 + 正中绯红 VIP 主台（进入主程）！
        if (r <= R_OUT - 0.8) {
          if (Math.abs(dx) <= 5 && r >= 20.5) {
            // 绯红 VIP 主台（高 1 格，配金铜镶边）
            set(x, Y_L3_FLOOR, z, B.templeBrick);
            set(x, Y_L3_FLOOR + 1, z, (Math.abs(dx) === 5 || r < 21.5 || r > R_OUT - 1.8) ? B.cuTile : B.crimsite);
          } else {
            // 两侧醒目黑白棋盘格地坪！
            const cx2 = Math.floor((dx + 100) / 2);
            const cz2 = Math.floor((dz + 100) / 2);
            set(x, Y_L3_FLOOR, z, ((cx2 + cz2) & 1) === 0 ? B.dsPolished : B.calcite);
          }
        }
        // 外沿深铁/金属桁架护栏（y=28）
        if (r >= R_OUT - 1.0 && r <= R_OUT) {
          set(x, Y_L3_FLOOR, z, B.dsPolished);
          set(x, Y_L3_FLOOR + 1, z, Math.abs(dx) <= 5 ? B.cuSlab('bottom') : B.barsA);
        }
        continue;
      }

      // 其余 270°（西、北、东）：6 级攀升金赭石阶梯观赛看台（靠近南侧观景廊时平滑斜降过渡，消除生硬黑墙！）
      const absFront = Math.abs(frontAngle);
      const southBlend = (dz > 0 && absFront < 1.08) ? Math.max(0.25, (absFront - 0.72) / 0.36) : 1.0;

      if (r <= 24.4) {
        const rawTier = Math.min(6, Math.max(0, Math.floor((r - R_BLEACH_IN) * 0.82)));
        const tier = Math.round(rawTier * southBlend);
        const seatY = Y_L3_ALTAR + 1 + tier; // y = 29..35
        const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;
        const isAisle = (deg % 30) < 3.5 || (deg % 30) > 26.5;
        const outDir = outwardFacing(dx, dz);

        // 看台下方实心支撑（留出 y=28..30 在 r=16.5..19.5 的环形避险通道连通升降梯！）
        for (let y = Y_L3_FLOOR + 1; y < seatY; y++) {
          if (r < 19.8 && y <= Y_L3_FLOOR + 3) continue;
          set(x, y, z, y % 3 === 0 ? B.cuCasing : B.dsBrick);
        }
        // 看台座椅阶梯（面向圆心 -> Minecraft 楼梯背面朝外，所以 facing = outwardFacing(dx, dz)！）
        set(x, seatY, z, isAisle ? B.cuStair(outDir) : B.ochStair(outDir));
      } else {
        // 外圈顶层环廊（r = 24.4..26.6）+ 经典环状小柱廊（在南侧过渡区平滑降低，配暖铜腰线！）
        const wallTopY = Math.round(Y_L3_FLOOR + 1 + 7 * southBlend);
        for (let y = Y_L3_FLOOR + 1; y <= wallTopY; y++) {
          const isCopperTrim = y === wallTopY || y === Y_L3_FLOOR + 3;
          set(x, y, z, isCopperTrim ? B.warmCopper(x, y, z) : (r > 25.5 ? B.darkWall(x, y, z) : B.dsBrick));
        }
        set(x, wallTopY + 1, z, B.dsPolished);
        if (r >= 25.4 && southBlend >= 0.85) {
          const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;
          const isMiniCol = (deg % 10) < 3.4;
          if (isMiniCol) {
            set(x, wallTopY + 2, z, B.dsPillar('y'));
            set(x, wallTopY + 3, z, B.dsPillar('y'));
          } else {
            set(x, wallTopY + 2, z, B.barsA);
          }
          set(x, wallTopY + 4, z, B.dsPolished);
        } else if (r >= 25.4) {
          set(x, wallTopY + 2, z, B.barsA);
        }
      }
    }
  }
  // VIP 主台前沿双青蓝信标灯（对照参考图 2、4、5 前沿那两盏超亮青蓝方块灯！）
  set(CX - 5, Y_L3_FLOOR + 2, CZ + 25, B.seaLantern);
  set(CX + 5, Y_L3_FLOOR + 2, CZ + 25, B.seaLantern);
  set(CX - 5, Y_L3_FLOOR + 1, CZ + 25, B.cuTile);
  set(CX + 5, Y_L3_FLOOR + 1, CZ + 25, B.cuTile);

  // 5) 东西两侧巨型氧化青绿铜「雅努斯守护面具」（雅努斯守护面具，y=27..39，dx=±26..±31！）
  // 对照全部 5 张参考图：上冠为弧形暖橙铜，面容为立体雕刻氧化青绿铜，深陷眼窝与威严鼻梁极富雕塑感！
  const buildGuardianMask = (sideX) => {
    const baseX = CX + sideX * 26;
    const outFace = sideX > 0 ? 'east' : 'west';

    // 高度 y = 27..39（13 格高），南北宽度 dz = -5..+5（11 格宽），向外突出 1..4 格
    // 字符含义：'.'=空  'C'=暖铜冠顶  'c'=暖铜边沿  'O'=氧化铜浅(+2)  'M'=氧化铜中(+3)  'H'=氧化铜高凸鼻/眉(+4)  'E'=深青眼窝(+1)
    const rows = [
      '...CCCCC...', // y=39 暖铜头冠顶
      '..CCCCCCC..', // y=38 暖铜头冠
      '.cCCCCCCCc.', // y=37 暖铜头冠檐
      '.cCOOOOOCc.', // y=36 铜绿交界额饰
      '.OOMMMMMOO.', // y=35 宽阔额头
      '.OMHHHHHMO.', // y=34 浓重眉弓（高凸）
      '.OMEHMHEMO.', // y=33 深陷双目 + 高挺鼻梁
      '.OOMMHMOO..', // y=32 颧骨与鼻梁
      '..OMHHHMO..', // y=31 鼻翼与面部主雕
      '..OOMMMOO..', // y=30 嘴部轮廓
      '...OMHMO...', // y=29 下唇与髭须
      '...OOMOO...', // y=28 下颌
      '....OOO....', // y=27 垂颏
    ];

    for (let rIdx = 0; rIdx < rows.length; rIdx++) {
      const y = 39 - rIdx;
      const line = rows[rIdx];
      for (let col = 0; col < line.length; col++) {
        const dz = col - 5;
        const ch = line[col];
        if (ch === '.') continue;
        const z = CZ + dz;
        // 实心承托背板贴合斗兽场外墙
        set(baseX, y, z, ch === 'C' || ch === 'c' ? B.cuTile : B.oxTile);

        if (ch === 'C') {
          set(baseX + sideX * 1, y, z, B.warmCopper(baseX + sideX, y, z));
          set(baseX + sideX * 2, y, z, B.warmCopper(baseX + sideX * 2, y, z));
          if (Math.abs(dz) <= 2) set(baseX + sideX * 3, y, z, B.cuTile);
        } else if (ch === 'c') {
          set(baseX + sideX * 1, y, z, B.cuShingle);
          set(baseX + sideX * 2, y, z, B.cuSlab('top'));
        } else if (ch === 'E') {
          // 深陷青黑眼窝（配暗铜绿石 + 深板岩瞳孔，强烈明暗对比！）
          set(baseX + sideX * 1, y, z, B.veridium);
          set(baseX + sideX * 2, y, z, B.dsPolished);
          del(baseX + sideX * 3, y, z);
          del(baseX + sideX * 4, y, z);
        } else if (ch === 'O') {
          set(baseX + sideX * 1, y, z, B.oxCopper(baseX + sideX, y, z));
          set(baseX + sideX * 2, y, z, B.weaTile);
        } else if (ch === 'M') {
          set(baseX + sideX * 1, y, z, B.oxTile);
          set(baseX + sideX * 2, y, z, B.oxCopper(baseX + sideX * 2, y, z));
          set(baseX + sideX * 3, y, z, B.oxCopper(baseX + sideX * 3, y, z));
        } else if (ch === 'H') {
          set(baseX + sideX * 1, y, z, B.oxTile);
          set(baseX + sideX * 2, y, z, B.oxTile);
          set(baseX + sideX * 3, y, z, B.oxCopper(baseX + sideX * 3, y, z));
          set(baseX + sideX * 4, y, z, B.oxTile);
        }
      }
    }
    // 冠顶阶梯柔化剪影
    for (let dz = -2; dz <= 2; dz++) {
      set(baseX + sideX * 2, 40, CZ + dz, B.cuSlab('bottom'));
    }
    // 面具双耳旁暖铜装饰耳饰
    for (let y = 31; y <= 35; y++) {
      set(baseX + sideX * 1, y, CZ - 5, B.cuTile);
      set(baseX + sideX * 1, y, CZ + 5, B.cuTile);
    }
  };

  buildGuardianMask(-1); // 西侧 (-X) 雅努斯守护面具
  buildGuardianMask(+1); // 东侧 (+X) 雅努斯守护面具

  // 6) 确保 4 座垂直升降梯出口在 L3 清晰贯通并设安全护栏（不影响玩家上下）
  for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    const lx = CX + sx * 13;
    const lz = CZ + sz * 13;
    del(lx, Y_L3_SUB, lz);
    del(lx, Y_L3_FLOOR, lz);
    // 梯井口保留可攀爬黄铜梯子直达 y=27，井口周缘铺铜半砖防误坠
    set(lx, Y_L3_FLOOR, lz, B.ladderB(sz < 0 ? 'south' : 'north'));
    set(lx + sx, Y_L3_FLOOR, lz, B.cuTile);
    set(lx, Y_L3_FLOOR, lz + sz, B.cuTile);
  }
}

/* ============================ §7 LAYER 4：天穹机械齿轮组与高空桁架环 ============================ */

function buildLayer4SkyClockwork() {
  const R_RING = 25.8;

  // 1) 8 根高挑纤细金属桁架立柱（22.5° + k*45°，精准夹持南侧 VIP 台与东西守护面具！）
  const pillarCoords = [];
  for (let k = 0; k < 8; k++) {
    const deg = 22.5 + k * 45;
    const rad = (deg * Math.PI) / 180;
    const px = Math.round(CX + Math.cos(rad) * R_RING);
    const pz = Math.round(CZ + Math.sin(rad) * R_RING);
    pillarCoords.push({ px, pz, rad, deg });

    // 立柱从 y=27（斗兽场外缘）直冲至 y=53（顶环冠顶）
    for (let y = Y_L3_FLOOR + 1; y <= Y_L4_RING + 2; y++) {
      let blk;
      if (y === Y_L3_FLOOR + 1 || y === Y_L3_FLOOR + 2) blk = B.cuTile; // 暖铜底座
      else if (y === Y_L4_MID || y === Y_L4_MID + 1) blk = B.cuTile;    // 中环暖铜节点
      else if (y >= Y_L4_RING && y <= Y_L4_RING + 2) blk = B.warmCopper(px, y, pz); // 顶环标志性橙铜柱头！
      else blk = (y % 2 === 0) ? B.scafA(false) : B.tuGrate;            // 通透金属桁架柱身
      set(px, y, pz, blk);
    }
    // 柱头外侧立面加宽 1 格暖铜节点（强还原参考图 2、3、4、5 顶环那 8 根醒目橙铜立柱头！）
    const ox = Math.round(Math.cos(rad));
    const oz = Math.round(Math.sin(rad));
    for (let y = Y_L4_RING - 1; y <= Y_L4_RING + 2; y++) {
      set(px, y, pz, B.cuTile);
    }
    set(px, Y_L4_RING + 3, pz, B.cuSlab('bottom'));
    set(px - ox, Y_L4_RING + 1, pz - oz, B.girder);
  }

  // 2) 圆形天穹齿轮传动框架（顶环 y=50..52 + 次环 y=46，下方 y=38..45 全面通透，完美衬托高空齿轮与吊灯！）
  const Y_SUB_RING = 46;
  for (let dz = -28; dz <= 28; dz++) {
    for (let dx = -28; dx <= 28; dx++) {
      const r = Math.hypot(dx, dz);
      const x = CX + dx, z = CZ + dz;
      // 顶层双层工业金属大环（r = 25.0..26.4）
      if (r >= R_RING - 0.7 && r <= R_RING + 0.6) {
        if (r >= R_RING - 0.3 && r <= R_RING + 0.35) {
          set(x, Y_L4_RING - 1, z, B.girder);
          set(x, Y_L4_RING, z, ((dx + dz) & 1) === 0 ? B.tuGrate : B.scafA(false));
          set(x, Y_L4_RING + 1, z, B.dsSlab('bottom'));
        } else {
          set(x, Y_L4_RING, z, B.girder);
        }
      }
      // 纤细次环（y=46，位于齿轮层上缘，不遮挡全景视线）
      if (r >= R_RING - 0.35 && r <= R_RING + 0.35) {
        set(x, Y_SUB_RING, z, ((dx + dz) & 1) === 0 ? B.girder : B.barsA);
      }
    }
  }
  // 重新压实 8 根橙铜柱头节点不被环覆盖
  for (const p of pillarCoords) {
    for (let y = Y_L4_RING - 1; y <= Y_L4_RING + 2; y++) set(p.px, y, p.pz, B.cuTile);
    set(p.px, Y_SUB_RING, p.pz, B.cuTile);
    set(p.px, Y_SUB_RING + 1, p.pz, B.cuTile);
  }

  // 3) 十字交叉高空桁架主梁（东西轴 + 南北轴，y=50..51，保持纤细通透！）
  for (let d = -25; d <= 25; d++) {
    set(CX + d, Y_L4_RING, CZ, Math.abs(d) % 4 === 0 ? B.ironInd : B.girder);
    set(CX + d, Y_L4_RING - 1, CZ, B.barsA);
    set(CX, Y_L4_RING, CZ + d, Math.abs(d) % 4 === 0 ? B.ironInd : B.girder);
    set(CX, Y_L4_RING - 1, CZ + d, B.barsA);
  }
  // 中心高空主轴吊座（y=47..52）
  for (let y = 47; y <= Y_L4_RING + 1; y++) {
    set(CX, y, CZ, y >= Y_L4_RING ? B.cuTile : B.shaft('y'));
  }
  set(CX, 49, CZ, B.brassBlock);

  // 4) 天穹悬浮机械齿轮群（1 座 16 格巨型中央主齿轮 + 8 座高低错落卫星齿轮，完全复刻参考图 1~5 震撼穹顶！）
  // 4a) 中央巨型镂空水平主齿轮（y=48..49，r=7.4，直径 ~16 格）
  buildVoxelGear({
    cx: CX, cy: 48, cz: CZ, plane: 'xz',
    radius: 7.4, innerR: 0, teeth: 16, spokes: 8, thickness: 1,
    rimBlk: B.ochBrick, spokeBlk: B.brassCasing, hubBlk: B.brassBlock, axleBlk: B.shaft('y'),
  });
  buildVoxelGear({
    cx: CX, cy: 49, cz: CZ, plane: 'xz',
    radius: 7.4, innerR: 0, teeth: 16, spokes: 4, thickness: 1,
    rimBlk: B.cuTile, spokeBlk: B.brassBlock, hubBlk: B.cuCasing, axleBlk: B.shaft('y'),
  });

  // 4b) 8 座高低错落卫星水平齿轮（四象限大副齿轮 + 四正轴中小啮合齿轮）
  const skyGears = [
    { cx: CX - 13, cz: CZ + 9,  cy: 46, r: 4.1, teeth: 10, spokes: 4, rim: B.ochBrick },
    { cx: CX + 13, cz: CZ + 9,  cy: 47, r: 4.1, teeth: 10, spokes: 4, rim: B.cuTile },
    { cx: CX - 12, cz: CZ - 11, cy: 49, r: 4.8, teeth: 12, spokes: 6, rim: B.ochBrick },
    { cx: CX + 12, cz: CZ - 11, cy: 48, r: 4.8, teeth: 12, spokes: 6, rim: B.cuTile },
    { cx: CX - 17, cz: CZ - 1,  cy: 47, r: 3.2, teeth: 8,  spokes: 4, rim: B.brassBlock },
    { cx: CX + 17, cz: CZ - 1,  cy: 48, r: 3.2, teeth: 8,  spokes: 4, rim: B.brassBlock },
    { cx: CX,      cz: CZ - 13, cy: 46, r: 3.4, teeth: 8,  spokes: 4, rim: B.ochBrick },
    { cx: CX,      cz: CZ + 13, cy: 45, r: 3.0, teeth: 8,  spokes: 4, rim: B.ochBrick },
  ];

  for (const g of skyGears) {
    buildVoxelGear({
      cx: g.cx, cy: g.cy, cz: g.cz, plane: 'xz',
      radius: g.r, innerR: 0, teeth: g.teeth, spokes: g.spokes, thickness: 1,
      rimBlk: g.rim, spokeBlk: B.brassCasing, hubBlk: B.brassBlock, axleBlk: B.shaft('y'),
    });
    for (let y = g.cy + 1; y <= Y_L4_RING; y++) {
      set(g.cx, y, g.cz, y === Y_L4_RING ? B.cuCasing : B.shaft('y'));
    }
    if (Math.abs(g.cx - CX) <= Math.abs(g.cz - CZ)) {
      const step = g.cx < CX ? 1 : -1;
      for (let x = g.cx; x !== CX; x += step) set(x, Y_L4_RING, g.cz, B.girder);
    } else {
      const step = g.cz < CZ ? 1 : -1;
      for (let z = g.cz; z !== CZ; z += step) set(g.cx, Y_L4_RING, z, B.girder);
    }
  }

  // 5) 吊装链条与灯火（16 条纤细垂悬锁链 + 青蓝灯笼与暖金灯笼，严格对照参考图 1~5！）
  for (let i = 0; i < 16; i++) {
    const deg = i * 22.5 + 11.25;
    const rad = (deg * Math.PI) / 180;
    const dist = (i % 2 === 0) ? 24.6 : 16.5;
    const lx = Math.round(CX + Math.cos(rad) * dist);
    const lz = Math.round(CZ + Math.sin(rad) * dist);
    const topY = (i % 2 === 0) ? Y_SUB_RING : Y_L4_RING;
    const botY = (i % 2 === 0) ? 39 : 41 + (i % 3);

    if (i % 2 === 1) {
      set(lx, topY, lz, B.girder);
      const stepX = lx < CX ? 1 : -1;
      const stepZ = lz < CZ ? 1 : -1;
      if (Math.abs(lx - CX) < Math.abs(lz - CZ)) {
        for (let x = lx; x !== CX; x += stepX) { if (!has(x, topY, lz)) set(x, topY, lz, B.barsA); }
      } else {
        for (let z = lz; z !== CZ; z += stepZ) { if (!has(lx, topY, z)) set(lx, topY, z, B.barsA); }
      }
    }
    for (let y = topY - 1; y >= botY + 1; y--) {
      if (!has(lx, y, lz)) set(lx, y, lz, B.chain('y'));
    }
    set(lx, botY, lz, (i % 3 === 0) ? B.lantern(true) : B.blueLamp);
  }
}

/* ============================ §8 主构建与 NBT 导出 ============================ */

export function buildAll() {
  cells.clear();
  buildLayer1Fortress();
  buildLayer2EngineCore();
  buildLayer3ArenaAndMasks();
  buildLayer4SkyClockwork();

  // 最终安全校验：确保召唤祭坛精确坐落于 (CX, Y_L3_ALTAR, CZ) 且正上方 5 格净空
  set(CX, Y_L3_ALTAR, CZ, B.altar);
  for (let dy = 1; dy <= 5; dy++) {
    for (let dz = -1; dz <= 1; dz++) {
      for (let dx = -1; dx <= 1; dx++) del(CX + dx, Y_L3_ALTAR + dy, CZ + dz);
    }
  }

  const palette = [];
  const palMap = new Map();
  const indexed = new Map();
  for (const [k, st] of cells) {
    let idx = palMap.get(st);
    if (idx === undefined) {
      idx = palette.length;
      palette.push(st);
      palMap.set(st, idx);
    }
    indexed.set(k, idx);
  }
  return { size: [SX, SY, SZ], palette, cells: indexed };
}

function main() {
  const args = process.argv.slice(2);
  let outPath = 'src/main/resources/data/northstar_planet_addon/structure/mercury_janus_temple.nbt';
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--out' && args[i + 1]) outPath = args[++i];
  }

  const built = buildAll();
  const res = writeStructure(outPath, { ...built, dataVersion: DATA_VERSION });

  // 统计各模组方块占比，验证「尽量使用机械动力、北极星与本模组方块」
  const counts = { create: 0, northstar: 0, northstar_planet_addon: 0, minecraft: 0, other: 0 };
  for (const idx of built.cells.values()) {
    const ns = built.palette[idx].split(':')[0];
    if (counts[ns] !== undefined) counts[ns]++;
    else counts.other++;
  }
  const total = res.blocks;
  const pct = (n) => ((n * 100) / total).toFixed(1) + '%';
  console.log(`Generated ${outPath}: size=${SX}x${SY}x${SZ}, blocks=${total}, palette=${res.palette}`);
  console.log(
    `Namespace mix: create=${counts.create} (${pct(counts.create)}), ` +
    `northstar=${counts.northstar} (${pct(counts.northstar)}), ` +
    `addon=${counts.northstar_planet_addon} (${pct(counts.northstar_planet_addon)}), ` +
    `minecraft=${counts.minecraft} (${pct(counts.minecraft)})`
  );
  if (!built.palette.includes(`${N}janus_altar`)) {
    throw new Error('Missing northstar_planet_addon:janus_altar in palette!');
  }
}

const isDirect = process.argv[1] && path.resolve(process.argv[1]).endsWith('gen_janus.mjs');
if (isDirect) main();
