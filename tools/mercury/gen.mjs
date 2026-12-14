// gen.mjs — 晨昏线竞技场（mercury_messenger_arena）机械动力风格圆形竞技场生成器（精修高还原版）
//
// 严格对照用户提供的三张参考图（高空 3/4 实景图、建筑结构拆解施工图、低角度前侧立面图）构建七大核心模块：
//   1) 核心竞技场底座与地坪（y=0..3）：圆形重型水星深岩基座 + 地下红石/机械动力传动室 + 平整素净水星石战斗地坪
//      （十字深色主轴带 + 四象限几何方框镶嵌 + 中央晨昏线圆盘与不可破坏 mercurius_altar 召唤祭坛）
//   2) 内圈 3 格不可破坏围墙与四向拱门（r=19..20.6, y=4..6）：以本模组不可破坏 messenger_arena_tile（暖铜切砖纹理）
//      为主体保障墨丘利撞墙硬直机制，配深板岩/钨钢壁柱与东西南北四向拱门（南门直通外观玩家入口）
//   3) 双层深板岩阶梯看台与中层铜阳台（r=20.6..29, y=6..15）：12 道暖铜放射状阶梯分隔深板岩看台扇区 + 中环暖铜壁龛灯带
//   4) 顶层环形冲刺跑道与氧化铜女墙冠顶（r=28.5..34, y=16..18）：360° 无遮挡环形跑道（正上方净空 ≥ 4 格）+ 标志性悬挑氧化铜垛口
//   5) 外墙竖向肋条机械骨架、正面通透柱廊与前置双角塔（r=30.5..34.5, y=0..26）：
//      深板岩/暖铜/氧化铜直通接地竖肋 + 模块化链条红石灯单元 + 南侧下层机械平台与暖铜脚手架走道
//      + 6 格高通透深板岩柱廊托起氧化铜悬挑天桥 + 前左/前右氧化铜角塔（右塔顶设多层暖铜蒸汽阀塔）
//   6) 东西双巨型工业侧塔、向内高空铜桁架吊臂与向外斜撑锚固脚（dx=±34, y=0..38）：
//      深板岩钨钢塔身 + 暖铜角柱腰线 + 青白发光竖窗 + 高耸氧化铜冠顶配暖铜脚手架格栅 + 双排气烟囱
//      + 向内悬挑铜桁架吊臂垂链 + 向外斜撑桁架落于暖光发光锚固基座
//   7) 后缘双巨型垂直机械齿轮、啮合副齿轮、配套小吊臂与北中枢尖塔（dz=-30, y=0..36）：
//      落地式后缘重型承重墩 + 15 格直径 12 齿暖铜外圈 + 镂空氧化铜辐条 + 黄铜飞轮轴心 + 前置啮合小齿轮 + 内侧双小吊臂垂链
//
// 材质策略：99%+ 采用 机械动力（Create）+ 机械动力：北极星（Northstar）+ 本附属模组（NorthstarPlanetAddon）方块，
// 仅吊链（minecraft:chain）与极少数高亮核心灯（minecraft:sea_lantern）使用原版方块。
//
// 尺寸：91 × 42 × 75（X: 0..90 东西，Y: 0..41 高度，Z: 0..74 南北；正立面与玩家入口朝南 +Z，巨型齿轮在北侧 -Z）
// 用法：
//   node tools/mercury/gen.mjs [--out path.nbt]
import fs from 'node:fs';
import path from 'node:path';
import { writeStructure } from '../moonsleep/nbt.mjs';

export const SX = 91;
export const SY = 42;
export const SZ = 75;
const DATA_VERSION = 3955; // Minecraft 1.21.1

export const CX = 45;
export const CZ = 37;

export const Y_BASE = 0;      // 底座接地层
export const Y_FLOOR = 3;     // 竞技场战斗地坪顶面（玩家站立于 y=4）
export const Y_PLAY = 4;      // 战斗平面（mercurius_altar 坐落于 CX, 4, CZ）
export const Y_RIM = 16;      // 顶层环形冲刺跑道地面（y=17..20 净空 4 格）

const R_ARENA = 19.0;         // 内圈战斗平地半径（直径 39 格）
const R_WALL_OUT = 20.6;      // 内圈 3 格不可破坏围墙外缘
const R_TRACK_IN = 29.0;      // 顶层环形冲刺跑道内缘
const R_TRACK_OUT = 33.2;     // 顶层环形冲刺跑道外缘 / 外墙半径

const M = 'minecraft:';
const C = 'create:';
const NS = 'northstar:';
const N = 'northstar_planet_addon:';

/* ============================ §1 体素容器与数学辅助 ============================ */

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

function hash3(x, y, z) {
  let h = (Math.round(x) * 374761393 + Math.round(y) * 668265263 + Math.round(z) * 2147483647) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}
function hash2(x, z) { return hash3(x, 23, z); }

function outwardFacing(dx, dz) {
  if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? 'east' : 'west';
  return dz >= 0 ? 'south' : 'north';
}

function isFrontColonnade(dx, dz) {
  if (dz <= 0) return false;
  const ang = Math.atan2(dx, dz); // 0 = 正南 +Z
  return Math.abs(ang) < 0.56; // 约 ±32° 范围
}

/* ============================ §2 材质调色板（Create + Northstar + Addon） ============================ */

