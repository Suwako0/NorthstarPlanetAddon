import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const get = (x,y,z) => v.cells.get(`${x},${y},${z}`) !== undefined;
const HX0=14,HX1=38,HZ0=6,HZ1=18;
const dump = (label, cells) => {
  let out = label + "\n";
  for (let y = 12; y >= 4; y--) {
    out += `y${String(y).padStart(2)} `;
    for (const [x,z] of cells) out += get(x,y,z) ? "#" : ".";
    out += "\n";
  }
  return out;
};
// 南墙 x14..38 于 z=18；内皮 z=17
const south = [], southSkin = [];
for (let x = HX0; x <= HX1; x++) { south.push([x,18]); southSkin.push([x,17]); }
console.log(dump("南墙 z18 (x14..38)", south));
console.log(dump("南墙内皮 z17", southSkin));
const north = [], northSkin = [];
for (let x = HX0; x <= HX1; x++) { north.push([x,HZ0]); northSkin.push([x,HZ0+1]); }
console.log(dump("北墙 z6", north));
console.log(dump("北墙内皮 z7", northSkin));
const east = [], eastSkin = [];
for (let z = HZ0; z <= HZ1; z++) { east.push([HX1,z]); eastSkin.push([HX1-1,z]); }
console.log(dump("东墙 x38 (z6..18)", east));
console.log(dump("东墙内皮 x37", eastSkin));
const west = [], westSkin = [];
for (let z = HZ0; z <= HZ1; z++) { west.push([HX0,z]); westSkin.push([HX0+1,z]); }
console.log(dump("西墙 x14", west));
console.log(dump("西墙内皮 x15", westSkin));
