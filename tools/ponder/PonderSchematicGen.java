import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/**
 * 生成「自动航线控制器」Ponder 场景用的结构文件（.nbt）。
 *
 * <p>Ponder 的结构格式就是原版 StructureTemplate：</p>
 * <pre>
 * { DataVersion: int, size: [x,y,z], palette: [{Name, Properties?}], blocks: [{pos, state}], entities: [] }
 * </pre>
 * <p>结构坐标从 (0,0,0) 起，y=0 那一层会被 {@code scene.showBasePlate()} 当作展示台。
 * 场景代码里的 {@code util.grid().at(x,y,z)} 就是这个结构的坐标。</p>
 *
 * <p>用法（仓库根目录）：</p>
 * <pre>
 *   javac -encoding UTF-8 -d tools/ponder/out tools/ponder/PonderSchematicGen.java
 *   java -cp tools/ponder/out PonderSchematicGen src/main/resources/assets/northstar_planet_addon/ponder
 * </pre>
 *
 * <p>三个场景的坐标必须与 {@code ShuttlePonderScenes} 里的常量保持一致；
 * 本文件末尾的 {@code main} 会把每张图的锚点打印出来，方便核对。</p>
 */
public final class PonderSchematicGen {

    // ---------------------------------------------------------------- 公共方块

    private static final String FLOOR_BORDER = "northstar:tungsten_plating";
    private static final String FLOOR_INNER = "create:industrial_iron_block";
    private static final String FLOOR_PAD = "northstar:titanium_plating";
    private static final String PLATE = "northstar:tungsten_plating";
    private static final String HULL = "northstar:titanium_plating";
    private static final String HULL_DARK = "northstar:tungsten_plating";
    private static final String GLASS = "create:framed_glass";
    private static final String LAMP = "northstar:glowstone_lamp";

    private static final String THRUSTER_BOTTOM = "northstar:rocket_thruster[top=true,bottom=false]";
    private static final String CONTROLS = "northstar:rocket_controls[facing=north]";
    private static final String AUTO_LANDER = "northstar:auto_lander";

    private static final String CONTROLLER = "northstar_planet_addon:shuttle_controller[facing=east]";
    private static final String PLATFORM = "northstar_planet_addon:rocket_loading_platform[facing=east]";
    private static final String DOCK = "northstar_planet_addon:refueling_dock[facing=north]";

    private static final String TANK_BOTTOM = "create:fluid_tank[shape=window,top=false,bottom=true]";
    private static final String TANK_TOP = "create:fluid_tank[shape=window,top=true,bottom=false]";
    private static final String PUMP = "create:mechanical_pump[facing=west]";
    private static final String PIPE_X = "create:fluid_pipe[east=true,west=true,up=false,down=false,north=false,south=false,waterlogged=false]";
    private static final String CHUTE = "create:chute[facing=down,shape=normal,waterlogged=false]";
    private static final String LEVER = "minecraft:lever[face=floor,facing=south,powered=false]";

    // ---------------------------------------------------------------- 工业机器

    private static final String ROOM_CORNER = "northstar:tungsten_plating";
    private static final String ROOM_GLASS = "minecraft:glass";
    private static final String ROOM_LAMP = "minecraft:redstone_lamp[lit=false]";
    private static final String SHAFT_X = "create:shaft[axis=x]";
    private static final String SHAFT_Z = "create:shaft[axis=z]";
    private static final String COGWHEEL_X = "create:cogwheel[axis=x]";
    private static final String COGWHEEL_Z = "create:cogwheel[axis=z]";
    private static final String MOON_STONE = "northstar:moon_stone";

    private static final String VACUUM_PUMP = "northstar_planet_addon:vacuum_pump[facing=west,powered=false]";
    private static final String VACUUM_SENSOR = "northstar_planet_addon:vacuum_sensor[facing=south,powered=false]";
    private static final String CENTRIFUGE = "northstar_planet_addon:titanium_centrifuge[facing=north]";
    private static final String PURE_MINER = "northstar_planet_addon:pure_miner[facing=north]";