const B = {
  // 1) 深色砖石与钨钢骨架
  darkWall: (x, y, z) => {
    const h = hash3(x, y, z);
    if (y % 4 === 0) return `${C}layered_deepslate`;
    if (h < 0.52) return `${C}cut_deepslate_bricks`;
    if (h < 0.76) return `${C}small_deepslate_bricks`;
    if (h < 0.90) return `${C}polished_cut_deepslate`;
    return `${NS}mercury_deep_stone`;
  },
  dsBrick: `${C}cut_deepslate_bricks`,
  dsSmall: `${C}small_deepslate_bricks`,
  dsPolished: `${C}polished_cut_deepslate`,
  dsLayered: `${C}layered_deepslate`,
  dsPillar: (axis = 'y') => `${C}deepslate_pillar[axis=${axis}]`,
  dsStair: (facing, half = 'bottom') => `${C}cut_deepslate_brick_stairs[facing=${facing},half=${half},shape=straight]`,
  dsSlab: (type = 'bottom') => `${C}cut_deepslate_brick_slab[type=${type}]`,

  // 2) Northstar 水星石材与钨钢金属（素净冷灰地坪，凸显几何纹样）
  mercFloor: (x, z, r) => {
    const ring = Math.round(r);
    if (ring === 13 || ring === 16) return `${NS}mercury_stone_bricks`;
    const h = hash2(x, z);
    if (h < 0.76) return `${NS}polished_mercury_stone`;
    if (h < 0.92) return `${NS}mercury_stone_bricks`;
    return `${N}cloud_stone`;
  },
  mercPolished: `${NS}polished_mercury_stone`,
  mercBrick: `${NS}mercury_stone_bricks`,
  mercChiseled: `${NS}chiseled_mercury_stone`,
  mercDeep: `${NS}mercury_deep_stone`,
  mercStair: (facing, half = 'bottom') => `${NS}mercury_stone_brick_stairs[facing=${facing},half=${half},shape=straight]`,
  mercLamp: `${NS}mercury_stone_lamp`,

  tuPlate: `${NS}tungsten_plating`,
  tuSheet: `${NS}tungsten_sheetmetal`,
  tuPillar: (axis = 'y') => `${NS}tungsten_pillar[axis=${axis}]`,
  tuGrate: `${NS}tungsten_grate`,
  tuStair: (facing, half = 'bottom') => `${NS}tungsten_plating_stairs[facing=${facing},half=${half},shape=straight]`,
  msPlate: `${NS}martian_steel_plating`,
  ironInd: `${C}industrial_iron_block`,
  railCasing: `${C}railway_casing`,

  // 3) 暖铜与本模组不可破坏晨昏线场地砖（切制暖铜质感）
  arenaTile: `${N}messenger_arena_tile`,
  altar: `${N}mercurius_altar`,
  warmCopper: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.54) return `${C}waxed_copper_tiles`;
    if (h < 0.86) return `${C}waxed_copper_shingles`;
    return `${C}waxed_exposed_copper_tiles`;
  },
  cuTile: `${C}waxed_copper_tiles`,
  cuShingle: `${C}waxed_copper_shingles`,
  exCuTile: `${C}waxed_exposed_copper_tiles`,
  cuStair: (facing, half = 'bottom') => `${C}waxed_copper_tile_stairs[facing=${facing},half=${half},shape=straight]`,
  cuSlab: (type = 'bottom') => `${C}waxed_copper_tile_slab[type=${type}]`,
  cuCasing: `${C}copper_casing`,
  brassCasing: `${C}brass_casing`,
  brassBlock: `${C}brass_block`,
  andesiteCasing: `${C}andesite_casing`,

  // 4) 氧化青绿铜（顶环垛口、双塔冠顶、前置角塔、大齿轮辐条）
  oxCopper: (x, y, z) => {
    const h = hash3(x, y, z);
    if (h < 0.46) return `${C}waxed_oxidized_copper_tiles`;
    if (h < 0.74) return `${C}waxed_oxidized_copper_shingles`;
    if (h < 0.90) return `${C}waxed_weathered_copper_tiles`;
    return `${C}waxed_weathered_copper_shingles`;
  },
  oxTile: `${C}waxed_oxidized_copper_tiles`,
  oxShingle: `${C}waxed_oxidized_copper_shingles`,
  weaTile: `${C}waxed_weathered_copper_tiles`,
  oxStair: (facing, half = 'bottom') => `${C}waxed_oxidized_copper_tile_stairs[facing=${facing},half=${half},shape=straight]`,
  oxSlab: (type = 'bottom') => `${C}waxed_oxidized_copper_tile_slab[type=${type}]`,

  // 5) 桁架、脚手架、栏杆、梯子、链条
  girder: `${C}metal_girder`,
  scafC: (bottom = false) => `${C}copper_scaffolding[bottom=${bottom}]`,
  scafB: (bottom = false) => `${C}brass_scaffolding[bottom=${bottom}]`,
  barsC: `${C}copper_bars`,
  barsB: `${C}brass_bars`,
  ladderC: (facing) => `${C}copper_ladder[facing=${facing},waterlogged=false]`,
  ironWin: `${C}ornate_iron_window`,
  chain: (axis = 'y') => `${M}chain[axis=${axis},waterlogged=false]`,

  // 6) Create 动能/蒸汽/流体/红石组件
  shaft: (axis = 'y') => `${C}shaft[axis=${axis}]`,
  cog: (axis = 'y') => `${C}cogwheel[axis=${axis}]`,
  largeCog: (axis = 'y') => `${C}large_cogwheel[axis=${axis}]`,
  ironLargeCog: (axis = 'y') => `${NS}iron_large_cogwheel[axis=${axis}]`,
  gearbox: (axis = 'y') => `${C}gearbox[axis=${axis}]`,
  flywheel: (axis = 'z') => `${C}flywheel[axis=${axis}]`,
  ropePulley: (axis = 'z') => `${C}rope_pulley[axis=${axis}]`,
  pipe: `${C}fluid_pipe`,
  tank: (top = false, bottom = false, shape = 'window') => `${C}fluid_tank[bottom=${bottom},shape=${shape},top=${top}]`,
  whistle: (facing = 'south', size = 'large', wall = false) => `${C}steam_whistle[facing=${facing},powered=false,size=${size},wall=${wall}]`,
  cuHandle: (facing = 'up') => `${C}copper_valve_handle[facing=${facing},waterlogged=false]`,
  redstoneLink: (facing = 'up', receiver = false) => `${C}redstone_link[facing=${facing},powered=false,receiver=${receiver}]`,
  roseLampOn: `${C}rose_quartz_lamp[activate=true,powered=true,powering=false]`,
  redNixie: (facing, face = 'floor') => `${C}red_nixie_tube[double_face=${face},facing=${facing},waterlogged=false]`,
  displayBoard: (facing) => `${C}display_board[down=false,facing=${facing},up=false,waterlogged=false]`,
  stressometer: (facing) => `${C}stressometer[axis_along_first=false,facing=${facing}]`,

  // 7) 照明与 Northstar / 本模组科技方块
  glowLamp: `${NS}glowstone_lamp`,
  warmLamp: `${NS}martian_steel_lamp`,
  blueLamp: `${NS}martian_steel_blue_lamp`,
  seaLantern: `${M}sea_lantern`,
  lantern: (hanging = false) => `${NS}glowstone_lantern[hanging=${hanging}]`,
  vent: `${NS}vent`,
  computer: (facing) => `${NS}computer_rack[facing=${facing}]`,
  tempReg: (facing) => `${NS}temperature_regulator[facing=${facing}]`,
  combEngine: (facing) => `${NS}combustion_engine[facing=${facing}]`,

  cloudStone: `${N}cloud_stone`,
  redIron: `${N}red_ironstone`,
  sulfur: `${N}sulfur_crystal_block`,
  heaterOn: `${N}tungsten_heater_plate[lit=true]`,
  vacPump: (facing) => `${N}vacuum_pump[facing=${facing},powered=false]`,
  vacSensor: (facing) => `${N}vacuum_sensor[facing=${facing},powered=false]`,
  centrifuge: (facing) => `${N}titanium_centrifuge[facing=${facing}]`,
};

/* ============================ §3 模块一：底座、地下红石机械室与竞技场地坪 ============================ */

