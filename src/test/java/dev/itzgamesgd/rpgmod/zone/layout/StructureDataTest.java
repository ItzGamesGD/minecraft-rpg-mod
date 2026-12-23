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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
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

    /** Reserved, but without a building for now: the dwarven forge town is shelved. */
    private static final Set<String> EMPTY = Set.of("volcano_town");

    @Test
    void everyReservedPlaceHasExactlyOneStructure() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        Map<String, String> builtOn = new TreeMap<>();
        for (Map.Entry<String, JsonObject> e : structures().entrySet()) {
            if (!e.getValue().has("place")) continue;
            assertEquals(null, builtOn.put(e.getValue().get("place").getAsString(), e.getKey()), "two structures on one place");
        }
        assertEquals(Set.copyOf(layout.places().stream().map(PlaceSlot::id).filter(id -> !EMPTY.contains(id)).toList()), builtOn.keySet());
        for (PlaceSlot slot : layout.places()) {
            if (EMPTY.contains(slot.id())) continue;
            JsonObject s = structures().get(builtOn.get(slot.id()));
            JsonArray min = s.getAsJsonArray("min");
            JsonArray size = s.getAsJsonArray("size");
            for (int axis : new int[] {0, 2}) {
                int low = min.get(axis).getAsInt();
                assertTrue(low >= -slot.radius() && low + size.get(axis).getAsInt() - 1 <= slot.radius(), slot.id() + " is too small for its structure");
            }
        }
        assertEquals(Set.copyOf(builtOn.values()), inSet("places"));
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
            assertEquals(-slot.radius(), layout.clearAt(c.x(), c.z()), 1.0E-6);
            assertEquals(5.0, layout.clearAt(c.x() + slot.radius() + 5.0, c.z()), 1.0E-6);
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
    void newWorldsStartNextToTheWorldTree() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        assertEquals("forest", layout.at(layout.start().x(), layout.start().z()).region());
        assertEquals(70.0, Math.hypot(layout.start().x(), layout.start().z()), 1.0E-6);
        JsonObject none = RegionLayoutTest.shipped();
        none.remove("start");
        assertEquals(new RegionLayout.Point(0.0, 0.0), RegionLayout.parse(none).start());
        JsonObject wrong = RegionLayoutTest.shipped();
        wrong.getAsJsonObject("start").addProperty("place", "nowhere");
        assertFalse(assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(wrong)).getMessage().isBlank());
    }
}
