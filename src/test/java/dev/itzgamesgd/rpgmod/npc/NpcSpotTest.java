package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** The game puts a person of the story on the highest block of their column, so nothing may be over them (decision 0086). */
class NpcSpotTest {
    @Test
    void nothingIsOverTheirHeads() throws Exception {
        Map<String, Map<Vec3, String>> places = new HashMap<>();
        TreeSet<String> under = new TreeSet<>();
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/rpgmod/npcs"))) {
            for (Path file : files.toList()) {
                JsonObject npc = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!npc.has("place") || !npc.has("offset")) continue;
                String place = npc.get("place").getAsString();
                if (!places.containsKey(place)) places.put(place, PlaceBlocks.of(place));
                double x = npc.getAsJsonArray("offset").get(0).getAsDouble();
                double z = npc.getAsJsonArray("offset").get(1).getAsDouble();
                for (int y = 1; y < 60; y++) {
                    String block = places.get(place).getOrDefault(new Vec3(x, y, z), "minecraft:air");
                    if (!block.equals("minecraft:air") && !block.contains("leaves") && !block.contains("carpet")) under.add(file.getFileName() + " is under " + block + " at " + y);
                }
            }
        }
        assertEquals(new TreeSet<>(), under);
    }
}
