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
