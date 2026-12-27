package dev.itzgamesgd.rpgmod.combat.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0049: the shipped skills, what a blow covers, and the points in the slots. */
class SkillTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static Skill read(String text) {
        return Skill.parse(JsonParser.parseString(text));
    }

    @Test
    void everySkillHasItsPictureAndItsWords() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(RESOURCES.resolve("data/rpgmod/skills"))) {
            files = found.toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            Skill skill = read(Files.readString(file));
            assertTrue(skill.damage(0) > 0, file + " does no damage");
            assertTrue(skill.cooldownTicks() > skill.ticks(), file + " is ready before it is over");
            Path icon = RESOURCES.resolve("assets/" + skill.icon().getNamespace() + "/textures/gui/sprites/" + skill.icon().getPath() + ".png");
            assertTrue(Files.exists(icon), file + " has no picture " + icon);
            for (String lang : List.of("ko_kr", "en_us")) {
                String words = Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
                for (String key : List.of(skill.name(), skill.about())) assertTrue(words.contains("\"" + key + "\""), key + " in " + lang);
            }
        }
    }

    /** Decision 0082: something is seen where it hurts, when it hurts. */
    @Test
    void everySkillCutsThroughTheAir() throws IOException {
        try (Stream<Path> found = Files.list(RESOURCES.resolve("data/rpgmod/skills"))) {
            for (Path file : found.toList()) {
                List<SkillPart> parts = read(Files.readString(file)).parts();
                SkillPart.Strike strike = parts.stream().filter(SkillPart.Strike.class::isInstance).map(SkillPart.Strike.class::cast).findFirst().orElseThrow();
                assertTrue(parts.stream().anyMatch(part -> part instanceof SkillPart.Cut cut && cut.at() >= strike.at() && cut.at() < strike.at() + strike.ticks()
                        && cut.area().reach() >= strike.area().reach()), file.toString());
            }
        }
    }

    @Test
    void anAreaIsAheadOrAllAround() {
        // Yaw 0 looks towards +z, and 90 towards -x.
        SkillArea ahead = new SkillArea(3, 90);
        assertTrue(ahead.holds(0, 3, 0, 0));
        assertTrue(ahead.holds(1.9, 2, 0, 0));
        assertFalse(ahead.holds(2.1, 2, 0, 0));
        assertFalse(ahead.holds(0, -2, 0, 0));
        assertTrue(ahead.holds(-2, 0, 90, 0));
        assertFalse(ahead.holds(0, 3.2, 0, 0));
        assertTrue(ahead.holds(0, 3.2, 0, 0.3), "its edge is within reach");
        assertTrue(ahead.holds(0, -0.9, 0, 0.3), "too close to miss");
        assertTrue(new SkillArea(3, 360).holds(0, -3, 0, 0));
    }

    @Test
    void looksAreSpreadOverTheWholeArea() {
        SkillArea ahead = new SkillArea(3, 90);
        assertEquals(-45, ahead.way(0, 0, 3));
        assertEquals(0, ahead.way(0, 1, 3));
        assertEquals(45, ahead.way(0, 2, 3));
        assertEquals(10, ahead.way(10, 0, 1));
        // All around, the last is not on top of the first.
        assertEquals(90, new SkillArea(3, 360).way(0, 3, 4));
    }

    @Test
    void pointsBelongToSlotsAndMakeThemStronger() {
        SkillPoints points = SkillPoints.NONE.more(1).more(1);
        assertEquals(List.of(0, 2), points.slots());
        assertEquals(0, points.in(2));
        assertEquals(2, points.spent());
        Skill skill = read("{\"name\": \"n\", \"icon\": \"a:b\", \"mana\": 1, \"cooldown\": 1.5, \"damage_per_point\": 0.1, \"parts\": ["
                + "{\"type\": \"strike\", \"reach\": 1, \"angle\": 90, \"damage\": 1}, {\"type\": \"strike\", \"at\": 4, \"ticks\": 3, \"reach\": 1, \"angle\": 90, \"damage\": 1}]}");
        assertEquals(30, skill.cooldownTicks());
        assertEquals(7, skill.ticks());
        assertEquals(2.4, skill.damage(2), 1e-9);
    }

    @Test
    void brokenSkillsAreRefusedAndSayWhere() {
        String start = "{\"name\": \"n\", \"icon\": \"a:b\", \"mana\": 1, \"cooldown\": 1, \"damage_per_point\": 0, \"parts\": [";
        for (String part : List.of("", "{\"type\": \"jump\"}", "{\"type\": \"dash\"}", "{\"type\": \"dash\", \"distance\": 5, \"tick\": 3}",
                "{\"type\": \"strike\", \"reach\": 0, \"angle\": 90, \"damage\": 1}", "{\"type\": \"sound\", \"sound\": \"a:b\", \"volume\": 1, \"pitch\": 1, \"ticks\": 2}",
                "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90}", "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90, \"color\": \"red\"}")) {
            String why = assertThrows(IllegalArgumentException.class, () -> read(start + part + "]}"), part).getMessage();
            assertTrue(why.contains("skill.parts"), why);
        }
    }
}
