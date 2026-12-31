package dev.itzgamesgd.rpgmod.combat.fight;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0087: whatever picture a file names is there, and every rune has all that a blow can need. */
class StrikePicturesTest {
    private static final Path DATA = Path.of("src/main/resources/data/rpgmod");
    private static final Path PICTURES = Path.of("src/main/resources/assets/rpgmod/textures/effect");

    private static Set<String> named(String folder, String key) throws IOException {
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.list(DATA.resolve(folder))) {
            for (Path file : files.toList()) {
                Matcher name = Pattern.compile("\"" + key + "\": *\"([^\"]+)\"").matcher(Files.readString(file));
                while (name.find()) found.add(name.group(1));
            }
        }
        return found;
    }

    @Test
    void everyPictureThatIsNamedIsThereAndNoOther() throws IOException {
        Set<String> wanted = new TreeSet<>(named("skills", "look"));
        wanted.addAll(named("techniques", "look"));
        // Not pictures, but what lies on the ground or goes along with somebody.
        wanted.removeAll(Set.of("gale", "ice", "mist"));
        Set<String> runes = named("runes", "looks");
        assertEquals(Set.of("fire", "ice", "lightning", "wind"), runes);
        for (String rune : runes) {
            for (String blow : new String[] {"slash", "wide_slash", "counter", "finisher", "trail", "blade", "burst"}) wanted.add(blow + "_" + rune);
        }
        // What stays on the ground, on enemies and between them (decisions 0102 and 0103).
        wanted.addAll(Set.of("flame_fire", "embers_fire", "bolt_lightning", "shock_lightning", "crystal_ice", "sheet_ice"));
        // What is always seen along the blade of each.
        wanted.addAll(Set.of("plain", "blaze_fire", "wisp_fire", "pop_lightning", "gust_wind", "mist_ice", "glint_ice", "flake_ice"));
        try (Stream<Path> files = Files.list(PICTURES)) {
            assertEquals(wanted, new TreeSet<>(files.map(file -> file.getFileName().toString().replace(".png", "")).toList()));
        }
    }
}
