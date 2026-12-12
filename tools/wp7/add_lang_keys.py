"""一次性脚本：补齐 WP-7 需要的语言键（en_us / zh_cn）。

只做「新增缺失键 + 修正两个过时描述」，不改任何既有键的语义。
写回时统一 UTF-8（无 BOM），json.dump(ensure_ascii=False) 保证中文可读。
"""
import json
import pathlib

LANG_DIR = pathlib.Path("src/main/resources/assets/northstar_planet_addon/lang")
EN = LANG_DIR / "en_us.json"
ZH = LANG_DIR / "zh_cn.json"

# (key, english, chinese)
NEW_KEYS = [
    # ---------------- 流体 / 群系 / 实体（WP-7.2 明确列出的缺失键） ----------------
    ("fluid.northstar_planet_addon.lunar_extract", "Lunar Extract", "月华萃取液"),
    ("biome.northstar_planet_addon.cloud_archipelago", "Cloud Archipelago", "云海群岛"),
    ("biome.northstar_planet_addon.fungal_forest", "Fungal Forest", "菌类森林"),
    ("biome.northstar_planet_addon.metal_frost_highlands", "Metal Frost Highlands", "金属霜原高地"),
    ("biome.northstar_planet_addon.lava_tube_galleries", "Lava Tube Galleries", "熔岩管画廊"),
    ("biome.northstar_planet_addon.acid_flats", "Acid Flats", "酸海平原"),
    ("entity.northstar_planet_addon.acidic_spear", "Acid Spear", "酸液矛"),
    ("entity.northstar_planet_addon.moon_dust_projectile", "Moon Dust", "月尘弹"),
    ("entity.northstar_planet_addon.moonlight_bolt", "Moonlight Bolt", "月华光矢"),

    # ---------------- 硫火背负罐（5 键：物品名 + 2 条 tooltip + 喷火器 2 条） ----------------
    ("item.northstar_planet_addon.sulfur_backpack", "Sulfur Backpack", "硫火背负罐"),
    ("tooltip.northstar_planet_addon.sulfur_backpack.fuel",
     "Sulfur fuel: %1$s / %2$s mB", "硫磺燃料：%1$s / %2$s mB"),
    ("tooltip.northstar_planet_addon.sulfur_backpack.hint",
     "Worn on the chest slot; the flame thrower draws from it. One sulfur crystal refills 500 mB.",
     "穿在胸甲槽，喷火器直接从罐里取燃料；手持再拿 1 颗硫晶可补 500 mB。"),
    ("tooltip.northstar_planet_addon.flamethrower.tank",
     "Backpack fuel: %1$s / %2$s mB", "背负罐燃料：%1$s / %2$s mB"),
    ("message.northstar_planet_addon.flamethrower_no_tank",
     "Wear a sulfur backpack first — it is the flame thrower's fuel tank",
     "需要先穿上硫火背负罐：它就是喷火器的燃料罐"),

    # ---------------- 航线控制器：启停文案与原生飞行状态 ----------------
    ("gui.northstar_planet_addon.shuttle.button.disable", "Pause", "暂停"),
    ("gui.northstar_planet_addon.shuttle.launch.waiting", "waiting", "待命"),
    ("gui.northstar_planet_addon.shuttle.launch.countdown", "countdown", "倒计时"),
    ("gui.northstar_planet_addon.shuttle.launch.ascending", "ascending", "上升中"),
    ("gui.northstar_planet_addon.shuttle.launch.descending", "descending", "下降中"),

    # ---------------- 钛离心机界面：右栏短标签 / 储罐与真空灯悬停 ----------------
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.slot.output.short", "Out", "输出"),
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.tank.short", "Tank", "储罐"),
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.tank.tip",
     "%1$s / %2$s mB — pipe it out", "%1$s / %2$s mB，可用管道抽出"),
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.idle",
     "This recipe needs no vacuum", "本配方不需要真空"),
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.active",
     "Running inside a vacuum", "正在真空中工作"),
    ("northstar_planet_addon.industry.gui.titanium_centrifuge.vacuum.tip.lost",
     "Vacuum recipe, but the machine is not in a vacuum right now",
     "真空配方，但机器当前不在真空中（已暂停）"),

    # ---------------- 工程师护目镜信息（7 台工业方块实体） ----------------
    ("northstar_planet_addon.industry.goggles.machine.status", "Status: %1$s", "状态：%1$s"),
    ("northstar_planet_addon.industry.goggles.machine.progress", "Progress: %1$s%%", "进度：%1$s%%"),
    ("northstar_planet_addon.industry.goggles.vacuum.status", "Status: %1$s", "状态：%1$s"),
    ("northstar_planet_addon.industry.goggles.vacuum.space",
     "Space: %1$s / %2$s blocks (this pump %3$s)", "空间：%1$s / %2$s 格（本机档位 %3$s）"),
    ("northstar_planet_addon.industry.goggles.vacuum.disabled",
     "Switched off — no stress, no vacuum", "开关已关：不抽真空、不占应力"),
    ("northstar_planet_addon.industry.goggles.vacuum.no_power",
     "Needs at least %1$s RPM", "转速不足：至少需要 %1$s RPM"),
    ("northstar_planet_addon.industry.goggles.centrifuge.tank",
     "Output tank: %1$s / %2$s mB", "输出罐：%1$s / %2$s mB"),
    ("northstar_planet_addon.industry.goggles.centrifuge.vacuum_recipe",
     "Vacuum recipe", "真空配方"),
    ("northstar_planet_addon.industry.goggles.miner.interval",
     "Mining interval: %1$s ticks (0 = idle)", "采掘间隔：%1$s tick（0 = 不工作）"),
    ("northstar_planet_addon.industry.goggles.miner.cache",
     "Ore cache: %1$s / %2$s slots", "矿石缓存：%1$s / %2$s 格"),
    ("northstar_planet_addon.industry.goggles.miner.no_drill",
     "No drill bit installed", "缺少钻头"),
    ("northstar_planet_addon.industry.goggles.miner.drill",
     "Drill bit: %1$s / %2$s", "钻头耐久：%1$s / %2$s"),
    ("northstar_planet_addon.industry.goggles.sensor.vacuum",
     "Vacuum at probe: %1$s", "探头前方真空：%1$s"),
    ("northstar_planet_addon.industry.goggles.sensor.vacuum.yes", "yes", "是"),
    ("northstar_planet_addon.industry.goggles.sensor.vacuum.no", "no", "否"),
    ("northstar_planet_addon.industry.goggles.sensor.probe",
     "Probe block: %1$s %2$s %3$s", "探头格：%1$s %2$s %3$s"),
    ("northstar_planet_addon.industry.goggles.sensor.space",
     "Sealed space ahead: %1$s blocks", "探头前方空间：%1$s 格"),
    ("northstar_planet_addon.industry.goggles.sensor.hint",
     "Probe is not inside a vacuum", "探头所在位置不是真空"),
    ("northstar_planet_addon.industry.goggles.dock.buffer",
     "Buffer: %1$s %2$s / %3$s mB", "缓存：%1$s %2$s / %3$s mB"),
    ("northstar_planet_addon.industry.goggles.dock.alias", "Alias: %1$s", "别名：%1$s"),
    ("northstar_planet_addon.industry.goggles.dock.endpoint", "Endpoint: %1$s", "端点归属：%1$s"),
    ("northstar_planet_addon.industry.goggles.dock.remote_only",
     "Remote only — accepts no fuel", "仅定位（B 端）：不接收燃料"),
    ("northstar_planet_addon.industry.goggles.controller.state", "State: %1$s", "状态：%1$s"),
    ("northstar_planet_addon.industry.goggles.controller.error", "Error: %1$s", "错误：%1$s"),
    ("northstar_planet_addon.industry.goggles.controller.endpoint_a", "Endpoint A: %1$s", "端点 A：%1$s"),
    ("northstar_planet_addon.industry.goggles.controller.endpoint_b", "Endpoint B: %1$s", "端点 B：%1$s"),
    ("northstar_planet_addon.industry.goggles.controller.no_rocket",
     "No rocket core bound", "未绑定火箭核心"),
    ("northstar_planet_addon.industry.goggles.controller.rocket", "Rocket core: %1$s", "火箭核心：%1$s"),
    ("northstar_planet_addon.industry.goggles.platform.mode", "Mode: %1$s", "模式：%1$s"),
    ("northstar_planet_addon.industry.goggles.platform.no_controller",
     "No controller bound — it will never load", "未绑定控制器：不会做装卸"),
    ("northstar_planet_addon.industry.goggles.platform.active",
     "Transferring this trip: %1$s slots moved", "本程已搬运：%1$s 格"),
    ("northstar_planet_addon.industry.goggles.platform.cache_full",
     "Cache not empty — waiting to unload", "缓存未清空：等待卸货"),
    ("northstar_planet_addon.industry.goggles.platform.cache",
     "Cache: %1$s / %2$s slots", "缓存：%1$s / %2$s 格"),
    ("northstar_planet_addon.industry.goggles.platform.wait",
     "Wait after docking: %1$s s", "停靠等待：%1$s 秒"),

    # ---------------- 金星 HUD ----------------
    ("hud.northstar_planet_addon.barometer",
     "%1$s°C · corrosion %2$s · %3$s", "环境 %1$s°C · 腐蚀 %2$s · %3$s"),
    ("hud.northstar_planet_addon.monsoon.active",
     "sulfur monsoon %1$s s", "硫酸季风剩 %1$s 秒"),
    ("hud.northstar_planet_addon.monsoon.next",
     "sulfur monsoon in %1$s d", "距硫酸季风 %1$s 天"),

    # ---------------- /northstar_shuttle 指令文案 ----------------
    ("command.northstar_planet_addon.shuttle.list.empty",
     "No automatic shuttle routes", "没有自动航线"),
    ("command.northstar_planet_addon.shuttle.list.entry",
     "#%1$s  %2$s  %3$s%4$s  error=%5$s  rocket=%6$s  %7$s",
     "#%1$s  %2$s  %3$s%4$s  错误=%5$s  火箭=%6$s  %7$s"),
    ("command.northstar_planet_addon.shuttle.list.enabled", "running", "运行中"),
    ("command.northstar_planet_addon.shuttle.list.disabled", "stopped", "已停止"),
    ("command.northstar_planet_addon.shuttle.list.stop_after_return", "(stops after return)", "（返航后停止）"),
    ("command.northstar_planet_addon.shuttle.list.no_rocket", "unbound", "未绑定"),
    ("command.northstar_planet_addon.shuttle.list.no_backup", "no snapshot", "无快照"),
    ("command.northstar_planet_addon.shuttle.list.backup",
     "snapshot %1$s blocks @ %2$s", "快照 %1$s 方块 @ %2$s"),
    ("command.northstar_planet_addon.shuttle.no_route_near",
     "No shuttle controller within 64 blocks — stand next to one or pass a route id",
     "附近（64 格内）没有自动航线控制器，请站到控制器旁或用航线 ID 指定"),
    ("command.northstar_planet_addon.shuttle.no_route_id",
     "Route not found: %1$s", "找不到航线 %1$s"),
    ("command.northstar_planet_addon.shuttle.restore.ok",
     "Rocket restored from the snapshot and re-bound to route #%1$s",
     "已从快照恢复火箭，并重新绑定到航线 #%1$s"),
    ("command.northstar_planet_addon.shuttle.restore.no_backup",
     "This route has no rocket snapshot yet (a snapshot is taken before every automatic launch)",
     "这条航线还没有火箭快照（快照在每次自动起飞前生成）"),
    ("command.northstar_planet_addon.shuttle.restore.already_present",
     "The bound rocket is still in the world — no restore needed",
     "绑定的火箭还在世界里，不需要恢复；如果位置不对请手动找回"),
    ("command.northstar_planet_addon.shuttle.restore.no_level",
     "No usable dimension to place the rocket in", "找不到可用的维度来放置火箭"),
    ("command.northstar_planet_addon.shuttle.restore.failed",
     "Restore failed — see the log", "恢复失败，详见日志"),
    ("command.northstar_planet_addon.shuttle.backup.ok",
     "Rocket snapshot saved", "已保存火箭快照"),
    ("command.northstar_planet_addon.shuttle.backup.no_rocket",
     "The rocket bound to this route cannot be found right now — no snapshot taken",
     "这条航线绑定的火箭当前找不到，无法生成快照"),
    ("command.northstar_planet_addon.shuttle.backup.failed",
     "Snapshot failed — see the log", "快照失败，详见日志"),

    # ---------------- 云图仪方向 ----------------
    ("message.northstar_planet_addon.chart.direction.n", "N", "北"),
    ("message.northstar_planet_addon.chart.direction.s", "S", "南"),
    ("message.northstar_planet_addon.chart.direction.e", "E", "东"),
    ("message.northstar_planet_addon.chart.direction.w", "W", "西"),
    ("message.northstar_planet_addon.chart.direction.here", "here", "脚下"),

    # ---------------- 金星 Boss 调试指令 ----------------
    ("commands.northstar_planet_addon.debug.no_boss",
     "[VenusModule] No boss within 64 blocks", "[VenusModule] 64 格内没有 Boss"),
    ("commands.northstar_planet_addon.debug.boss",
     "[VenusModule] %1$s", "[VenusModule] %1$s"),
    ("commands.northstar_planet_addon.debug.dps",
     "%1$s: used %2$s in this window / cap %3$s", "%1$s：本窗口已用 %2$s / 上限 %3$s"),
    ("commands.northstar_planet_addon.debug.trace",
     "Last resolution: %1$s raw=%2$s plate=%3$s core=%4$s [%5$s]",
     "最近一次结算：%1$s raw=%2$s plate=%3$s core=%4$s [%5$s]"),

    # ---------------- 弱点命中反馈 ----------------
    ("message.northstar_planet_addon.weak_point_hit",
     "✦ Weak point hit · %1$s · overload +%2$s",
     "✦ 弱点命中 · %1$s · 过载 +%2$s"),

    # ---------------- 月球 / 水星 / 宇宙合金道具提示 ----------------
    ("tooltip.northstar_planet_addon.moon_pearl",
     "Right-click Dreamsleep Grass on the Moon to raise a Dreamsleep Altar (one pearl per altar).",
     "在月球右键梦眠草，可原地立起一座梦眠祭坛（每枚月明珠一座）。"),
    ("tooltip.northstar_planet_addon.moon_pearl.blocked",
     "Refuses to overwrite indestructible blocks or anything holding a block entity.",
     "不会覆盖不可破坏的方块，也不会覆盖箱子 / 机器这类带方块实体的方块。"),
    ("tooltip.northstar_planet_addon.moon_spirit_elixir",
     "Each elixir raises max health by 2, up to %1$s in total.",
     "每枚永久 +2 生命上限，最多 %1$s 枚。"),
    ("tooltip.northstar_planet_addon.moon_spirit_elixir.altar",
     "After each elixir you must be blessed by a Moon Spirit Altar before drinking another.",
     "每服一枚后，必须再去月灵石坛接受一次赐福才能继续服用。"),
    ("tooltip.northstar_planet_addon.moon_spirit_elixir.progress",
     "Progress: %1$s / %2$s", "当前进度：%1$s / %2$s"),
    ("tooltip.northstar_planet_addon.moon_spirit_elixir.ready",
     "Ready to drink", "现在可以服用"),
    ("tooltip.northstar_planet_addon.moon_spirit_elixir.needs_altar",
     "Needs a Moon Spirit Altar blessing", "需要月灵石坛赐福"),
    ("tooltip.northstar_planet_addon.moon_spirit_altar",
     "Right-click to bless: re-arms one elixir. Each altar works once, then goes dark.",
     "右键赐福：重新点亮一次服用资格；每座石坛只能用一次，随后失活。"),
    ("tooltip.northstar_planet_addon.moon_deer_axe",
     "Holding it keeps Resistance I on the wielder; strikes scatter moonlight.",
     "持握时持续获得抗性 I；命中会溅起月华。"),
    ("tooltip.northstar_planet_addon.mooncake",
     "A lunar pastry: Regeneration for 10 s and Luck for 60 s.",
     "月宫点心：食用后获得 10 秒再生与 60 秒幸运。"),
    ("tooltip.northstar_planet_addon.moon_shell",
     "Moon rabbits trade for golden carrots — drop one near them.",
     "月兔会拿东西换金胡萝卜：把金胡萝卜丢在它附近即可。"),
    ("tooltip.northstar_planet_addon.tungsten_anchor_pin",
     "Drive it into the ground: Mercurius is stopped, stunned and broken when he dashes into it. Max %1$s at once.",
     "插在地上：墨丘利冲刺撞上会被刹停、硬直并破防。同一场地最多 %1$s 枚。"),
    ("tooltip.northstar_planet_addon.tungsten_heater_plate",
     "Light it with flint and steel or a fire charge. It is Janus' night-side heat source and burns for 30 s.",
     "用打火石或火焰弹点燃：它是雅努斯夜面的热源，燃烧 30 秒后自行熄灭。"),
    ("tooltip.northstar_planet_addon.coolant_bomb",
     "Throw it: the impact freezes the ground to -150 °C for 20 s — Janus' day-side weakness.",
     "投掷：落点会被降到 -150 °C 并持续 20 秒，是雅努斯昼面的破防手段。"),
    ("tooltip.northstar_planet_addon.reflection_mirror",
     "Hold it in daylight and aim at the Blazing Sunfish King to break its storm ward.",
     "白天手持并对准灼阳鱼王，可打断它的风暴庇护并破防。"),
    ("tooltip.northstar_planet_addon.cosmic_alloy.tool",
     "Cosmic gravity: drops from blocks you break (and mobs you kill with the sword) are pulled to you.",
     "宇宙引力：用它挖方块（剑则击杀生物）时，掉落物会被吸到身边。"),
]

