# Authority index

This file tells you which document is the current authority for a design question. It replaces MoreMinecrafts' `CONTENT_AUTHORITY_INDEX.md`, kept deliberately small (decision 0005).

## Current authority

| Question | Authority |
|---|---|
| What the mod is and how it is built (world structure, systems, data, phases) | [`design/DESIGN.md`](design/DESIGN.md) |
| Why a choice was made, and whether it is settled | [`decisions/`](decisions/) (numbered records) |
| How agents work in this repository | [`../AGENTS.md`](../AGENTS.md) (body on hold until the game concept is settled; follow `decisions/` meanwhile) |
| Development and testing workflow | [`DEVELOPMENT_RULES.md`](DEVELOPMENT_RULES.md) |
| Which asset ids exist and whether their art is placeholder or final (a list, not design; decision 0018) | [`design/ASSETS.md`](design/ASSETS.md) |

## Rules

- `DESIGN.md` is the single current design. When a decision changes the design, update `DESIGN.md` in the same PR and add the next numbered decision record.
- A decision record marked `확정` (settled) is authority until a later record supersedes it by number. A later record says which earlier record it replaces; the earlier record gets a one-line `Superseded by NNNN` note and is otherwise left as history.
- If `DESIGN.md` and a settled decision record disagree, that is a conflict: stop and ask the owner. Do not pick the newer file by date.
- "아직 정하지 않은 것" in `DESIGN.md` lists open questions. Nothing on that list may be decided by an agent.
- Conversation, PR descriptions, issue comments and code are not design authority until the owner's decision is written into `DESIGN.md` or a decision record.
- [`history/`](history/) (monthly `YYYY-MM.md`) keeps ideas, agreements from conversation, experiment results, play loop logs and reasons for dropping things. It is reference only, never authority, even where an entry says something was decided (decision 0011).
- Promotion path: a history entry becomes authority only when the owner adopts it. Then add the next numbered decision record (`확정`), update `DESIGN.md` in the same PR if the design changes, and add the number to the table below. Agents do not promote history entries on their own.

## Settled decisions

