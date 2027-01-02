package dev.itzgamesgd.rpgmod.combat.mob;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Decisions 0028 and 0113: every goblin has the files its id promises, and received attacks strike when they hurt. */
class GoblinFilesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/rpgmod");
    private static final Path DATA = Path.of("src/main/resources/data/rpgmod");

    @Test
    void everyKindHasAModelATextureAndAName() throws IOException {
        for (String id : new String[] {"mossear_goblin", "oliveear_goblin", "coinpouch_goblin", "goblin_captain", "orc_warrior", "orc_shield", "orc_javelin", "orc_centurion", "ruin_keeper", "ruin_goblin"}) {
            JsonObject model = JsonParser.parseString(Files.readString(ASSETS.resolve("mobs/" + id + ".json"))).getAsJsonObject();
            for (String bone : new String[] {"root", "body", "head"}) assertTrue(model.getAsJsonObject("bones").has(bone), id + " has no " + bone);
            for (String move : new String[] {"run", "attack", "jump"}) assertTrue(model.getAsJsonObject("animations").has(move), id + " cannot " + move);
            assertTrue(Files.exists(ASSETS.resolve("textures/entity/" + id + ".png")), id + " has no texture");
            for (String lang : new String[] {"ko_kr", "en_us"}) {
                assertTrue(Files.readString(ASSETS.resolve("lang/" + lang + ".json")).contains("entity.rpgmod." + id), id + " has no name in " + lang);
            }
        }
    }

    @Test
    void receivedAttacksStrikeWithinATickOfTheDamage() throws IOException {
        // The game fits the usual blow to its tick from where GoblinModel takes the drawn one to fall.
        for (String id : new String[] {"goblin_captain", "orc_warrior"}) assertEquals(7.2, blow(id, "attack"), 0.01, id);
        JsonObject leader = read(DATA.resolve("bosses/goblin_leader.json")).getAsJsonObject("attacks");
        for (String attack : new String[] {"sweep", "smash"}) strikesWithTheDamage("goblin_leader", leader.getAsJsonObject(attack));
        for (String id : new String[] {"goblin_captain", "orc_warrior"}) {
            for (JsonElement habit : read(DATA.resolve("mobs/" + id + ".json")).getAsJsonArray("habits")) strikesWithTheDamage(id, habit.getAsJsonObject());
        }
    }

    private static void strikesWithTheDamage(String id, JsonObject attack) throws IOException {
        JsonElement strike = attack.getAsJsonArray("strikes").get(0);
        int hurts = strike.isJsonObject() ? strike.getAsJsonObject().get("at").getAsInt() : strike.getAsInt();
        String animation = attack.get("animation").getAsString();
        assertEquals(hurts, blow(id, animation), 1, id + " " + animation);
    }

    /** When it falls in the file, in ticks. */
    private static double blow(String id, String animation) throws IOException {
        return read(ASSETS.resolve("mobs/" + id + ".json")).getAsJsonObject("animations").getAsJsonObject(animation).get("blow").getAsDouble() * 20;
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
