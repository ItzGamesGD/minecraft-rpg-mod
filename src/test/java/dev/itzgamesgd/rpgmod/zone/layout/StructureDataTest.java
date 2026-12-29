package dev.itzgamesgd.rpgmod.zone.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

/** Decision 0015: the structure files the tools write agree with each other and with the shipped region layout. */
class StructureDataTest {
    private static final Path DATA = Path.of("src/main/resources/data/rpgmod");

    private static Map<String, JsonObject> structures() throws IOException {
        Map<String, JsonObject> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("worldgen/structure"))) {
            for (Path p : files.toList()) {
                found.put(p.getFileName().toString().replace(".json", ""), JsonParser.parseString(Files.readString(p)).getAsJsonObject());
            }
        }
        return found;
    }

    private static Set<String> inSet(String set) throws IOException {
        Set<String> ids = new HashSet<>();
        for (JsonElement e : JsonParser.parseString(Files.readString(DATA.resolve("worldgen/structure_set/" + set + ".json")))
                .getAsJsonObject().getAsJsonArray("structures")) {
            ids.add(e.getAsJsonObject().get("structure").getAsString().replace("rpgmod:", ""));
        }
        return ids;
    }

    /** Only reserved for now: the dwarven forge town is shelved. */
    private static final Set<String> RESERVED = Set.of("volcano_town");

    @Test
    void everyPlaceThatIsNotReservedHasOneStructureInItsMiddle() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        Map<String, String> builtOn = new TreeMap<>();
        Set<String> built = new HashSet<>();
        for (Map.Entry<String, JsonObject> e : structures().entrySet()) {
            if (!e.getValue().has("place")) continue;
            built.add(e.getKey());
            // A place too wide for one structure has others around the one in its middle.
            if (e.getValue().has("offset")) continue;
            assertEquals(null, builtOn.put(e.getValue().get("place").getAsString(), e.getKey()), "two structures on one place");
        }
        assertEquals(Set.copyOf(layout.places().stream().map(PlaceSlot::id).filter(id -> !RESERVED.contains(id)).toList()), builtOn.keySet());
        assertEquals(built, inSet("places"));
    }

    @Test
    void structuresAndTheirFoundationsStayOnTheirPlaceAnyWayRound() throws Exception {
        for (int radius : new int[] {2048, 4096, 8192}) {
            Map<String, PlaceSlot> slots = new TreeMap<>();
            for (PlaceSlot slot : RegionLayoutTest.layout(radius).places()) slots.put(slot.id(), slot);
            for (Map.Entry<String, JsonObject> e : structures().entrySet()) {
                if (!e.getValue().has("place")) continue;
                PlaceSlot slot = slots.get(e.getValue().get("place").getAsString());
                Set<Long> columns = new HashSet<>();
                for (JsonElement part : e.getValue().getAsJsonArray("parts")) addColumns(part.getAsJsonObject(), columns);
                addColumns(e.getValue().getAsJsonObject("foundation"), columns);
                assertFalse(columns.isEmpty(), e.getKey());
                JsonArray shift = e.getValue().has("offset") ? e.getValue().getAsJsonArray("offset") : new JsonArray();
                for (long column : columns) {
                    int x = (int) (column >> 32);
                    int z = (int) column;
                    // Farther than this from where it begins, the game cuts a structure off.
                    assertTrue(Math.max(Math.abs(x), Math.abs(z)) <= 127, e.getKey() + " is too wide for one structure at " + x + " " + z);
                    if (!shift.isEmpty()) {
                        x += shift.get(0).getAsInt();
                        z += shift.get(1).getAsInt();
                    }
                    for (int turn = 0; turn < 4; turn++) {
                        // The middle of the place is a point in the middle column, so half a block either way does not count.
                        assertTrue(Math.hypot(x, z) <= slot.radius(), e.getKey() + " sticks out of " + slot.id() + " at " + x + " " + z);
                        int turned = -z;
                        z = x;
                        x = turned;
                    }
                }
            }
        }
    }

    /** The columns in which a template has blocks, seen from the middle of its structure. */
    private static void addColumns(JsonObject part, Set<Long> columns) throws IOException {
        Path file = DATA.resolve("structure/" + part.get("template").getAsString().replace("rpgmod:", "") + ".nbt");
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        ListTag palette = tag.getListOrEmpty("palette");
        ListTag blocks = tag.getListOrEmpty("blocks");
        JsonArray offset = part.getAsJsonArray("offset");
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            if (palette.getCompoundOrEmpty(block.getIntOr("state", 0)).getStringOr("id", "").equals("minecraft:air")) continue;
            ListTag pos = block.getListOrEmpty("pos");
            long x = offset.get(0).getAsInt() + pos.getIntOr(0, 0);
            columns.add(x << 32 | (offset.get(2).getAsInt() + pos.getIntOr(2, 0)) & 0xFFFFFFFFL);
        }
    }

    @Test
    void scatteredStructuresNameRealRegionsAndAllAreInTheSet() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        Set<String> scattered = new HashSet<>();
        structures().forEach((id, s) -> {
            for (JsonElement r : s.getAsJsonArray("regions")) assertTrue(layout.regionIds().contains(r.getAsString()), id + " names " + r);
            if (!s.has("place")) scattered.add(id);
        });
        assertEquals(scattered, inSet("wild"));
        for (String region : layout.regionIds()) {
            long kinds = structures().values().stream().filter(s -> !s.has("place"))
                    .filter(s -> s.getAsJsonArray("regions").asList().stream().anyMatch(r -> r.getAsString().equals(region))).count();
            assertTrue(kinds >= 10, region + " has only " + kinds + " kinds");
        }
    }

    @Test
    void everyTemplateFileExistsAndIsUsed() throws Exception {
        Set<Path> used = new HashSet<>();
        structures().forEach((id, s) -> {
            s.getAsJsonArray("parts").forEach(p -> used.add(file(p.getAsJsonObject())));
            used.add(file(s.getAsJsonObject("foundation")));
        });
        try (Stream<Path> dungeons = Files.list(DATA.resolve("dungeons"))) {
            for (Path dungeon : dungeons.toList()) {
                for (JsonElement room : JsonParser.parseString(Files.readString(dungeon)).getAsJsonObject().getAsJsonArray("rooms")) {
                    used.add(DATA.resolve("structure/room/" + room.getAsJsonObject().get("template").getAsString() + ".nbt"));
                }
            }
        }
        try (Stream<Path> trainings = Files.list(DATA.resolve("training"))) {
            for (Path training : trainings.toList()) {
                used.add(DATA.resolve("structure/room/" + JsonParser.parseString(Files.readString(training)).getAsJsonObject().get("room").getAsString() + ".nbt"));
            }
        }
        for (Path p : used) assertTrue(Files.isRegularFile(p), p + " is missing");
        try (Stream<Path> files = Files.walk(DATA.resolve("structure"))) {
            assertEquals(used, Set.copyOf(files.filter(Files::isRegularFile).toList()));
        }
    }

    private static Path file(JsonObject part) {
        return DATA.resolve("structure/" + part.get("template").getAsString().replace("rpgmod:", "") + ".nbt");
    }

    @Test
    void clearanceIsMeasuredToBordersPlacesAndLandmarks() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point c = layout.centerOf(slot);
            assertEquals(-slot.range(), layout.clearAt(c.x(), c.z()), 1.0E-6);
            // The ground levelled around the place counts as well (decision 0016).
            assertEquals(-5.0, layout.clearAt(c.x() + slot.range() - 5.0, c.z()), 1.0E-6);
        }
        assertTrue(layout.clearAt(0.0, -layout.centerRadius()) <= 0.0, "the river is a border");
    }

    @Test
    void volcanoFlowsRunOutwardWithoutTouchingEachOther() throws Exception {
        Landmark volcano = RegionLayout.parse(RegionLayoutTest.shipped()).landmarks().stream()
                .filter(l -> l.id().equals("volcano_peak")).findFirst().orElseThrow();
        double radius = volcano.radius();
        assertTrue(volcano.flows().stream().anyMatch(f -> f.block().equals("minecraft:lava") && f.from() * radius < volcano.lake().radius()),
                "one flow should start in the crater");
        for (LavaFlow flow : volcano.flows()) {
            for (double d = flow.from(); d <= flow.to(); d += 0.01) {
                RegionLayout.Point p = RegionLayout.polar(flow.angleAt(d), d * radius);
                assertTrue(flow.distance(p.x(), p.z(), radius) < 0.0, flow.id() + " should cover its own middle at " + d);
                for (LavaFlow other : volcano.flows()) {
                    assertTrue(other == flow || other.distance(p.x(), p.z(), radius) > 12.0, flow.id() + " runs into " + other.id() + " at " + d);
                }
            }
            RegionLayout.Point behind = RegionLayout.polar(flow.angleAt(flow.to()) + 180.0, flow.to() * radius);
            assertTrue(flow.distance(behind.x(), behind.z(), radius) > radius * 0.5);
        }
        assertThrows(IllegalArgumentException.class, () -> new LavaFlow("x", "minecraft:lava", 0, 0.5, 0.4, 3, 0));
    }

    @Test
    void newWorldsStartInTheGladeAndTheRoadPassesTheVillage() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        assertEquals("forest", layout.at(layout.start().x(), layout.start().z()).region());
        assertEquals("forest_start", layout.placeAt(layout.start().x(), layout.start().z()).orElseThrow().id());
        Trail road = layout.trails().getFirst();
        List<String> passed = new ArrayList<>();
        for (RegionLayout.Point p : road.way()) {
            layout.placeAt(p.x(), p.z()).map(PlaceSlot::id).filter(id -> passed.isEmpty() || !passed.getLast().equals(id)).ifPresent(passed::add);
            RegionHit hit = layout.at(p.x(), p.z());
            assertTrue(hit.inside() && (!hit.onBorder() || hit.border() == Border.CENTER), "the road runs into a border at " + p);
        }
        assertEquals(List.of("forest_start", "forest_village", "plains_town"), passed);
        RegionLayout.Point village = layout.centerOf(place(layout, "forest_village"));
        assertTrue(Math.hypot(layout.start().x() - village.x(), layout.start().z() - village.z()) < 450, "the village should be a short walk away");
        RegionLayout.Point gate = road.way().getLast();
        assertEquals(124.0, gate.z() - layout.centerOf(place(layout, "plains_town")).z(), 1.0E-6);
        JsonObject none = RegionLayoutTest.shipped();
        none.remove("start");
        assertEquals(new RegionLayout.Point(0.0, 0.0), RegionLayout.parse(none).start());
        JsonObject wrong = RegionLayoutTest.shipped();
        wrong.getAsJsonObject("start").addProperty("place", "nowhere");
        assertFalse(assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(wrong)).getMessage().isBlank());
    }

    private static PlaceSlot place(RegionLayout layout, String id) {
        return layout.places().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aTrailIsAsWideAsItSaysAndKnowsItsNearestSpot() {
        Trail trail = Trail.through("t", 4, List.of(new RegionLayout.Point(0, 0), new RegionLayout.Point(200, 0)), List.of());
        assertEquals(new RegionLayout.Point(0, 0), trail.way().getFirst());
        assertEquals(new RegionLayout.Point(200, 0), trail.way().getLast());
        for (RegionLayout.Point p : trail.way()) {
            assertTrue(Math.abs(p.z()) <= 9.0, "strays " + p);
            assertEquals(0.0, trail.nearest(p.x(), p.z(), 3).distance(), 1.0E-6);
        }
        assertEquals(null, trail.nearest(100, 40, 10));
        Trail twice = Trail.through("t", 4, List.of(new RegionLayout.Point(0, 0), new RegionLayout.Point(0, 0), new RegionLayout.Point(200, 0)), List.of());
        assertEquals(trail.way().size(), twice.way().size());
        assertThrows(IllegalArgumentException.class, () -> Trail.through("t", 4, List.of(), List.of()));
        assertEquals(2.0, Math.abs(trail.beside(0, 2).z()), 0.6);
        assertThrows(IllegalArgumentException.class, () -> Trail.through("t", 40, List.of(new RegionLayout.Point(0, 0), new RegionLayout.Point(9, 0)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> Trail.through("t", 4, List.of(new RegionLayout.Point(0, 0)), List.of()));
    }
}
