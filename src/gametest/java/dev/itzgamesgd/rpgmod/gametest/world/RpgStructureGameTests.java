package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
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
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Decision 0015 checks, in the RPG dimension of the GameTest server: every template holds only blocks this version has,
 * each reserved place gets its structure, scattered ones keep to their regions and clear of borders, places and
 * landmarks, and what stands in the world is what the templates say.
 */
public final class RpgStructureGameTests {
    /** One structure standing in the world. */
    record Standing(String id, SiteStructure structure, BlockPos middle, Rotation rotation) {
    }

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
                wrong++;
                here.merge(expected + " -> " + actual.getBlock(), 1, Integer::sum);
            }
        }
        String worst = here.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(6)
                .map(e -> e.getKey().replaceAll("Block\\{minecraft:(\\w+)}", "$1") + " " + e.getValue()).collect(Collectors.joining(", "));
        System.out.printf("RPG_STRUCTURE %s at %d %d %d %s: %d blocks, %d with a vein, %d different: %s%n", s.id(), s.middle().getX(), s.middle().getY(),
                s.middle().getZ(), s.rotation(), total, ground, wrong, worst);
        here.forEach((k, v) -> lost.merge(k, v, Integer::sum));
        if (wrong > Math.max(8, total * 0.001) || ground > total * 0.05) {
            faults.add(s.id() + " differs from its templates in " + wrong + " of " + total + " blocks: " + worst);
        }
    }

    @GameTest
    public void everyPlaceIsBuilt(GameTestHelper ctx) {
        RpgTerrainGameTests.World w = RpgTerrainGameTests.World.of(ctx);
        Map<String, SiteStructure> sites = sites(w);
        Map<String, Integer> lost = new HashMap<>();
        List<String> faults = new ArrayList<>();
        for (PlaceSlot slot : w.layout().places()) {
            RegionLayout.Point c = w.layout().centerOf(slot);
            List<Standing> here = startsAt(w, sites, new ChunkPos(c.blockX() >> 4, c.blockZ() >> 4));
            // The dwarven forge town is shelved; its place stays reserved and empty.
            if (slot.id().equals("volcano_town")) {
                ctx.assertTrue(here.isEmpty(), "volcano_town should be empty for now");
                continue;
            }
            ctx.assertTrue(here.size() == 1, slot.id() + " has " + here.stream().map(Standing::id).toList());
            Standing s = here.getFirst();
            ctx.assertTrue(s.structure().place().orElse("").equals(slot.id()), slot.id() + " got " + s.id());
            ctx.assertTrue(s.structure().reach() <= slot.radius(), s.id() + " is wider than its place");
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            for (int a = 0; a < 360; a += 15) {
                RegionLayout.Point o = RegionLayout.polar(a, slot.radius() * (a % 30 == 0 ? 0.95 : 0.5));
                int y = w.ground(c.x() + o.x(), c.z() + o.z()) - 1;
                low = Math.min(low, y - s.middle().getY());
                high = Math.max(high, y - s.middle().getY());
            }
            System.out.println("RPG_STRUCTURE ground of " + slot.id() + ": y " + s.middle().getY() + ", " + low + " to " + high);
            ctx.assertTrue(low >= -3 && high <= 3, "the ground of " + slot.id() + " is not level: " + low + " to " + high);
            compare(w, s, lost, faults);
        }
        print(lost);
        ctx.assertTrue(faults.isEmpty(), String.join("; ", faults));
        ctx.succeed();
    }

    /** The structure standing on each reserved place. */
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