    public static void main(String[] args) throws Exception {
        Path out = Paths.get(args.length > 0
                ? args[0]
                : "src/main/resources/assets/northstar_planet_addon/ponder");
        Files.createDirectories(out);

        Schematic intro = new Schematic(13, 8, 13);
        buildIntro(intro);
        write(intro, out.resolve("shuttle_intro.nbt"));

        Schematic refuel = new Schematic(11, 8, 11);
        buildRefuel(refuel);
        write(refuel, out.resolve("shuttle_refuel.nbt"));
        // 加注接口自己的 Ponder 场景与控制器「加注」场景共用同一张布局图。
        write(refuel, out.resolve("shuttle_dock.nbt"));

        Schematic loading = new Schematic(11, 8, 11);
        buildLoading(loading);
        write(loading, out.resolve("shuttle_loading.nbt"));
        // 装卸平台自己的 Ponder 场景与控制器「装卸」场景共用同一张布局图。
        write(loading, out.resolve("shuttle_platform.nbt"));

        // ---------------------------------------------------------- 工业机器
        Schematic vacuumPump = new Schematic(13, 6, 13);
        buildVacuumPump(vacuumPump);
        write(vacuumPump, out.resolve("vacuum_pump.nbt"));

        Schematic centrifuge = new Schematic(11, 8, 11);
        buildCentrifuge(centrifuge);
        write(centrifuge, out.resolve("titanium_centrifuge.nbt"));

        Schematic pureMiner = new Schematic(11, 8, 11);
        buildPureMiner(pureMiner);
        write(pureMiner, out.resolve("pure_miner.nbt"));

        System.out.println("锚点（必须与 ShuttlePonderScenes / DockPonderScene / PlatformPonderScene 一致）：");
        System.out.println("  shuttle_intro   : controller=(2,1,6) platform=(3,1,6) dockA=(8,1,3) dockB=(8,1,9) lever=(2,1,7)");
        System.out.println("  shuttle_refuel  : controller=(2,1,5) platform=(3,1,5) dockA=(6,1,3) dockB=(6,1,8) tank=(10,1,3) pump=(9,1,3)");
        System.out.println("  shuttle_loading : controller=(3,1,5) platform=(4,1,5) chute=(4,2,5)   dockA=(8,1,5)");
        System.out.println("  shuttle_dock    : 与 shuttle_refuel 相同");
        System.out.println("  shuttle_platform: 与 shuttle_loading 相同");
        System.out.println("  vacuum_pump     : pump=(9,2,6) shaft=(10,2,6) cogwheel=(11,2,6) sensor=(6,2,9) lamp=(6,2,10)(5,2,9) glass=(4,2,9)");
        System.out.println("  titanium_centrifuge: machine=(5,1,5) shaft=(5,1,6)(5,1,7) cogwheel=(5,1,8) chute=(5,2,5) tank=(8,1,5)");
        System.out.println("  pure_miner      : machine=(5,1,5) shaft=(6,1,5)(7,1,5) cogwheel=(8,1,5)");
    }

    // ---------------------------------------------------------------- 场景 1：总览

    private static void buildIntro(Schematic s) {
        floor(s);
        pad(s, 8, 3);
        pad(s, 8, 9);

        s.set(2, 1, 6, CONTROLLER);
        s.set(3, 1, 6, PLATFORM);
        s.set(2, 1, 7, LEVER);

        s.set(8, 1, 3, DOCK);
        s.set(8, 1, 9, DOCK);

        rocket(s, 8, 3);
    }

    // ---------------------------------------------------------------- 场景 2：燃料

    private static void buildRefuel(Schematic s) {
        floor(s);
        pad(s, 6, 3);
        pad(s, 6, 8);

        s.set(2, 1, 5, CONTROLLER);
        s.set(3, 1, 5, PLATFORM);

        // 燃料站：储罐 → 泵 → 管道 → 接口（管道从火箭底座下面穿过，接在接口西面）
        s.set(10, 1, 3, TANK_BOTTOM);
        s.set(10, 2, 3, TANK_TOP);
        s.set(9, 1, 3, PUMP);
        s.set(8, 1, 3, PIPE_X);
        s.set(7, 1, 3, PIPE_X);

        s.set(6, 1, 3, DOCK);
        s.set(6, 1, 8, DOCK);

        rocket(s, 6, 3);
    }

    // ---------------------------------------------------------------- 场景 3：装卸

    private static void buildLoading(Schematic s) {
        floor(s);
        pad(s, 8, 5);

        s.set(3, 1, 5, CONTROLLER);
        s.set(4, 1, 5, PLATFORM);
        s.set(4, 2, 5, CHUTE);

        s.set(8, 1, 5, DOCK);
        rocket(s, 8, 5);
        // 货舱外侧挂两个物品保险库：对应“卸货/装货”场景里说的火箭物品保险库。
        s.set(6, 4, 5, "create:item_vault[axis=x,large=false]");
        s.set(10, 4, 5, "create:item_vault[axis=x,large=false]");
    }

    // ---------------------------------------------------------------- 结构零件

