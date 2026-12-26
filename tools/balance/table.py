"""How long the first area takes, from the real data files and what the measuring bot found (decision 0056).

python3 tools/balance/table.py   prints the table. Nothing is written.

One round is one guild request: out to the hunting ground, walking around it until the goal is met, back and paid. From
+5 every third round is the dungeon instead. The bot's numbers are in PACE; a person looks around, talks and rests more,
so the minutes are for comparing changes, not a promise.
"""
import json
from pathlib import Path

DATA = Path(__file__).parents[2] / "src/main/resources/data/rpgmod"
# Weapon steps from the start: how many the bot of HuntMeasure strikes down in a minute, looking for them included. It
# hardly depends on the weapon: they are down in a few blows, and what takes time is the way to the next.
PACE = {1: 12.4, 3: 11.2, 7: 12.8}
# Minutes: waypoint, guild, smith and the way back to the first goblins; the dungeon with its way.
TOWN, DUNGEON = 1.5, 3
# What the way from the glade to the capital takes and brings (MeasureClientTest, road), with its quest.
ROAD_MINUTES = 18
# Quests that are more than a talk, with their ways.
MINUTES = {"bandit_chief": 6, "undercroft": 6, "village_nights 1": 7, "village_nights 2": 7, "merchant_road 1": 6, "merchant_road 2": 8,
           "stone_buyer": 9, "spreading_stones": 5}
PACKS = [p for p in sorted((DATA / "packs").glob("goblin_ground_*.json"))]


def read(path):
    return json.loads((DATA / path).read_text())


def gains(effects):
    """What a list of effects gives on average."""
    out = {}
    for e in effects:
        kind = {"give_experience": "xp", "give_money": e.get("currency", "gold"), "give_material": e.get("material")}.get(e["type"].split(":")[1])
        if kind is None:
            continue
        amount = e["amount"] if not isinstance(e["amount"], dict) else (e["amount"]["min"] + e["amount"]["max"]) / 2
        out[kind] = out.get(kind, 0) + amount * e.get("chance", 1)
    return out


def add(to, more, times=1):
    for k, v in more.items():
        to[k] = to.get(k, 0) + v * times
    return to


def mob_gains():
    return {m: gains(f["effects"]) for f in map(json.loads, (p.read_text() for p in (DATA / "hunting").glob("*.json"))) for m in f["mobs"]}


def lap(stones):
    """One lap: every pack of the hunting ground once. What it brings, and who falls. Once the stones have spread, others stand there."""
    out, of, fallen = {}, mob_gains(), {}
    for path in PACKS:
        pack = json.loads(path.read_text())
        if "when" in pack and (pack["when"]["type"] == "rpgmod:quest_finished") != stones:
            continue
        for mob, n in pack["mobs"].items():
            add(out, of[mob], n)
            add(fallen, {mob: n})
    return out, fallen


def laps(request, fallen):
    """How many laps until its goal is met."""
    goal = request["goal"]
    mob = goal["match"]["mob"]
    a_lap = sum(fallen.values()) if mob.startswith("#") else fallen[mob]
    return max(1, goal.get("count", 1) / a_lap)


def pace(step):
    known = sorted(PACE)
    step = max(step, known[0])
    for a, b in zip(known, known[1:]):
        if step <= b:
            return PACE[a] + (PACE[b] - PACE[a]) * (step - a) / (b - a)
    return PACE[known[-1]]