function buildBaseAndFloor() {
  // 1) 圆形重型基座（y=0..3，半径 33.4，收进外墙竖肋之内使竖肋直通接地！）
  for (let dz = -34; dz <= 34; dz++) {
    for (let dx = -34; dx <= 34; dx++) {
      const r = Math.hypot(dx, dz);
      if (r > 33.4) continue;
      const x = CX + dx, z = CZ + dz;
      set(x, 0, z, r > 31.5 ? B.darkWall(x, 0, z) : B.mercDeep);
      if (r > 14.2) {
        set(x, 1, z, r > 31.5 ? B.darkWall(x, 1, z) : B.dsBrick);
        set(x, 2, z, r > 31.5 ? B.darkWall(x, 2, z) : B.dsPolished);
      }
      set(x, Y_FLOOR, z, B.dsPolished);
    }
  }

  // 2) 地下红石/机械动力传动室（y=1..2, r<=14）
  for (let dz = -14; dz <= 14; dz++) {
    for (let dx = -14; dx <= 14; dx++) {
      const r = Math.hypot(dx, dz);
      if (r > 14.2) continue;
      const x = CX + dx, z = CZ + dz;
      set(x, 0, z, ((dx + dz) & 1) === 0 ? B.tuPlate : B.dsPolished);
      if (r > 12.8) {
        set(x, 1, z, B.tuPlate);
        set(x, 2, z, B.dsBrick);
      } else {
        del(x, 1, z);
        del(x, 2, z);
      }
    }
  }
  set(CX, 1, CZ, B.brassBlock);
  set(CX, 2, CZ, B.gearbox('y'));
  for (let d = 1; d <= 11; d++) {
    set(CX + d, 1, CZ, d % 3 === 0 ? B.cog('x') : B.shaft('x'));
    set(CX - d, 1, CZ, d % 3 === 0 ? B.cog('x') : B.shaft('x'));
    set(CX, 1, CZ + d, d % 3 === 0 ? B.cog('z') : B.shaft('z'));
    set(CX, 1, CZ - d, d % 3 === 0 ? B.cog('z') : B.shaft('z'));
    if (d % 4 === 0) {
      set(CX + d, 2, CZ, B.pipe);
      set(CX - d, 2, CZ, B.pipe);
      set(CX, 2, CZ + d, B.pipe);
      set(CX, 2, CZ - d, B.pipe);
    }
  }
  for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    set(CX + sx * 5, 1, CZ + sz * 5, B.ironLargeCog('y'));
    set(CX + sx * 5, 2, CZ + sz * 5, B.redstoneLink('up', true));
    set(CX + sx * 8, 1, CZ + sz * 4, B.flywheel('x'));
    set(CX + sx * 4, 1, CZ + sz * 8, B.flywheel('z'));
    set(CX + sx * 8, 1, CZ + sz * 8, B.heaterOn);
    set(CX + sx * 8, 2, CZ + sz * 8, B.roseLampOn);
    set(CX + sx * 6, 2, CZ + sz * 2, B.glowLamp);
    set(CX + sx * 2, 2, CZ + sz * 6, B.glowLamp);
  }
  set(CX - 9, 1, CZ - 2, B.vacPump('east'));
  set(CX + 9, 1, CZ - 2, B.centrifuge('west'));
  set(CX - 9, 1, CZ + 2, B.computer('east'));
  set(CX + 9, 1, CZ + 2, B.tempReg('west'));

  // 3) 核心竞技场战斗地坪（y=3, r<=19.2）— 素净平滑水星石底 + 醒目深色十字 + 四象限方框 + 中央晨昏圆盘
  for (let dz = -20; dz <= 20; dz++) {
    for (let dx = -20; dx <= 20; dx++) {
      const r = Math.hypot(dx, dz);
      if (r > R_ARENA + 0.3) continue;
      const x = CX + dx, z = CZ + dz;
      const adx = Math.abs(dx), adz = Math.abs(dz);

      let blk = B.mercFloor(x, z, r);

      // 外圈暖铜不可破坏镶边环（r=17.4..19.2）
      if (r >= 17.4) {
        blk = r >= 18.2 ? B.arenaTile : (((dx + dz) & 1) === 0 ? B.exCuTile : B.arenaTile);
      }
      // 十字深色主轴带（沿 X 与 Z 轴，宽 3 格）
      else if (adx <= 1 || adz <= 1) {
        if (adx === 0 || adz === 0) {
          blk = ((adx + adz) % 4 === 0) ? B.arenaTile : B.dsPolished;
        } else {
          blk = B.dsBrick;
        }
      }
      // 四象限几何方框镶嵌（中心在 (±8, ±8)，5×5 框）
      else if (adx >= 6 && adx <= 10 && adz >= 6 && adz <= 10) {
        const edge = adx === 6 || adx === 10 || adz === 6 || adz === 10;
        const corner = (adx === 6 || adx === 10) && (adz === 6 || adz === 10);
        if (corner) blk = B.arenaTile;
        else if (edge) blk = B.dsBrick;
        else if (adx === 8 && adz === 8) blk = B.mercLamp;
        else blk = B.mercChiseled;
      }

      // 中央晨昏线圆盘（r <= 4.6）
      if (r <= 4.6) {
        if (r >= 3.6) {
          blk = (adx <= 1 || adz <= 1) ? B.arenaTile : B.dsBrick;
        } else if (r >= 2.2) {
          blk = (adx === adz) ? B.brassBlock : B.tuPlate;
        } else if (r >= 1.1) {
          blk = (adx === 0 || adz === 0) ? B.glowLamp : B.arenaTile;
        } else {
          blk = B.brassBlock;
        }
      }

      set(x, Y_FLOOR, z, blk);
    }
  }

  // 4) 中央晨昏线召唤祭坛（mercurius_altar）
  set(CX, Y_PLAY, CZ, B.altar);
}

/* ============================ §4 模块二：内圈 3 格不可破坏围墙与四向拱门 ============================ */

function buildInnerRetainingWall() {
  for (let dz = -22; dz <= 22; dz++) {
    for (let dx = -22; dx <= 22; dx++) {
      const r = Math.hypot(dx, dz);
      if (r < R_ARENA - 0.1 || r > R_WALL_OUT + 0.2) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx);
      const sectorDeg = ((ang * 180 / Math.PI) % 30 + 30) % 30;
      const isPillar = sectorDeg < 3.6 || sectorDeg > 26.4;

      for (let y = Y_PLAY; y <= Y_PLAY + 2; y++) {
        if (isPillar) {
          set(x, y, z, y === Y_PLAY + 2 ? B.arenaTile : B.tuPillar('y'));
        } else {
          set(x, y, z, B.arenaTile);
        }
      }
      set(x, Y_PLAY + 3, z, isPillar ? B.cuTile : B.dsPolished);
      const lampDeg = ((ang * 180 / Math.PI) % 60 + 60) % 60;
      if ((lampDeg < 3.0 || lampDeg > 57.0) && r < R_ARENA + 0.9) {
        set(x, Y_PLAY + 2, z, B.mercLamp);
      }
    }
  }

  const carvePortal = (axis, sign) => {
    for (let t = -2; t <= 2; t++) {
      for (let dist = 18; dist <= 23; dist++) {
        const x = axis === 'z' ? CX + t : CX + sign * dist;
        const z = axis === 'z' ? CZ + sign * dist : CZ + t;
        const at = Math.abs(t);
        if (at <= 1) {
          const hMax = at === 0 ? Y_PLAY + 3 : Y_PLAY + 2;
          for (let y = Y_PLAY; y <= hMax; y++) del(x, y, z);
          set(x, hMax + 1, z, B.arenaTile);
          set(x, Y_FLOOR, z, B.mercPolished);
        } else {
          for (let y = Y_PLAY; y <= Y_PLAY + 3; y++) {
            set(x, y, z, y === Y_PLAY + 3 ? B.cuTile : B.arenaTile);
          }
          if (dist === 19) set(x, Y_PLAY + 2, z, B.glowLamp);
        }
      }
    }
  };
  carvePortal('z', +1);
  carvePortal('z', -1);
  carvePortal('x', +1);
  carvePortal('x', -1);
}

