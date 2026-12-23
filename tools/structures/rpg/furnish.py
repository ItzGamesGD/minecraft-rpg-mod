"""Furnishes every room of a structure (decision 0030).

rooms.py finds the rooms. Each gets a use (home, study, armory, ...) from its size, its floor and what already stands in
it, and pieces of furniture from the theme of the structure. Doorways, stairs and the front of chests stay empty, and
after every piece one must still be able to walk to each remaining spot of the floor.
"""
from __future__ import annotations

from dataclasses import dataclass, field

import kit
from kit import noise, rot_state
from rooms import KINDS, SIDES, Room, name_of, rooms

FOOD = ("bread", "apple", "baked_potato", "honey_bottle", "carrot", "cookie", "pumpkin_pie", "beetroot_soup", "glow_berries", "bowl")
BOOKS = ("book", "writable_book", "paper", "map", "feather", "ink_sac", "compass", "clock", "spyglass", "glass_bottle")
ARMS = ("stone_sword", "wooden_axe", "bow", "arrow", "wooden_sword", "stone_axe", "leather_helmet", "leather_boots", "wooden_spear", "shield")
TOOLS = ("stone_pickaxe", "shears", "brick", "coal", "stone_hoe", "bucket", "flint_and_steel", "stick", "string", "copper_ingot")
BREWS = ("glass_bottle", "spider_eye", "fermented_spider_eye", "sugar", "red_mushroom", "brown_mushroom", "bone", "slime_ball", "honeycomb", "amethyst_shard")
CURIOS = ("amethyst_shard", "copper_ingot", "gold_nugget", "bone", "nautilus_shell", "clay_ball", "brick", "feather", "flint", "lapis_lazuli")


@dataclass
class Theme:
    wood: str = "oak"
    stone: str = "stone_bricks"  # hearths, altars
    rug: tuple = ("red", "white")
    bed: str = "red"
    banner: str = "red"
    plants: tuple = ("potted_poppy", "potted_fern", "potted_blue_orchid", "potted_azure_bluet")
    candle: str = "candle"
    lamp: str = kit.HANG
    chain: str = "iron_chain[axis=y]"
    fire: str = "campfire[lit=true]"
    torch: str = "wall_torch"
    small: tuple = ("store", "study", "bedroom")
    middle: tuple = ("home", "study", "dining", "bedroom")
    large: tuple = ("hall",)
    fill: float = 0.62  # how much of the walls is lined with something
    curios: tuple = CURIOS
    match_wood: bool = True  # take the wood that the room itself is built of


@dataclass
class Piece:
    w: int
    d: int
    blocks: list  # (x, z, up, block, nbt or None): x along the wall, z away from it
    wall: bool = True


# --- pieces. All are drawn against a north wall, their front to the south.

def _pick(options, seed):
    return options[int(seed * 9973) % len(options)]


def _candles(t, seed):
    return f"{t.candle}[candles={1 + int(seed * 97) % 3},lit=true]"


def _top(t, seed):
    """Something small on a table."""
    return _candles(t, seed) if seed % 0.1 < 0.055 or not t.plants else _pick(t.plants, seed)


def _shelf(t, things, seed):
    items = [{"Slot": k, "id": "minecraft:" + _pick(things, (seed * (7 + 3 * k)) % 1), "count": 1} for k in range(3) if (seed * (31 + k)) % 1 < 0.85]
    return f"{t.wood}_shelf[facing=south,powered=false,side_chain=unconnected]", {"id": "minecraft:shelf", "Items": items} if items else None


def _slab(t):
    return f"{t.wood}_slab[type=top]"


def _seat(t, facing):
    return f"{t.wood}_stairs[facing={facing},half=bottom,shape=straight]"


def bookcase(t, room_h, s):
    w, h = 2 + int(s * 50) % 3, min(3, room_h - 1) if room_h > 2 else 2
    out = []
    for x in range(w):
        for y in range(h - (x == w - 1 and s > 0.6 and h > 1)):
            odd = (s * (11 + 5 * x + 3 * y)) % 1
            if odd < 0.28:
                slots = ",".join(f"slot_{k}_occupied={'true' if (odd * (17 + 7 * k)) % 1 < 0.7 else 'false'}" for k in range(6))
                out.append((x, 0, y, f"chiseled_bookshelf[facing=south,{slots}]", None))
            else:
                out.append((x, 0, y, "bookshelf", None))
    if s > 0.6 and h > 1:
        out.append((w - 1, 0, h - 1, _top(t, s), None))
    return Piece(w, 1, out)


def desk(t, room_h, s):
    out = [(0, 0, 0, _slab(t), None), (1, 0, 0, _slab(t), None), (0, 1, 0, _seat(t, "south"), None), (1, 0, 1, _top(t, s), None)]
    if room_h > 2:
        out += [(x, 0, 2, *_shelf(t, BOOKS, (s * (3 + x)) % 1)) for x in range(2)]
    return Piece(2, 2, out)


