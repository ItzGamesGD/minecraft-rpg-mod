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
                "rune_infuse", "rune_infuse_fire", "rune_infuse_lightning", "rune_infuse_wind", "rune_infuse_ice",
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
                "forge/forge_bg", "forge/panel", "forge/title_bar", "forge/anvil",
                "forge/button_enhance", "forge/button_enhance_hover", "forge/button_enhance_off",
                "forge/button_break", "forge/button_break_hover",
                "forge/emblem", "forge/gem_empty", "forge/gem_filled")) {
            Path png = ASSETS.resolve("textures/gui/sprites/" + sprite + ".png");
            assertTrue(Files.isRegularFile(png), "missing UI sprite " + png);
        }
        Path panelMeta = ASSETS.resolve("textures/gui/sprites/forge/panel.png.mcmeta");
        assertTrue(Files.isRegularFile(panelMeta), "missing 9-slice metadata " + panelMeta);
        for (String additive : List.of(
                "ring1", "ring2", "ring3", "circle_core",
                "vfx_sparks", "vfx_flash", "vfx_pillar", "hammer_strike", "ember_soft")) {
            Path png = ASSETS.resolve("textures/gui/forge/" + additive + ".png");
            assertTrue(Files.isRegularFile(png), "missing additive forge texture " + png);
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
