package dev.itzgamesgd.rpgmod.zone.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
