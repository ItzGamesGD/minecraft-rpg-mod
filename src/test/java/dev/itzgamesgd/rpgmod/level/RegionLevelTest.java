package dev.itzgamesgd.rpgmod.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.level.RegionLevels.RegionLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class RegionLevelTest {
    private static RegionLevel parse(String json) {
        return RegionLevel.parse(JsonParser.parseString(json));
    }

    @Test
    void readsOneRegionPerFileAndRefusesHalfAFile() {
        assertEquals(new RegionLevel("forest", 1), parse("{\"region\": \"forest\", \"level\": 1}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"region\": \"forest\"}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"region\": \"forest\", \"level\": 0}"));
        assertThrows(IllegalArgumentException.class, () -> parse("[]"));
    }

    @Test
    void twoFilesForOneRegionAreReported() {
        TreeMap<Identifier, RegionLevel> files = new TreeMap<>();
        files.put(Identifier.parse("rpgmod:a"), new RegionLevel("forest", 1));
        files.put(Identifier.parse("rpgmod:b"), new RegionLevel("forest", 2));
        List<String> problems = new ArrayList<>();
        RegionLevels.check(files, problems::add);
        assertEquals(1, problems.size(), problems.toString());
    }
}
