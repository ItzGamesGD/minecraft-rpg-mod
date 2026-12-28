package dev.itzgamesgd.rpgmod.zone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Whoever the story takes somewhere stands on the ground there, and neither in a wall nor on a roof (decision 0079). */
class TravelFilesTest {
    private static final Pattern SOFT = Pattern.compile("minecraft:(air|.*grass|fern|bush|.*_carpet|.*mushroom|dead_bush|leaf_litter|wildflowers|dandelion|poppy|cornflower|oxeye_daisy|allium|azure_bluet|.*_tulip)");

    @Test
    void everyJourneyEndsOnFreeGround() throws IOException {
        List<JsonObject> journeys = new ArrayList<>();
        for (String folder : List.of("quests", "requests", "checkpoints")) {
            try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/rpgmod").resolve(folder))) {
                for (Path file : files.toList()) collect(JsonParser.parseString(Files.readString(file)), journeys);
            }
        }
        assertTrue(journeys.size() >= 4, "only " + journeys.size() + " journeys found");
        Map<String, Map<Vec3, String>> places = new HashMap<>();
        for (JsonObject journey : journeys) {
            String place = journey.get("place").getAsString();
            if (!places.containsKey(place)) places.put(place, PlaceBlocks.of(place));
            JsonArray at = journey.getAsJsonArray("at");
            // A whole number is the middle of a column. Somebody is 0.6 wide.
            for (double x : new double[] {0.2, 0.8}) for (double z : new double[] {0.2, 0.8}) {
                Vec3 column = new Vec3(Math.floor(at.get(0).getAsDouble() + x), 0, Math.floor(at.get(1).getAsDouble() + z));
                assertEquals(0, highest(places.get(place), column), "the journey to " + place + " " + at + " ends on something at " + column);
            }
        }
    }

    /** The highest thing there one cannot stand in, which is the ground itself where nothing stands. */
    private static int highest(Map<Vec3, String> blocks, Vec3 column) {
        for (int y = 40; y > 0; y--) if (!soft(blocks.getOrDefault(column.add(0, y, 0), "minecraft:air"))) return y;
        return 0;
    }

    private static boolean soft(String block) {
        return !block.equals("minecraft:grass_block") && SOFT.matcher(block).matches();
    }

    private static void collect(JsonElement element, List<JsonObject> journeys) {
        if (element.isJsonArray()) element.getAsJsonArray().forEach(one -> collect(one, journeys));
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        if (object.has("type") && object.get("type").getAsString().equals("rpgmod:travel")) journeys.add(object);
        object.asMap().values().forEach(one -> collect(one, journeys));
    }
}
