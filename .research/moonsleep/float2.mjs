import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const has = (x,y,z) => v.cells.has(`${x},${y},${z}`);
const dirs = [[1,0,0],[-1,0,0],[0,1,0],[0,-1,0],[0,0,1],[0,0,-1]];
let isolated = 0, samples = [];
for (const [k, s] of v.cells) {
  const [x, y, z] = k.split(",").map(Number);
  if (dirs.some(([dx,dy,dz]) => has(x+dx, y+dy, z+dz))) continue;
  isolated++;
  if (samples.length < 15) samples.push(`${x},${y},${z} ${v.palette[s].split("[")[0]}`);
}
console.log("孤立方块（六面皆空）:", isolated);
console.log(samples.join("\n"));
