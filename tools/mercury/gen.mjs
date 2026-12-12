// gen.mjs — 水星双 Boss 场地结构生成器（WP-4.3）
//
// 产出两个结构方块 .nbt（供 worldgen/structure 的 jigsaw single_pool_element 引用）：
//
//   1) mercury_messenger_arena  晨昏线竞技场（墨丘利）
//      51×6×51 —— 半径 24 的圆形硬地面 + 3 格高不可破坏围墙 + 中央 mercurius_altar。
//      围墙是墨丘利「冲刺撞墙 → 硬直 + 破防」的支点，所以整圈都铺满、不留缺口。
//
//   2) mercury_janus_temple     双面神殿（雅努斯）
//      25×12×25 —— 下层封闭大厅（janus_altar 在正中）+ 上层露天甲板 + 3 格高女儿墙。
//      上层露天 = 受昼夜与太阳风暴影响（雅努斯的形态与破防都读世界时间）；
//      下层封闭 = 安全但拿不到窗口。楼梯把两层连起来（否则上层永远上不去）。
//
// 方块全部使用模组自己的「不可破坏场地砖」（messenger_arena_tile / janus_temple_brick），
// 外加北极星的水星石材与灯做点缀 —— 调色板里不允许出现 minecraft:air（StructureTemplate 遇到
// 解析不了的 id 会静默退化成空气，这是水星两个场地最可能的隐性事故，见 GameTest
// mercuryBossArenasStructureLoad）。
//
// 与 Java 侧的关系：MercuryArenaBuilder 仍然保留着同一套形状（给 /mercuryboss arena 指令做
// 现场调试用），这里是它在世界生成里的正式落地版本。改形状时两边要一起改。
//
// 用法：
//   node tools/mercury/gen.mjs [--dump]
import { writeStructure, S } from '../moonsleep/nbt.mjs';

const DATA_VERSION = 3955; // Minecraft 1.21.1
const OUT_DIR = 'src/main/resources/data/northstar_planet_addon/structure';

const M = 'minecraft:';
const NS = 'northstar:';
const N = 'northstar_planet_addon:';

const TILE = N + 'messenger_arena_tile';
const BRICK = N + 'janus_temple_brick';
const POLISHED = NS + 'polished_mercury_stone';
const LAMP = NS + 'mercury_stone_lamp';
const PILLAR = NS + 'tungsten_pillar';

/* ============================ 通用体素容器 ============================ */

class Voxels {
  constructor(size) {
    this.size = size;
    this.cells = new Map();
    this.blockEntities = new Map();
  }

  key(x, y, z) {
    return `${x},${y},${z}`;
  }

  inside(x, y, z) {
    return x >= 0 && y >= 0 && z >= 0
      && x < this.size[0] && y < this.size[1] && z < this.size[2];
  }

  set(x, y, z, state) {
    if (!this.inside(x, y, z)) {
      throw new Error(`out of bounds: [${x},${y},${z}] size=${this.size}`);
    }
    this.cells.set(this.key(x, y, z), state);
  }

  /** 只在「还没放过东西」时铺，用于让细节覆盖基础材质。 */
  setIfEmpty(x, y, z, state) {
    if (!this.inside(x, y, z)) {
      return;
    }
    if (!this.cells.has(this.key(x, y, z))) {
      this.cells.set(this.key(x, y, z), state);
    }
  }

  setBlockEntity(x, y, z, nbt) {
    this.blockEntities.set(this.key(x, y, z), nbt);
  }

  fill(x0, y0, z0, x1, y1, z1, state) {
    for (let x = x0; x <= x1; x++) {
      for (let y = y0; y <= y1; y++) {
        for (let z = z0; z <= z1; z++) {
          this.set(x, y, z, state);
        }
      }
    }
  }

  toStructure(path) {
    const palette = [...new Set(this.cells.values())];
    const index = new Map(palette.map((name, i) => [name, i]));
    const cells = new Map();
    for (const [key, state] of this.cells) {
      cells.set(key, index.get(state));
    }
    return writeStructure(path, {
      size: this.size,
      palette,
      cells,
      dataVersion: DATA_VERSION,
      blockEntities: this.blockEntities,
    });
  }
}

