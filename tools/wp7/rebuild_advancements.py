"""一次性脚本：重建统一成就树（WP-7.3）。

结构：
    星海开拓（root，总根，不再以 northstar:tungsten_ingot 为前提）
    ├── 月球   moon_arrival
    │     ├── moon_forest          月林（群系）
    │     ├── moon_sleep_temple    月眠神殿（结构）
    │     ├── lunar_deer_defeated  月鹿
    │     └── moon_spirit_elixir   月灵丹药
    ├── 水星   mercury_arrival
    │     ├── mercury_dry_riverbed 干涸海床（群系）
    │     ├── mercury_sunbath      直射阳光（沐浴阳光效果）
    │     ├── mercury_blazing_sunfish_king 灼阳鱼王
    │     ├── mercurius            墨丘利
    │     └── janus                雅努斯
    ├── 火星   mars_arrival
    │     ├── mars_sandstorm       沙尘暴（沙尘护目镜）
    │     ├── mars_ares            阿瑞斯
    │     └── mars_molten_core     熔核套（四件齐全）
    ├── 金星   cloud_harbor → fungal_harvest / frost_highlands → nephele
    │          → arrival → lava_tube_city / acid_industry → hephaestus
    │          → aphrodite → phosphoros
    └── 工业   industry_root
          ├── industry_shuttle / industry_vacuum_pump
          ├── industry_centrifuge / industry_pure_miner
          └── industry_cosmic_alloy

只改成就文件本身的 parent / criteria / lang 键引用，不动任何代码或世界生成数据。
"""

import json
import pathlib

ROOT = pathlib.Path("src/main/resources/data/northstar_planet_addon/advancement")
ADV = "northstar_planet_addon:"


def write(name, data):
    path = ROOT / f"{name}.json"
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(data, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print("wrote", path.name)


def display(key, icon, frame="task", background=None, hidden=False):
    node = {
        "icon": {"id": icon, "count": 1},
        "title": {"translate": f"advancement.northstar_planet_addon.{key}.title"},
        "description": {"translate": f"advancement.northstar_planet_addon.{key}.description"},
        "frame": frame,
        "show_toast": True,
        "announce_to_chat": True,
        "hidden": hidden,
    }
    if background is not None:
        node["background"] = background
    return node


def advance(name, key, icon, criteria, parent=None, frame="task", background=None, hidden=False):
    data = {"display": display(key, icon, frame, background, hidden)}
    if parent is not None:
        data["parent"] = ADV + parent
    data["criteria"] = criteria
    write(name, data)


def inventory(item, count_min=None):
    predicate = {"items": item}
    if count_min is not None:
        predicate["count"] = {"min": count_min}
    return {"inv": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [predicate]}}}


def all_of(*items):
    """inventory_changed 的 items 列表是 AND 语义：全都拥有才算达成。"""
    return {"inv": {"trigger": "minecraft:inventory_changed",
                    "conditions": {"items": [{"items": item} for item in items]}}}


def dimension(dim):
    return {"dim": {"trigger": "minecraft:changed_dimension", "conditions": {"to": dim}}}


def at_location(location_predicate):
    return {"loc": {"trigger": "minecraft:location",
                    "conditions": {"player": [{
                        "condition": "minecraft:entity_properties",
                        "entity": "this",
                        "predicate": {"location": location_predicate}}]}}}


def kills(entity_type):
    return {"kill": {"trigger": "minecraft:player_killed_entity",
                     "conditions": {"entity": {"type": entity_type}}}}


