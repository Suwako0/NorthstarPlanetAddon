import fs from "node:fs";
const p = "tools/moonsleep/gen.mjs";
let s = fs.readFileSync(p, "utf8");
// 檐口封边 + 台基底皮改用月深岩（暗一档），走路面用抛光月岩（亮一档）
s = s.replaceAll("set(x, EAVE_Y, EZ1, B.slab('top')); set(x, EAVE_Y, EZ0, B.slab('top'));",
                 "set(x, EAVE_Y, EZ1, B.deepSlab('top')); set(x, EAVE_Y, EZ0, B.deepSlab('top'));");
s = s.replaceAll("set(EX0, EAVE_Y, z, B.slab('top')); set(EX1, EAVE_Y, z, B.slab('top'));",
                 "set(EX0, EAVE_Y, z, B.deepSlab('top')); set(EX1, EAVE_Y, z, B.deepSlab('top'));");
s = s.replaceAll("set(x, y0 - 1, rz1, B.slab('top')); set(x, y0 - 1, rz0, B.slab('top'));",
                 "set(x, y0 - 1, rz1, B.deepSlab('top')); set(x, y0 - 1, rz0, B.deepSlab('top'));");
s = s.replaceAll("set(rx0, y0 - 1, z, B.slab('top')); set(rx1, y0 - 1, z, B.slab('top'));",
                 "set(rx0, y0 - 1, z, B.deepSlab('top')); set(rx1, y0 - 1, z, B.deepSlab('top'));");
// 新增 deepSlab 词汇
s = s.replace("  deepStone: `${NS}moon_deep_stone`,",
              "  deepStone: `${NS}moon_deep_stone`,\n  deepSlab: (type = 'top') => `${NS}moon_deep_stone_slab[type=${type},waterlogged=false]`,");
fs.writeFileSync(p, s, "utf8");
console.log("patched");