    /**
     * 真空装置：5×5×3 的密闭房间（内部 x4..8 / z4..8 / y1..3，共 75 格空气）。
     * 四面墙和屋顶全部用玻璃：Ponder 默认镜头从西北看，实心墙会把泵和传感器挡死；
     * 玻璃在真空扫描里同样算墙，所以「全玻璃房」既满足密闭判定，又能看清内部。
     */
    private static void buildVacuumPump(Schematic s) {
        floor(s);
        for (int y = 1; y <= 3; y++) {
            for (int x = 3; x <= 9; x++) {
                for (int z = 3; z <= 9; z++) {
                    boolean perimeter = x == 3 || x == 9 || z == 3 || z == 9;
                    if (!perimeter) {
                        continue;
                    }
                    boolean corner = (x == 3 || x == 9) && (z == 3 || z == 9);
                    s.set(x, y, z, corner ? ROOM_CORNER : ROOM_GLASS);
                }
            }
        }
        for (int x = 3; x <= 9; x++) {
            for (int z = 3; z <= 9; z++) {
                s.set(x, 4, z, ROOM_GLASS);
            }
        }

        s.set(9, 2, 6, VACUUM_PUMP);
        s.set(10, 2, 6, SHAFT_X);
        s.set(11, 2, 6, COGWHEEL_X);

        // 传感器装在正面（南墙），探头朝房间（北）；默认镜头从西北看，正好看到探头一面。
        s.set(6, 2, 9, VACUUM_SENSOR);
        s.set(6, 2, 10, ROOM_LAMP);
        s.set(5, 2, 9, ROOM_LAMP);
    }

    /** 钛离心机：正面观察窗朝北、背面接轴；上方溜槽进料，侧面管道接输出罐。 */
    private static void buildCentrifuge(Schematic s) {
        floor(s);
        s.set(5, 1, 5, CENTRIFUGE);
        s.set(5, 1, 6, SHAFT_Z);
        s.set(5, 1, 7, SHAFT_Z);
        s.set(5, 1, 8, COGWHEEL_Z);
        s.set(5, 2, 5, CHUTE);
        s.set(6, 1, 5, PIPE_X);
        s.set(7, 1, 5, PIPE_X);
        s.set(8, 1, 5, TANK_BOTTOM);
        s.set(8, 2, 5, TANK_TOP);
    }

    /** 纯净集矿器：月面风格展示台，动力从 FACING 顺时针面（东侧）接入。 */
    private static void buildPureMiner(Schematic s) {
        lunarFloor(s);
        s.set(5, 1, 5, PURE_MINER);
        s.set(6, 1, 5, SHAFT_X);
        s.set(7, 1, 5, SHAFT_X);
        s.set(8, 1, 5, COGWHEEL_X);
    }

    /** y=0 展示台：外圈钨板、内圈工业铁块，中间留出各场景的钛板落点。 */
    private static void floor(Schematic s) {
        for (int x = 0; x < s.sx; x++) {
            for (int z = 0; z < s.sz; z++) {
                boolean border = x == 0 || z == 0 || x == s.sx - 1 || z == s.sz - 1;
                s.set(x, 0, z, border ? FLOOR_BORDER : FLOOR_INNER);
            }
        }
    }

    /** 月面展示台：外圈钨板、内圈月岩，给纯净集矿器一点「太空环境」的暗示。 */
    private static void lunarFloor(Schematic s) {
        for (int x = 0; x < s.sx; x++) {
            for (int z = 0; z < s.sz; z++) {
                boolean border = x == 0 || z == 0 || x == s.sx - 1 || z == s.sz - 1;
                s.set(x, 0, z, border ? FLOOR_BORDER : MOON_STONE);
            }
        }
    }

