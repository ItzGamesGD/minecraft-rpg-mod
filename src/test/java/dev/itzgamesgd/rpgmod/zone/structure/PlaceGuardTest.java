package dev.itzgamesgd.rpgmod.zone.structure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Decision 0071: vanilla's lakes stay away from what the layout builds. */
class PlaceGuardTest {
    private static RegionLayout shipped() throws Exception {
        return RegionLayout.parse(JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/rpgmod/worldgen/world_preset/rpg.json"))).getAsJsonObject()
                .getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator").getAsJsonObject("biome_source").getAsJsonObject("layout"));
    }

    @Test
    void noLakeOnAPlaceOrARoad() throws Exception {
        RegionLayout layout = shipped();
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point middle = layout.centerOf(slot);
            for (double part : new double[] {0, 0.7, 1}) {
                assertTrue(PlaceGuard.lakeOnPlace(layout, (int) (middle.x() + slot.radius() * part), 70, middle.blockZ()), slot.id());
            }
        }
        for (Trail trail : layout.trails()) for (RegionLayout.Point at : trail.way()) assertTrue(PlaceGuard.lakeOnPlace(layout, at.blockX() + 6, 70, at.blockZ()), trail.id());
    }

    @Test
    void elsewhereAndFarBelowTheyMayBe() throws Exception {
        RegionLayout layout = shipped();
        RegionLayout.Point village = layout.centerOf(layout.places().stream().filter(slot -> slot.id().equals("forest_village")).findFirst().orElseThrow());
        assertFalse(PlaceGuard.lakeOnPlace(layout, village.blockX(), 20, village.blockZ()));
        int free = 0;
        for (int x = -1000; x <= 1000; x += 100) for (int z = -1000; z <= 1000; z += 100) if (!PlaceGuard.lakeOnPlace(layout, x, 70, z)) free++;
        assertTrue(free > 200, "most of the map is as it was, " + free + " of 441");
    }
}
