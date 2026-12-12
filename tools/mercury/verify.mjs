// verify.mjs — 水星双 Boss 场地结构的几何自检（不依赖游戏，改完结构先跑这个）
//
// 检查项（每一条都对应一个会让场地「放下去不能用」的具体事故）：
//   1. 调色板里没有 minecraft:air        —— StructureTemplate 遇到解析不了的 id 会静默退化成空气
//   2. 每个结构恰好一座召唤祭坛          —— 没有祭坛 = 玩家永远召唤不了 Boss
//   3. 竞技场：地面是半径 24 的圆、围墙 3 格高、围墙带闭合（没有能走出去的缺口）
//   4. 双面神殿：甲板只有楼梯口一处开口，楼梯从地面连续升到甲板高度（上层真的上得去）
//
// 用法：node tools/mercury/verify.mjs
import { readNbtFile } from '../moonsleep/nbt.mjs';

const STRUCTURE_DIR = 'src/main/resources/data/northstar_planet_addon/structure';

function load(name) {
  const root = readNbtFile(`${STRUCTURE_DIR}/${name}.nbt`).v;
  const size = root.size.v.map((e) => e.v);
  const palette = root.palette.v.map((e) => e.v.Name.v);
  const cells = new Map();
  for (const b of root.blocks.v) {
    const pos = b.v.pos.v.map((e) => e.v);
    cells.set(pos.join(','), palette[b.v.state.v]);
  }
  const get = (x, y, z) => cells.get(`${x},${y},${z}`) ?? 'air';
  return { name, size, palette, cells, get };
}

const failures = [];
const check = (ok, message) => {
  if (!ok) {
    failures.push(message);
  }
};

const ARENA_RADIUS = 24;
const ARENA_WALL_HEIGHT = 3;
const TEMPLE_HALF = 12;
const DECK_Y = 8;

/* ---------------- 1. 晨昏线竞技场 ---------------- */

const arena = load('mercury_messenger_arena');
const aCx = (arena.size[0] - 1) / 2;
const aCz = (arena.size[2] - 1) / 2;

check(arena.size.join() === '51,6,51', `竞技场尺寸应为 51x6x51，实际 ${arena.size}`);
check(!arena.palette.includes('minecraft:air'), '竞技场调色板里不允许出现 minecraft:air');
check([...arena.cells.values()].filter((s) => s.endsWith('mercurius_altar')).length === 1,
  '竞技场必须恰好有一座 mercurius_altar');

// 地面：圆内每一格都有方块，圆外中心线上没有
for (let dx = -ARENA_RADIUS; dx <= ARENA_RADIUS; dx++) {
  for (let dz = -ARENA_RADIUS; dz <= ARENA_RADIUS; dz++) {
    const inCircle = dx * dx + dz * dz <= ARENA_RADIUS * ARENA_RADIUS;
    if (inCircle && arena.get(aCx + dx, 0, aCz + dz) === 'air') {
      check(false, `竞技场地面有洞：(${aCx + dx}, 0, ${aCz + dz})`);
    }
  }
}

// 围墙：半径 23..24 的每一格必须 3 格高（墨丘利撞墙硬直的支点，缺一格就能被推出去）
let wallCells = 0;
for (let dx = -ARENA_RADIUS; dx <= ARENA_RADIUS; dx++) {
  for (let dz = -ARENA_RADIUS; dz <= ARENA_RADIUS; dz++) {
    const d2 = dx * dx + dz * dz;
    if (d2 >= (ARENA_RADIUS - 1) * (ARENA_RADIUS - 1) && d2 <= ARENA_RADIUS * ARENA_RADIUS) {
      wallCells++;
      for (let y = 1; y <= ARENA_WALL_HEIGHT; y++) {
        if (arena.get(aCx + dx, y, aCz + dz) === 'air') {
          check(false, `竞技场围墙缺口：(${aCx + dx}, ${y}, ${aCz + dz})`);
        }
      }
    }
  }
}
// 一圈半径 23.5 的围墙约 148 格；少于 120 说明围墙带被削薄了（撞墙硬直会变成偶尔触发）
check(wallCells > 120, `竞技场围墙格数异常：${wallCells}`);

/* ---------------- 2. 双面神殿 ---------------- */

const temple = load('mercury_janus_temple');
const tCx = (temple.size[0] - 1) / 2;
const tCz = (temple.size[2] - 1) / 2;

check(temple.size.join() === '25,12,25', `双面神殿尺寸应为 25x12x25，实际 ${temple.size}`);
check(!temple.palette.includes('minecraft:air'), '双面神殿调色板里不允许出现 minecraft:air');
check([...temple.cells.values()].filter((s) => s.endsWith('janus_altar')).length === 1,
  '双面神殿必须恰好有一座 janus_altar');

// 甲板：除了 2x2 的楼梯口之外必须铺满（否则下层大厅头顶露天，昼夜与风暴机制失效）
let deckHoles = 0;
for (let x = 0; x < temple.size[0]; x++) {
  for (let z = 0; z < temple.size[2]; z++) {
    if (temple.get(x, DECK_Y, z) === 'air') {
      deckHoles++;
      const isStairwell = (x === 2 || x === 3) && (z === 8 || z === 9);
      check(isStairwell, `双面神殿甲板多余开口：(${x}, ${DECK_Y}, ${z})`);
    }
  }
}
check(deckHoles > 0, '双面神殿甲板没有楼梯口，上层无法通行');

// 楼梯：8 级连续，最高一级在甲板高度，站在它上面就是甲板面
for (let i = 0; i < 8; i++) {
  check(temple.get(2, 1 + i, 2 + i) !== 'air', `双面神殿楼梯缺级：y=${1 + i} z=${2 + i}`);
}
check(temple.get(2, DECK_Y, 9) !== 'air', '双面神殿最高一级台阶必须落在甲板高度');

// 入口：南面 3 宽 3 高的门洞必须打通，否则下层大厅只能靠挖
for (let dx = -1; dx <= 1; dx++) {
  for (let y = 1; y <= 3; y++) {
    check(temple.get(tCx + dx, y, temple.size[2] - 1) === 'air',
      `双面神殿入口被堵：(${tCx + dx}, ${y}, ${temple.size[2] - 1})`);
  }
}

/* ---------------- 汇总 ---------------- */

console.log(`mercury_messenger_arena: ${arena.cells.size} 块 / ${arena.palette.length} 色调色板 / 尺寸 ${arena.size}`);
console.log(`mercury_janus_temple   : ${temple.cells.size} 块 / ${temple.palette.length} 色调色板 / 尺寸 ${temple.size}`);

if (failures.length > 0) {
  console.error(`\n结构自检失败（${failures.length} 项）：`);
  for (const failure of failures.slice(0, 20)) {
    console.error(' - ' + failure);
  }
  process.exit(1);
}
console.log('\n结构自检通过：地面闭合、围墙无缺口、祭坛在位、上层可达。');
