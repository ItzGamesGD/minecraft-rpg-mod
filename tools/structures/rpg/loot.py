"""Chest contents. Placeholders from vanilla items until the item system of the mod is decided: something to find, no balance."""


def _item(name, weight, lo=1, hi=1):
    e = {"type": "minecraft:item", "name": f"minecraft:{name}", "weight": weight}
    if hi > 1:
        e["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e


def _table(*items, rolls=(3, 6)):
    return {"type": "minecraft:chest", "pools": [{"rolls": {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]}, "entries": [_item(*i) for i in items]}]}


BASIC = (("bread", 4, 1, 4), ("coal", 4, 1, 5), ("string", 2, 1, 4))
TABLES = {
    "common": _table(*BASIC, ("apple", 4, 1, 3), ("iron_nugget", 3, 1, 8), ("leather", 2, 1, 3)),
    "elven": _table(("arrow", 5, 2, 10), ("sweet_berries", 4, 2, 6), ("honey_bottle", 2, 1, 2), ("bow", 1), ("emerald", 1, 1, 2)),
    "ruin": _table(("bone", 5, 1, 5), ("rotten_flesh", 3, 1, 4), ("gold_nugget", 4, 2, 9), ("iron_ingot", 2, 1, 3), ("book", 2, 1, 2)),
    "imperial": _table(*BASIC, ("iron_ingot", 3, 1, 4), ("iron_sword", 1), ("shield", 1), ("gold_ingot", 1, 1, 2)),
    "orc": _table(("cooked_porkchop", 4, 1, 4), ("bone", 4, 1, 6), ("iron_axe", 1), ("leather", 3, 1, 5), ("gold_nugget", 3, 2, 8)),
    "smith": _table(("iron_ingot", 5, 1, 5), ("coal", 5, 2, 8), ("copper_ingot", 4, 2, 8), ("gold_ingot", 2, 1, 3), ("iron_pickaxe", 1)),
    "demon": _table(("blaze_powder", 3, 1, 3), ("magma_cream", 3, 1, 3), ("gold_ingot", 3, 1, 4), ("obsidian", 2, 1, 3), ("netherite_scrap", 1)),
    "arcane": _table(("book", 5, 1, 3), ("paper", 4, 1, 5), ("amethyst_shard", 4, 1, 6), ("lapis_lazuli", 4, 2, 8), ("ender_pearl", 1), ("experience_bottle", 2, 1, 3)),
    "frost": _table(("snowball", 4, 2, 10), ("cooked_cod", 4, 1, 4), ("rabbit_hide", 3, 1, 4), ("iron_ingot", 2, 1, 3), ("diamond", 1)),
    "holy": _table(("candle", 4, 1, 4), ("golden_apple", 1), ("gold_nugget", 4, 2, 9), ("glowstone_dust", 3, 1, 6), ("book", 3, 1, 2)),
    "desert": _table(("glass_bottle", 4, 1, 3), ("gold_nugget", 4, 2, 9), ("dried_kelp", 3, 1, 5), ("emerald", 2, 1, 2), ("spyglass", 1)),
    "tomb": _table(("bone", 5, 2, 6), ("gold_ingot", 4, 1, 4), ("emerald", 2, 1, 3), ("golden_sword", 1), ("diamond", 1)),
    "goblin": _table(("gold_nugget", 5, 2, 12), ("rotten_flesh", 4, 1, 4), ("flint", 3, 1, 4), ("raw_gold", 2, 1, 3), ("stone_sword", 1)),
    "bandit": _table(*BASIC, ("emerald", 2, 1, 3), ("gold_ingot", 2, 1, 2), ("crossbow", 1)),
    "dragon": _table(("gold_ingot", 5, 2, 6), ("emerald", 3, 1, 4), ("diamond", 2, 1, 2), ("dragon_breath", 2, 1, 2), rolls=(5, 8)),
}
