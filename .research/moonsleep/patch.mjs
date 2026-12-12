import fs from "node:fs";
let p = "tools/moonsleep/gen.mjs";
let s = fs.readFileSync(p, "utf8");
// 出桁：改成深色原木（原 stripped 太浅，檐口整条发黄）
s = s.replaceAll("beamX: `${M}stripped_dark_oak_log[axis=x]`", "beamX: `${M}dark_oak_log[axis=x]`");
s = s.replaceAll("beamZ: `${M}stripped_dark_oak_log[axis=z]`", "beamZ: `${M}dark_oak_log[axis=z]`");
// 檐口封边：改用深色橡木活板门，和深瓦屋面成一片
s = s.replaceAll("trapTop: (facing) => `${M}spruce_trapdoor", "trapTop: (facing) => `${M}dark_oak_trapdoor");
fs.writeFileSync(p, s, "utf8");
console.log("patched");
