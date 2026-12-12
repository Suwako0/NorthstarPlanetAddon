import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const hist = new Map();
for (const [k, s] of v.cells) {
  const n = v.palette[s].split("[")[0];
  hist.set(n, (hist.get(n) ?? 0) + 1);
}
const total = v.cells.size;
const rows = [...hist].sort((a,b)=>b[1]-a[1]);
console.log("total", total, "kinds", rows.length);
let modBlocks = 0, modCount = 0;
for (const [n, c] of rows) {
  const isMod = n.startsWith("northstar");
  if (isMod) { modBlocks += c; modCount++; }
  console.log(`${String(c).padStart(6)}  ${(100*c/total).toFixed(1).padStart(5)}%  ${n}`);
}
console.log(`\n模组方块：${modCount} 种 / ${modBlocks} 块 = ${(100*modBlocks/total).toFixed(1)}%`);
