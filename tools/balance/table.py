"""How long the first area takes, from the real data files and what the measuring bot found (decision 0056).

python3 tools/balance/table.py   prints the table. Nothing is written.

One round is what a player does between two visits to the capital: three requests, walking around the hunting ground
until they are done, and every third round the dungeon. The bot's numbers are in PACE; a person is slower than the bot
in finding the way and faster in using openings, so the minutes are for comparing changes, not a promise.
"""
import json
from pathlib import Path

DATA = Path(__file__).parents[2] / "src/main/resources/data/rpgmod"
# Weapon steps from the start: minutes one lap around the hunting ground takes. From HuntMeasure.
PACE = {0: 3.4, 3: 2.4, 6: 1.9, 10: 1.6}
# Minutes: waypoint, guild, smith and the way back to the first goblins; the dungeon with its way.
TOWN, DUNGEON = 1.5, 3.5
# What the way from the glade to the capital takes and brings (MeasureClientTest, road), with its quest.
ROAD_MINUTES = 18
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


def lap():
    """One lap: every pack of the hunting ground once."""
    out, of, count = {}, mob_gains(), 0
    for path in PACKS:
        for mob, n in json.loads(path.read_text())["mobs"].items():
            add(out, of[mob], n)
            count += n
    return out, count


def pace(step):
    known = sorted(PACE)
    for a, b in zip(known, known[1:]):
        if step <= b:
            return PACE[a] + (PACE[b] - PACE[a]) * (step - a) / (b - a)
    return PACE[known[-1]]


def main():
    ground, count = lap()
    print("one lap:", count, "goblins", {k: round(v, 1) for k, v in ground.items()})
    asked = [read(f"requests/{n}.json") for n in ("outer_goblins", "inner_goblins", "many_goblins", "coin_pouches", "goblin_captain")]
    request = {}
    for r in asked:
        add(request, gains(r["rewards"]), 1 / len(asked))
    print("one request:", {k: round(v, 1) for k, v in request.items()})
    dungeon = gains(read("dungeons/goblin_undercroft.json")["rewards"])
    add(dungeon, gains(read("requests/undercroft.json")["rewards"]))
    print("dungeon and its request:", dungeon)

    levels = read("growth/player.json")["experience"]
    tiers = read("smithing/swordsman.json")["tiers"]
    steps = [(f"+{i + 1}", s) for i, s in enumerate(tiers[0]["steps"])] + [("breakthrough", tiers[0]["breakthrough"])]
    quests = {name: read(f"quests/{name}.json") for name in ("first_road", "guild_start", "bandit_chief", "undercroft", "breakthrough")}
    paid = {name: gains([e for s in q["stages"] for e in s.get("effects", [])]) for name, q in quests.items()}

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
            add(have, ground, 2)
            add(have, request, 3)
            minutes += TOWN + 2 * pace(step)
            if step >= 5 and rounds % 3 == 0:
                add(have, dungeon)
                minutes += DUNGEON
        add(have, need, -1)
        step += 1
        for quest, at in (("guild_start", 3), ("bandit_chief", 4), ("undercroft", 5), ("breakthrough", 11)):
            if step == at:
                add(have, paid[quest])
                if quest == "bandit_chief":
                    add(have, mob_gains()["rpgmod:bandit_chief"])
                    minutes += 6
        print(f"{name:>13} {minutes:8.0f} {rounds:7} {level():6}   left " + ", ".join(f"{k} {v:.0f}" for k, v in have.items() if k != "xp"))


if __name__ == "__main__":
    main()