| No. | Decision |
|---|---|
| 0001 | New repository; only build, CI and GameTest setup carried over from MoreMinecrafts |
| 0002 | Same Minecraft / Fabric versions as MoreMinecrafts 0.1.0-alpha |
| 0003 | One Gradle module, feature packages that meet only through `core` |
| 0004 | Content is datapack JSON; code is the engine |
| 0005 | One design document plus numbered decision records |
| 0006 | Phases and the fun gate |
| 0007 | Claude Code session rules |
| 0008 | MIT license and repository governance carried over from MoreMinecrafts |
| 0009 | Game systems tried first as small gray-box experiments (E1–E5); play loop capture on demand. Order and E4 superseded in part by 0012, which also allows minimal feedback |
| 0010 | Structure tools (mcbuild, blueprints) carried over; AGENTS.md body on hold |
| 0011 | Ideas and logs go in monthly `history/`; they become authority only through a decision record |
| 0012 | Whole-game structure: region liberation (C) + breakthrough hunting (A) + build mastery (B); 5 regions (plains, volcano, winter, desert around a central forest); 6 classes; shared world, personal rewards; `RPG` world preset with JSON region layout; first slice = swordsman + forest |
| 0013 | World skeleton: `rpgmod:rpg` world type; region layout set by one map radius (equal-area center circle + ring sectors), stored in each world; river and ridge borders; zone registry of reserved places; region levels from JSON (forest = 1) |
| 0014 | Region terrain: no sea inside the map; ground height per region from density function JSON; landmarks (volcano, snow peak, frozen lake, great dune, mesa) placed in the layout JSON like reserved places; gray-box region biomes; terrain written into each world. Replaces 0013's vanilla ground and placeholder ocean biomes |
| 0015 | Fantasy structures: fixed structures on 14 of the 15 reserved places (the volcano town is empty for now), 48 kinds scattered over the regions until they get fixed positions too; the volcano reshaped with lava flows; built by code in `tools/structures/rpg/` into `.nbt`; level ground at places; new worlds start south of the World Tree. No mobs; chest loot is placeholder |
| 0016 | Place mechanics: a place is one line in the layout; height found from the ground unless written down; `facing`; levelled ground checked against borders, landmarks and other places; reserved places; vanilla structures keep off places |
| 0017 | Start flow: class selection screen (vanilla data dialog `rpgmod:class_select`, only the swordsman open) on first join; the class is stored in the versioned per-world player profile (`core.profile`, `rpgmod:profiles`; core 1 of 0018, server-written) and the class kit is given once; classes and kits in `data/rpgmod/classes`; the class weapon is marked in `custom_data`. No hub travel yet (hub undecided) |
| 0018 | Core pipeline: six shared cores (player profile from 0017, data registries, conditions and effects, event bus, interactions, server-decided UI) in `core`; content grows by JSON, sometimes one new condition, effect or event type; tutorial is a quest type. Asset rule: stable ids first, vanilla stand-ins or generated placeholders, `design/ASSETS.md` tracks status, final art replaces files by the same name, no vanilla textures committed |
| 0020 | Core content and play loop: six core contents (quests, hunting, gear growth, bosses and hunts, guild requests, dungeons); one new feature per place, order forest → plains → World Tree → desert → winter → volcano → demon realm; next region locked per player; progress personal; magic stones (마석) as the root of the story; breakthrough motivated by a fight that cannot be won without it; six production stages; first slice = forest story + capital smithy and guild. Replaces parts of 0006 (what comes before the fun gate) and 0012 (shared liberation, first slice, build order). 0019 is unused (PR #14) |
| 0021 | Own screens for character select and smithing, as an exception to "vanilla dialog first" in 0018: three messages (show, close, press), the server accepts presses only from the open screen. Shared JSON folder reader. Character select shows the class model, weapon, health, mana and relative stats (draft values). Smithing never fails, max +10; the class weapon is bound to its player. The bandit camp joins the first slice |
| 0022 | Smithing data: one JSON track per class (the number of steps is the cap), draft costs and attack for +1 to +10, materials as marked items in `data/rpgmod/materials`, money and unlocks in the player profile (version 2, with a section per feature); the class weapon never wears out |
| 0023 | Hunting rewards: event bus with `MobKilled` for every player who took part in a kill; money and materials per mob group from `data/rpgmod/hunting`, rolled per player and put straight into the inventory; draft numbers leave part of the money to guild requests |
| 0024 | Smithing window (server-checked, no inventory in it, opened by operator command until the smith exists); iron scrap is the only smithing material and stronger mobs give more of it; window sprites drawn by `tools/ui/build.py`. Supersedes the three materials of 0022 and 0023 and the flat-color screens of 0021 |
| 0025 | The class weapon is bound: no dropping, storing (own chests too), handing over or losing on death; only the class weapon; class reset takes it back |
| 0026 | NPCs and dialogues from datapack JSON, actions registered in `core.interact`; the first is the smith at the forge of the plains capital, who opens the smithing window and re-forges a lost class weapon |
| 0027 | Class selection screen: own window instead of the data dialog, figure in class gear, comparable stats in the class files, asked again until a class is picked |
| 0028 | Three goblins from the owner's Blockbench models, drawn with the game's own model parts and keyframes; blows land mid-swing and can be stepped out of; forest and goblin dens |
| 0029 | NPC dialogue window of its own (portrait, answers beside it, words appearing one by one); how lines are written; NPC skins drawn by `tools/skins/build.py` |
| 0030 | Every room of every structure is furnished by rule (`rooms.py`, `furnish.py`): a use per room, a palette per place, nothing blocked |
| 0031 | New players start by the fire of the forest camp, a new place between the World Tree and the kingdom, with its keeper and a merchant; a guard at the capital's gate |
| 0032 | First route: a glade deep in the forest, then the camp, then the forest village, then the kingdom; `trails` in the layout draw the road and its bridge |
| 0033 | The forest camp is gone: from the glade the road goes straight to the forest village. Supersedes 0031 and the camp in 0032 |
| 0034 | Dodge and parry are shared by every class and open on first entering the forest village (`moves`, `mobs` JSON, server decides); objectives are steps ended by events (`quests` JSON), shown by `core.ui.RpgHuds`; signs along trails |
| 0035 | Packs of mobs hold fixed spots beside the roads (`packs` JSON, `core.TrailLookup`): there only while someone is around, the fallen are remembered and come back later; first two between the glade and the forest village |
| 0036 | Quests: main ones one after the other, no refusing; stages of four kinds (arrive, talk, kill, deliver) with counts, all from `quests` JSON; progress per player, rewards once; npcs say a quest's lines through `core.interact.Talks`. Replaces the data shape in 0034 §3 |
| 0037 | Quest tracker: a 3D arrow just below the boss bars points straight at the objective, only in first person and only for arrival stages; drawn on the HUD by the client |
| 0038 | Bosses fight from `bosses` JSON (attacks, second phase, groggy gauge): yellow warnings can be parried, red ones (`heavy_blow`) only dodged; good answers fill the gauge; the fight starts over once everyone has left for 5 s. Skipping a boss is to be stopped by a translucent barrier on the way onwards, reusable for region unlocking |
| 0039 | Barriers (`barriers` JSON): regions closed until an unlock, per player; the server puts back whoever is in one, the client draws a translucent wall and stops at it. First: desert, winter and volcano until the bandit chief falls. Reusable for region unlocking |
| 0040 | The bandit chief comes out in a forest clearing beside the road (`bosses` JSON `site`) for whoever the capital's guard has asked, with two men (`rpgmod:bandit`), two more in the second phase; leaving resets it. Second quest; quest stages may `unlock` and, for kills, say `again` after a lost fight |
| 0041 | How texts are written: natural Korean that says who, what and why; one manner of speech per character; no particle after an inserted word; what has to fit where (`KoreanTextTest`) |
| 0042 | Pack goblins chase up to 40 blocks without letting go, stand on the road and show their names; a new 'RPG' world starts with day kept, inventories kept and vanilla monsters off (packs and bosses still come). Changes the spots in 0035 |
| 0043 | The second quest starts with upgrading the weapon (stage kind `rpgmod:unlocked`); the chief and his men are weaker and wait longer for whoever left; the 3D arrow shows for every stage, points at the nearest pack still to be hunted (`core.HuntLookup`), and is drawn as something overhead really looks. Changes 0037, 0038 §5, 0040 |
| 0044 | Order of work: finish the pipeline of all six core contents first (eleven steps, one test content each), then fill places in play order from the central forest; small changes run related tests only, big features get a limited play check, the end of the pipeline a full play loop. Kingdom as hub, hunting grounds of their own |
| 0045 | Growth: one class weapon to the end (upgrade, breakthrough, tiers); one rune worn at a time changes every skill and the weapon's look, two alike merge into the next grade, no sockets and no upgrading of runes; levels give stat and skill points, skill points belong to the slot; one more currency per region. Winter comes before the desert. Changes 0020, 0022 |
| 0046 | Health and mana bars, money and weapon beside the hotbar, status window (K); no hunger: health comes back only out of a fight, mana always (`recovery` in the class files), health potions in place of food |
| 0047 | Conditions and effects (`core.rule`): quest rewards and stages, hunting rewards, barriers and boss sites are written with the same parts; a feature registers its own. `/rpgmod unlock give\|take` replaces the barrier command. Changes the JSON of 0023, 0036, 0039, 0040 |
| 0048 | Levels: experience from content (`rpgmod:give_experience`), each level gives some health, attack, mana and 3 stat points, spent on the status window's stats page; all numbers in `growth/player.json`, provisional; other features read `core.GrowthLookup`; the game's own experience is not used |
| 0049 | Skills: up to three slots (Z, X, C) opened by level; one `skills` file per skill, a list of timed parts (dash, strike, look, sound); the class file says which are in the slots; mana and cooldown; skill points belong to the slot. The swordsman has a dash slash and an area slash; numbers provisional |
| 0050 | Runes: kept in the profile, not as items; one is worn and puts its skills into the slots and its look on the weapon; not changed in a fight; two of one merge into the next grade; found in hunting with a rising chance and given by the chief's quest; `burn` and `chain` marks on strikes; the four shipped runes are examples until 0062 |
| 0051 | Weapon tiers and breakthrough: each tier goes to +10 and a breakthrough leads to the next one's +0, never weaker; it needs a condition, money and materials, and the tier limits the grade of rune worn or merged into. New curve that leaps at +3, +6 and +10, costs that grow evenly; hard steel from +6. One currency per region in `data/rpgmod/currencies`, exchanged 100 to 1 both ways. Changes 0022 and 0024 |
| 0052 | Waypoints: `data/rpgmod/waypoints`, found by coming within 12 blocks, used by touching one, free and at once, not in a fight, kept in the profile; drawn with display entities so existing worlds get them. The kingdom square is the hub, with a waypoint and the money changer, who takes over the exchange from the smith (0051) |
| 0053 | First hunting ground: place `forest_hunting` west of the road between the kingdom and the forest village, three zones of packs from easy to a goblin captain, its own path, signs and waypoint. Packs stand beside a trail or in a place and may have a condition (`when`); the goblins on the road only come while the first quest runs. Changes 0035, widens the clearing of 0040 |
| 0054 | Guild requests: `data/rpgmod/requests`, three on the board of the clerk in the kingdom, one at a time, reported for pay, no daily limit; a taken one leads the objective and the quest waits below it; goals are those of quest stages (0036) |
| 0055 | Dungeons: `data/rpgmod/dungeons`, rooms (`structure/room`) put up anew for each group in the empty dimension `rpgmod:dungeon`; waves per room, barred doors, reward for everyone there at the end and more the first time; whoever falls is out; no limit on runs. Gate at the goblin hunting ground; first dungeon is a test. Quests and requests can wait for `dungeon_cleared` |
| 0056 | The loop connected: three guiding quests (provisional, no story) lead through smith, guild request, hunting ground, +3, the chief, the dungeon, +10, breakthrough and a merged rune; conditions `weapon_at_least` and `requests_done`; upgrade costs and experience stretched (table from `tools/balance/table.py`); `tougher` in pack and dungeon files makes the same mob stronger in one place; drawn icons and swords in use. Changes numbers in 0043, 0048, 0051, 0053, 0055 |
| 0061 | Townsfolk: `data/rpgmod/townsfolk`, one file per town, people without a name who stand, sit or walk a way and are never saved; lines over their heads that only that player sees, news (`when`) first and once, and they turn to where they point; right click for the next line, only named npcs open a window. New condition `rpgmod:hunted` (kills counted in the profile). The knight at the training yard; what one does there is 0063 |
| 0063 | Training yard of the kingdom: straw men (`data/rpgmod/dummies`) that show each blow's damage to whoever deals it; the knight's trial (10 blows dodged or parried, 3 hits fail) and the hold (goblins for 90 seconds), `data/rpgmod/training`, each player in a room of their own in the empty dimension `rpgmod:training`; nobody dies there, records are kept, each mark pays once, practice mobs give nothing. Boss files may have `weapon` and `sparring` |