/* ============================ §5 模块三：双层深板岩阶梯看台与中层铜阳台 ============================ */

function buildGrandstands() {
  for (let dz = -30; dz <= 30; dz++) {
    for (let dx = -30; dx <= 30; dx++) {
      const r = Math.hypot(dx, dz);
      if (r <= R_WALL_OUT || r > R_TRACK_IN + 0.4) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx);
      const sectorDeg = ((ang * 180 / Math.PI) % 30 + 30) % 30;
      const isAisle = sectorDeg < 3.6 || sectorDeg > 26.4;
      const outDir = outwardFacing(dx, dz);

      let seatY;
      let isBalcony = false;
      if (r < 24.4) {
        seatY = 7 + Math.min(3, Math.floor(r - 20.6));
      } else if (r < 25.8) {
        seatY = 11;
        isBalcony = true;
      } else {
        seatY = 12 + Math.min(3, Math.floor(r - 25.8));
      }

      for (let y = Y_FLOOR + 1; y < seatY; y++) {
        set(x, y, z, y % 3 === 0 ? B.tuPlate : B.dsBrick);
      }

      if (isBalcony) {
        set(x, seatY - 1, z, isAisle ? B.cuTile : B.arenaTile);
        set(x, seatY, z, isAisle ? B.cuStair(outDir) : B.cuTile);
        const midDeg = ((ang * 180 / Math.PI) % 15 + 15) % 15;
        if (!isAisle && (midDeg < 2.4 || midDeg > 12.6) && r < 25.2) {
          set(x, seatY - 1, z, B.mercLamp);
        }
        if (!isAisle && r < 25.0) {
          set(x, seatY + 1, z, B.barsC);
        }
      } else if (isAisle) {
        set(x, seatY, z, B.cuStair(outDir));
      } else {
        set(x, seatY, z, B.dsStair(outDir));
      }
    }
  }
}

/* ============================ §6 模块四：顶层环形冲刺跑道与氧化铜冠顶 ============================ */

function buildUpperSprintTrackAndCrown() {
  for (let dz = -35; dz <= 35; dz++) {
    for (let dx = -35; dx <= 35; dx++) {
      const r = Math.hypot(dx, dz);
      if (r < R_TRACK_IN - 0.5 || r > R_TRACK_OUT + 1.2) continue;
      const x = CX + dx, z = CZ + dz;
      const ang = Math.atan2(dz, dx);
      const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;
      const front = isFrontColonnade(dx, dz);

      // 1) 环形跑道路面（y=16），正面柱廊上方保持轻盈凌空的桥板厚度（仅 1 格厚，下方配间断牛腿齿！）
      if (r >= R_TRACK_IN && r <= R_TRACK_OUT + 0.2) {
        if (!front) {
          set(x, Y_RIM - 1, z, r > R_TRACK_OUT - 1.2 ? B.oxCopper(x, Y_RIM - 1, z) : B.tuPlate);
        } else {
          // 正面柱廊桥底仅在边缘设牛腿齿，使柱廊通透高度达 6 格（y=10..15）！
          del(x, Y_RIM - 1, z);
          if (r >= R_TRACK_OUT - 0.8 && Math.floor(deg / 6) % 2 === 0) {
            set(x, Y_RIM - 1, z, B.oxSlab('top'));
          }
        }

        let trackBlk;
        if (r > R_TRACK_OUT - 0.9) trackBlk = B.oxCopper(x, Y_RIM, z);
        else if (r < R_TRACK_IN + 0.9) trackBlk = B.oxCopper(x, Y_RIM, z);
        else if (Math.abs(r - 31.1) < 0.7) trackBlk = B.arenaTile;
        else trackBlk = ((x + z) & 1) === 0 ? B.exCuTile : B.mercPolished;
        set(x, Y_RIM, z, trackBlk);

        // 跑道正上方至少 5 格严格清空（满足「净空 4 格」铁律）
        for (let y = Y_RIM + 1; y <= Y_RIM + 5; y++) del(x, y, z);
      }

      // 2) 内圈俯瞰女墙（r=28.5..29.3, y=17）
      if (r >= R_TRACK_IN - 0.5 && r <= R_TRACK_IN + 0.4) {
        const crenel = Math.floor(deg / 6) % 2 === 0;
        set(x, Y_RIM, z, B.oxCopper(x, Y_RIM, z));
        set(x, Y_RIM + 1, z, crenel ? B.oxCopper(x, Y_RIM + 1, z) : B.oxSlab('bottom'));
      }

      // 3) 外圈悬挑氧化铜冠顶与轻盈垛口（r=32.5..34.1, y=16..18）
      if (r >= R_TRACK_OUT - 0.6 && r <= R_TRACK_OUT + 1.0) {
        const crenel = Math.floor(deg / 7.5) % 2 === 0;
        set(x, Y_RIM, z, B.oxCopper(x, Y_RIM, z));
        if (r >= R_TRACK_OUT - 0.1 && r <= R_TRACK_OUT + 0.7) {
          set(x, Y_RIM + 1, z, front ? (crenel ? B.oxSlab('bottom') : B.barsC) : (crenel ? B.oxCopper(x, Y_RIM + 1, z) : B.oxSlab('bottom')));
        }
      }
    }
  }
}

/* ============================ §7 模块五：外墙直通竖肋骨架、正面通透柱廊与前置双角塔 ============================ */

