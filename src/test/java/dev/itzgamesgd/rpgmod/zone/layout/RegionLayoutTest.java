package dev.itzgamesgd.rpgmod.zone.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class RegionLayoutTest {
    static JsonObject shipped() throws Exception {
        try (InputStream in = RegionLayoutTest.class.getResourceAsStream("/data/rpgmod/worldgen/world_preset/rpg.json")) {
            JsonObject preset = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator")
                    .getAsJsonObject("biome_source").getAsJsonObject("layout");
        }
    }

    static RegionLayout layout(int radius) throws Exception {
        JsonObject json = shipped();
        json.addProperty("radius", radius);
        return RegionLayout.parse(json);
    }

    @Test
    void shippedLayoutPutsForestInTheMiddleAndOppositesAcross() throws Exception {
        RegionLayout l = RegionLayout.parse(shipped());
        assertEquals("forest", l.at(0, 0).region());
        assertEquals("plains", l.at(0, -1500).region());
        assertEquals("volcano", l.at(1500, 0).region());
        assertEquals("winter", l.at(0, 1500).region());
        assertEquals("desert", l.at(-1500, 0).region());
        assertEquals("winter", l.opposite("plains").orElseThrow());
        assertEquals("desert", l.opposite("volcano").orElseThrow());
        assertNull(l.at(0, -3000).region());
    }

    /** Decision 0079: nothing to look at beside the first road, all along it. */
    @Test
    void theFirstRoadIsQuietAndNothingElseIs() throws Exception {
        RegionLayout l = RegionLayout.parse(shipped());
        Trail road = l.trails().stream().filter(trail -> trail.id().equals("forest_road")).findFirst().orElseThrow();
        assertTrue(l.quiet(road) >= 128, "nothing comes into sight from it");
        for (RegionLayout.Point at : road.way()) assertTrue(l.quietAt(at.x(), at.z(), 0));
        assertFalse(l.quietAt(1500, 0, 20) || l.quietAt(0, 1500, 20) || l.quietAt(-1500, 0, 20), "the other regions keep what they have");
    }

    @Test
    void everyRegionGetsTheSameAreaAtAnySize() throws Exception {
        for (int radius : new int[] {2048, 3072, 4096, 8192}) {
            RegionLayout l = layout(radius);
            Map<String, Integer> count = new HashMap<>();
            int step = radius / 128;
            for (int x = -radius; x <= radius; x += step) {
                for (int z = -radius; z <= radius; z += step) {
                    String r = l.at(x + 0.5, z + 0.5).region();
                    if (r != null) count.merge(r, 1, Integer::sum);
                }
            }
            double mean = count.values().stream().mapToInt(Integer::intValue).average().orElseThrow();
            for (Map.Entry<String, Integer> e : count.entrySet()) {
                assertTrue(Math.abs(e.getValue() - mean) / mean < 0.03, radius + " " + e);
            }
            assertEquals(5, count.size());
        }
    }

    @Test
    void middlesAndPlacesLandInTheirRegionAtAnySize() throws Exception {
        for (int radius : new int[] {2048, 3072, 4096, 8192}) {
            RegionLayout l = layout(radius);
            for (String id : l.regionIds()) {
                RegionLayout.Point p = l.middleOf(id);
                assertEquals(id, l.at(p.x(), p.z()).region(), radius + " " + id);
            }
            for (PlaceSlot s : l.places()) {
                RegionLayout.Point p = l.centerOf(s);
                assertEquals(s.region(), l.at(p.x(), p.z()).region());
                assertEquals(s.id(), l.placeAt(p.x(), p.z()).orElseThrow().id());
            }
        }
    }

    @Test
    void landmarksStayInTheirRegionAndApartAtAnySize() throws Exception {
        for (int radius : new int[] {2048, 4096, 8192}) {
            RegionLayout l = layout(radius);
            assertEquals(Set.of("volcano_peak", "winter_peak", "winter_lake", "desert_great_dune", "desert_mesa"),
                    l.landmarks().stream().map(Landmark::id).collect(Collectors.toSet()));
            for (Landmark m : l.landmarks()) {
                RegionLayout.Point c = l.centerOf(m);
                assertEquals(m.id(), l.landmarkAt(c.x(), c.z()).orElseThrow().id());
                for (int a = 0; a < 360; a += 5) {
                    RegionLayout.Point o = RegionLayout.polar(a, m.radius());
                    RegionHit rim = l.at(c.x() + o.x(), c.z() + o.z());
                    assertEquals(m.region(), rim.region(), radius + " " + m.id() + " rim at " + a);
                    assertFalse(rim.onBorder(), radius + " " + m.id() + " rim at " + a + " is on a border");
                }
                l.slots().filter(s -> s != m).forEach(s -> {
                    RegionLayout.Point o = l.centerOf(s);
                    assertTrue(Math.hypot(c.x() - o.x(), c.z() - o.z()) >= m.radius() + s.radius(), radius + " " + m.id() + " and " + s.id());
                });
            }
        }
        RegionLayout small = layout(2048);
        RegionLayout big = layout(4096);
        RegionLayout.Point near = small.centerOf(small.landmarks().getFirst());
        RegionLayout.Point far = big.centerOf(big.landmarks().getFirst());
        assertEquals(near.x() * 2, far.x(), 1e-6);
        assertEquals(near.z() * 2, far.z(), 1e-6);
    }

    @Test
    void badLandmarksAreRefused() throws Exception {
        assertRefused("volcano_peak", "touches a border", l -> l.addProperty("along", 0.95));
        assertRefused("volcano_peak", "overlap", l -> {
            l.addProperty("along", 0.5);
            l.addProperty("depth", 0.5);
        });
        assertRefused("volcano_peak", "unknown region", l -> l.addProperty("region", "ocean"));
        assertRefused("volcano_peak", "lake radius", l -> l.getAsJsonObject("lake").addProperty("radius", 380));
        assertRefused("volcano_town", "listed twice", l -> l.addProperty("id", "volcano_town"));
    }

    @Test
    void levelledGroundKeepsClearAtAnySizeAndClashesAreRefused() throws Exception {
        for (int radius : new int[] {2048, 4096, 8192}) {
            RegionLayout l = layout(radius);
            for (PlaceSlot a : l.places()) {
                assertTrue(a.range() > a.radius(), a.id());
                RegionLayout.Point pa = l.centerOf(a);
                for (Slot b : l.slots().toList()) {
                    RegionLayout.Point pb = l.centerOf(b);
                    assertTrue(a == b || Math.hypot(pa.x() - pb.x(), pa.z() - pb.z()) >= a.range() + b.range(), radius + " " + a.id() + " " + b.id());
                }
            }
        }
        // What decision 0015 shipped: 192 blocks, 14 of them on the ridge at the edge of the map.
        assertSlotRefused("winter_boss", "levelled out to 192) touches a border (edge)", l -> l.addProperty("reach", 2.0));
        assertSlotRefused("desert_tower", "levelled out to", l -> l.addProperty("reach", 12.0));
        assertSlotRefused("volcano_town", "and landmark volcano_peak (radius 380) overlap", l -> l.addProperty("reach", 2.5));
        // Without levelling only the place itself counts, but that still does.
        RegionLayout.parse(with("volcano_town", l -> {
            l.addProperty("reach", 2.5);
            l.addProperty("level", false);
        }));
        assertSlotRefused("volcano_town", "overlap", l -> {
            l.addProperty("along", 0.7);
            l.addProperty("level", false);
        });
        assertSlotRefused("volcano_town", "no reach", l -> l.addProperty("kind", "harbor"));
    }

    @Test
    void aPlaceNeedsOnlyItsLineAndIsLevelledWhenBuilt() throws Exception {
        JsonObject json = shipped();
        json.getAsJsonArray("places").add(JsonParser.parseString(
                "{\"id\": \"camp\", \"region\": \"volcano\", \"kind\": \"town\", \"along\": 0.2, \"depth\": 0.3, \"radius\": 40}"));
        PlaceSlot camp = RegionLayout.parse(json).places().getLast();
        assertEquals(72.0, camp.range(), 1.0E-9);
        assertEquals(Facing.NORTH, camp.facing());
        assertTrue(camp.isLevelled(true));
        assertFalse(camp.isLevelled(false));
        json.getAsJsonArray("places").get(json.getAsJsonArray("places").size() - 1).getAsJsonObject().addProperty("level", true);
        assertTrue(RegionLayout.parse(json).places().getLast().isLevelled(false));
    }

    @Test
    void structuresTurnTheWayTheirPlaceFaces() throws Exception {
        RegionLayout shipped = RegionLayout.parse(shipped());
        for (PlaceSlot slot : shipped.places()) {
            // Decisions 0053, 0071 and 0072: their ways in are turned to the road.
            assertEquals(Map.of("forest_hunting", 3, "forest_hideout", 1, "forest_stones", 1).getOrDefault(slot.id(), 0), shipped.quarterTurns(slot), slot.id() + " must stay as it was");
        }
        String[] ids = {"north", "east", "south", "west"};
        for (int i = 0; i < 4; i++) {
            String facing = ids[i];
            RegionLayout l = RegionLayout.parse(with("winter_boss", p -> p.addProperty("facing", facing)));
            assertEquals(i, l.quarterTurns(l.places().stream().filter(p -> p.id().equals("winter_boss")).findFirst().orElseThrow()));
        }
        assertSlotRefused("winter_boss", "unknown facing up", p -> p.addProperty("facing", "up"));
        // The front is the south side of the plan. Turned toward the center it looks at the middle of the map to within 45 degrees.
        for (PlaceSlot slot : shipped.places()) {
            RegionLayout l = RegionLayout.parse(with(slot.id(), p -> p.addProperty("facing", "toward_center")));
            PlaceSlot turned = l.places().stream().filter(p -> p.id().equals(slot.id())).findFirst().orElseThrow();
            RegionLayout.Point c = l.centerOf(turned);
            if (Math.hypot(c.x(), c.z()) < 1.0) {
                assertEquals(0, l.quarterTurns(turned));
                continue;
            }
            double front = 180.0 + 90.0 * l.quarterTurns(turned);
            double off = Math.abs(Math.IEEEremainder(front - RegionLayout.angleOf(-c.x(), -c.z()), 360.0));
            assertTrue(off <= 45.001, slot.id() + " looks " + off + " degrees past the center");
        }
    }

    @Test
    void groundIsFoundTheSameWayEveryTime() {
        SlotGround.HeightAt hills = (x, z) -> (float) (100.0 + 30.0 * Math.sin(x / 40.0) * Math.cos(z / 55.0) + 8.0 * Math.sin(x / 7.0));
        for (int radius : new int[] {24, 64, 96}) {
            float low = Float.POSITIVE_INFINITY;
            float high = Float.NEGATIVE_INFINITY;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.hypot(x, z) > radius) continue;
                    low = Math.min(low, hills.at(300 + x, -200 + z));
                    high = Math.max(high, hills.at(300 + x, -200 + z));
                }
            }
            int found = SlotGround.median(hills, 300.0, -200.0, radius);
            assertEquals(found, SlotGround.median(hills, 300.0, -200.0, radius));
            assertTrue(found >= low && found <= high, radius + ": " + found + " is not between " + low + " and " + high);
        }
        assertEquals(70, SlotGround.median((x, z) -> 70.2F, 0.5, 0.5, 40.0));
        // A single peak on flat land does not lift the place.
        assertEquals(70, SlotGround.median((x, z) -> Math.hypot(x, z) < 12 ? 200.0F : 70.0F, 0.0, 0.0, 40.0));
        assertEquals(80, SlotGround.median((x, z) -> 80.0F + x, 0.0, 0.0, 40.0));
    }

    private static JsonObject with(String slot, Consumer<JsonObject> change) throws Exception {
        JsonObject json = shipped();
        for (String list : new String[] {"places", "landmarks"}) {
            json.getAsJsonArray(list).forEach(e -> {
                if (e.getAsJsonObject().get("id").getAsString().equals(slot)) change.accept(e.getAsJsonObject());
            });
        }
        return json;
    }

    private static void assertSlotRefused(String slot, String why, Consumer<JsonObject> breakIt) throws Exception {
        JsonObject json = with(slot, breakIt);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(json));
        assertTrue(e.getMessage().contains(slot) && e.getMessage().contains(why), e.getMessage());
    }

    private static void assertRefused(String named, String why, Consumer<JsonObject> breakIt) throws Exception {
        JsonObject json = shipped();
        breakIt.accept(json.getAsJsonArray("landmarks").get(0).getAsJsonObject());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(json));
        assertTrue(e.getMessage().contains(named) && e.getMessage().contains(why), e.getMessage());
    }

    @Test
    void regionWeightsFadeAcrossBordersWithoutBreaks() throws Exception {
        for (int radius : new int[] {2048, 8192}) {
            RegionLayout l = layout(radius);
            RegionGeometry g = l.geometry();
            float[] w = new float[g.regionCount()];
            float[] before = new float[w.length];
            for (double distance : new double[] {l.centerRadius(), l.centerRadius() + 60, radius * 0.7, radius - 5, radius + 50}) {
                int steps = (int) (distance * 2 * Math.PI);
                g.weights(0, -distance, 96, before);
                for (int i = 1; i <= steps; i++) {
                    RegionLayout.Point p = RegionLayout.polar(i * 360.0 / steps, distance);
                    g.weights(p.x(), p.z(), 96, w);
                    float sum = 0;
                    for (int k = 0; k < w.length; k++) {
                        assertTrue(Math.abs(w[k] - before[k]) < 0.03, "jump at " + p);
                        sum += w[k];
                    }
                    assertEquals(1.0F, sum, 1e-4F);
                    System.arraycopy(w, 0, before, 0, w.length);
                }
            }
            for (int k = 0; k < w.length; k++) {
                RegionLayout.Point m = l.middleOf(g.regionAt(k));
                g.weights(m.x(), m.z(), 96, w);
                assertEquals(1.0F, w[k], 1e-6F, g.regionAt(k));
            }
            assertEquals(1.0, g.insideWeight(0, -radius, 96), 1e-9);
            assertEquals(0.0, g.insideWeight(0, -radius - 96, 96), 1e-9);
        }
    }

    @Test
    void bordersAreMeasured() throws Exception {
        RegionLayout l = RegionLayout.parse(shipped());
        double rc = l.centerRadius();
        RegionHit nearCenterLine = l.at(0, -(rc + 5));
        assertEquals(Border.CENTER, nearCenterLine.border());
        assertEquals(5, nearCenterLine.borderDistance(), 1e-6);
        assertTrue(nearCenterLine.onBorder());
        RegionLayout.Point line = l.ringLine(1, 1500);
        RegionHit onLine = l.at(line.x(), line.z());
        assertEquals(Border.RING, onLine.border());
        assertTrue(onLine.borderDistance() < 1e-6);
        RegionGeometry g = l.geometry();
        assertEquals(5, g.borderDistance(Border.CENTER, 0, -(rc + 5)), 1e-6);
        assertEquals(0, g.borderDistance(Border.RING, line.x(), line.z()), 1e-6);
        assertEquals(48, g.borderDistance(Border.EDGE, 2000, 0), 1e-6);
        assertTrue(l.at(l.middleOf("volcano").x(), l.middleOf("volcano").z()).borderDistance() > 200);
    }

    @Test
    void badLayoutsAreRefusedWithReadableErrors() throws Exception {
        JsonObject tooSmall = shipped();
        tooSmall.addProperty("radius", 100);
        assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(tooSmall));
        JsonObject missing = shipped();
        missing.getAsJsonObject("regions").remove("desert");
        assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(missing));
        JsonObject onBorder = shipped();
        onBorder.getAsJsonArray("places").get(1).getAsJsonObject().addProperty("depth", 0.999);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RegionLayout.parse(onBorder));
        assertTrue(e.getMessage().contains("forest_tower"), e.getMessage());
    }
}
