import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
// 中线剖面：x=26，看 y14..19 每层 z 方向的填充情况
for (let y = 19; y >= 13; y--) {
  let row = "";
  for (let z = 0; z <= 24; z++) {
    const s = v.cells.get(`26,${y},${z}`);
    row += s === undefined ? "." : "#";
  }
  console.log("y" + String(y).padStart(2) + " z0..24  " + row);
}
