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
                // What falls from the sky is seen by itself.
                if (parts.stream().anyMatch(SkillPart.Drop.class::isInstance)) continue;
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
    void aLeapComesDownAgain() {
        SkillPart.Leap leap = new SkillPart.Leap(0, 8, 3, 1.5);
        assertEquals(0, leap.height(0));
        assertEquals(1.5, leap.height(4));
        assertEquals(0, leap.height(8));
        assertEquals(leap.height(2), leap.height(6), 1e-9);
    }

    /** Decision 0101: the first is for one enemy, the third for everyone around, and what the body does ends with the blow. */
    @Test
    void theKnightsOwnSkillsFollowTheirSlots() throws IOException {
        Skill first = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/leap_smash.json")));
        assertTrue(first.parts().stream().filter(SkillPart.Strike.class::isInstance).allMatch(part -> ((SkillPart.Strike) part).most() == 1));
        Skill third = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/sky_sword.json")));
        SkillPart.Drop drop = third.parts().stream().filter(SkillPart.Drop.class::isInstance).map(SkillPart.Drop.class::cast).findFirst().orElseThrow();
        assertTrue(drop.reach() > drop.ahead() + 1, "whoever stands behind is reached as well");
        assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/items/" + drop.item().getPath() + ".json")));
        for (String name : List.of("leap_smash", "wide_sweep", "sky_sword")) {
            Skill skill = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/" + name + ".json")));
            SkillPart.Motion motion = skill.parts().stream().filter(SkillPart.Motion.class::isInstance).map(SkillPart.Motion.class::cast).findFirst().orElseThrow();
            int lands = skill.parts().stream().mapToInt(part -> part instanceof SkillPart.Strike strike ? strike.at() : part instanceof SkillPart.Drop one ? one.at() + one.ticks() - 1 : -1).max().orElseThrow();
            assertTrue(Math.abs(motion.strike() - lands) <= 1, name + " lands at " + lands + " and its motion at " + motion.strike());
            assertTrue(motion.ticks() > motion.strike() + 5, name + " has no way back");
        }
    }

    /** Decision 0101: those that were there before are kept, though no slot has them now. */
    @Test
    void theOlderSkillsAreKept() throws IOException {
        Skill dash = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/dash_slash.json")));
        assertTrue(dash.parts().stream().anyMatch(SkillPart.Dash.class::isInstance));
        Skill area = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/area_slash.json")));
        assertTrue(area.parts().stream().anyMatch(part -> part instanceof SkillPart.Strike strike && strike.area().angle() == 360));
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
        for (String part : List.of("", "{\"type\": \"jump\"}", "{\"type\": \"dash\"}", "{\"type\": \"dash\", \"distance\": 5, \"tick\": 3}", "{\"type\": \"leap\", \"distance\": 5}", "{\"type\": \"motion\", \"name\": \"dance\", \"strike\": 3}",
                "{\"type\": \"strike\", \"reach\": 1, \"angle\": 90, \"damage\": 1, \"most\": 0}", "{\"type\": \"drop\", \"ahead\": 1, \"reach\": 3, \"damage\": 1, \"size\": 1, \"color\": \"#FFFFFF\"}",
                "{\"type\": \"strike\", \"reach\": 0, \"angle\": 90, \"damage\": 1}", "{\"type\": \"sound\", \"sound\": \"a:b\", \"volume\": 1, \"pitch\": 1, \"ticks\": 2}",
                "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90}", "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90, \"color\": \"red\"}")) {
            String why = assertThrows(IllegalArgumentException.class, () -> read(start + part + "]}"), part).getMessage();
            assertTrue(why.contains("skill.parts"), why);
        }
    }
}
