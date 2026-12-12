"""一次一次性脚本：为 WP-7.3 的成就树补齐语言键。

同时把总根从「北极星星球附属 / 获得铷」改写为「星海开拓 / Northstar Planet Addon」。
"""

import json
import pathlib

LANG_DIR = pathlib.Path("src/main/resources/assets/northstar_planet_addon/lang")
EN = LANG_DIR / "en_us.json"
ZH = LANG_DIR / "zh_cn.json"

KEYS = [
    # ---------------- 总根 ----------------
    ("advancement.northstar_planet_addon.root.title",
     "Northstar Planet Addon", "星海开拓"),
    ("advancement.northstar_planet_addon.root.description",
     "One addon, five planets: the machines, bosses and materials that tie the Northstar planets together.",
     "一个附属模组串起五颗星球：把北极星各星球的机器、Boss 与材料连成一条线。"),

    # ---------------- 月球 ----------------
    ("advancement.northstar_planet_addon.moon_arrival.title", "Moonrise", "登月"),
    ("advancement.northstar_planet_addon.moon_arrival.description",
     "Set foot on the Moon", "踏上北极星的月球"),
    ("advancement.northstar_planet_addon.moon_forest.title", "Moonforest", "月林"),
    ("advancement.northstar_planet_addon.moon_forest.description",
     "Walk into the Moonforest", "走进月林群系"),
    ("advancement.northstar_planet_addon.moon_sleep_temple.title", "Dreamsleep Temple", "月眠神殿"),
    ("advancement.northstar_planet_addon.moon_sleep_temple.description",
     "Find the Moon Sleep Temple", "找到月眠神殿"),
    ("advancement.northstar_planet_addon.lunar_deer_defeated.title", "Antler of Moonlight", "月华之角"),
    ("advancement.northstar_planet_addon.lunar_deer_defeated.description",
     "Defeat the Dreamsleep Moon Deer", "击败梦眠月鹿"),
    ("advancement.northstar_planet_addon.moon_spirit_elixir.title", "Moon Spirit", "月灵入体"),
    ("advancement.northstar_planet_addon.moon_spirit_elixir.description",
     "Obtain a Moon Spirit Elixir", "获得月灵丹药"),

    # ---------------- 水星 ----------------
    ("advancement.northstar_planet_addon.mercury_arrival.title", "Sunward", "逐日"),
    ("advancement.northstar_planet_addon.mercury_arrival.description",
     "Set foot on Mercury", "踏上北极星的水星"),
    ("advancement.northstar_planet_addon.mercury_dry_riverbed.title", "Dry Riverbed", "干涸海床"),
    ("advancement.northstar_planet_addon.mercury_dry_riverbed.description",
     "Walk the Dry Riverbed", "走进干涸海床群系"),
    ("advancement.northstar_planet_addon.mercury_sunbath.title", "Blazing Sun", "暴晒"),
    ("advancement.northstar_planet_addon.mercury_sunbath.description",
     "Stand in Mercury's open daylight long enough to gain Sunbath",
     "顶着水星地表的直射阳光，获得「沐浴阳光」效果"),
    ("advancement.northstar_planet_addon.mercury_blazing_sunfish_king.title",
     "King of Skyfish", "灼阳鱼王"),
    ("advancement.northstar_planet_addon.mercury_blazing_sunfish_king.description",
     "Defeat the Blazing Sunfish King", "击败灼阳鱼王"),

    # ---------------- 火星 ----------------
    ("advancement.northstar_planet_addon.mars_arrival.title", "Red Dust", "赤尘"),
    ("advancement.northstar_planet_addon.mars_arrival.description",
     "Set foot on Mars", "踏上北极星的火星"),
    ("advancement.northstar_planet_addon.mars_sandstorm.title", "Sandstorm", "沙尘暴"),
    ("advancement.northstar_planet_addon.mars_sandstorm.description",
     "Craft sandstorm goggles to keep your sight in the storm",
     "做出沙尘护目镜，在沙尘暴里保住视野"),
    ("advancement.northstar_planet_addon.mars_ares.title", "Molten Heart", "熔核之心"),
    ("advancement.northstar_planet_addon.mars_ares.description",
     "Defeat Ares", "击败阿瑞斯"),
    ("advancement.northstar_planet_addon.mars_molten_core.title", "Molten Core Set", "熔核套装"),
    ("advancement.northstar_planet_addon.mars_molten_core.description",
     "Own all four pieces of molten core armour", "集齐熔核护甲四件"),

    # ---------------- 金星：云海层 ----------------
    ("advancement.northstar_planet_addon.nephele.title", "Cloud Breaker", "碎云者"),
    ("advancement.northstar_planet_addon.nephele.description",
     "Defeat Nephele, the cloud whale — the surface is now open to you",
     "击败云鲸涅斐勒，金星地表的下降通道由此打开"),
    ("advancement.northstar_planet_addon.cloud_city_logs.title", "Archivist", "档案学者"),
    ("advancement.northstar_planet_addon.cloud_city_logs.description",
     "Collect 24 cloud map fragments", "集齐 24 张云图残页"),
    ("advancement.northstar_planet_addon.frost_highlands.title", "Frost Highlands", "霜原高地"),
    ("advancement.northstar_planet_addon.frost_highlands.description",
     "Reach the high cloud islands of the Frost Highlands", "登上海拔 180 格以上的霜原高地云岛"),

    # ---------------- 金星：地表层 ----------------
    ("advancement.northstar_planet_addon.arrival.title", "Through the Clouds", "穿云而下"),
    ("advancement.northstar_planet_addon.arrival.description",
     "Dive through the cloud sea and mine tungsten on the Venus surface",
     "穿云降落到金星地表，并采到钨"),
    ("advancement.northstar_planet_addon.hephaestus.title", "Forge Breaker", "熔炉终结者"),
    ("advancement.northstar_planet_addon.hephaestus.description",
     "Defeat Hephaestus", "击败赫菲斯托斯"),
    ("advancement.northstar_planet_addon.aphrodite.title", "The Last Phosphoros", "最后的启明星"),
    ("advancement.northstar_planet_addon.aphrodite.description",
     "Defeat Aphrodite, Queen of Acid", "击败酸之女王阿佛洛狄忒"),

    # ---------------- 工业 ----------------
    ("advancement.northstar_planet_addon.industry_root.title", "Industry", "工业起步"),
    ("advancement.northstar_planet_addon.industry_root.description",
     "Obtain lunar silicate residue and open the industry line",
     "获得月球硅质残渣，开启工业线"),
    ("advancement.northstar_planet_addon.industry_shuttle.title", "Automatic Route", "自动航线"),
    ("advancement.northstar_planet_addon.industry_shuttle.description",
     "Craft a shuttle controller", "做出一台自动航线控制器"),
    ("advancement.northstar_planet_addon.industry_vacuum_pump.title", "Vacuum", "真空"),
    ("advancement.northstar_planet_addon.industry_vacuum_pump.description",
     "Craft a vacuum pump", "做出一台真空装置"),
    ("advancement.northstar_planet_addon.industry_centrifuge.title", "Centrifuge", "离心"),
    ("advancement.northstar_planet_addon.industry_centrifuge.description",
     "Craft a titanium centrifuge", "做出一台钛离心机"),
    ("advancement.northstar_planet_addon.industry_pure_miner.title", "Pure Miner", "纯净集矿"),
    ("advancement.northstar_planet_addon.industry_pure_miner.description",
     "Craft a pure miner", "做出一台纯净集矿器"),
    ("advancement.northstar_planet_addon.industry_cosmic_alloy.title", "Cosmic Alloy", "宇宙合金"),
    ("advancement.northstar_planet_addon.industry_cosmic_alloy.description",
     "Smelt a cosmic alloy ingot", "冶炼出一块宇宙合金锭"),
]


def main():
    for name, index in (("en_us", 1), ("zh_cn", 2)):
        path = LANG_DIR / f"{name}.json"
        data = json.loads(path.read_text(encoding="utf-8"))
        added = 0
        for entry in KEYS:
            key = entry[0]
            if key in data:
                # 已有键（例如 root / cloud_harbor / acid_industry）按新文案覆盖
                data[key] = entry[index]
            else:
                data[key] = entry[index]
                added += 1
        with path.open("w", encoding="utf-8", newline="\n") as handle:
            json.dump(data, handle, ensure_ascii=False, indent=2)
            handle.write("\n")
        print(name, "added", added, "total", len(data))


if __name__ == "__main__":
    main()
