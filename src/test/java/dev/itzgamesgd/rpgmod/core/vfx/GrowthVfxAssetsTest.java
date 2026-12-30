package dev.itzgamesgd.rpgmod.core.vfx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Verifies every generated growth VFX particle, 3D model, and smithing UI sprite is present and valid. */
class GrowthVfxAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/rpgmod");

    @Test
    void everyGrowthParticleDefinitionAndTextureExists() throws IOException {
        List<String> particles = List.of(
                "enhance_spark", "breakthrough_ring",
                "rune_infuse", "rune_infuse_fire", "rune_infuse_lightning",
                "level_up");
        for (String name : particles) {
            Path def = ASSETS.resolve("particles/" + name + ".json");
            assertTrue(Files.isRegularFile(def), "missing particle definition " + def);
            JsonObject json = JsonParser.parseString(Files.readString(def)).getAsJsonObject();
            JsonArray textures = json.getAsJsonArray("textures");
            assertTrue(textures.size() >= 4, name + " should have animated frames");
            for (JsonElement entry : textures) {
                String id = entry.getAsString();
                assertTrue(id.startsWith("rpgmod:"), "texture must use rpgmod namespace: " + id);
                Path png = ASSETS.resolve("textures/particle/" + id.substring("rpgmod:".length()) + ".png");
                assertTrue(Files.isRegularFile(png), "missing particle texture " + png);
            }
        }
    }

    @Test
    void effectModelsAndUiSpritesExist() throws IOException {
        for (String model : List.of("breakthrough_ring", "level_up")) {
            Path jsonPath = ASSETS.resolve("vfx/" + model + ".json");
            Path pngPath = ASSETS.resolve("textures/vfx/" + model + ".png");
            assertTrue(Files.isRegularFile(jsonPath), "missing 3D effect model " + jsonPath);
            assertTrue(Files.isRegularFile(pngPath), "missing 3D effect texture " + pngPath);
            JsonObject json = JsonParser.parseString(Files.readString(jsonPath)).getAsJsonObject();
            assertTrue(json.has("bones") && json.getAsJsonObject("bones").has("root"), model + " must have root bone");
        }
        for (String sprite : List.of(
                "vfx/ui_slot_glow", "vfx/ui_combine_flash",
                "smithing/anvil", "smithing/hammer",
                "smithing/rune_circle_outer", "smithing/rune_circle_inner",
                "smithing/star_node", "smithing/star_node_dim",
                "smithing/crucible", "smithing/spotlight_beam",
                "smithing/radial_halo", "smithing/spark_dot")) {
            Path png = ASSETS.resolve("textures/gui/sprites/" + sprite + ".png");
            assertTrue(Files.isRegularFile(png), "missing UI sprite " + png);
        }
    }

    @Test
    void provisionalGradeColorsAndElementColorsAreDistinct() {
        assertEquals(6, GrowthVfx.GRADE_COLORS.length, "E through S grades should have 6 colors");
        Set<Integer> distinct = new HashSet<>();
        for (int color : GrowthVfx.GRADE_COLORS) distinct.add(color);
        assertEquals(6, distinct.size(), "each grade color should be distinct");
        assertNotEquals(GrowthParticles.elementColor("fire"), GrowthParticles.elementColor("lightning"));
        assertNotEquals(0, GrowthParticles.elementColor(""));
    }
}