function buildExteriorWallAndFrontFacade() {
  // 1) 全周外墙直通接地竖向肋条（y=0..wallTop，消除截断黑环，完美还原参考图 1、3 的竖向机械棱柱群！）
  for (let dz = -35; dz <= 35; dz++) {
    for (let dx = -35; dx <= 35; dx++) {
      const r = Math.hypot(dx, dz);
      if (r < 29.8 || r > 34.2) continue;
      const x = CX + dx, z = CZ + dz;
      const front = isFrontColonnade(dx, dz);
      const ang = Math.atan2(dz, dx);
      const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;
      const ribIdx = Math.floor(deg / 5.5);
      const isRibOuter = (deg % 5.5) < 2.7;

      const wallTop = front ? 9 : (Y_RIM - 1);

      // 内层实体筒墙
      if (r <= 32.3) {
        for (let y = 0; y <= wallTop; y++) {
          set(x, y, z, B.darkWall(x, y, z));
        }
      }

      // 外层直通接地竖向交替肋条（从 y=0 一直通到 wallTop！）
      if (r > 32.0 && r <= (isRibOuter ? 33.9 : 32.9)) {
        const ribType = ribIdx % 6;
        for (let y = 0; y <= wallTop; y++) {
          let blk;
          if (ribType === 0 || ribType === 3) {
            blk = (y % 5 === 0) ? B.tuPlate : B.dsPillar('y');
          } else if (ribType === 1 || ribType === 4) {
            blk = (y >= wallTop - 1) ? B.cuTile : (y % 4 === 0 ? B.cuCasing : B.warmCopper(x, y, z));
          } else if (ribType === 2) {
            blk = (y >= wallTop - 4 || y <= 3) ? B.oxCopper(x, y, z) : B.dsPillar('y');
          } else {
            // 施工图左下角「模块化单元拆解 1:1」：铜块 + 深板岩柱 + 锁链 + 暖光灯
            if (y === 2) blk = B.glowLamp;
            else if (y === 3 || y === 4) blk = B.chain('y');
            else if (y === 5) blk = B.cuTile;
            else if (y === 6 || y === 7) blk = B.dsPillar('y');
            else blk = B.cuTile;
          }
          set(x, y, z, blk);
        }
      }
    }
  }

  // 2) 南侧正面下层机械平台（y=9..10）与 6 格高通透深板岩柱廊（y=10..15）
  for (let dz = 22; dz <= 35; dz++) {
    for (let dx = -22; dx <= 22; dx++) {
      if (!isFrontColonnade(dx, dz)) continue;
      const r = Math.hypot(dx, dz);
      if (r < 28.5 || r > 33.6) continue;
      const x = CX + dx, z = CZ + dz;
      // 彻底清空柱廊层 y=10..15，还原参考图 3 极具层次感的通透前廊！
      if (r > 29.2) {
        for (let y = 10; y <= 15; y++) del(x, y, z);
      }
      if (r >= 29.5 && r <= 33.4) {
        const isScafBand = r >= 29.8 && r <= 31.2;
        set(x, 9, z, isScafBand ? B.cuCasing : (((x + z) % 3 === 0) ? B.weaTile : B.dsPolished));
        // 醒目的橙色暖铜脚手架走道带（参考图 1、3 前景那条标志性的暖铜格栅！）
        if (r >= 29.6 && r <= 30.8) {
          set(x, 10, z, B.scafC(false));
        }
      }
    }
  }
  // 南侧平台上的红色机械细节与蒸汽管网（精准复刻参考图 1、3 前景中的红色机械装置！）
  for (const [dx, dz] of [[-5, 31], [-4, 31], [4, 31], [5, 31]]) {
    set(CX + dx, 10, CZ + dz, B.roseLampOn);
    set(CX + dx, 10, CZ + dz - 1, B.pipe);
  }
  set(CX - 2, 10, CZ + 31, B.redIron);
  set(CX - 1, 10, CZ + 31, B.redNixie('south', 'floor'));
  set(CX + 2, 10, CZ + 31, B.redIron);
  set(CX + 1, 10, CZ + 31, B.redNixie('south', 'floor'));
  set(CX, 10, CZ + 31, B.combEngine('south'));

  // 5 根纤细高挑的深板岩/钨钢柱廊立柱（y=10..15，直抵 y=16 氧化铜天桥底！）
  const pillarAngles = [-0.36, -0.18, 0.0, 0.18, 0.36];
  for (const a of pillarAngles) {
    const px = Math.round(CX + Math.sin(a) * 32.6);
    const pz = Math.round(CZ + Math.cos(a) * 32.6);
    for (let y = 10; y <= 15; y++) {
      set(px, y, pz, y === 10 || y === 15 ? B.tuPlate : B.dsPillar('y'));
    }
    set(px, 15, pz + 1, B.oxSlab('top'));
  }

  // 3) 前置双氧化铜角塔（西南角塔 + 东南高耸暖铜蒸汽机械塔）
  const buildFrontPylon = (side) => {
    const ang = side * 0.56;
    const px = Math.round(CX + Math.sin(ang) * 33.0);
    const pz = Math.round(CZ + Math.cos(ang) * 33.0);

    for (let y = 0; y <= 18; y++) {
      for (let oz = -1; oz <= 1; oz++) {
        for (let ox = -1; ox <= 1; ox++) {
          const isCorner = Math.abs(ox) === 1 && Math.abs(oz) === 1;
          set(px + ox, y, pz + oz, isCorner ? B.dsPillar('y') : B.oxCopper(px + ox, y, pz + oz));
        }
      }
      if (y === 8 || y === 15 || y === 18) {
        for (let ox = -1; ox <= 1; ox++) {
          set(px + ox, y, pz + 1, B.cuTile);
          set(px + ox, y, pz - 1, B.cuTile);
        }
      }
    }
    // 角柱外侧暖铜脚手架竖梯与暖金发光灯 + 旁侧青白灯窗（复刻参考图 3 前景冷暖光对比！）
    const sx = px + side;
    const sz = pz + 2;
    for (let y = 1; y <= 17; y++) {
      set(sx, y, sz, (y === 3 || y === 4) ? B.glowLamp : B.scafC(false));
    }
    set(sx, 0, sz, B.cuTile);
    // 旁侧深墙嵌青白竖光窗
    set(px + side * 2, 4, pz + 1, B.seaLantern);
    set(px + side * 2, 5, pz + 1, B.blueLamp);

    if (side === -1) {
      fill(px - 1, 19, pz - 1, px + 1, 20, pz + 1, (x, y, z) => (y === 20 ? B.cuTile : B.cuCasing));
      set(px, 21, pz, B.vent);
      set(px - 1, 21, pz, B.whistle('south', 'medium', false));
      set(px + 1, 20, pz + 1, B.glowLamp);
    } else {
      // 右前标志性多层暖铜蒸汽机械阀塔（y=19..26，高耸醒目！）
      fill(px - 1, 19, pz - 1, px + 1, 22, pz + 1, (x, y, z) =>
        (Math.abs(x - px) === 1 && Math.abs(z - pz) === 1) ? B.scafC(false) : B.warmCopper(x, y, z)
      );
      fill(px - 1, 23, pz - 1, px + 1, 24, pz + 1, B.cuCasing);
      set(px, 23, pz + 1, B.scafC(false));
      set(px - 1, 24, pz, B.tank(true, false, 'window'));
      set(px, 25, pz, B.cuTile);
      set(px, 26, pz, B.whistle('south', 'large', false));
      set(px + 1, 25, pz, B.vent);
      set(px, 21, pz + 2, B.pipe);
      set(px, 22, pz + 2, B.cuHandle('south'));
    }
  };
  buildFrontPylon(-1);
  buildFrontPylon(+1);

  // 4) 南侧「玩家入口」宏伟拱门通道（从最外墙 z=CZ+36 贯通至竞技场内圈 z=CZ+19）
  for (let z = CZ + 19; z <= CZ + 36; z++) {
    for (let dx = -2; dx <= 2; dx++) {
      const x = CX + dx;
      const adx = Math.abs(dx);
      let floorY = Y_FLOOR;
      if (z === CZ + 36) floorY = 0;
      else if (z === CZ + 35) floorY = 1;
      else if (z === CZ + 34) floorY = 2;

      if (adx <= 1) {
        for (let y = 0; y <= floorY; y++) set(x, y, z, y === floorY ? B.mercPolished : B.dsBrick);
        if (z >= CZ + 34 && z <= CZ + 35) set(x, floorY, z, B.mercStair('north'));
        const clearTop = adx === 0 ? floorY + 4 : floorY + 3;
        for (let y = floorY + 1; y <= clearTop; y++) del(x, y, z);
        if (z <= CZ + 34) {
          set(x, clearTop + 1, z, z === CZ + 34 ? B.oxTile : B.arenaTile);
        }
        if (adx === 0 && (z === CZ + 24 || z === CZ + 29 || z === CZ + 33)) {
          set(x, clearTop, z, B.lantern(true));
        }
      } else if (z <= CZ + 34) {
        for (let y = 0; y <= Y_FLOOR + 4; y++) {
          set(x, y, z, z === CZ + 34 ? B.cuTile : (y === Y_FLOOR + 2 ? B.arenaTile : B.dsBrick));
        }
      }
    }
  }
  // 东侧通往地下红石机械室的维修通道
  for (let step = 0; step < 3; step++) {
    const sx = CX + 2 + step;
    const sz = CZ + 22;
    for (let y = 1; y <= 3; y++) del(sx, y, sz);
    set(sx, 0, sz, B.tuPlate);
  }
  // 东/西/北门后方通往顶层环形跑道的内部直跑铜梯
  for (const [dxDir, dzDir] of [[0, -1], [1, 0], [-1, 0]]) {
    const lx = CX + dxDir * 24;
    const lz = CZ + dzDir * 24;
    const facing = dxDir === 1 ? 'west' : dxDir === -1 ? 'east' : 'south';
    for (let y = Y_PLAY; y <= Y_RIM; y++) {
      del(lx, y, lz);
      set(lx, y, lz, B.ladderC(facing));
      set(lx + dxDir, y, lz + dzDir, B.tuPlate);
    }
  }
}

