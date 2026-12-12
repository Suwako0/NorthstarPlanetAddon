import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const name = (x,y,z) => { const s = v.cells.get(`${x},${y},${z}`); return s===undefined ? null : v.palette[s].split("[")[0]; };
const legend = (n) => {
  if (!n) return ".";
  if (n.includes("wilter_log")) return "P";      // 柱/梁
  if (n.includes("wilter_planks")) return "p";   // 腰板/筋
  if (n.includes("moonlight_planks")) return "w"; // 月华板（地板/墙板）
  if (n.includes("glowstone_lamp")) return "G";  // 障子
  if (n.includes("glowstone_lantern")) return "L";
  if (n.includes("moon_stone_bricks")) return "b";
  if (n.includes("moon_stone_brick_slab")) return "s";
  if (n.includes("moon_stone_brick_stairs")) return "t";
  if (n.includes("moon_stone_brick_wall")) return "=";
  if (n.includes("chiseled")) return "C";
  if (n.includes("polished")) return "O";
  if (n.includes("moon_deep_stone")) return "D";
  if (n.includes("moon_stone")) return "M";
  if (n.includes("moon_sand")) return "~";
  if (n.includes("hot_spring")) return "~";
  return "#";
};
// 纵向剖面：z=10（殿内），x 10..44
for (let y = 14; y >= 0; y--) {
  let row = "";
  for (let x = 10; x <= 44; x++) row += legend(name(x, y, 10));
  console.log(`y${String(y).padStart(2)} ${row}`);
}
console.log("     x10                      x26                     x44");
