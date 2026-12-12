// 一次性巡检：统计结构 .nbt 中每个 palette 下标的使用次数。
// 用法：node tools/moonsleep/inspect_palette.mjs <file.nbt> [<file2.nbt> ...]
import { readNbtFile } from './nbt.mjs';

for (const path of process.argv.slice(2)) {
  const root = readNbtFile(path);
  const palette = root.v.palette?.v ?? [];
  const blocks = root.v.blocks?.v ?? [];
  const used = new Map();
  for (const b of blocks) {
    const s = b.v.state.v;
    used.set(s, (used.get(s) ?? 0) + 1);
  }
  console.log(`== ${path}`);
  console.log(`   palette=${palette.length} blocks=${blocks.length} size=${JSON.stringify(root.v.size?.v.map((e) => e.v))}`);
  palette.forEach((entry, i) => {
    console.log(`   [${i}] x${used.get(i) ?? 0}  ${entry.v.Name.v}` +
      (entry.v.Properties ? ' ' + JSON.stringify(Object.fromEntries(Object.entries(entry.v.Properties.v).map(([k, v]) => [k, v.v]))) : ''));
  });
}