/* ============================ §8 模块六：东西双巨型工业侧塔、向内吊臂与向外斜撑锚固脚 ============================ */

function buildSideTowersAndCranes() {
  for (const side of [-1, +1]) {
    const tx = CX + side * 34; // 西塔 x=11，东塔 x=79
    const tz = CZ + 2;
    const half = 4;            // 9×9 宏伟方形塔体，高至 y=33（巍峨挺拔！）
    const outFace = side === -1 ? 'west' : 'east';
    const inFace = side === -1 ? 'east' : 'west';

    // 1) 塔身主结构（y=0..33）
    for (let y = 0; y <= 33; y++) {
      for (let oz = -half; oz <= half; oz++) {
        for (let ox = -half; ox <= half; ox++) {
          const x = tx + ox, z = tz + oz;
          const aox = Math.abs(ox), aoz = Math.abs(oz);
          const onShell = aox === half || aoz === half;
          const isCorner = aox >= half - 1 && aoz >= half - 1;
          const isEdgeCenter = (aox === half && aoz <= 1) || (aoz === half && aox <= 1);

          if (!onShell) {
            if (y <= 3 || y === 15 || y === 24 || y === 31) {
              set(x, y, z, y === 31 ? B.oxTile : B.dsPolished);
            } else if (y === 32) {
              set(x, y, z, B.oxCopper(x, y, z));
            } else if (y === 33) {
              if (aox <= 2 && aoz <= 2) set(x, y, z, B.oxSlab('bottom'));
            } else if (y >= 16 && y <= 30) {
              del(x, y, z);
            } else {
              set(x, y, z, B.dsBrick);
            }
            continue;
          }

          // 顶部氧化青绿铜冠顶（y=25..33）配中央 3×5 暖铜脚手架格栅面板！
          if (y >= 25) {
            if (y === 33) {
              set(x, y, z, isCorner ? B.oxTile : B.oxSlab('bottom'));
            } else if (y === 32) {
              set(x, y, z, B.oxCopper(x, y, z));
            } else if (isEdgeCenter && y >= 26 && y <= 30) {
              set(x, y, z, B.scafC(false));
              const bx = x - Math.sign(ox) * (aox === half ? 1 : 0);
              const bz = z - Math.sign(oz) * (aoz === half ? 1 : 0);
              set(bx, y, bz, B.cuCasing);
            } else {
              set(x, y, z, B.oxCopper(x, y, z));
            }
          } else if (y === 24 || y === 16 || y === 10 || y === 3) {
            // 四道水平暖铜腰带
            set(x, y, z, isCorner ? B.cuTile : B.cuCasing);
          } else {
            if (isCorner) {
              set(x, y, z, (y % 2 === 0) ? B.cuTile : B.cuShingle);
            } else if (isEdgeCenter && y >= 18 && y <= 22) {
              // 标志性青白发光竖窗（居中发光，深色钨钢框）
              if (aox === 0 || aoz === 0) {
                set(x, y, z, (y >= 19 && y <= 21) ? B.seaLantern : B.blueLamp);
              } else {
                set(x, y, z, B.tuPlate);
              }
            } else if (isEdgeCenter && y >= 11 && y <= 15) {
              set(x, y, z, (aox === 0 || aoz === 0) ? B.ironWin : B.dsPillar('y'));
            } else {
              set(x, y, z, B.darkWall(x, y, z));
            }
          }
        }
      }
    }

    // 塔顶双排气烟囱（y=33..35）
    for (const czOff of [-2, 2]) {
      set(tx, 33, tz + czOff, B.tuPlate);
      set(tx, 34, tz + czOff, B.vent);
      set(tx + side, 34, tz + czOff, B.whistle(outFace, 'medium', false));
    }

    // 塔身与顶层环形冲刺跑道之间的贯通拱门 + 内部仪表控制室
    for (let y = 16; y <= 19; y++) {
      for (let oz = -1; oz <= 1; oz++) {
        del(tx - side * half, y, tz + oz);
        del(tx - side * (half - 1), y, tz + oz);
      }
    }
    set(tx, 16, tz - 2, B.computer('south'));
    set(tx, 16, tz + 2, B.vacSensor('north'));
    set(tx + side * 2, 16, tz, B.displayBoard(inFace));
    set(tx + side * 2, 17, tz, B.stressometer(inFace));
    set(tx, 23, tz, B.lantern(true));

    // 塔身外侧暖铜竖梯与外置蒸汽管道
    for (let y = 4; y <= 24; y++) {
      set(tx + side * (half + 1), y, tz - 2, y % 5 === 0 ? B.cuCasing : B.pipe);
      set(tx + side * (half + 1), y, tz + 2, B.scafC(false));
    }

    // 2) 向内悬挑高空铜桁架吊臂（y=34..36，从塔顶内侧向内跨出 12 格，配深板岩阶梯斜撑与垂链！）
    const craneZ = tz - 2;
    for (let step = 0; step <= 11; step++) {
      const x = tx - side * (half + step);
      set(x, 35, craneZ, step % 3 === 0 ? B.cuTile : B.scafC(false));
      set(x, 35, craneZ + 1, step % 3 === 0 ? B.girder : B.scafC(false));
      if (step <= 9 && step % 2 === 0) {
        set(x, 34, craneZ, B.girder);
      }
    }
    fill(tx - side * half, 33, craneZ - 1, tx - side * (half - 2), 35, craneZ + 2, B.cuCasing);
    set(tx - side * (half - 1), 36, craneZ, B.brassBlock);

    // 阶梯状深板岩/钨钢斜撑（y=26..34）
    for (let s = 0; s <= 7; s++) {
      const bx = tx - side * (half + 1 + s);
      const by = 26 + s;
      set(bx, by, craneZ, B.dsBrick);
      set(bx, by + 1, craneZ, B.tuStair(outFace, 'top'));
      if (s % 2 === 0) set(bx, by, craneZ + 1, B.girder);
    }

    // 吊臂末端滑轮与垂链（垂至 y=21，严格高于 y=16..20 环形跑道 4 格净空！）
    const tipX = tx - side * (half + 11);
    set(tipX, 34, craneZ, B.ropePulley('z'));
    set(tipX, 34, craneZ + 1, B.cuCasing);
    set(tipX - side, 35, craneZ, B.cuTile);
    for (let y = 23; y <= 33; y++) {
      set(tipX, y, craneZ, B.chain('y'));
    }
    set(tipX, 22, craneZ, B.brassCasing);
    set(tipX, 21, craneZ, B.lantern(true));

    // 3) 向外伸出的铜桁架斜撑脚与地面强发光锚固基座（参考图 1、3 画面最左与最右标志性发光铜桩！）
    const legX = tx + side * (half + 5); // 西侧 x=2，东侧 x=88
    const legZ = tz + 1;
    // 塔体中段向外水平横梁（y=17..18，两端略挑出增加力量感）
    for (let step = 1; step <= 6; step++) {
      const x = tx + side * (half + step);
      if (!inBounds(x, 18, legZ)) continue;
      set(x, 18, legZ, step === 5 ? B.cuTile : B.scafC(false));
      set(x, 17, legZ, step === 5 ? B.cuCasing : B.girder);
      if (step === 2 || step === 4) {
        set(x, 18, legZ - 1, B.barsC);
        set(x, 18, legZ + 1, B.barsC);
      }
    }
    // 竖直/微斜主铜支柱（y=3..17）
    for (let y = 3; y <= 17; y++) {
      set(legX, y, legZ, y % 4 === 0 ? B.cuTile : B.scafC(false));
      if (y === 16) set(legX - side, 16, legZ, B.cuStair(outFace, 'top'));
    }
    // 地面 5×5 高亮发光铜锚固基座（y=0..3，侧面可见耀眼暖光灯核！）
    for (let oz = -2; oz <= 2; oz++) {
      for (let ox = -2; ox <= 2; ox++) {
        const ax = legX + ox, az = legZ + oz;
        if (!inBounds(ax, 0, az)) continue;
        const aox = Math.abs(ox), aoz = Math.abs(oz);
        set(ax, 0, az, B.cuTile);
        if (aox <= 1 && aoz <= 1) {
          set(ax, 1, az, (aox === 0 && aoz === 0) ? B.sulfur : B.glowLamp);
          set(ax, 2, az, (aox === 0 && aoz === 0) ? B.cuTile : B.glowLamp);
          if (aox === 0 && aoz === 0) set(ax, 3, az, B.cuCasing);
        } else if (aox === 2 && aoz === 2) {
          set(ax, 1, az, B.cuTile);
          set(ax, 2, az, B.cuSlab('bottom'));
        } else {
          const f = aox === 2 ? (ox > 0 ? 'west' : 'east') : (oz > 0 ? 'north' : 'south');
          set(ax, 1, az, B.cuStair(f));
        }
      }
    }
  }
}

