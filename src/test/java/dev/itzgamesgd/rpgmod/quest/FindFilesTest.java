package dev.itzgamesgd.rpgmod.quest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Whoever is to look into something gets to it: it lies on the floor, not on the roof over it (decision 0071). */
class FindFilesTest {
    private static final Pattern SOFT = Pattern.compile("minecraft:(air|.*grass|fern|bush|.*_carpet|.*mushroom|dead_bush|leaf_litter|wildflowers)");
    /** A bank or a step at most. What is higher is a roof. */
    private static final int LOW = 2;

    @Test
    void everyFindLiesOnTheFloor() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.list(Path.of("src/main/resources/data/rpgmod/finds"))) {
            files = all.toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            Finds.Find find = Finds.Find.parse(JsonParser.parseString(Files.readString(file)));
            Map<Vec3, String> blocks = PlaceBlocks.of(find.place());
            Finds.Offset open = find.levelWith();
            double floor = blocks.entrySet().stream().filter(e -> e.getKey().x == open.x() && e.getKey().z == open.z() && !soft(e.getValue())).mapToDouble(e -> e.getKey().y).max().orElse(0);
            assertTrue(floor <= LOW, file + ": there is a roof at " + open + ", " + floor + " high. Give it a level_with");
            Vec3 at = new Vec3(find.at().x(), floor + 1, find.at().z());
            assertTrue(soft(blocks.getOrDefault(at, "minecraft:air")) && soft(blocks.getOrDefault(at.add(0, 1, 0), "minecraft:air")), file + ": something is in the way at " + at);
            assertFalse(soft(blocks.getOrDefault(at.add(0, -1, 0), "minecraft:grass_block")), file + ": it hangs in the air at " + at);
            long sides = Stream.of(new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1))
                    .filter(side -> soft(blocks.getOrDefault(at.add(side), "minecraft:air")) && soft(blocks.getOrDefault(at.add(side).add(0, 1, 0), "minecraft:air"))).count();
            assertTrue(sides > 0, file + ": nobody gets to it");
        }
    }

    private static boolean soft(String block) {
        return !block.equals("minecraft:grass_block") && SOFT.matcher(block).matches();
    }
}
