package dev.itzgamesgd.rpgmod.combat.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
                Skill skill = read(Files.readString(file));
                List<SkillPart> parts = Stream.concat(skill.parts().stream(), skill.again().stream()).toList();
                // What falls from the sky is seen by itself, and so is what flies away or waits in the sword.
                // What only lies on the ground is seen as long as it is there.
                if (parts.stream().anyMatch(part -> part instanceof SkillPart.Drop || part instanceof SkillPart.Wave || part instanceof SkillPart.Charge)) continue;
                var strikes = parts.stream().filter(SkillPart.Strike.class::isInstance).map(SkillPart.Strike.class::cast).toList();
                if (strikes.isEmpty()) {
                    assertTrue(parts.stream().anyMatch(SkillPart.Field.class::isInstance), file.toString());
                    continue;
                }
                SkillPart.Strike strike = strikes.getFirst();
                assertTrue(parts.stream().anyMatch(part -> part instanceof SkillPart.Cut cut && cut.at() >= strike.at() && cut.at() < strike.at() + strike.ticks()
                        && cut.area().reach() >= strike.area().reach()
                        || part instanceof SkillPart.Show show && (show.kind() == SkillPart.Show.Kind.THRUST || show.kind() == SkillPart.Show.Kind.SPIKES) && show.at() == strike.at() && show.reach() >= strike.area().reach()), file.toString());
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
        SkillPart.Leap leap = new SkillPart.Leap(0, 8, 3, 1.5, 0);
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
    }

    /** Decisions 0101 and 0102: the body does each blow when it lands, and has a way back after it. */
    @Test
    void everyMotionEndsInItsBlows() throws IOException {
        int moved = 0;
        try (Stream<Path> found = Files.list(RESOURCES.resolve("data/rpgmod/skills"))) {
            for (Path file : found.toList()) {
                Skill skill = read(Files.readString(file));
                var motions = skill.parts().stream().filter(SkillPart.Motion.class::isInstance).map(SkillPart.Motion.class::cast).toList();
                if (motions.isEmpty()) continue;
                moved++;
                SkillPart.Motion motion = motions.getFirst();
                int lands = skill.parts().stream().mapToInt(part -> switch (part) {
                    case SkillPart.Strike strike -> strike.at();
                    case SkillPart.Drop drop -> drop.at() + drop.ticks() - 1;
                    case SkillPart.Wave wave -> wave.at();
                    case SkillPart.Charge charge -> charge.at();
                    case SkillPart.Field field -> field.at();
                    default -> -1;
                }).max().orElseThrow();
                // The first press of some only lifts them up, and the blow comes with the second.
                if (lands < 0 && !skill.again().isEmpty()) continue;
                assertTrue(Math.abs(motion.strike() - lands) <= 1, file + " lands at " + lands + " and its motion at " + motion.strike());
                assertTrue(motion.ticks() > motion.strike() + 5, file + " has no way back");
            }
        }
        assertEquals(27, moved, "the knight's own three and twenty-four of the runes");
    }

    /** Decision 0102: fire gives the greater blows, and lightning breaks off what enemies do. */
    @Test
    void fireBurnsAndLightningHolds() throws IOException {
        for (String name : List.of("fire_1_thrust", "fire_1_fan", "fire_1_whirl", "fire_2_blade", "fire_2_fan", "fire_2_eruption")) {
            assertTrue(marks(name).stream().anyMatch(SkillMark.Burn.class::isInstance), name + " burns");
        }
        for (String name : List.of("lightning_1_thrust", "lightning_1_charge", "lightning_1_burst", "lightning_2_flash", "lightning_2_trident", "lightning_2_storm")) {
            assertTrue(marks(name).stream().anyMatch(SkillMark.Shock.class::isInstance), name + " shocks");
        }
        for (int slot = 0; slot < 3; slot++) for (int grade = 1; grade <= 2; grade++) {
            double fire = skillIn("fire_" + grade, slot).damage(0);
            double lightning = skillIn("lightning_" + grade, slot).damage(0);
            assertTrue(fire > lightning, "slot " + (slot + 1) + " of grade " + grade + ": fire " + fire + ", lightning " + lightning);
        }
    }

    /** Decision 0103: wind is quick and gathers enemies, and ice slows and freezes them. Neither hits as hard as fire. */
    @Test
    void windGathersAndIceHolds() throws IOException {
        for (String name : List.of("ice_1_thrust", "ice_1_fan", "ice_1_mist", "ice_2_spike", "ice_2_sheet", "ice_2_ring")) {
            assertTrue(marks(name).stream().anyMatch(mark -> mark instanceof SkillMark.Frost || mark instanceof SkillMark.Freeze || mark instanceof SkillMark.Slow), name + " is cold");
        }
        for (int grade = 1; grade <= 2; grade++) {
            String rune = "wind_" + grade;
            assertTrue(skillIn(rune, 0).cooldownTicks() + skillIn(rune, 1).cooldownTicks() <= skillIn("fire_" + grade, 0).cooldownTicks() + skillIn("fire_" + grade, 1).cooldownTicks(), rune + " is ready again at least as soon as fire");
            for (int slot = 0; slot < 3; slot++) for (String other : List.of("wind_", "ice_")) {
                double fire = skillIn("fire_" + grade, slot).damage(0);
                double less = skillIn(other + grade, slot).damage(0);
                assertTrue(fire >= less, other + grade + ", slot " + (slot + 1) + ": " + less + ", and fire " + fire);
            }
        }
        List<SkillPart> winds = new ArrayList<>();
        for (int grade = 1; grade <= 2; grade++) for (int slot = 0; slot < 3; slot++) winds.addAll(skillIn("wind_" + grade, slot).parts());
        assertEquals(2, winds.stream().filter(SkillPart.Pull.class::isInstance).count(), "one of each grade draws them together");
    }

    /** Decision 0103: what a second press adds is there from the start, and only a skill that leaves time for it has one. */
    @Test
    void aSecondPressHasTimeAndABlow() throws IOException {
        Skill dive = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/wind_1_dive.json")));
        assertFalse(dive.again().isEmpty());
        assertTrue(dive.again().stream().anyMatch(SkillPart.Strike.class::isInstance), "it comes down on somebody");
        assertTrue(dive.damage(0) > 0, "and that is counted");
        assertTrue(dive.parts().stream().filter(SkillPart.Rise.class::isInstance).mapToInt(SkillPart::ticks).max().orElse(0) >= 40, "they are up there for two seconds");
    }

    private static Skill skillIn(String rune, int slot) throws IOException {
        var skills = JsonParser.parseString(Files.readString(RESOURCES.resolve("data/rpgmod/runes/" + rune + ".json"))).getAsJsonObject()
                .getAsJsonObject("classes").getAsJsonObject("swordsman").getAsJsonArray("skills");
        assertEquals(3, skills.size(), rune + " fills every slot");
        return read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/" + skills.get(slot).getAsString().replace("rpgmod:", "") + ".json")));
    }

    private static List<SkillMark> marks(String name) throws IOException {
        return read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/" + name + ".json"))).parts().stream().flatMap(part -> switch (part) {
            case SkillPart.Strike strike -> strike.marks().stream();
            case SkillPart.Wave wave -> wave.marks().stream();
            case SkillPart.Charge charge -> charge.marks().stream();
            case SkillPart.Field field -> field.marks().stream();
            default -> Stream.<SkillMark>empty();
        }).toList();
    }

    /** Decision 0101: those that were there before are kept, though no slot has them now. */
    @Test
    void theOlderSkillsAreKept() throws IOException {
        Skill dash = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/dash_slash.json")));
        assertTrue(dash.parts().stream().anyMatch(SkillPart.Dash.class::isInstance));
        Skill area = read(Files.readString(RESOURCES.resolve("data/rpgmod/skills/area_slash.json")));
        assertTrue(area.parts().stream().anyMatch(part -> part instanceof SkillPart.Strike strike && strike.area().angle() == 360));
        // The runes' (decision 0102).
        for (String name : List.of("fire_1_dash", "fire_1_area", "fire_2_dash", "fire_2_area", "lightning_1_dash", "lightning_1_area", "lightning_2_dash", "lightning_2_area")) {
            assertTrue(marks(name).stream().anyMatch(mark -> !(mark instanceof SkillMark.Shock)), name);
        }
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
                "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90}", "{\"type\": \"cut\", \"reach\": 3, \"angle\": 90, \"color\": \"red\"}",
                "{\"type\": \"charge\", \"blows\": 0, \"seconds\": 8, \"damage\": 1}", "{\"type\": \"fire\", \"reach\": 3, \"angle\": 90}",
                "{\"type\": \"show\", \"name\": \"dance\", \"reach\": 3, \"color\": \"#FFFFFF\"}", "{\"type\": \"motion\", \"name\": \"whirl\", \"ticks\": 9, \"strikes\": []}",
                "{\"type\": \"strike\", \"reach\": 1, \"angle\": 90, \"damage\": 1, \"marks\": [{\"type\": \"shock\"}]}")) {
            String why = assertThrows(IllegalArgumentException.class, () -> read(start + part + "]}"), part).getMessage();
            assertTrue(why.contains("skill.parts"), why);
        }
    }
}