def bed(t, room_h, s):
    out = [(0, 0, 0, f"{t.bed}_bed[facing=north,occupied=false,part=head]", None), (0, 1, 0, f"{t.bed}_bed[facing=north,occupied=false,part=foot]", None),
           (1, 0, 0, "barrel[facing=south,open=false]", None), (1, 0, 1, _top(t, s), None)]
    return Piece(2, 2, out)


def cot(t, room_h, s):
    return Piece(1, 2, [(0, 0, 0, f"{t.bed}_bed[facing=north,occupied=false,part=head]", None), (0, 1, 0, f"{t.bed}_bed[facing=north,occupied=false,part=foot]", None)])


def kitchen(t, room_h, s):
    out = [(0, 0, 0, "smoker[facing=south,lit=true]", None), (1, 0, 0, _slab(t), None), (2, 0, 0, "water_cauldron[level=3]", None),
           (3, 0, 0, "barrel[facing=up,open=false]", None), (3, 0, 1, _top(t, s), None)]
    if s < 0.35:
        out.append((1, 0, 1, "cake[bites=1]", None))
    if room_h > 2:
        out += [(x, 0, 2, *_shelf(t, FOOD, (s * (5 + x)) % 1)) for x in (1, 2)]
    return Piece(4, 1, out)


def hearth(t, room_h, s):
    if room_h < 3:
        return None
    out = [(0, 0, 0, t.stone, None), (1, 0, 0, t.fire, None), (2, 0, 0, t.stone, None), (0, 0, 1, t.stone, None), (2, 0, 1, t.stone, None)]
    out += [(x, 0, 2, t.stone, None) for x in range(3)]
    out += [(1, 0, y, t.stone, None) for y in range(3, min(room_h, 9))]
    if room_h > 3:
        out += [(0, 0, 3, _candles(t, s), None), (2, 0, 3, _top(t, s), None)]
    return Piece(3, 1, out)


def cabinet(t, room_h, s):
    out = [(0, 0, 0, "barrel[facing=south,open=false]", None), (1, 0, 0, "barrel[facing=south,open=false]", None)]
    if room_h > 2:
        out += [(0, 0, 1, *_shelf(t, t.curios, s)), (1, 0, 1, _top(t, s), None)]
    else:
        out.append((int(s * 10) % 2, 0, 1, _top(t, s), None))
    return Piece(2, 1, out)


def crates(t, room_h, s):
    out = [(0, 0, 0, "barrel[facing=up,open=false]", None), (1, 0, 0, _pick(("barrel[facing=south,open=false]", "composter[level=0]", "hay_block[axis=x]"), s), None)]
    if s > 0.3:
        out.append((0, 0, 1, "barrel[facing=south,open=false]", None))
    if s > 0.7:
        out.append((1, 1, 0, "barrel[facing=up,open=false]", None))
    return Piece(2, 2 if s > 0.7 else 1, out)


def pot(t, room_h, s):
    if s < 0.5:
        return Piece(1, 1, [(0, 0, 0, "decorated_pot[cracked=false,facing=south,waterlogged=false]", None)])
    return Piece(1, 1, [(0, 0, 0, "barrel[facing=up,open=false]", None), (0, 0, 1, _pick(t.plants, s) if t.plants else _candles(t, s), None)])


def armory(t, room_h, s):
    out = [(0, 0, 0, "grindstone[face=floor,facing=south]", None), (1, 0, 0, "barrel[facing=up,open=false]", None), (2, 0, 0, "smithing_table", None)]
    out += [(x, 0, 1 if x != 1 else 2, *_shelf(t, ARMS, (s * (3 + x)) % 1)) for x in range(3) if room_h > 2 or x != 1]
    return Piece(3, 1, out)


def smithy(t, room_h, s):
    out = [(0, 0, 0, "blast_furnace[facing=south,lit=true]", None), (1, 0, 0, "lava_cauldron" if s < 0.5 else "water_cauldron[level=3]", None),
           (2, 0, 0, "anvil[facing=east]", None)]
    if room_h > 2:
        out += [(x, 0, 2, *_shelf(t, TOOLS, (s * (3 + x)) % 1)) for x in (1, 2)]
    return Piece(3, 1, out)


def alchemy(t, room_h, s):
    out = [(0, 0, 0, _slab(t), None), (0, 0, 1, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]", None),
           (1, 0, 0, _slab(t), None), (1, 0, 1, _candles(t, s), None), (2, 0, 0, "water_cauldron[level=2]", None)]
    if room_h > 2:
        out += [(x, 0, 2, *_shelf(t, BREWS, (s * (3 + x)) % 1)) for x in (0, 1)]
    return Piece(3, 1, out)


