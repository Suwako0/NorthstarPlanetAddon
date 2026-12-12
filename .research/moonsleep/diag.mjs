import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const get = (x,y,z) => { const s = v.cells.get(`${x},${y},${z}`); return s===undefined ? null : v.palette[s].split("[")[0].replace("minecraft:",""); };
const HX0=14,HX1=38,HZ0=6,HZ1=18;
// 1) 四个墙平面 + 内侧皮：逐层数空格
const planes = [
  ["south z18", (i,y)=>get(i,y,18)],
  ["north z6 ", (i,y)=>get(i,y,6)],
  ["west  x14", (i,y)=>get(14,y,i)],
  ["east  x38", (i,y)=>get(38,y,i)],
  ["skin z17 ", (i,y)=>get(i,y,17)],
  ["skin z7  ", (i,y)=>get(i,y,7)],
  ["skin x15 ", (i,y)=>get(15,y,i)],
  ["skin x39 ", (i,y)=>get(39,y,i)],
];
console.log("=== 墙面/内皮 逐层空格数（y=4..13）===");
for (const [name, f] of planes) {
  let line = "";
  for (let y = 4; y <= 13; y++) {
    let holes = 0, tot = 0;
    for (let i = HZ0; i <= HZ1; i++) {
      if (name.includes("x14") || name.includes("x38") || name.includes("x15") || name.includes("x39")) {
        if (i > HZ1) break; tot++; if (f(i,y) === null) holes++;
      } else { tot++; if (f(i,y) === null) holes++; }
    }
    line += ` y${y}:${holes}/${tot}`;
  }
  console.log(name, line);
}
// 2) 屋面空腔：屋面范围内每列是否夹着空气
console.log("\n=== 屋面夹层空气（y14..24，列内自上而下连续实体之间）===");
let slots = [];
for (let x = 11; x <= 41; x++) for (let z = 3; z <= 21; z++) {
  let top = -1;
  for (let y = 24; y >= 14; y--) if (get(x,y,z)) { top = y; break; }
  if (top < 0) continue;
  for (let y = top - 1; y >= 14; y--) {
    if (!get(x,y,z)) {
      // 上面有实体、下面某处还有实体 => 夹层
      let below = false;
      for (let k = y - 1; k >= 13; k--) if (get(x,k,z)) { below = true; break; }
      if (below) { slots.push(`x${x} z${z} y${y}`); break; }
    }
  }
}
console.log(slots.length ? slots.slice(0,40).join(" | ") : "无夹层空气");
