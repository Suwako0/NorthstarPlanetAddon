import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const has = (x,y,z) => v.cells.has(`${x},${y},${z}`);
// 悬空检查：所有非地面方块，正下方连续 6 格内必须有支撑
let floating = 0, samples = [];
for (const [k, s] of v.cells) {
  const [x, y, z] = k.split(",").map(Number);
  if (y <= 2) continue;                       // 地面/基座层不查
  let sup = false;
  for (let d = 1; d <= 8; d++) if (has(x, y - d, z)) { sup = true; break; }
  if (!sup) { floating++; if (samples.length < 12) samples.push(`${x},${y},${z} ${v.palette[s].split("[")[0]}`); }
}
console.log("无支撑方块:", floating);
console.log(samples.join("\n"));