def altar(t, room_h, s):
    out = [(0, 0, 0, t.stone, None), (1, 0, 0, t.stone, None), (2, 0, 0, t.stone, None), (0, 0, 1, _candles(t, s), None), (2, 0, 1, _candles(t, s + 0.3), None),
           (1, 0, 1, "decorated_pot[cracked=false,facing=south,waterlogged=false]", None)]
    out += [(x, 1, 0, f"{t.rug[0]}_carpet", None) for x in range(3)]
    return Piece(3, 2, out)


def bench(t, room_h, s):
    return Piece(2 + int(s * 10) % 2, 1, [(x, 0, 0, _seat(t, "north"), None) for x in range(2 + int(s * 10) % 2)])


def loom(t, room_h, s):
    c = _pick(t.rug, s)
    return Piece(2, 1, [(0, 0, 0, "loom[facing=south]", None), (1, 0, 0, f"{c}_wool", None), (1, 0, 1, f"{t.rug[-1]}_carpet", None)])


def straw(t, room_h, s):
    """A place to sleep for those without beds."""
    return Piece(2, 2, [(0, 0, 0, "hay_block[axis=x]", None), (0, 1, 0, f"{t.rug[0]}_carpet", None), (1, 1, 0, f"{t.rug[-1]}_carpet", None), (1, 0, 0, f"{t.rug[0]}_carpet", None)])


def bones(t, room_h, s):
    return Piece(1, 1, [(0, 0, 0, "bone_block[axis=y]", None), (0, 0, 1, f"skeleton_skull[powered=false,rotation={int(s * 16)}]", None)])


def map_table(t, room_h, s):
    return Piece(2, 1, [(0, 0, 0, "cartography_table", None), (1, 0, 0, _slab(t), None), (1, 0, 1, _candles(t, s), None)])


def music(t, room_h, s):
    return Piece(1, 1, [(0, 0, 0, "jukebox[has_record=false]", None), (0, 0, 1, _candles(t, s), None)])


# use -> wall pieces, most wanted first, with how many of each at most; whether there is a table; whether there is a rug
USES = {
    "home": (((bed, 1), (hearth, 1), (kitchen, 1), (cabinet, 2), (desk, 1), (bookcase, 1), (pot, 2)), True, True),
    "bedroom": (((bed, 2), (desk, 1), (bookcase, 1), (cabinet, 2), (loom, 1), (pot, 2)), False, True),
    "dining": (((hearth, 1), (kitchen, 1), (cabinet, 2), (bench, 2), (crates, 1), (music, 1), (pot, 2)), True, True),
    "study": (((bookcase, 4), (desk, 2), (map_table, 1), (cabinet, 1), (bench, 1), (pot, 2)), True, True),
    "store": (((crates, 6), (cabinet, 2), (pot, 2)), False, False),
    "armory": (((armory, 3), (crates, 2), (bench, 1), (map_table, 1)), True, False),
    "smithy": (((smithy, 2), (armory, 1), (crates, 2), (cabinet, 1)), False, False),
    "barracks": (((cot, 6), (crates, 2), (armory, 1), (bench, 1)), True, False),
    "alchemy": (((alchemy, 2), (bookcase, 2), (cabinet, 2), (desk, 1), (pot, 1)), False, True),
    "chapel": (((altar, 1), (bench, 6), (pot, 3), (bookcase, 1)), False, True),
    "hall": (((hearth, 2), (bench, 8), (bookcase, 3), (cabinet, 4), (pot, 8), (map_table, 1)), True, True),
    "den": (((straw, 4), (crates, 3), (bones, 2), (kitchen, 1)), False, False),
    "tomb": (((pot, 8), (altar, 1), (bones, 3)), False, False),
}

ELF = Theme("birch", "calcite", ("green", "white"), "green", "green", ("potted_flowering_azalea_bush", "potted_lily_of_the_valley", "potted_blue_orchid", "potted_allium"),
            "white_candle", torch="copper_wall_torch", small=("study", "store", "bedroom"), middle=("study", "bedroom", "dining", "alchemy"))
EMPIRE = Theme("dark_oak", "stone_bricks", ("blue", "white"), "blue", "blue", small=("store", "bedroom", "study"), middle=("home", "study", "dining", "home"))
FORT = Theme("spruce", "stone_bricks", ("blue", "gray"), "gray", "blue", ("potted_fern", "potted_dead_bush"), small=("store", "armory"), middle=("barracks", "armory", "dining", "store"),
             large=("barracks", "hall"))
VILLAGE = Theme("spruce", "cobblestone", ("red", "white"), "red", "red", small=("store", "bedroom"), middle=("home", "dining", "home"), large=("dining",))
WIZARD = Theme("dark_oak", "polished_deepslate", ("purple", "blue"), "purple", "purple", ("potted_crimson_fungus", "potted_warped_fungus", "potted_allium", "potted_fern"),
               "purple_candle", small=("alchemy", "study"), middle=("study", "alchemy", "study", "bedroom"), large=("study", "hall"))
