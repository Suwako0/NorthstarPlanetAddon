// fix_old_modid.mjs — WP-1.4 一次性迁移：修掉结构 .nbt 里残留的旧 modid。
//
// 做两件事：
//   1. palette 里所有以 `northstar_moon_addon:` 开头的方块 Name 换成 `northstar_planet_addon:`；
//   2. 把 `minecraft:air` 从 palette 里摘掉（同时删掉引用它的 blocks 条目并重映射下标）——
//      空气是结构方块格式的隐式默认值，留在调色板里会让「palette 中不允许出现 minecraft:air」
//      那条回归断言失效，而调色板里带 air 恰恰是「方块 id 拼错悄悄退化成空气」的表现。
//
// 用法：node tools/moonsleep/fix_old_modid.mjs <file.nbt> [<file2.nbt> ...]
import { readNbtFile, writeNbtFile, L } from './nbt.mjs';

const OLD_PREFIX = 'northstar_moon_addon:';
const NEW_PREFIX = 'northstar_planet_addon:';
const TAG_COMPOUND = 10;

for (const path of process.argv.slice(2)) {
  const root = readNbtFile(path);
  const palette = root.v.palette.v;
  const blocks = root.v.blocks.v;

  let renamed = 0;
  for (const entry of palette) {
    const name = entry.v.Name.v;
    if (name.startsWith(OLD_PREFIX)) {
      entry.v.Name.v = NEW_PREFIX + name.slice(OLD_PREFIX.length);
      renamed++;
    }
  }

  // 去掉 air：palette 里剩下的下标需要重映射
  const remap = new Map();
  const kept = [];
  palette.forEach((entry, oldIndex) => {
    if (entry.v.Name.v === 'minecraft:air') {
      remap.set(oldIndex, -1);
      return;
    }
    remap.set(oldIndex, kept.length);
    kept.push(entry);
  });
  const droppedBlocks = blocks.filter((b) => remap.get(b.v.state.v) === -1).length;
  const remapped = blocks.filter((b) => remap.get(b.v.state.v) !== -1);
  for (const b of remapped) {
    b.v.state.v = remap.get(b.v.state.v);
  }

  root.v.palette = L(kept);
  root.v.palette.elem = TAG_COMPOUND;
  root.v.blocks = L(remapped);
  root.v.blocks.elem = TAG_COMPOUND;

  writeNbtFile(path, root);
  console.log(`${path}: renamed=${renamed} palette ${palette.length} -> ${kept.length} ` +
    `blocks ${blocks.length} -> ${remapped.length} (dropped air=${droppedBlocks})`);
}
