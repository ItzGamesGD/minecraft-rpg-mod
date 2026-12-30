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
# Decision 0085: somebody's own story as a request. From which step on it is asked, and how long it takes with its ways:
# through the kingdom, into the woods and back, and to the stone circle and back at a run, with the waypoints in between.
FAVORS = {"hide_and_seek": (3, 4), "withered_flowers": (5, 5), "old_promise": (7, 5), "hunters_bow": (8, 5)}
# The sapphire mine in the plains (decision 0091), where the bot is stopped by nothing but its wounds: enemies in a minute
# by the steps of the D weapon, resting included, for somebody who parries every other blow.
PLAINS_PACE = {0: 8.6, 5: 11.0}
# The way to the mine and back with the foreman and the boxes, and the ways of the favors there; a round has the waypoint of the entrance.
PLAINS_STORY, PLAINS_FAVORS = 12, {"buried_seeds": 6, "quiet_orc": 4}
# The ancient ruin (decision 0094) from its waypoint: the way in, the fights of the rooms, the two devices and the boss.
RUIN = 3.5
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


def stages(quest, first=None, until=None):
    """The stages of a quest from this one on, until that one, by the last word of their text."""
    all_ = read(f"quests/{quest}.json")["stages"]
    names = [stage["text"].split(".")[-1] for stage in all_]
    return all_[names.index(first) if first else 0:names.index(until) if until else len(all_)]


def pays(quest, first=None, until=None):
    """What these stages give, and what the quest itself does if its end is one of them."""
    end = [] if until else read(f"quests/{quest}.json").get("rewards", [])
    return gains([e for stage in stages(quest, first, until) for e in stage.get("effects", [])] + end)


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
    paid = {name: pays(name) for name in ("first_road", "guild_start", "bandit_chief", "undercroft", "stone_buyer", "spreading_stones", "breakthrough")}
    favors = {name: gains(read(f"requests/{name}.json")["rewards"]) for name in FAVORS}
    print("favors:", favors)

    # The village pays for the first night before +4 and for the second one after it, and so do those who come.
    paid["village_nights 1"] = pays("village_nights", until="upgrade")
    paid["village_nights 2"] = pays("village_nights", "upgrade")
    for i, night in enumerate(read("defences/forest_village.json")["nights"]):
        for mob in (m for w in night["waves"] for p in w["parties"] for m in p["mobs"]):
            add(paid[f"village_nights {i + 1}"], mob_gains()[mob])

    # The merchant pays at the end of the ride, before +6, and the guild after the hideout.
    paid["merchant_road 1"] = pays("merchant_road", until="upgrade")
    paid["merchant_road 2"] = pays("merchant_road", "upgrade")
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
    asked_for = []
    for name, cost in steps:
        need = {**cost["money"], **cost["materials"]}
        while any(have.get(k, 0) < v for k, v in need.items()):
            rounds += 1
            ground, fallen, request, around = hunts[step >= 7]
            favor = next((name for name in favors if step >= FAVORS[name][0]), None)
            if favor:
                add(have, favors.pop(favor))
                minutes += FAVORS[favor][1]
                asked_for.append(favor)
            elif step >= 5 and rounds % 3 == 0:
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
    print("of the rounds, somebody asked for", ", ".join(asked_for) or "none")
    plains(have, level)


