package dev.itzgamesgd.rpgmod.gametest.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.SlotGround;
import dev.itzgamesgd.rpgmod.zone.structure.EveryChunkPlacement;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Decision 0015 checks, in the RPG dimension of the GameTest server: every template holds only blocks this version has,
 * each place gets its structure, reserved ones stay empty and other structures keep off them (decision 0016), scattered ones keep to their regions and clear of borders, places and
 * landmarks, and what stands in the world is what the templates say.
 */
public final class RpgStructureGameTests {
    /** One structure standing in the world. */
    record Standing(String id, SiteStructure structure, BlockPos middle, Rotation rotation) {
    }

    /** What stands where on the shipped map. Decision 0016 must not move anything that was already there. */
    private static final Map<String, String> STANDS = Map.ofEntries(
            Map.entry("forest_town", "world_tree 0, 70, 0 NONE"),
            Map.entry("forest_start", "forest_glade -150, 66, -215 NONE"),
            Map.entry("forest_village", "forest_village 0, 69, -596 NONE"),
            Map.entry("forest_clearing", "bandit_clearing 41, 76, -833 NONE"),
            Map.entry("forest_hideout", "bandit_hideout 150, 72, -745 CLOCKWISE_90"),
            Map.entry("forest_stones", "trading_stones 205, 70, -608 CLOCKWISE_90"),
            Map.entry("forest_hunting", "goblin_hunting_ground -176, 74, -791 COUNTERCLOCKWISE_90"),
            Map.entry("forest_tower", "moon_tower 503, 68, -1 NONE"),
            Map.entry("forest_rest", "forest_rest 317, 78, 189 NONE"),
            Map.entry("mage_tower", "mage_tower 99, 76, 758 NONE"),
            Map.entry("forest_boss", "lost_temple -324, 76, 444 NONE"),
            Map.entry("plains_town", "imperial_capital -1, 68, -1199 NONE"),
            Map.entry("plains_mine", "sapphire_mine 519, 70, -1480 NONE"),
            Map.entry("plains_tower", "beacon_tower -493, 68, -1518 NONE"),
            Map.entry("plains_boss", "orc_fortress -1, 69, -1822 NONE"),
            Map.entry("volcano_tower", "ember_spire 1517, 71, -493 NONE"),
            Map.entry("volcano_boss", "demon_citadel 1821, 79, -1 NONE"),
            Map.entry("winter_town", "wizard_town 0, 108, 1198 NONE"),
            Map.entry("winter_tower", "frost_tower 492, 104, 1517 NONE"),
            Map.entry("winter_boss", "ice_palace 0, 134, 1821 NONE"),
            Map.entry("desert_town", "oasis_city -1199, 84, 0 NONE"),
            Map.entry("desert_tower", "sun_obelisk -1518, 84, 492 NONE"),
            Map.entry("desert_boss", "great_pyramid -1822, 77, 0 NONE"));

    private static final Set<Block> VEINED = Set.of(Blocks.STONE, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE, Blocks.TUFF,
            Blocks.DEEPSLATE, Blocks.DIRT);

