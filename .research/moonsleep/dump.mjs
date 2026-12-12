import { readNbtFile } from "D:/work/mod/minecraft-pack-preset/skills/minecraft-architecture-generation/scripts/gen/nbt.mjs";
const { root } = readNbtFile("D:/game/mod/NorthstarPlanetAddon/src/main/resources/data/northstar_planet_addon/structure/moon_sleep_temple.nbt");
console.log("keys", Object.keys(root));
console.log("size", root.size, "DataVersion", root.DataVersion ?? root.dataVersion);
console.log("palette n", root.palette.length);
console.log(root.palette.slice(0,30).map(p=>p.Name).join("\n"));
console.log("blocks n", root.blocks.length, "entities", root.entities?.length);