/* ============================ 1. 晨昏线竞技场 ============================ */

const ARENA_RADIUS = 24;
const ARENA_WALL_HEIGHT = 3;

function buildMessengerArena() {
  const half = ARENA_RADIUS + 1;              // 51 = 2 * 25 + 1，围墙上再留 1 圈余量
  const size = [half * 2 + 1, ARENA_WALL_HEIGHT + 3, half * 2 + 1];
  const v = new Voxels(size);
  const cx = half;
  const cz = half;
  const floorRadiusSq = ARENA_RADIUS * ARENA_RADIUS;
  const innerWallSq = (ARENA_RADIUS - 1) * (ARENA_RADIUS - 1);

  for (let dx = -ARENA_RADIUS; dx <= ARENA_RADIUS; dx++) {
    for (let dz = -ARENA_RADIUS; dz <= ARENA_RADIUS; dz++) {
      const distanceSq = dx * dx + dz * dz;
      if (distanceSq > floorRadiusSq) {
        continue;
      }
      const x = cx + dx;
      const z = cz + dz;
      // 地面（y = 0，站立面 y = 1）
      v.set(x, 0, z, TILE);
      // 外圈 3 格高围墙：这就是墨丘利冲刺撞硬直用的支点
      if (distanceSq >= innerWallSq) {
        for (let y = 1; y <= ARENA_WALL_HEIGHT; y++) {
          v.set(x, y, z, TILE);
        }
      }
    }
  }

  // 中央 5×5 抛光石台（视觉中心，与地面同高，不挡冲刺）
  for (let dx = -2; dx <= 2; dx++) {
    for (let dz = -2; dz <= 2; dz++) {
      v.set(cx + dx, 0, cz + dz, POLISHED);
    }
  }

  // 四个正方向的场地灯：嵌在围墙顶上（y = 4），给夜面 / 风暴天一点可读的边界光
  const wallTop = ARENA_WALL_HEIGHT + 1;
  for (const [dx, dz] of [[ARENA_RADIUS, 0], [-ARENA_RADIUS, 0], [0, ARENA_RADIUS], [0, -ARENA_RADIUS]]) {
    v.setIfEmpty(cx + dx, wallTop, cz + dz, LAMP);
  }
  // 四个正方向的围墙换成钨柱：围墙「有棱角」读起来才像竞技场，而不是一个碗。
  // 位置取半径 23（正好落在 23² ≤ d² ≤ 24² 的围墙带里），灯在它外一圈的墙顶上。
  for (const [dx, dz] of [[ARENA_RADIUS - 1, 0], [-(ARENA_RADIUS - 1), 0], [0, ARENA_RADIUS - 1], [0, -(ARENA_RADIUS - 1)]]) {
    for (let y = 1; y <= ARENA_WALL_HEIGHT; y++) {
      v.set(cx + dx, y, cz + dz, PILLAR);
    }
  }

  // 中央祭坛（召唤点 + 场地中心）
  v.set(cx, 1, cz, N + 'mercurius_altar');

  return v;
}

/* ============================ 2. 双面神殿 ============================ */

const TEMPLE_HALF = 12;          // 25 宽
const HALL_HEIGHT = 8;           // 下层墙高（y = 1..8）
const DECK_Y = HALL_HEIGHT;      // 甲板层：y = 8（站立面 y = 9）
const RAIL_HEIGHT = 3;           // 上层女儿墙：y = 9..11
const STAIR_STEP_COUNT = 8;      // 台阶数：把 y = 1 一路抬到 y = 8