    private static Map<String, SiteStructure> sites(RpgTerrainGameTests.World w) {
        Map<String, SiteStructure> sites = new TreeMap<>();
        for (Map.Entry<ResourceKey<Structure>, Structure> e : w.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).entrySet()) {
            if (e.getValue() instanceof SiteStructure site) sites.put(e.getKey().identifier().getPath(), site);
        }
        return sites;
    }

    private static CompoundTag read(Identifier template) {
        String path = "/data/" + template.getNamespace() + "/structure/" + template.getPath() + ".nbt";
        try (InputStream in = RpgStructureGameTests.class.getResourceAsStream(path)) {
            if (in == null) throw new AssertionError("no file " + path);
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (java.io.IOException e) {
            throw new AssertionError(path + ": " + e, e);
        }
    }

    /** The template's palette. Fails on a block or property that does not exist, which the game itself would skip silently. */
    private static List<BlockState> palette(Identifier template, CompoundTag tag) {
        List<BlockState> states = new ArrayList<>();
        ListTag list = tag.getListOrEmpty("palette");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            Identifier name = Identifier.parse(entry.getStringOr("id", ""));
            if (!BuiltInRegistries.BLOCK.containsKey(name)) throw new AssertionError(template + " uses unknown block " + name);
            BlockState state = BuiltInRegistries.BLOCK.getValue(name).defaultBlockState();
            CompoundTag properties = entry.getCompoundOrEmpty("properties");
            for (String key : properties.keySet()) state = with(template, state, key, properties.getStringOr(key, ""));
            states.add(state);
        }
        return states;
    }

    private static BlockState with(Identifier template, BlockState state, String key, String value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(key);
        if (property == null) throw new AssertionError(template + ": " + state.getBlock() + " has no property " + key);
        return set(template, state, property, value);
    }

    private static <T extends Comparable<T>> BlockState set(Identifier template, BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow(
                () -> new AssertionError(template + ": " + state.getBlock() + " " + property.getName() + " cannot be " + value)));
    }

    @GameTest
    public void everyTemplateUsesRealBlocksAndLoot(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        Map<String, SiteStructure> sites = sites(w);
        Set<String> loot = new TreeSet<>();
        Set<Block> used = new HashSet<>();
        sites.forEach((id, site) -> {
            List<SiteStructure.Part> parts = new ArrayList<>(site.parts());
            parts.add(site.foundation().part());
            for (SiteStructure.Part part : parts) {
                CompoundTag tag = read(part.template());
                palette(part.template(), tag).forEach(s -> used.add(s.getBlock()));
                ctx.assertTrue(w.level().getStructureTemplateManager().get(part.template()).isPresent(), "the game does not find " + part.template());
                ListTag blocks = tag.getListOrEmpty("blocks");
                for (int i = 0; i < blocks.size(); i++) {
                    String table = blocks.getCompoundOrEmpty(i).getCompoundOrEmpty("nbt").getStringOr("LootTable", "");
                    if (!table.isEmpty()) loot.add(table);
                }
            }
        });
        for (String table : loot) {
            ctx.assertTrue(w.level().getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE)
                    .get(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(table))).isPresent(), "no loot table " + table);
        }
        System.out.println("RPG_STRUCTURE " + sites.size() + " structures, " + used.size() + " kinds of block, loot " + loot);
        ctx.assertTrue(sites.size() >= 60, "only " + sites.size() + " structures");
        ctx.succeed();
    }

    private static List<Standing> startsAt(RpgTerrainGameTests.World w, Map<String, SiteStructure> sites, ChunkPos pos) {
        ChunkAccess chunk = w.level().getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS);
        List<Standing> found = new ArrayList<>();
        sites.forEach((id, site) -> {
            StructureStart start = chunk.getStartForStructure(site);
            if (start == null || !start.isValid()) return;
            CompoundTag tag = start.getPieces().getFirst().createTag(StructurePieceSerializationContext.fromLevel(w.level()));
            found.add(new Standing(id, site, tag.read("Middle", BlockPos.CODEC).orElseThrow(), tag.read("Rotation", Rotation.CODEC).orElseThrow()));
        });
        return found;
    }

    /** A chunk after the game has joined its fences and stairs and dropped what hangs on nothing, as when a player comes near. */
    private static ChunkAccess settled(RpgTerrainGameTests.World w, ChunkPos pos) {
        LevelChunk chunk = w.level().getChunk(pos.x(), pos.z());
        chunk.postProcessGeneration(w.level());
        return chunk;
    }

    /** Compares the whole structure with its templates, block by block. */
    private static void compare(RpgTerrainGameTests.World w, Standing s, Map<String, Integer> lost, List<String> faults) {
        int total = 0;
        int wrong = 0;
        int ground = 0;
        int trunks = 0;
        // Asks for all its chunks at once, so that they are made side by side.
        w.level().getChunkSource().addTicketWithRadius(TicketType.UNKNOWN, ChunkPos.containing(s.middle()), s.structure().reach() / 16 + 2);
        Map<String, Integer> here = new HashMap<>();
        Map<ChunkPos, ChunkAccess> chunks = new HashMap<>();
        for (SiteStructure.Part part : s.structure().parts()) {
            CompoundTag tag = read(part.template());
            List<BlockState> palette = palette(part.template(), tag);
            ListTag blocks = tag.getListOrEmpty("blocks");
            Vec3i o = part.offset();
            for (int i = 0; i < blocks.size(); i++) {
                CompoundTag block = blocks.getCompoundOrEmpty(i);
                Block expected = palette.get(block.getIntOr("state", 0)).getBlock();
                if (expected == Blocks.AIR) continue;
                ListTag p = block.getListOrEmpty("pos");
                BlockPos pos = StructureTemplate.transform(new BlockPos(o.getX() + p.getIntOr(0, 0), o.getY() + p.getIntOr(1, 0),
                        o.getZ() + p.getIntOr(2, 0)), Mirror.NONE, s.rotation(), BlockPos.ZERO).offset(s.middle());
                BlockState actual = chunks.computeIfAbsent(ChunkPos.containing(pos), c -> settled(w, c)).getBlockState(pos);
                total++;
                if (actual.is(expected)) continue;
                // Ore and gravel veins of a neighbouring chunk that was finished later reach a little into stone.
                if (VEINED.contains(expected) && actual.isSolidRender()) {
                    ground++;
                    continue;
                }
                // Where a tree of a dense wood has come up through a lawn or a path, there is dirt below its trunk.
                if (actual.is(Blocks.DIRT)) {
                    BlockState above = chunks.computeIfAbsent(ChunkPos.containing(pos), c -> settled(w, c)).getBlockState(pos.above());
                    if (above.is(BlockTags.LOGS) || above.is(Blocks.MUSHROOM_STEM)) {
                        trunks++;
                        continue;
                    }
                }
                wrong++;
                here.merge(expected + " -> " + actual.getBlock(), 1, Integer::sum);
            }
        }
        String worst = here.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(6)
                .map(e -> e.getKey().replaceAll("Block\\{minecraft:(\\w+)}", "$1") + " " + e.getValue()).collect(Collectors.joining(", "));
        System.out.printf("RPG_STRUCTURE %s at %d %d %d %s: %d blocks, %d with a vein, %d different: %s%n", s.id(), s.middle().getX(), s.middle().getY(),
                s.middle().getZ(), s.rotation(), total, ground, wrong, worst);
        here.forEach((k, v) -> lost.merge(k, v, Integer::sum));
        if (wrong > Math.max(8, total * 0.001) || trunks > total * 0.01 || ground > total * 0.05) {
            faults.add(s.id() + " differs from its templates in " + wrong + " of " + total + " blocks: " + worst);
        }
    }

    /** Raiders whose way leads to a spot under a beam or in a wall stay where they came from (decision 0079). */
    @GameTest
    public void whereADefenceIsFoughtIsFree(GameTestHelper ctx) throws java.io.IOException {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        List<Standing> built = placed(w);
        List<String> faults = new ArrayList<>();
        int spots = 0;
        for (var file : ctx.getLevel().getServer().getResourceManager().listResources("defences", id -> id.getPath().endsWith(".json")).entrySet()) {
            try (var reader = file.getValue().openAsReader()) {
                JsonObject defence = JsonParser.parseReader(reader).getAsJsonObject();
                Standing at = built.stream().filter(s -> s.structure().place().orElse("").equals(defence.get("place").getAsString())).findFirst().orElseThrow();
                List<JsonElement> named = new ArrayList<>();
                defence.getAsJsonObject("people").asMap().values().forEach(who -> named.add(who.getAsJsonObject().get("at")));
                named.add(defence.getAsJsonObject("wakes").get("at"));
                defence.getAsJsonArray("nights").forEach(night -> night.getAsJsonObject().getAsJsonArray("waves").forEach(wave -> wave.getAsJsonObject().getAsJsonArray("parties")
                        .forEach(party -> Set.of("from", "to").forEach(end -> named.add(party.getAsJsonObject().get(end))))));
                for (JsonElement spot : named) {
                    BlockPos column = at.middle().offset(new BlockPos(spot.getAsJsonArray().get(0).getAsInt(), 0, spot.getAsJsonArray().get(1).getAsInt()).rotate(at.rotation()));
                    w.level().getChunk(column.getX() >> 4, column.getZ() >> 4);
                    BlockPos feet = w.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
                    BlockState below = w.level().getBlockState(feet.below());
                    spots++;
                    if (feet.getY() - w.ground(column.getX(), column.getZ()) > 2 || below.is(BlockTags.LOGS) || !below.getFluidState().isEmpty()
                            || !w.level().getBlockState(feet).getCollisionShape(w.level(), feet).isEmpty()) {
                        faults.add(file.getKey().getPath() + " " + spot + ": on " + below + " at " + feet.toShortString());
                    }
                }
            }
        }
        ctx.assertTrue(spots > 20 && faults.isEmpty(), spots + " spots, " + String.join("; ", faults));
        ctx.succeed();
    }

    @GameTest
    public void everyPlaceIsBuilt(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        Map<String, SiteStructure> sites = sites(w);
        Map<String, Integer> lost = new HashMap<>();
        List<String> faults = new ArrayList<>();
        Set<String> built = built(w);
        ctx.assertTrue(built.size() == 23 && !built.contains("volcano_town"), "built places are " + built);
        for (PlaceSlot slot : w.layout().places()) {
            RegionLayout.Point c = w.layout().centerOf(slot);
            List<Standing> here = startsAt(w, sites, new ChunkPos(c.blockX() >> 4, c.blockZ() >> 4));
            if (!built.contains(slot.id())) {
                ctx.assertTrue(here.isEmpty(), slot.id() + " is only reserved but has " + here.stream().map(Standing::id).toList());
                continue;
            }
            ctx.assertTrue(here.size() == 1, slot.id() + " has " + here.stream().map(Standing::id).toList());
            Standing s = here.getFirst();
            ctx.assertTrue(s.structure().place().orElse("").equals(slot.id()), slot.id() + " got " + s.id());
            ctx.assertTrue(s.structure().reach() <= slot.radius(), s.id() + " is wider than its place");
            levelGround(ctx, w, slot, s.middle().getY());
            String stands = s.id() + " " + s.middle().toShortString() + " " + s.rotation();
            ctx.assertTrue(stands.equals(STANDS.get(slot.id())), slot.id() + " has " + stands + ", not " + STANDS.get(slot.id()));
            compare(w, s, lost, faults);
            // What is too wide for one structure has others around the one in the middle, on the same level.
            sites.forEach((id, part) -> {
                if (!part.place().orElse("").equals(slot.id()) || id.equals(s.id())) return;
                BlockPos middle = part.fromMiddle(s.rotation()).offset(s.middle());
                Standing beside = startsAt(w, Map.of(id, part), ChunkPos.containing(middle)).stream().findFirst().orElse(null);
                if (beside == null || !beside.middle().equals(middle) || beside.rotation() != s.rotation()) faults.add(id + " is " + beside + " and not at " + middle);
                else compare(w, beside, lost, faults);
            });
        }
        print(lost);
        ctx.assertTrue(faults.isEmpty(), String.join("; ", faults));
        ctx.succeed();
    }

    /** Places added to the map with one line each: the ground follows, the structure turns, and what is only reserved stays land. */
    @GameTest
    public void addedPlacesNeedOnlyALineInTheLayout(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx, RpgTerrainGameTests.PLACES_LEVEL);
        RpgTerrainGameTests.World without = RpgTerrainGameTests.World.of(ctx);
        Map<String, SiteStructure> sites = sites(w);
        Set<String> built = built(w);
        Map<String, Rotation> turned = Map.of("test_auto", Rotation.NONE, "test_east", Rotation.CLOCKWISE_90,
                // It stands west of the middle of the map, so its south front has to look east.
                "test_center", Rotation.COUNTERCLOCKWISE_90);
        List<String> faults = new ArrayList<>();
        int checked = 0;
        for (PlaceSlot slot : w.layout().places()) {
            if (!slot.id().startsWith("test_")) continue;
            checked++;
            RegionLayout.Point c = w.layout().centerOf(slot);
            int median = SlotGround.median(without::plannedHeight, c.x(), c.z(), slot.radius());
            float level = w.plannedHeight(c.blockX(), c.blockZ());
            System.out.println("RPG_STRUCTURE added " + slot.id() + ": median of the ground " + median + ", now " + level);
            List<Standing> here = startsAt(w, sites, new ChunkPos(c.blockX() >> 4, c.blockZ() >> 4));
            if (!turned.containsKey(slot.id())) {
                ctx.assertTrue(!built.contains(slot.id()) && here.isEmpty(), slot.id() + " should be reserved but has " + here);
                staysLand(ctx, w, slot);
            }
            if (!slot.isLevelled(built.contains(slot.id()))) {
                for (int a = 0; a < 360; a += 15) {
                    RegionLayout.Point o = RegionLayout.polar(a, slot.radius() * 0.8);
                    ctx.assertTrue(w.ground(c.x() + o.x(), c.z() + o.z()) == without.ground(c.x() + o.x(), c.z() + o.z()), slot.id() + " changed the ground");
                }
                continue;
            }
            // The planned height goes through the game's own height scale, which costs a little precision.
            ctx.assertTrue(Math.abs(level - median) < 0.1F, slot.id() + " is levelled to " + level + ", not the median " + median);
            levelGround(ctx, w, slot, median);
            if (!turned.containsKey(slot.id())) continue;
            ctx.assertTrue(here.size() == 1, slot.id() + " has " + here.stream().map(Standing::id).toList());
            Standing s = here.getFirst();
            ctx.assertTrue(s.id().startsWith("moved_") && s.structure().place().orElse("").equals(slot.id()), slot.id() + " got " + s.id());
            ctx.assertTrue(s.middle().getX() == c.blockX() && s.middle().getZ() == c.blockZ(), s.id() + " is not in the middle of its place");
            ctx.assertTrue(s.rotation() == turned.get(slot.id()), slot.id() + " is turned " + s.rotation());
            // The templates are turned the same way for this, so the blocks have to be turned in the world.
            compare(w, s, new HashMap<>(), faults);
        }
        ctx.assertTrue(checked == 5, "only " + checked + " test places");
        ctx.assertTrue(faults.isEmpty(), String.join("; ", faults));
        ctx.succeed();
    }

    @GameTest
    public void reservedPlaceIsLeftAsLand(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        PlaceSlot slot = w.layout().places().stream().filter(p -> p.id().equals("volcano_town")).findFirst().orElseThrow();
        ctx.assertTrue(slot.level().isEmpty() && !slot.isLevelled(false), "a reserved place is not levelled unless it says so");
        staysLand(ctx, w, slot);
        ctx.succeed();
    }

    /** Vanilla villages, outposts, mineshafts and the like keep off places and their levelled ground, and only there. */
    @GameTest
    public void otherStructuresKeepOffPlaces(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        ChunkGeneratorStructureState state = w.level().getChunkSource().getGeneratorState();
        Map<String, Integer> elsewhere = new TreeMap<>();
        int tried = 0;
        for (PlaceSlot slot : w.layout().places()) {
            RegionLayout.Point c = w.layout().centerOf(slot);
            int around = (int) (slot.range() / 16) + 6;
            for (int x = (c.blockX() >> 4) - around; x <= (c.blockX() >> 4) + around; x++) {
                for (int z = (c.blockZ() >> 4) - around; z <= (c.blockZ() >> 4) + around; z++) {
                    int cx = x;
                    int cz = z;
                    // Making every chunk would take minutes; the game itself only looks at those the structure sets pick.
                    if (state.possibleStructureSets().stream().map(Holder::value).noneMatch(set -> !(set.placement() instanceof EveryChunkPlacement)
                            && set.structures().stream().noneMatch(e -> e.structure().value() instanceof SiteStructure)
                            && set.placement().isStructureChunk(state, cx, cz))) continue;
                    ChunkAccess chunk = w.level().getChunk(x, z, ChunkStatus.STRUCTURE_STARTS);
                    ChunkPos pos = chunk.getPos();
                    boolean inside = Math.hypot(pos.getMiddleBlockX() - c.x(), pos.getMiddleBlockZ() - c.z()) <= slot.range();
                    if (inside) tried++;
                    for (StructureStart start : chunk.getAllStarts().values()) {
                        if (!start.isValid() || start.getStructure() instanceof SiteStructure) continue;
                        String id = String.valueOf(w.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()));
                        BoundingBox box = start.getBoundingBox();
                        double dx = c.x() - Math.clamp(c.x(), box.minX(), box.maxX() + 1.0);
                        double dz = c.z() - Math.clamp(c.z(), box.minZ(), box.maxZ() + 1.0);
                        ctx.assertTrue(!inside && Math.hypot(dx, dz) > slot.range(), id + " at " + pos + " comes onto " + slot.id());
                        elsewhere.merge(id, 1, Integer::sum);
                    }
                }
            }
        }
        System.out.println("RPG_STRUCTURE kept off places: " + tried + " chunks where one could start, near them stand " + elsewhere);
        ctx.assertTrue(tried >= 10, "only " + tried + " chunks on places could have a structure");
        ctx.assertTrue(!elsewhere.isEmpty(), "no vanilla structure near any place, so this shows nothing");
        ctx.succeed();
    }

    @GameTest
    public void commandsTellAboutPlacesAndGoThere(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        for (PlaceSlot slot : w.layout().places()) {
            RegionLayout.Point c = w.layout().centerOf(slot);
            BlockPos to = RpgWorld.standingSpot(w.level(), c.blockX(), c.blockZ(), slot.radius());
            System.out.println("RPG_STRUCTURE standing spot of " + slot.id() + ": " + to.toShortString());
            ctx.assertTrue(Math.hypot(to.getX() - c.x(), to.getZ() - c.z()) <= slot.radius() + 1.0, "the spot is off " + slot.id());
            ctx.assertTrue(Math.abs(to.getY() - w.ground(c.x(), c.z())) <= 3, "the spot on " + slot.id() + " is not on its ground: " + to);
            for (BlockPos p : List.of(to, to.above())) {
                ctx.assertTrue(w.level().getBlockState(p).getCollisionShape(w.level(), p).isEmpty(), "no room at " + p + " on " + slot.id());
            }
            ctx.assertTrue(w.level().getBlockState(to.below()).isSolidRender(), "nothing to stand on at " + to);
        }
        CommandDispatcher<CommandSourceStack> commands = w.level().getServer().getCommands().getDispatcher();
        CommandSourceStack operator = w.level().getServer().createCommandSourceStack();
        CommandNode<CommandSourceStack> tp = commands.getRoot().getChild("rpgmod").getChild("zone").getChild("tp");
        ctx.assertTrue(tp.canUse(operator) && !tp.canUse(operator.withPermission(PermissionSet.NO_PERMISSIONS)), "only operators may use /rpgmod zone tp");
        ctx.succeed();
    }

    private static Set<String> built(RpgTerrainGameTests.World w) {
        return SiteStructure.placesBuiltBy(w.level().registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).listElements()).stream()
                .filter(id -> w.layout().places().stream().anyMatch(p -> p.id().equals(id))).collect(Collectors.toSet());
    }

    private static void levelGround(GameTestHelper ctx, RpgTerrainGameTests.World w, PlaceSlot slot, int height) {
        RegionLayout.Point c = w.layout().centerOf(slot);
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int a = 0; a < 360; a += 15) {
            RegionLayout.Point o = RegionLayout.polar(a, slot.radius() * (a % 30 == 0 ? 0.95 : 0.5));
            int y = w.ground(c.x() + o.x(), c.z() + o.z()) - 1;
            low = Math.min(low, y - height);
            high = Math.max(high, y - height);
        }
        System.out.println("RPG_STRUCTURE ground of " + slot.id() + ": y " + height + ", " + low + " to " + high);
        ctx.assertTrue(low >= -3 && high <= 3, "the ground of " + slot.id() + " is not level: " + low + " to " + high);
    }

    /** Nothing is built on the place: no structure reaches into it, and no block stands on its ground. For regions without trees. */
    private static void staysLand(GameTestHelper ctx, RpgTerrainGameTests.World w, PlaceSlot slot) {
        RegionLayout.Point c = w.layout().centerOf(slot);
        int r = slot.radius();
        for (int x = c.blockX() - r; x <= c.blockX() + r; x += 4) {
            for (int z = c.blockZ() - r; z <= c.blockZ() + r; z += 4) {
                if (Math.hypot(x - c.x(), z - c.z()) > r) continue;
                ChunkAccess chunk = w.level().getChunk(x >> 4, z >> 4);
                // A neighbour may reach into a chunk at the rim without reaching the place.
                ctx.assertTrue(Math.hypot(x - c.x(), z - c.z()) > r - 24 || chunk.getAllReferences().entrySet().stream().allMatch(e -> e.getValue().isEmpty()), slot.id() + " is under a structure at " + x + " " + z);
                // The floor under water: a flooded cave mouth is land too.
                int above = w.level().getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - w.ground(x, z);
                ctx.assertTrue(above <= 1, "a block stands " + above + " over the ground of " + slot.id() + " at " + x + " " + z);
            }
        }
    }

    /** The structure standing on each place that has one. */
    static List<Standing> placed(RpgTerrainGameTests.World w) {
        Map<String, SiteStructure> sites = sites(w);
        return w.layout().places().stream().map(w.layout()::centerOf)
                .flatMap(c -> startsAt(w, sites, new ChunkPos(c.blockX() >> 4, c.blockZ() >> 4)).stream()).toList();
    }

    /** Every scattered structure on the map, found the way the game places them. */
    static List<Standing> scattered(RpgTerrainGameTests.World w) {
        Map<String, SiteStructure> sites = sites(w);
        sites.values().removeIf(s -> s.place().isPresent());
        RandomSpreadStructurePlacement spread = (RandomSpreadStructurePlacement) w.level().registryAccess()
                .lookupOrThrow(Registries.STRUCTURE_SET).getValue(Identifier.fromNamespaceAndPath("rpgmod", "wild")).placement();
        long seed = w.level().getChunkSource().getGeneratorState().getLevelSeed();
        int cells = w.layout().radius() / 16 / spread.spacing() + 1;
        List<Standing> found = new ArrayList<>();
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                found.addAll(startsAt(w, sites, spread.getPotentialStructureChunk(seed, i * spread.spacing(), j * spread.spacing())));
            }
        }
        return found;
    }

    /** Of each kind the one nearest to the middle of the map, by name. */
    static List<Standing> firstOfEachKind(List<Standing> all) {
        Map<String, Standing> first = new TreeMap<>();
        for (Standing s : all) {
            first.merge(s.id(), s, (a, b) -> a.middle().distSqr(BlockPos.ZERO) <= b.middle().distSqr(BlockPos.ZERO) ? a : b);
        }
        return List.copyOf(first.values());
    }

    @GameTest
    public void structuresAreScatteredOverTheirRegions(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        RegionLayout l = w.layout();
        Map<String, SiteStructure> sites = sites(w);
        Map<String, List<Standing>> byRegion = new TreeMap<>();
        List<Standing> scattered = scattered(w);
        for (Standing s : scattered) {
            RegionHit hit = l.at(s.middle().getX(), s.middle().getZ());
            ctx.assertTrue(hit.inside() && s.structure().regions().contains(hit.region()), s.id() + " stands in " + hit.region());
            ctx.assertTrue(l.clearAt(s.middle().getX(), s.middle().getZ()) > s.structure().reach(),
                    s.id() + " at " + s.middle() + " touches a border, place or landmark");
            for (Standing other : scattered) {
                double apart = Math.sqrt(s.middle().distSqr(other.middle().atY(s.middle().getY())));
                ctx.assertTrue(s == other || apart >= s.structure().reach() + other.structure().reach(),
                        s.id() + " at " + s.middle() + " runs into " + other.id() + " at " + other.middle());
            }
            byRegion.computeIfAbsent(hit.region(), k -> new ArrayList<>()).add(s);
        }
        List<Standing> firstOf = firstOfEachKind(scattered);
        for (String region : l.regionIds()) {
            List<Standing> here = byRegion.getOrDefault(region, List.of());
            Map<String, Long> kinds = here.stream().collect(Collectors.groupingBy(Standing::id, TreeMap::new, Collectors.counting()));
            System.out.println("RPG_STRUCTURE scattered in " + region + ": " + here.size() + " " + kinds);
            ctx.assertTrue(here.size() >= 10, "only " + here.size() + " structures scattered in " + region);
            ctx.assertTrue(kinds.size() >= 6, "only these kinds in " + region + ": " + kinds.keySet());
        }
        Set<String> missing = new TreeSet<>(sites.keySet());
        firstOf.forEach(s -> missing.remove(s.id()));
        missing.removeIf(id -> sites.get(id).place().isPresent());
        System.out.println("RPG_STRUCTURE not on this map: " + missing);
        Map<String, Integer> lost = new HashMap<>();
        List<String> faults = new ArrayList<>();
        firstOf.forEach(s -> compare(w, s, lost, faults));
        print(lost);
        ctx.assertTrue(faults.isEmpty(), String.join("; ", faults));
        ctx.succeed();
    }

    private static void print(Map<String, Integer> lost) {
        lost.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(40)
                .forEach(e -> System.out.println("RPG_STRUCTURE changed " + e.getValue() + " " + e.getKey()));
    }
}
