import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const name = (x,y,z) => { const s = v.cells.get(`${x},${y},${z}`); return s===undefined?".":"#"; };
// 逐层“空腔”检查：屋面区间 y16..20 里，每一层在屋面轮廓内是否还有整段空气
for (let y = 16; y <= 21; y++) {
  let holes = 0, filled = 0;
  for (let x = 12; x <= 40; x++) for (let z = 4; z <= 20; z++) {
    if (name(x,y,z) === ".") holes++; else filled++;
  }
  console.log(`y${y}: filled=${filled} empty_in_roof_box=${holes}`);
}
// 北面 / 南面中线剖面各看一次
for (const x of [16, 26, 36]) {
  const rows = [];
  for (let y = 20; y >= 12; y--) {
    let r = "";
    for (let z = 0; z <= 24; z++) r += name(x, y, z);
    rows.push(`x${x} y${y} ${r}`);
  }
  console.log(rows.join("\n"));
}