    /** 在展示台上给火箭接口铺一块钛板，视觉上标出“停机位”。 */
    private static void pad(Schematic s, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                s.set(cx + dx, 0, cz + dz, FLOOR_PAD);
            }
        }
    }

    /** 3×3 底座 + 四片尾翼、三层船身、顶部自动着陆器的迷你火箭（y=2..7）。 */
    private static void rocket(Schematic s, int cx, int cz) {
        // y=2：3×3 底座 + 中央主推进器 + 四向尾翼
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                s.set(cx + dx, 2, cz + dz, HULL_DARK);
            }
        }
        s.set(cx, 2, cz, THRUSTER_BOTTOM);
        s.set(cx - 2, 2, cz, PLATE);
        s.set(cx + 2, 2, cz, PLATE);
        s.set(cx, 2, cz - 2, PLATE);
        s.set(cx, 2, cz + 2, PLATE);

        // y=3：船身（正面控制台，四角深色加强件）
        ring(s, cx, 3, cz, HULL);
        s.set(cx, 3, cz - 1, CONTROLS);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                s.set(cx + dx, 3, cz + dz, HULL_DARK);
            }
        }

        // y=4：一圈观察窗
        ring(s, cx, 4, cz, GLASS);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                s.set(cx + dx, 4, cz + dz, HULL);
            }
        }

        // y=5：深色腰带 + 四角指示灯
        ring(s, cx, 5, cz, HULL_DARK);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                s.set(cx + dx, 5, cz + dz, LAMP);
            }
        }

        // y=6：上段船身
        ring(s, cx, 6, cz, HULL);

        // y=7：顶盖 + 自动着陆器
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                s.set(cx + dx, 7, cz + dz, HULL_DARK);
            }
        }
        s.set(cx, 7, cz, AUTO_LANDER);
    }

    /** 3×3 的一圈墙（中心留空）。 */
    private static void ring(Schematic s, int cx, int y, int cz, String block) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                s.set(cx + dx, y, cz + dz, block);
            }
        }
    }

    // ---------------------------------------------------------------- 结构模型

    private static final class Schematic {
        final int sx;
        final int sy;
        final int sz;
        /** key = (y * sz + z) * sx + x */
        final LinkedHashMap<Long, String> blocks = new LinkedHashMap<>();

        Schematic(int sx, int sy, int sz) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
        }

        void set(int x, int y, int z, String block) {
            if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) {
                throw new IllegalArgumentException("block outside structure: " + x + "," + y + "," + z);
            }
            blocks.put((((long) y * sz) + z) * sx + x, block);
        }
    }

    /** 写一个 StructureTemplate 格式的 gzip NBT。 */
    private static void write(Schematic s, Path path) throws IOException {
        LinkedHashMap<String, Integer> palette = new LinkedHashMap<>();
        List<long[]> order = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        for (Map.Entry<Long, String> e : s.blocks.entrySet()) {
            Integer idx = palette.get(e.getValue());
            if (idx == null) {
                idx = palette.size();
                palette.put(e.getValue(), idx);
            }
            order.add(new long[]{e.getKey()});
            states.add(idx);
        }

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(path))))) {
            out.writeByte(10);   // root compound
            out.writeUTF("");

            writeNamedInt(out, "DataVersion", 3955); // Minecraft 1.21.1
            writeNamedIntList(out, "size", s.sx, s.sy, s.sz);

            out.writeByte(9);    // palette: list of compounds
            out.writeUTF("palette");
            out.writeByte(10);
            out.writeInt(palette.size());
            for (String block : palette.keySet()) {
                out.writeByte(8); // Name
                out.writeUTF("Name");
                out.writeUTF(blockName(block));
                String props = blockProps(block);
                if (!props.isEmpty()) {
                    out.writeByte(10);
                    out.writeUTF("Properties");
                    List<String[]> entries = new ArrayList<>();
                    for (String pair : props.split(",")) {
                        int eq = pair.indexOf('=');
                        entries.add(new String[]{pair.substring(0, eq), pair.substring(eq + 1)});
                    }
                    for (String[] entry : entries) {
                        out.writeByte(8);
                        out.writeUTF(entry[0]);
                        out.writeUTF(entry[1]);
                    }
                    out.writeByte(0);
                }
                out.writeByte(0);
            }

            out.writeByte(9);    // blocks: list of compounds
            out.writeUTF("blocks");
            out.writeByte(10);
            out.writeInt(order.size());
            for (int i = 0; i < order.size(); i++) {
                long key = order.get(i)[0];
                int x = (int) (key % s.sx);
                long rest = key / s.sx;
                int z = (int) (rest % s.sz);
                int y = (int) (rest / s.sz);
                out.writeByte(9); // pos
                out.writeUTF("pos");
                out.writeByte(3);
                out.writeInt(3);
                out.writeInt(x);
                out.writeInt(y);
                out.writeInt(z);
                out.writeByte(3); // state
                out.writeUTF("state");
                out.writeInt(states.get(i));
                out.writeByte(0);
            }

            out.writeByte(9);    // entities
            out.writeUTF("entities");
            out.writeByte(10);
            out.writeInt(0);

            out.writeByte(0);    // end root
        }
        System.out.println("wrote " + path + " (" + s.sx + "x" + s.sy + "x" + s.sz
                + ", " + order.size() + " blocks, " + palette.size() + " states)");
    }

    private static String blockName(String block) {
        int bracket = block.indexOf('[');
        return bracket < 0 ? block : block.substring(0, bracket);
    }

    private static String blockProps(String block) {
        int bracket = block.indexOf('[');
        return bracket < 0 ? "" : block.substring(bracket + 1, block.length() - 1);
    }

    private static void writeNamedInt(DataOutputStream out, String name, int value) throws IOException {
        out.writeByte(3);
        out.writeUTF(name);
        out.writeInt(value);
    }

    private static void writeNamedIntList(DataOutputStream out, String name, int... values) throws IOException {
        out.writeByte(9);
        out.writeUTF(name);
        out.writeByte(3);
        out.writeInt(values.length);
        for (int v : values) {
            out.writeInt(v);
        }
    }

    private PonderSchematicGen() {
    }
}