ORC = Theme("spruce", "cobbled_deepslate", ("red", "black"), "black", "red", ("potted_dead_bush", "potted_red_mushroom"), small=("store", "den"), middle=("den", "armory", "store", "dining"),
            large=("dining", "armory"))
GOBLIN = Theme("spruce", "cobblestone", ("brown", "green"), "brown", "green", ("potted_brown_mushroom", "potted_red_mushroom"), small=("den", "store"), middle=("den", "store"), large=("den",), fill=0.5)
DEMON = Theme("crimson", "polished_blackstone_bricks", ("red", "black"), "red", "red", ("potted_crimson_fungus", "potted_wither_rose", "potted_crimson_roots"), "red_candle",
              kit.SOUL_HANG, fire="soul_campfire[lit=true]", torch="soul_wall_torch", small=("store", "armory", "alchemy"), middle=("armory", "alchemy", "barracks", "study"),
              large=("hall", "chapel"))
VAMPIRE = Theme("dark_oak", "polished_blackstone_bricks", ("red", "black"), "red", "red", ("potted_wither_rose", "potted_poppy", "potted_dead_bush"), "red_candle",
                small=("bedroom", "store"), middle=("study", "dining", "bedroom", "alchemy"))
ICE = Theme("birch", "packed_ice", ("light_blue", "white"), "light_blue", "light_blue", ("potted_blue_orchid", "potted_azure_bluet", "potted_oxeye_daisy"), "light_blue_candle",
            kit.SOUL_HANG, fire="soul_campfire[lit=true]", torch="soul_wall_torch", small=("study", "store"), middle=("study", "bedroom", "dining", "chapel"), match_wood=False)
DESERT = Theme("acacia", "cut_sandstone", ("orange", "white"), "orange", "orange", ("potted_cactus", "potted_dead_bush", "potted_acacia_sapling"), "orange_candle",
               small=("store", "bedroom", "store"), middle=("home", "dining", "home", "study"))
TOMB = Theme("acacia", "chiseled_sandstone", ("orange", "red"), "orange", "orange", ("potted_dead_bush",), "orange_candle", small=("tomb",), middle=("tomb",), large=("tomb",), fill=0.45)
CRYPT = Theme("dark_oak", "stone_bricks", ("gray", "black"), "black", "black", ("potted_wither_rose", "potted_dead_bush"), small=("tomb",), middle=("tomb",), large=("tomb",), fill=0.45,
              lamp=kit.SOUL_HANG, torch="soul_wall_torch")
NORTH = Theme("spruce", "cobblestone", ("red", "white"), "white", "red", ("potted_spruce_sapling", "potted_fern"), small=("store", "bedroom"), middle=("home", "dining"), large=("dining",))
DWARF = Theme("dark_oak", "polished_deepslate", ("orange", "gray"), "orange", "orange", ("potted_brown_mushroom",), small=("store", "smithy"), middle=("smithy", "store", "dining", "armory"),
              large=("smithy", "dining"))
FAIRY = Theme("cherry", "smooth_quartz", ("pink", "white"), "pink", "pink", ("potted_pink_tulip", "potted_red_mushroom", "potted_allium", "potted_cherry_sapling"), "pink_candle",
              small=("bedroom", "home"), middle=("home", "bedroom"))
WITCH = Theme("mangrove", "cobblestone", ("purple", "green"), "purple", "purple", ("potted_red_mushroom", "potted_brown_mushroom", "potted_mangrove_propagule"), "green_candle",
              small=("alchemy",), middle=("alchemy",), large=("alchemy",))
SHIP = Theme("spruce", "copper_block", ("red", "white"), "red", "red", ("potted_fern",), small=("store", "store", "barracks"), middle=("store", "barracks", "dining"))

THEMES = {
    "world_tree": ELF, "moon_tower": ELF, "lost_temple": ELF, "elf_waystation": ELF, "treehouse_village": ELF, "dryad_grove": ELF,
    "imperial_capital": EMPIRE, "beacon_tower": FORT, "imperial_watchtower": FORT, "border_fort": FORT, "ruined_watchtower": FORT,
    "windmill": VILLAGE, "farmstead": VILLAGE, "roadside_inn": VILLAGE, "hobbit_burrows": VILLAGE, "merchant_caravan": VILLAGE,
    "wizard_town": WIZARD, "wizard_tower": WIZARD, "hermit_tower": WIZARD, "floating_isle": WIZARD, "witch_hut": WITCH, "mushroom_village": FAIRY,
    "orc_fortress": ORC, "orc_camp": ORC, "goblin_den": GOBLIN, "bandit_camp": GOBLIN,
    "demon_citadel": DEMON, "ember_spire": DEMON, "demon_gate": DEMON, "vampire_manor": VAMPIRE, "graveyard": CRYPT,
    "ice_palace": ICE, "frost_tower": ICE, "oasis_city": DESERT, "desert_watch": DESERT, "sun_obelisk": DESERT, "nomad_camp": DESERT,
    "great_pyramid": TOMB, "lone_sphinx": TOMB, "buried_temple": TOMB, "viking_village": NORTH, "hunter_lodge": NORTH, "ice_fisher": NORTH,
    "dwarf_mine": DWARF, "dwarf_outpost": DWARF, "dwarf_forge_town": DWARF, "airship_wreck": SHIP, "frozen_ship": SHIP,
}
CAMP = Theme("spruce", "cobblestone", ("green", "brown"), "green", "green", ("potted_fern", "potted_spruce_sapling", "potted_brown_mushroom"), small=("store", "barracks"),
             middle=("barracks", "home"), large=("dining",))