def main():
    # ---------------------------------------------------------------- 总根
    # 不再以「拿到铷锭」为前提：整棵树从进服第一刻就能展开，branch 各自有自己的前提。
    write("root", {
        "display": display("root", "northstar_planet_addon:cosmic_alloy_ingot", "task",
                           background="minecraft:textures/block/gilded_blackstone.png"),
        "criteria": {"joined": {"trigger": "minecraft:tick"}},
    })

    # ---------------------------------------------------------------- 月球
    advance("moon_arrival", "moon_arrival", "northstar_planet_addon:moon_pearl",
            dimension("northstar:moon"), parent="root")
    advance("moon_forest", "moon_forest", "northstar_planet_addon:moonlight_sapling",
            at_location({"dimension": "northstar:moon",
                         "biomes": "northstar_planet_addon:moon_forest"}),
            parent="moon_arrival")
    advance("moon_sleep_temple", "moon_sleep_temple", "northstar_planet_addon:dreamsleep_altar",
            at_location({"dimension": "northstar:moon",
                         "structures": "northstar_planet_addon:moon_sleep_temple"}),
            parent="moon_arrival", frame="goal")
    advance("lunar_deer_defeated", "lunar_deer_defeated", "northstar_planet_addon:moon_deer_antler",
            kills("northstar_planet_addon:lunar_deer"), parent="moon_arrival", frame="challenge")
    advance("moon_spirit_elixir", "moon_spirit_elixir", "northstar_planet_addon:moon_spirit_elixir",
            inventory("northstar_planet_addon:moon_spirit_elixir"),
            parent="lunar_deer_defeated", frame="goal")

    # ---------------------------------------------------------------- 水星
    advance("mercury_arrival", "mercury_arrival", "northstar_planet_addon:mercury_sand",
            dimension("northstar:mercury"), parent="root")
    advance("mercury_dry_riverbed", "mercury_dry_riverbed", "northstar_planet_addon:mercury_sand",
            at_location({"dimension": "northstar:mercury",
                         "biomes": "northstar_planet_addon:dry_riverbed"}),
            parent="mercury_arrival")
    advance("mercury_sunbath", "mercury_sunbath", "northstar_planet_addon:sunfish_slice",
            {"sun": {"trigger": "minecraft:effects_changed",
                     "conditions": {"effects": {"northstar_planet_addon:sunbath": {}}}}},
            parent="mercury_arrival")
    advance("mercury_blazing_sunfish_king", "mercury_blazing_sunfish_king",
            "northstar_planet_addon:corona_scale",
            kills("northstar_planet_addon:blazing_sunfish_king"),
            parent="mercury_sunbath", frame="goal")
    advance("mercurius", "mercurius", "northstar_planet_addon:caduceus_core",
            kills("northstar_planet_addon:mercurius"), parent="mercury_arrival", frame="challenge")
    advance("janus", "janus", "northstar_planet_addon:janus_mask",
            kills("northstar_planet_addon:janus"), parent="mercurius", frame="challenge")

    # ---------------------------------------------------------------- 火星
    advance("mars_arrival", "mars_arrival", "northstar_planet_addon:sandstorm_goggles",
            dimension("northstar:mars"), parent="root")
    advance("mars_sandstorm", "mars_sandstorm", "northstar_planet_addon:sandstorm_goggles",
            inventory("northstar_planet_addon:sandstorm_goggles"), parent="mars_arrival")
    advance("mars_ares", "mars_ares", "northstar_planet_addon:star_core_heart",
            kills("northstar_planet_addon:ares"), parent="mars_arrival", frame="challenge")
    advance("mars_molten_core", "mars_molten_core", "northstar_planet_addon:molten_core_chestplate",
            all_of("northstar_planet_addon:molten_core_helmet",
                   "northstar_planet_addon:molten_core_chestplate",
                   "northstar_planet_addon:molten_core_leggings",
                   "northstar_planet_addon:molten_core_boots"),
            parent="mars_ares", frame="goal")

    # ---------------------------------------------------------------- 金星（先云海、后地表）
    advance("cloud_harbor", "cloud_harbor", "northstar_planet_addon:cloud_sail_membrane",
            dimension("northstar_planet_addon:venus_clouds"), parent="root")
    advance("fungal_harvest", "fungal_harvest", "northstar_planet_addon:fungus_fiber",
            {"inv": {"trigger": "minecraft:inventory_changed", "conditions": {
                "player": [{"condition": "minecraft:entity_properties", "entity": "this",
                            "predicate": {"location": {
                                "dimension": "northstar_planet_addon:venus_clouds"}}}],
                "items": [{"items": "northstar_planet_addon:fungus_fiber"}]}}},
            parent="cloud_harbor")
    advance("frost_highlands", "frost_highlands", "northstar_planet_addon:frost_scale",
            at_location({"dimension": "northstar_planet_addon:venus_clouds",
                         "position": {"y": {"min": 180}}}),
            parent="cloud_harbor", frame="goal")
    advance("cloud_city_logs", "cloud_city_logs", "northstar_planet_addon:cloud_map_fragment",
            inventory("northstar_planet_addon:cloud_map_fragment", 24),
            parent="cloud_harbor", frame="challenge")
    advance("nephele", "nephele", "northstar_planet_addon:whale_bone",
            kills("northstar_planet_addon:nephele"), parent="cloud_harbor", frame="goal")
    advance("arrival", "arrival", "northstar:tungsten_ingot",
            {"inv": {"trigger": "minecraft:inventory_changed", "conditions": {
                "player": [{"condition": "minecraft:entity_properties", "entity": "this",
                            "predicate": {"location": {"dimension": "northstar:venus"}}}],
                "items": [{"items": "northstar:tungsten_ingot"}]}}},
            parent="nephele")
    advance("lava_tube_city", "lava_tube_city", "northstar_planet_addon:sulfur_crystal_block",
            at_location({"dimension": "northstar_planet_addon:venus_clouds",
                         "position": {"y": {"min": 185, "max": 245}}}),
            parent="arrival", frame="goal")
    advance("acid_industry", "acid_industry", "northstar_planet_addon:acid_proof_alloy_plate",
            inventory("northstar_planet_addon:acid_proof_alloy_plate", 4),
            parent="arrival", frame="goal")
    advance("hephaestus", "hephaestus", "northstar_planet_addon:core_shard",
            kills("northstar_planet_addon:hephaestus"), parent="acid_industry", frame="goal")
    advance("aphrodite", "aphrodite", "northstar_planet_addon:phosphoros_core",
            kills("northstar_planet_addon:aphrodite"), parent="hephaestus", frame="challenge")
    advance("phosphoros", "phosphoros", "northstar_planet_addon:phosphoros_core",
            inventory("northstar_planet_addon:phosphoros_core"),
            parent="aphrodite", frame="challenge")

    # ---------------------------------------------------------------- 工业
    advance("industry_root", "industry_root", "northstar_planet_addon:lunar_silicate_residue",
            inventory("northstar_planet_addon:lunar_silicate_residue"), parent="root")
    advance("industry_shuttle", "industry_shuttle", "northstar_planet_addon:shuttle_controller",
            inventory("northstar_planet_addon:shuttle_controller"), parent="industry_root", frame="goal")
    advance("industry_vacuum_pump", "industry_vacuum_pump", "northstar_planet_addon:vacuum_pump",
            inventory("northstar_planet_addon:vacuum_pump"), parent="industry_root")
    advance("industry_centrifuge", "industry_centrifuge",
            "northstar_planet_addon:titanium_centrifuge",
            inventory("northstar_planet_addon:titanium_centrifuge"), parent="industry_root")
    advance("industry_pure_miner", "industry_pure_miner", "northstar_planet_addon:pure_miner",
            inventory("northstar_planet_addon:pure_miner"), parent="industry_root")
    advance("industry_cosmic_alloy", "industry_cosmic_alloy",
            "northstar_planet_addon:cosmic_alloy_ingot",
            inventory("northstar_planet_addon:cosmic_alloy_ingot"),
            parent="industry_root", frame="challenge")


if __name__ == "__main__":
    main()
