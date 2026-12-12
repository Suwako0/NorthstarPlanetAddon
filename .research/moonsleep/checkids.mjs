import { loadStructure } from "../../tools/moonsleep/render.mjs";
import fs from "node:fs";
const v = loadStructure("./src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
const names = new Set(v.palette.map(s => s.split("[")[0]));
const list = fs.readFileSync("D:/work/mod/minecraft-pack-preset/skills/minecraft-architecture-generation/references/measured/block-ids-1.20.1.txt","utf8")
  .split(/\r?\n/).map(s=>s.trim()).filter(Boolean);
const known = new Set(list.map(s=>s.includes(":")?s:"minecraft:"+s));
const modBlocks = new Set(fs.readFileSync(".research/moonsleep/modblocks.txt","utf8").split(/\r?\n/).filter(Boolean));
const unknown = [...names].filter(n => !known.has(n) && !modBlocks.has(n));
console.log("palette entries:", v.palette.length, "unique names:", names.size);
console.log("size:", v.size);
console.log("unknown ids:", unknown.length ? unknown.join(", ") : "none");
