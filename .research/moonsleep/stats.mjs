import { loadStructure } from "../../tools/moonsleep/render.mjs";
const v = loadStructure("./.research/moonsleep/t7.nbt");
const out = {};
for (const [k, s] of v.cells) {
  const name = v.palette[s].split("[")[0];
  out[name] = (out[name] ?? 0) + 1;
}
const top = Object.entries(out).sort((a,b)=>b[1]-a[1]);
console.log(top.map(([n,c])=>`${c}\t${n}`).join("\n"));
const lant = [];
for (const [k, s] of v.cells) if (v.palette[s].startsWith("minecraft:lantern")) lant.push(k);
console.log("lanterns:", lant.length, lant.join(" | "));
