import fs from "node:fs";
const p = "tools/moonsleep/gen.mjs";
let s = fs.readFileSync(p, "utf8");
s = s.replaceAll("B.deepSlab('top')", "B.slab('top')");          // 撤回：moon_deep_stone_slab 不存在
s = s.replace("  deepSlab: (type = 'top') => `${NS}moon_deep_stone_slab[type=${type},waterlogged=false]`,\n", "");
fs.writeFileSync(p, s, "utf8");
console.log("reverted");