def plains(have, level):
    """From the breakthrough to D +10 on what the plains pay, with nothing exchanged (decision 0091). Follows on what is left of the forest."""
    steps, mobs = read("smithing/swordsman.json")["tiers"][1]["steps"], mob_gains()
    ground, fallen = {}, {}
    for path in sorted((DATA / "packs").glob("mine_*.json")):
        if path.stem == "mine_road":
            continue
        for mob, n in json.loads(path.read_text())["mobs"].items():
            add(ground, mobs[mob], n)
            add(fallen, {mob: n})
    asked = [read(f"requests/{n}.json") for n in ("orc_warriors", "orc_shields", "orc_javelins", "orc_centurion")]
    request, around = {}, 0
    for one in asked:
        add(request, gains(one["rewards"]), 1 / len(asked))
        around += laps(one, fallen) / len(asked)
    print()
    print("the sapphire mine, one lap:", {k.split(":")[1]: v for k, v in fallen.items()}, {k: round(v, 1) for k, v in ground.items()})
    print("one request:", {k: round(v, 1) for k, v in request.items()}, f"after {around:.1f} laps")
    round_minutes = TOWN + around * sum(fallen.values()) / PLAINS_PACE[5]
    of_a_round = add(dict(ground), request)
    print("  in a minute at D +5:", {k: round(v / round_minutes, 1) for k, v in of_a_round.items()})
    # Decision 0095: nobody has to go to the ruin for D +10, so what follows leaves it out.
    ruin, inside = read("dungeons/old_ruin.json"), {}
    for enemy in (enemy for room in ruin["rooms"] for wave in room.get("waves", []) for enemy in wave):
        add(inside, mobs.get(enemy["mob"], {}))
    add(add(inside, gains(ruin["rewards"])), gains(read("requests/old_ruin.json")["rewards"]))
    print("the ancient ruin with its request:", {k: round(v, 1) for k, v in inside.items()})
    print("  in a minute:", {k: round(v / (TOWN + RUIN), 1) for k, v in inside.items()})
    print("the story:", pays("sapphire_mine"), "favors:", {n: gains(read(f"requests/{n}.json")["rewards"]) for n in PLAINS_FAVORS})
    for name in ("undercroft_again", "mage_tower"):
        if (DATA / f"quests/{name}.json").exists():
            add(have, pays(name))
    print(f"after the mage tower level {level()}")
    add(have, pays("sapphire_mine"))
    favors, minutes, rounds = dict(PLAINS_FAVORS), PLAINS_STORY, 0
    print(f"{'step':>13} {'minutes':>8} {'rounds':>7} {'level':>6}")
    for i, cost in enumerate(steps):
        need = {**cost["money"], **cost["materials"]}
        while any(have.get(k, 0) < v for k, v in need.items()):
            if favors:
                name, takes = favors.popitem()
                add(have, gains(read(f"requests/{name}.json")["rewards"]))
                minutes += takes
                continue
            rounds += 1
            add(have, ground, around)
            add(have, request)
            pace = PLAINS_PACE[0] + (PLAINS_PACE[5] - PLAINS_PACE[0]) * min(i, 5) / 5
            minutes += TOWN + around * sum(fallen.values()) / pace
        add(have, need, -1)
        print(f"{f'D +{i + 1}':>13} {minutes:8.0f} {rounds:7} {level():6}   left " + ", ".join(f"{k} {v:.0f}" for k, v in have.items() if k != "xp"))


# The fights of the story in their order: whom the player strikes down before that one, and what has paid by then, as
# (quest, first stage, the stage after the last); without the last one its end pays as well.
STORY = [
    ("the kingdom", {"mossear_goblin": 25, "goblin_leader": 1}, [("first_road", None, None)]),
    ("the bandit chief", "request", []),
    ("the ruins", {"bandit_chief": 1, "bandit": 2}, [("guild_start", None, None), ("bandit_chief", None, None)]),
    ("the first night", {"mossear_goblin": 6, "oliveear_goblin": 4}, [("undercroft", None, None)]),
    ("the second night", 0, [("village_nights", None, "upgrade")]),
    ("the cart", 1, [("village_nights", "upgrade", None)]),
    ("the hideout", {"bandit": 8}, [("merchant_road", None, "upgrade")]),
    ("the mercenary", {"bandit": 11, "bandit_deputy": 1}, [("merchant_road", "upgrade", None), ("stone_buyer", None, "go")]),
    ("the spreading stones", {"stone_mercenary": 1}, [("stone_buyer", "go", None)]),
    ("the breakthrough", {"stonetouched_goblin": 8}, [("spreading_stones", None, None)]),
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
        for quest, first, until in paying:
            add(have, pays(quest, first, until))
            if until:
                asks = stages(quest, until)[0].get("when", {}).get("level")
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