/* ============================ §9 模块七：后缘双巨型垂直齿轮、落地承重墩、副齿轮与小吊臂 ============================ */

function buildRearGiantGearsAndCranes() {
  for (const side of [-1, +1]) {
    const gx = CX + side * 15; // x=30, x=60
    const gy = 26;             // 齿轮圆心高度（底缘落于 y=19，顶齿高至 y=34！）
    const gz = CZ - 30;        // z=7

    // 1) 落地式重型承重墩（从 y=0 直抵齿轮底座 y=22，彻底消除悬空！）
    for (let y = 0; y <= 22; y++) {
      for (let ox = -5; ox <= 5; ox++) {
        const aox = Math.abs(ox);
        // 底部宽墩（y=0..16）融入圆墙，上部为双腿托架（aox=3..5）+ 中央主轴支柱（aox=0）
        if (y <= Y_RIM) {
          if (aox <= 5) {
            set(gx + ox, y, gz - 1, aox === 5 || aox === 0 ? B.cuTile : B.darkWall(gx + ox, y, gz - 1));
            set(gx + ox, y, gz - 2, aox === 4 ? B.oxCopper(gx + ox, y, gz - 2) : B.dsBrick);
          }
        } else {
          if (aox >= 3 && aox <= 5) {
            set(gx + ox, y, gz - 1, B.darkWall(gx + ox, y, gz - 1));
            set(gx + ox, y, gz - 2, B.dsBrick);
            if (aox === 4) set(gx + ox, y, gz, B.cuTile);
          }
        }
      }
    }
    // 后侧中央立柱托起主轴（y=0..gy+1）
    for (let y = 0; y <= gy + 1; y++) {
      set(gx, y, gz - 2, B.tuPlate);
      set(gx, y, gz - 3, y % 5 === 0 ? B.cuTile : B.dsPillar('y'));
    }

    // 2) 15 格直径巨型机械齿轮（12 颗暖铜外齿 + 暖铜轮缘 + 8 根氧化青绿铜镂空辐条 + 黄铜轴心）
    for (let dy = -8; dy <= 8; dy++) {
      for (let dx = -8; dx <= 8; dx++) {
        const r = Math.hypot(dx, dy);
        if (r > 7.6) continue;
        const ang = Math.atan2(dy, dx);
        const deg = ((ang * 180 / Math.PI) % 360 + 360) % 360;

        const toothMod = deg % 30;
        const isTooth = toothMod < 7.4 || toothMod > 22.6;
        const spokeMod = deg % 45;
        const isSpoke = spokeMod < 7.8 || spokeMod > 37.2;

        const x = gx + dx, y = gy + dy;

        if (r > 6.1 && r <= 7.5 && isTooth) {
          set(x, y, gz, B.warmCopper(x, y, gz));
          set(x, y, gz - 1, B.cuTile);
        } else if (r >= 4.7 && r <= 6.1) {
          set(x, y, gz, r < 5.2 ? B.cuCasing : B.warmCopper(x, y, gz));
          set(x, y, gz - 1, B.cuTile);
        } else if (r >= 1.7 && r < 4.7) {
          if (isSpoke) {
            set(x, y, gz, B.oxCopper(x, y, gz));
            set(x, y, gz - 1, B.weaTile);
          }
        } else if (r < 1.7) {
          set(x, y, gz, r < 0.8 ? B.brassBlock : B.cuCasing);
          set(x, y, gz - 1, B.tuPlate);
        }
      }
    }
    set(gx, gy, gz + 1, B.flywheel('z'));
    set(gx, gy, gz + 2, B.shaft('z'));
    set(gx, gy, gz - 2, B.ironLargeCog('z'));

    // 3) 前置啮合副小齿轮（对应施工图「核心机械齿轮」放大图）
    const sgx = gx - side * 7;
    const sgy = gy - 4;
    const sgz = gz + 1;
    for (let dy = -3; dy <= 3; dy++) {
      for (let dx = -3; dx <= 3; dx++) {
        const r = Math.hypot(dx, dy);
        if (r > 3.4) continue;
        const deg = ((Math.atan2(dy, dx) * 180 / Math.PI) % 360 + 360) % 360;
        const isTooth = (deg % 45) < 15 || (deg % 45) > 30;
        if (r <= 1.2) set(sgx + dx, sgy + dy, sgz, B.brassBlock);
        else if (r <= 2.3) set(sgx + dx, sgy + dy, sgz, B.cuTile);
        else if (isTooth) set(sgx + dx, sgy + dy, sgz, B.cuShingle);
      }
    }
    set(sgx, sgy, sgz + 1, B.largeCog('z'));
    set(sgx, sgy, sgz - 1, B.gearbox('z'));
    for (let y = Y_RIM; y < sgy; y++) {
      set(sgx, y, sgz - 1, B.dsPillar('y'));
    }

    // 4) 齿轮内侧配套悬臂小吊车（优雅拱起，配清晰垂链与发光吊重）
    const jx = gx - side * 8;
    const jzBase = gz + 1;
    for (let y = Y_RIM + 1; y <= 28; y++) {
      set(jx, y, jzBase, y % 3 === 0 ? B.cuTile : B.tuPillar('y'));
    }
    for (let s = 0; s <= 5; s++) {
      const cx = jx - side * Math.floor(s / 2);
      const cz = jzBase + s;
      set(cx, 29, cz, s % 2 === 0 ? B.cuTile : B.scafC(false));
      if (s === 1 || s === 2) set(cx, 28, cz, B.girder);
      if (s === 2) set(cx, 27, cz - 1, B.dsBrick);
    }
    const jTipX = jx - side * 2;
    const jTipZ = jzBase + 5;
    set(jTipX, 28, jTipZ, B.ropePulley('x'));
    for (let y = 23; y <= 27; y++) {
      set(jTipX, y, jTipZ, B.chain('y'));
    }
    set(jTipX, 22, jTipZ, B.cuCasing);
    set(jTipX, 21, jTipZ, B.lantern(true));
  }

  // 5) 北侧正中（12 点钟方向）排气信标小尖塔
  const nx = CX;
  const nz = CZ - 33;
  fill(nx - 1, Y_RIM + 1, nz - 1, nx + 1, Y_RIM + 3, nz + 1, (x, y, z) =>
    (x === nx && z === nz) ? B.glowLamp : B.warmCopper(x, y, z)
  );
  set(nx, Y_RIM + 4, nz, B.cuCasing);
  set(nx, Y_RIM + 5, nz, B.whistle('south', 'large', false));
  set(nx, Y_RIM + 6, nz, B.vent);
  set(nx - 1, Y_RIM + 4, nz, B.oxSlab('bottom'));
  set(nx + 1, Y_RIM + 4, nz, B.oxSlab('bottom'));
}