# 需要修正的既有键（去掉已删除机制里的描述）
FIXES = {
    "message.northstar_planet_addon.barometer": (
        "Temperature %1$s°C, corrosion %2$s, %3$s",
        "环境 %1$s°C，腐蚀 %2$s，%3$s",
    ),
    "advancement.northstar_planet_addon.acid_industry.description": (
        "Produce 4 acid-proof alloy plates",
        "产出 4 块耐酸合金板",
    ),
    # 启停按钮拆成「启用 / 暂停」两键，原值改成只用其中一半
    "gui.northstar_planet_addon.shuttle.button.enable": ("Enable", "启用"),
}


def load(path):
    with path.open("r", encoding="utf-8") as handle:
        return json.load(handle)


def save(path, data):
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(data, handle, ensure_ascii=False, indent=2)
        handle.write("\n")


def main():
    en = load(EN)
    zh = load(ZH)

    added = 0
    for key, en_text, zh_text in NEW_KEYS:
        if key in en or key in zh:
            print("skip existing:", key)
            continue
        en[key] = en_text
        zh[key] = zh_text
        added += 1

    fixed = 0
    for key, (en_text, zh_text) in FIXES.items():
        if key not in en:
            raise SystemExit("fix target missing in en_us: " + key)
        en[key] = en_text
        zh[key] = zh_text
        fixed += 1

    save(EN, en)
    save(ZH, zh)
    print("added", added, "keys; fixed", fixed, "; en total", len(en), "; zh total", len(zh))


if __name__ == "__main__":
    main()
