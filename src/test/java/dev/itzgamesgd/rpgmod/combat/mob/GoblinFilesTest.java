package dev.itzgamesgd.rpgmod.combat.mob;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Decision 0028: every goblin has the files its id promises. */
class GoblinFilesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/rpgmod");

    @Test
    void everyKindHasAModelATextureAndAName() throws IOException {
        for (String id : new String[] {"mossear_goblin", "oliveear_goblin", "coinpouch_goblin", "orc_warrior", "orc_shield", "orc_javelin", "orc_centurion", "ruin_keeper", "ruin_goblin"}) {
            JsonObject model = JsonParser.parseString(Files.readString(ASSETS.resolve("mobs/" + id + ".json"))).getAsJsonObject();
            for (String bone : new String[] {"root", "body", "head"}) assertTrue(model.getAsJsonObject("bones").has(bone), id + " has no " + bone);
            for (String move : new String[] {"run", "attack", "jump"}) assertTrue(model.getAsJsonObject("animations").has(move), id + " cannot " + move);
            assertTrue(Files.exists(ASSETS.resolve("textures/entity/" + id + ".png")), id + " has no texture");
            for (String lang : new String[] {"ko_kr", "en_us"}) {
                assertTrue(Files.readString(ASSETS.resolve("lang/" + lang + ".json")).contains("entity.rpgmod." + id), id + " has no name in " + lang);
            }
        }
    }
}