/* ============================ §10 竞技场照明与细部机械点缀 ============================ */

function addPerimeterDetails() {
  for (let deg = 0; deg < 360; deg += 30) {
    const rad = deg * Math.PI / 180;
    const dx = Math.sin(rad) * 33.4;
    const dz = Math.cos(rad) * 33.4;
    if (Math.abs(dx) > 27) continue;
    if (dz > 20 && Math.abs(dx) < 22) continue;
    if (dz < -24) continue;
    const x = Math.round(CX + dx);
    const z = Math.round(CZ + dz);
    set(x, Y_RIM + 1, z, B.cuTile);
    set(x, Y_RIM + 2, z, B.glowLamp);
    set(x, Y_RIM + 3, z, B.oxSlab('bottom'));
  }

  // 东西塔侧外露铜蒸汽管道与压力罐
  for (const side of [-1, +1]) {
    const px = CX + side * 29;
    const pz = CZ + 9;
    for (let y = 2; y <= 14; y++) {
      set(px, y, pz, y === 2 ? B.cuCasing : (y <= 6 ? B.tank(y === 6, y === 2, 'window') : B.pipe));
    }
    set(px, 15, pz, B.whistle('south', 'small', false));
  }

  // 最终安全校验：确保战斗内场（r<=18, y=4..10）完全洁净，仅中央保留 mercurius_altar
  for (let dz = -18; dz <= 18; dz++) {
    for (let dx = -18; dx <= 18; dx++) {
      if (Math.hypot(dx, dz) > 18.2) continue;
      for (let y = Y_PLAY; y <= Y_PLAY + 6; y++) {
        if (dx === 0 && dz === 0 && y === Y_PLAY) continue;
        del(CX + dx, y, CZ + dz);
      }
    }
  }
  set(CX, Y_PLAY, CZ, B.altar);
}

/* ============================ §11 主构建与导出 ============================ */

function buildAll() {
  buildBaseAndFloor();
  buildInnerRetainingWall();
  buildGrandstands();
  buildUpperSprintTrackAndCrown();
  buildExteriorWallAndFrontFacade();
  buildSideTowersAndCranes();
  buildRearGiantGearsAndCranes();
  addPerimeterDetails();
}

function main() {
  const args = process.argv.slice(2);
  let outPath = path.resolve('src/main/resources/data/northstar_planet_addon/structure/mercury_messenger_arena.nbt');
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--out' && args[i + 1]) outPath = path.resolve(args[++i]);
  }

  buildAll();

  const palette = [];
  const palMap = new Map();
  const indexedCells = new Map();
  const nsCount = { create: 0, northstar: 0, northstar_planet_addon: 0, minecraft: 0, other: 0 };
  const uniqueIds = new Set();
  for (const [k, state] of cells.entries()) {
    let idx = palMap.get(state);
    if (idx === undefined) {
      idx = palette.length;
      palette.push(state);
      palMap.set(state, idx);
    }
    indexedCells.set(k, idx);
    const name = state.split('[')[0];
    uniqueIds.add(name);
    const ns = name.split(':')[0];
    if (ns in nsCount) nsCount[ns]++;
    else nsCount.other++;
  }

  writeStructure(outPath, {
    size: [SX, SY, SZ],
    palette,
    cells: indexedCells,
    dataVersion: DATA_VERSION,
  });

  const total = indexedCells.size;
  const modPct = (((nsCount.create + nsCount.northstar + nsCount.northstar_planet_addon) / total) * 100).toFixed(2);
  console.log(`Wrote ${outPath}`);
  console.log(`Size: ${SX} x ${SY} x ${SZ} | Total blocks: ${total} | Unique block types: ${uniqueIds.size} | Palette states: ${palette.length}`);
  console.log(`Namespace breakdown:`, nsCount, `| Mod blocks: ${modPct}%`);
}

main();