function buildJanusTemple() {
  const wide = TEMPLE_HALF * 2 + 1;                     // 25
  const size = [wide, DECK_Y + RAIL_HEIGHT + 1, wide];  // y = 0..11 → 12
  const v = new Voxels(size);
  const cx = TEMPLE_HALF;
  const cz = TEMPLE_HALF;

  // 下层地面
  for (let x = 0; x < wide; x++) {
    for (let z = 0; z < wide; z++) {
      v.set(x, 0, z, BRICK);
    }
  }

  // 下层四面墙（y = 1..8）
  for (let y = 1; y <= HALL_HEIGHT; y++) {
    for (let x = 0; x < wide; x++) {
      for (let z = 0; z < wide; z++) {
        const edge = x === 0 || x === wide - 1 || z === 0 || z === wide - 1;
        if (edge) {
          v.set(x, y, z, BRICK);
        }
      }
    }
  }

  // 四角钨柱：双面神殿的「门框」
  for (const [x, z] of [[0, 0], [0, wide - 1], [wide - 1, 0], [wide - 1, wide - 1]]) {
    for (let y = 1; y <= HALL_HEIGHT; y++) {
      v.set(x, y, z, PILLAR);
    }
  }

  // 四面墙中段嵌灯（y = 5）：下层大厅是全封闭的，没有光源就是一片黑
  for (const [x, z] of [[cx, 0], [cx, wide - 1], [0, cz], [wide - 1, cz]]) {
    v.set(x, 5, z, LAMP);
  }

  // 南面（+z）入口：3 宽 3 高的门洞
  for (let dx = -1; dx <= 1; dx++) {
    for (let y = 1; y <= 3; y++) {
      v.cells.delete(v.key(cx + dx, y, wide - 1));
    }
  }

  // 上层甲板（y = 8）：除「楼梯口」外铺满
  // 楼梯口固定在 x = 2..3, z = 8..9 —— 楼梯正好从此处穿出甲板。
  const stairXs = [2, 3];
  const stairHoleZ = [8, 9];
  for (let x = 0; x < wide; x++) {
    for (let z = 0; z < wide; z++) {
      const inHole = stairXs.includes(x) && stairHoleZ.includes(z);
      if (!inHole) {
        v.set(x, DECK_Y, z, BRICK);
      }
    }
  }

  // 上层女儿墙（y = 9..11）：只围一圈 → 上面完全露天
  for (let y = DECK_Y + 1; y <= DECK_Y + RAIL_HEIGHT; y++) {
    for (let x = 0; x < wide; x++) {
      for (let z = 0; z < wide; z++) {
        const edge = x === 0 || x === wide - 1 || z === 0 || z === wide - 1;
        if (edge) {
          v.set(x, y, z, BRICK);
        }
      }
    }
  }

  // 内部楼梯：2 格宽，沿 +z 上行，i = 0..7 → (y = 1+i, z = 2+i)
  // 最高一级 y = 8 落在楼梯口里，站上去就是甲板高度（站立面 y = 9）。
  for (let i = 0; i < STAIR_STEP_COUNT; i++) {
    const y = 1 + i;
    const z = 2 + i;
    for (const x of stairXs) {
      // 只补无方块的位置：甲板层那一级不能把甲板挖开
      v.set(x, y, z, BRICK);
    }
  }

  // 中央祭坛 + 3×3 抛光石基座
  for (let dx = -1; dx <= 1; dx++) {
    for (let dz = -1; dz <= 1; dz++) {
      v.set(cx + dx, 0, cz + dz, POLISHED);
    }
  }
  v.set(cx, 1, cz, N + 'janus_altar');

  return v;
}

/* ============================ 主流程 ============================ */

const arena = buildMessengerArena();
const arenaStats = arena.toStructure(`${OUT_DIR}/mercury_messenger_arena.nbt`);

const temple = buildJanusTemple();
const templeStats = temple.toStructure(`${OUT_DIR}/mercury_janus_temple.nbt`);

console.log('mercury_messenger_arena:', arenaStats, 'size=', arena.size);
console.log('mercury_janus_temple  :', templeStats, 'size=', temple.size);

// 自检：祭坛必须在结构里（结构放下去没有祭坛 = 玩家永远召唤不了 Boss）
for (const [name, v] of [['arena', arena], ['temple', temple]]) {
  const altars = [...v.cells.values()].filter((s) => s.includes('_altar'));
  if (altars.length !== 1) {
    throw new Error(`${name}: 祭坛数量应为 1，实际 ${altars.length}`);
  }
  if ([...v.cells.values()].includes(M + 'air')) {
    throw new Error(`${name}: 调色板里不允许出现 minecraft:air`);
  }
}