def main():
    hunts = {}
    for stones in (False, True):
        ground, fallen = lap(stones)
        print("one lap:", {k.split(":")[1]: v for k, v in fallen.items()}, {k: round(v, 1) for k, v in ground.items()})
        asked = [read(f"requests/{n}.json") for n in ("stonetouched_goblins" if stones else "outer_goblins", "inner_goblins", "many_goblins", "coin_pouches", "goblin_captain")]
        request, around = {}, 0
        for r in asked:
            add(request, gains(r["rewards"]), 1 / len(asked))
            around += laps(r, fallen) / len(asked)
        print("one request:", {k: round(v, 1) for k, v in request.items()}, f"after {around:.1f} laps")
        hunts[stones] = ground, fallen, request, around
    dungeon = gains(read("dungeons/goblin_undercroft.json")["rewards"])
    add(dungeon, gains(read("requests/undercroft.json")["rewards"]))
    print("dungeon and its request:", dungeon)

    levels = read("growth/player.json")["experience"]
    tiers = read("smithing/swordsman.json")["tiers"]
    steps = [(f"+{i + 1}", s) for i, s in enumerate(tiers[0]["steps"])] + [("breakthrough", tiers[0]["breakthrough"])]
    quests = {name: read(f"quests/{name}.json") for name in ("first_road", "guild_start", "bandit_chief", "undercroft", "village_nights", "merchant_road", "stone_buyer", "spreading_stones", "breakthrough")}
    paid = {name: gains([e for s in q["stages"] for e in s.get("effects", [])] + q.get("rewards", [])) for name, q in quests.items()}

    # The village pays for the first night before +4 and for the second one after it, and so do those who come.
    first = quests["village_nights"]["stages"][:3]
    paid["village_nights 1"] = gains([e for s in first for e in s.get("effects", [])])
    paid["village_nights 2"] = {k: v - paid["village_nights 1"].get(k, 0) for k, v in paid["village_nights"].items()}
    for i, night in enumerate(read("defences/forest_village.json")["nights"]):
        for mob in (m for w in night["waves"] for p in w["parties"] for m in p["mobs"]):
            add(paid[f"village_nights {i + 1}"], mob_gains()[mob])

    # The merchant pays at the end of the ride, before +6, and the guild after the hideout.
    paid["merchant_road 1"] = gains([e for s in quests["merchant_road"]["stages"][:3] for e in s.get("effects", [])])
    paid["merchant_road 2"] = {k: v - paid["merchant_road 1"].get(k, 0) for k, v in paid["merchant_road"].items()}
    for mob in (m for a in read("escorts/merchant_cart.json")["attacks"] for p in a["parties"] for m in p["mobs"]):
        add(paid["merchant_road 1"], mob_gains()[mob])
    for path in (DATA / "packs").glob("hideout_*.json"):
        for mob, n in json.loads(path.read_text())["mobs"].items():
            add(paid["merchant_road 2"], mob_gains()[mob], n)

    # The mercenary at the stones, and the goblins the clerk asks for.
    add(paid["stone_buyer"], mob_gains()["rpgmod:stone_mercenary"])
    add(paid["spreading_stones"], mob_gains()["rpgmod:stonetouched_goblin"], 8)

    have, minutes, rounds, spent_xp = {}, ROAD_MINUTES, 0, 0
    add(have, paid["first_road"])
    # The goblins on the way there: about 25 of the weakest.
    add(have, mob_gains()["rpgmod:mossear_goblin"], 25)

    def level():
        left, at = have.get("xp", 0), 1
        for need in levels:
            if left < need:
                return at
            left -= need
            at += 1
        return at

    print(f"{'step':>13} {'minutes':>8} {'rounds':>7} {'level':>6}")
    step = 0
    for name, cost in steps:
        need = {**cost["money"], **cost["materials"]}
        while any(have.get(k, 0) < v for k, v in need.items()):
            rounds += 1
            ground, fallen, request, around = hunts[step >= 7]
            if step >= 5 and rounds % 3 == 0:
                add(have, dungeon)
                minutes += TOWN + DUNGEON
            else:
                add(have, ground, around)
                add(have, request)
                minutes += TOWN + around * sum(fallen.values()) / pace(step)
        add(have, need, -1)
        step += 1
        for quest, at in (("guild_start", 3), ("bandit_chief", 3), ("undercroft", 3), ("village_nights 1", 3), ("village_nights 2", 4), ("merchant_road 1", 5), ("merchant_road 2", 6), ("stone_buyer", 7), ("spreading_stones", 8), ("breakthrough", 11)):
            if step == at:
                add(have, paid[quest])
                if quest == "bandit_chief":
                    add(have, mob_gains()["rpgmod:bandit_chief"])
                minutes += MINUTES.get(quest, 0)
        print(f"{name:>13} {minutes:8.0f} {rounds:7} {level():6}   left " + ", ".join(f"{k} {v:.0f}" for k, v in have.items() if k != "xp"))