THEMES["forest_camp"] = CAMP
THEMES["forest_village"] = VILLAGE
# Left alone: nests, holes and what is meant to be bare.
BARE = {"forest_glade", "sandworm_bones", "scorpion_pit", "spider_nest", "salamander_nest", "dragon_nest", "griffin_nest", "mammoth_bones", "meteor"}


class Furnisher:
    def __init__(self, c: kit.Canvas, room: Room, theme: Theme, seed: int):
        self.c, self.room, self.seed = c, room, seed
        self.blocked: set = set()
        self.dressed: set = set()  # carpets
        self.t = self._matched(theme)
        self.count = 0

    def _matched(self, theme: Theme) -> Theme:
        """The theme with the wood that is under one's feet or in the walls here."""
        if not theme.match_wood:
            return theme
        votes: dict[str, int] = {}
        a, y = self.c.a, self.room.y
        for x, z in self.room.cells:
            for dx, dy, dz in ((0, -1, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1)):
                name = name_of(a[min(max(x + dx, 0), a.shape[0] - 1), y + dy, min(max(z + dz, 0), a.shape[2] - 1)])
                for wood in ("dark_oak", "pale_oak", "oak", "spruce", "birch", "jungle", "acacia", "mangrove", "cherry", "crimson", "warped"):
                    if name.startswith((wood + "_planks", wood + "_log", "stripped_" + wood)):
                        votes[wood] = votes.get(wood, 0) + 1
                        break
        if not votes or max(votes.values()) < 5:
            return theme
        import dataclasses
        return dataclasses.replace(theme, wood=max(sorted(votes), key=votes.get))

    def rnd(self, *k) -> float:
        k = (*k, 0, 0, 0)[:3]
        return float(noise(k[0] * 7 + self.room.y, k[1] * 13 + self.seed, k[2] * 17 + self.room.area, self.seed + 91))

    # --- placing

    def _solid_wall(self, x, z, y):
        a = self.c.a
        return 0 <= x < a.shape[0] and 0 <= z < a.shape[2] and KINDS.full[a[x, y, z]]

    def _open(self, x, z, up):
        """Whether the layer `up` above the floor is free here."""
        return up < self.room.height[(x, z)] and self.c.a[x, self.room.y + up, z] == self.air

    @property
    def air(self):
        return kit.idx("air")

    def walkable(self, without) -> bool:
        """Whether the rest of the floor still hangs together and every doorway is on it."""
        rest = self.room.cells - self.blocked - without
        if self.room.keep & without or not rest or any(not cells & rest for cells in self.room.things.values()):
            return False
        front, seen = [next(iter(self.room.keep & rest), None) or next(iter(rest))], set()
        seen.add(front[0])
        while front:
            x, z = front.pop()
            for dx, dz in SIDES.values():
                n = (x + dx, z + dz)
                if n in rest and n not in seen:
                    seen.add(n)
                    front.append(n)
        return len(seen) == len(rest)

    def put(self, piece: Piece, x, z, side) -> bool:
        """Sets the piece down with its left back corner at (x, z), its front toward `side`."""
        turns = ("south", "west", "north", "east").index(side)
        cells, taken = [], set()
        for px, pz, up, block, nbt in piece.blocks:
            qx, qz = px, pz
            for _ in range(turns):
                qx, qz = -qz, qx
            at = (x + qx, z + qz)
            soft = KINDS.is_soft(block)
            if at not in self.room.cells or at in self.blocked or not self._open(*at, up):
                return False
            if up == 0 and not soft:
                if at in self.room.keep or at in self.dressed:
                    return False
                taken.add(at)
            if up == 0 and soft and at in self.dressed:
                return False
            if piece.wall and pz == 0:
                bx, bz = at[0] - SIDES[side][0], at[1] - SIDES[side][1]
                if not self._solid_wall(bx, bz, self.room.y + up) or (up == 0 and not self._solid_wall(bx, bz, self.room.y)):
                    return False
            cells.append((at, up, rot_state(block, turns), nbt))
        if taken and not self.walkable(taken):
            return False
        for (cx, cz), up, block, nbt in cells:
            spot = (cx - self.c.rx, self.room.y + up - self.c.down, cz - self.c.rz)
            self.c.set(*spot, block, nbt)
            if up == 0 and (cx, cz) not in taken:
                self.dressed.add((cx, cz))
        self.blocked |= taken
        self.count += 1
        return True

    def walls(self):
        """Places along the walls: (x, z, side one looks at with the back to the wall)."""
        spots = []
        for x, z in sorted(self.room.cells):
            for side, (dx, dz) in SIDES.items():
                if (x - dx, z - dz) not in self.room.cells and self._solid_wall(x - dx, z - dz, self.room.y):
                    spots.append((x, z, side))
        return sorted(spots, key=lambda s: self.rnd(s[0], s[1], len(s[2])))

    def is_tent(self, spots) -> bool:
        """Cloth walls: no place for a chimney."""
        cloth = sum(name_of(self.c.a[x - SIDES[side][0], self.room.y, z - SIDES[side][1]]).endswith("_wool") for x, z, side in spots)
        return cloth * 2 > len(spots)

    # --- what goes where

    def use(self) -> str:
        near = set()
        a, y = self.c.a, self.room.y
        for x, z in self.room.cells:
            for dx, dz in SIDES.values():
                if 0 <= x + dx < a.shape[0] and 0 <= z + dz < a.shape[2]:
                    near.add(name_of(a[x + dx, y, z + dz]))
        if near & {"anvil", "blast_furnace"} and "smithing_table" in near | {"smithing_table"} and "anvil" in near:
            return "smithy"
        if any(n.endswith("_bed") for n in near):
            return "home" if self.room.area >= 14 and "furnace" in near else "bedroom"
        if near & {"enchanting_table", "lectern"}:
            return "study"
        if near & {"brewing_stand"}:
            return "alchemy"
        options = self.t.small if self.room.area < 14 else self.t.middle if self.room.area < 130 else self.t.large
        return options[int(self.rnd(5) * len(options)) % len(options)]

    def furnish(self) -> str:
        use = self.use()
        wanted, table, rug = USES[use]
        spots = self.walls()
        if self.is_tent(spots):
            wanted = tuple(w for w in wanted if w[0] is not hearth)
        high = lambda s: self.room.height[(s[0], s[1])]
        goal = len(spots) * self.t.fill - len(self.room.things)
        if use == "tomb" and self.room.area >= 40:
            self.sarcophagus()
        if self.room.area >= 200 and use in ("hall", "dining", "study", "barracks", "armory", "chapel", "smithy"):
            self.hall(use)
        elif table and self.room.area >= 24:
            self.table(1 if self.room.area < 90 else 2)
        used = 0
        big = max(1, round(self.room.area / 90))
        for turn in range(3):
            for n, (make, most) in enumerate(wanted):
                for k in range(most * big if turn else 1):
                    if used >= goal:
                        break
                    s = self.rnd(n + 20 * turn, k, 3)
                    for spot in spots:
                        if (spot[0], spot[1]) in self.blocked:
                            continue
                        piece = make(self.t, high(spot), s)
                        if piece and self.put(piece, *spot):
                            used += piece.w
                            break
                    else:
                        break
        self.banners(spots, use)
        if rug and 16 <= self.room.area < 200:
            self.rug()
        self.lights(spots)
        return use

    def hall(self, use):
        """A great room: a runner of carpet down the middle and rows of long tables, benches or workbenches beside it."""
        xs, zs = zip(*self.room.cells)
        along_x = max(xs) - min(xs) >= max(zs) - min(zs)
        mx, mz = (round(v) for v in self.room.middle())
        long = max(xs) - min(xs) if along_x else max(zs) - min(zs)
        at = (lambda i, j: (mx + i, mz + j)) if along_x else (lambda i, j: (mx + j, mz + i))
        a, b = self.t.rug[0], self.t.rug[-1]
        side, back = ("south", "north") if along_x else ("east", "west")
        n = 0
        for i in range(-long // 2 + 3, long // 2 - 6, 8):
            for j in (3, 8, -7, -12):
                s = self.rnd(i, j, 4)
                if use == "chapel" or use == "study" and (n % 3 == 2):
                    rows = [[(x, z, 0, _seat(self.t, "north"), None) for x in range(5)] for z in (0, 2)]
                    blocks = rows[0] + rows[1]
                elif use == "smithy":
                    blocks = [(0, 1, 0, "anvil[facing=east]", None), (2, 1, 0, "smithing_table", None), (3, 1, 0, "water_cauldron[level=3]", None), (4, 1, 0, "grindstone[face=floor,facing=south]", None)]
                elif use == "barracks":
                    blocks = [q for x in (0, 2, 4) for q in ((x, 0, 0, f"{self.t.bed}_bed[facing=north,occupied=false,part=head]", None), (x, 1, 0, f"{self.t.bed}_bed[facing=north,occupied=false,part=foot]", None))]
                    blocks += [(x, 0, 0, "barrel[facing=up,open=false]", None) for x in (1, 3)]
                else:
                    blocks = []
                    for x in range(6):
                        blocks += [(x, 1, 0, _slab(self.t), None), (x, 0, 0, _seat(self.t, "north"), None), (x, 2, 0, _seat(self.t, "south"), None)]
                        if (x + n) % 2 == 0:
                            blocks.append((x, 1, 1, _top(self.t, (s + x * 0.17) % 1), None))
                # A little to one side if something is in the way.
                for di, dj in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1), (2, 0), (2, 1), (-2, 0), (1, 1), (0, 2), (3, 0)):
                    x, z = at(i + di, j + dj)
                    if self.put(Piece(6, 3, blocks, wall=False), x if along_x else x + 2, z, "south" if along_x else "west"):
                        break
                n += 1
        for i in range(-long // 2 + 1, long // 2):
            for j in range(-1, 2):
                p = at(i, j)
                if p in self.room.cells and p not in self.blocked and p not in self.dressed and self._open(*p, 0):
                    self.c.set(p[0] - self.c.rx, self.room.y - self.c.down, p[1] - self.c.rz, f"{a if j else b}_carpet")
                    self.dressed.add(p)
        # Chandeliers in two rows.
        for i in range(-long // 2 + 4, long // 2 - 2, 7):
            for j in (-5, 5):
                self.chandelier(*at(i, j))

    def sarcophagus(self):
        """Someone important lies in the middle, with pots and lights around."""
        mx, mz = (round(v) for v in self.room.middle())
        for x, z in sorted(self.room.cells, key=lambda p: (abs(p[0] - mx) + abs(p[1] - mz), p))[:80]:
            cut = self.t.stone.replace("chiseled_", "smooth_")
            blocks = [(i, 0, 0, self.t.stone, None) for i in range(4)] + [(i, 0, 1, f"{cut}_slab[type=bottom]" if "sandstone" in cut else "stone_brick_slab[type=bottom]", None) for i in range(4)]
            if self.put(Piece(4, 1, blocks, wall=False), x, z, "south"):
                break
        else:
            return
        for n, (dx, dz) in enumerate(((-3, -3), (6, -3), (-3, 3), (6, 3), (1, -4), (2, 4), (-5, 0), (8, 0))):
            s = self.rnd(n, 2, 6)
            lit = [(0, 0, 0, self.t.stone, None), (0, 0, 1, _candles(self.t, s), None)]
            urn = [(0, 0, 0, "decorated_pot[cracked=false,facing=south,waterlogged=false]", None)]
            for ox, oz in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1)):
                if self.put(Piece(1, 1, urn if n < 4 else lit, wall=False), x + dx + ox, z + dz + oz, "south"):
                    break

    def chandelier(self, x, z):
        """A cross of beams on a chain, a lamp under each end."""
        arms = [(x + dx, z + dz) for dx, dz in SIDES.values()]
        if not {(x, z), *arms} <= set(self.room.cells):
            return
        h = self.room.height[(x, z)]
        up = min(h - 2, 6)
        if up < 4 or not self._ceiling(x, z, h) or not all(self._open(*p, u) for p in ((x, z), *arms) for u in (up, up - 1)):
            return
        spot = lambda p, u: (p[0] - self.c.rx, self.room.y + u - self.c.down, p[1] - self.c.rz)
        for u in range(up + 1, h):
            self.c.set(*spot((x, z), u), self.t.chain)
        self.c.set(*spot((x, z), up), f"{self.t.wood}_fence[east=true,north=true,south=true,west=true]")
        for (dx, dz), p in zip(SIDES.values(), arms):
            to = {(0, 1): "north", (0, -1): "south", (1, 0): "west", (-1, 0): "east"}[(dx, dz)]
            self.c.set(*spot(p, up), f"{self.t.wood}_fence[{to}=true]")
            self.c.set(*spot(p, up - 1), self.t.lamp)

    def table(self, most):
        """Tables with chairs on both sides, near the middle, with room to walk around."""
        mx, mz = self.room.middle()
        spots = sorted(self.room.cells, key=lambda p: (round(abs(p[0] - mx) + abs(p[1] - mz)), p))
        done = 0
        for x, z in spots[: 60 * most]:
            if done >= most:
                return
            for side in ("south", "east"):
                along = (1, 0) if side == "south" else (0, 1)
                for long in ((4, 3, 2) if self.room.area > 40 else (2, 1)):
                    cross = (along[1], along[0])
                    around = {(x + along[0] * i + cross[0] * j, z + along[1] * i + cross[1] * j) for i in range(-1, long + 1) for j in range(-2, 3)}
                    if not around <= self.room.cells - self.blocked or self.room.height[(x, z)] < 3:
                        continue
                    s = self.rnd(x, z, 8)
                    blocks = []
                    for i in range(long):
                        blocks += [(i, 1, 0, _slab(self.t), None), (i, 0, 0, _seat(self.t, "north"), None), (i, 2, 0, _seat(self.t, "south"), None)]
                        if (i + int(s * 10)) % 2 == 0:
                            blocks.append((i, 1, 1, _top(self.t, (s + i * 0.13) % 1), None))
                    # Drawn from the row of chairs at the back.
                    bx, bz = x - cross[0], z - cross[1]
                    if side == "east":
                        bx, bz = x + cross[0], z
                        ok = self.put(Piece(long, 3, blocks, wall=False), bx, bz, "west")
                    else:
                        ok = self.put(Piece(long, 3, blocks, wall=False), bx, bz, "south")
                    if ok:
                        done += 1
                        break
                else:
                    continue
                break

    def rug(self):
        """A bordered carpet on the free floor in the middle."""
        free = self.room.cells - self.blocked - self.dressed
        mx, mz = (round(v) for v in self.room.middle())
        reach = 2 if self.room.area < 60 else 3 if self.room.area < 200 else 5
        a, b = self.t.rug[0], self.t.rug[-1]
        for x in range(mx - reach, mx + reach + 1):
            for z in range(mz - reach, mz + reach + 1):
                if (x, z) not in free or (x, z) in self.room.keep and self.room.area < 40:
                    continue
                edge = max(abs(x - mx), abs(z - mz))
                color = b if edge == reach - 1 or edge == 0 else a
                self.c.set(x - self.c.rx, self.room.y - self.c.down, z - self.c.rz, f"{color}_carpet")
                self.dressed.add((x, z))

    def banners(self, spots, use):
        if use not in ("hall", "armory", "barracks", "chapel", "dining") or self.room.area < 30:
            return
        last = []
        for x, z, side in spots:
            up = 2 if self.room.height[(x, z)] > 3 else 1
            if any(abs(x - p) + abs(z - q) < 5 for p, q in last) or not self._open(x, z, up) or not self._open(x, z, up - 1):
                continue
            if (x, z) in self.blocked and self.c.a[x, self.room.y + 1, z] != self.air:
                continue
            dx, dz = SIDES[side]
            if self._solid_wall(x - dx, z - dz, self.room.y + up):
                self.c.banner(x - self.c.rx, self.room.y + up - self.c.down, z - self.c.rz, side, self.t.banner)
                last.append((x, z))
            if len(last) >= 2 + self.room.area // 60:
                return

    def lights(self, spots):
        """Enough lamps to see the furniture: from the ceiling where it is high, else on the wall."""
        a, y = self.c.a, self.room.y
        lit = []
        KINDS.refresh()
        for x, z in self.room.cells:
            for up in range(min(self.room.height[(x, z)] + 1, a.shape[1] - y)):
                if KINDS.light[a[x, y + up, z]]:
                    lit.append((x, z))
                    break
        far = lambda x, z, d: all(abs(x - p) + abs(z - q) > d for p, q in lit)
        mx, mz = self.room.middle()
        for x, z in sorted(self.room.cells, key=lambda p: (round(abs(p[0] - mx) + abs(p[1] - mz)), p)):
            h = self.room.height[(x, z)]
            if h >= 4 and far(x, z, 7) and self._ceiling(x, z, h) and all(self._open(x, z, u) for u in range(2, h)):
                n = max(0, h - 1 - 3) if h < 9 else h - 5
                self.c.hang(x - self.c.rx, y + h - 1 - self.c.down, z - self.c.rz, n, self.t.lamp, self.t.chain)
                lit.append((x, z))
        for x, z, side in spots:
            dx, dz = SIDES[side]
            if far(x, z, 6) and (x, z) not in self.blocked and self._open(x, z, 1) and self._solid_wall(x - dx, z - dz, y + 1):
                self.c.set(x - self.c.rx, y + 1 - self.c.down, z - self.c.rz, f"{self.t.torch}[facing={side}]")
                lit.append((x, z))

    def _ceiling(self, x, z, h):
        return self.room.y + h < self.c.a.shape[1] and KINDS.full[self.c.a[x, self.room.y + h, z]]


def furnish(id: str, c: kit.Canvas, report=None) -> int:
    """Furnishes the whole canvas. Returns how many pieces were set down."""
    if id in BARE:
        return 0
    theme, pieces = THEMES.get(id, VILLAGE), 0
    for n, room in enumerate(rooms(c)):
        f = Furnisher(c, room, theme, n + 1)
        use = f.furnish()
        pieces += f.count
        if report is not None:
            report.append((room, use, f.count))
    return pieces