# The fights of the story in their order: whom the player strikes down before that one, and what has paid by then, as
# (quest, first stage, the stage after the last, whether its end pays as well).
STORY = [
    ("the kingdom", {"mossear_goblin": 25, "goblin_leader": 1}, [("first_road", 0, 99, True)]),
    ("the bandit chief", "request", []),
    ("the ruins", {"bandit_chief": 1, "bandit": 2}, [("guild_start", 0, 99, True), ("bandit_chief", 0, 99, True)]),
    ("the first night", {"mossear_goblin": 6, "oliveear_goblin": 4}, [("undercroft", 0, 99, True)]),
    ("the second night", 0, [("village_nights", 0, 3, False)]),
    ("the cart", 1, [("village_nights", 3, 99, True)]),
    ("the hideout", {"bandit": 8}, [("merchant_road", 0, 4, False)]),
    ("the mercenary", {"bandit": 11, "bandit_deputy": 1}, [("merchant_road", 4, 99, True)]),
    ("the spreading stones", {"stone_mercenary": 1}, [("stone_buyer", 0, 99, True)]),
    ("the breakthrough", {"stonetouched_goblin": 8}, [("spreading_stones", 0, 99, True)]),
]


def story(share, potions=0):
    """How strong the weapon is before each fight, for someone who puts every coin into it and strikes down this share of who comes.

    With potions, so many are bought before each fight from the bandit chief on, and only the rest goes into the weapon."""
    price = read("shops/potion_seller.json")["goods"][0]["price"]
    steps, mobs, have, level = read("smithing/swordsman.json")["tiers"][0]["steps"], mob_gains(), {}, 0
    nights = read("defences/forest_village.json")["nights"]
    print(f"with {share:.0%} of the enemies struck down{f' and {potions} potions bought for each fight' if potions else ''}, the weapon before each fight:")
    for name, enemies, paying in STORY:
        if enemies == "request":
            # The one request that the story asks for, and of those the one that pays the least.
            asked = [gains(read(f"requests/{n}.json")["rewards"]) for n in ("outer_goblins", "inner_goblins", "many_goblins", "coin_pouches", "goblin_captain")]
            add(have, min(asked, key=lambda r: r["gold"]))
            enemies = {"mossear_goblin": 12 / share}
        elif isinstance(enemies, int):
            night, enemies = nights[enemies], {}
            for mob in (m.split(":")[1] for w in night["waves"] for p in w["parties"] for m in p["mobs"]):
                add(enemies, {mob: 1})
        for mob, n in enemies.items():
            add(have, mobs.get(f"rpgmod:{mob}", {}), n if n == 1 else n * share)
        if name != "the kingdom":
            have["gold"] -= min(potions, have["gold"] // price) * price
        asks = None
        for quest, first, last, ends in paying:
            file = read(f"quests/{quest}.json")
            add(have, gains([e for s in file["stages"][first:last] for e in s.get("effects", [])] + (file.get("rewards", []) if ends else [])))
            if last < len(file["stages"]):
                asks = file["stages"][last].get("when", {}).get("level")
        while level < len(steps):
            need = {**steps[level]["money"], **steps[level]["materials"]}
            if any(have.get(k, 0) < v for k, v in need.items()):
                break
            add(have, need, -1)
            level += 1
        print(f"{name:>22}  +{level:<2} {f'asked for +{asks}' if asks else '':<14} left " + ", ".join(f"{k} {have.get(k, 0):.0f}" for k in ("gold", "iron_scrap", "steel")))


if __name__ == "__main__":
    main()
    for share in (1, 0.5):
        for potions in (0, 5, 10):
            print()
            story(share, potions)
