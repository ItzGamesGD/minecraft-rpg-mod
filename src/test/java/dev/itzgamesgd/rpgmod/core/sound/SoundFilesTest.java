package dev.itzgamesgd.rpgmod.core.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0083: every sound the mod names has its files, and every file is heard somewhere. */
class SoundFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/rpgmod");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");
    private static final Pattern NAMED = Pattern.compile("\"(?:sound|music)\": *\"rpgmod:([a-z_./0-9]+)\"");
    /** They are heard inside the player's own head, so they may be wider than one point. */
    private static final Set<String> EVERYWHERE = Set.of(RpgSounds.DONE.path(), RpgSounds.LEVEL_UP.path());

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    /** Which files each sound plays, and whether they are read bit by bit. */
    private static Map<String, Map<String, Boolean>> sounds() throws IOException {
        Map<String, Map<String, Boolean>> all = new TreeMap<>();
        for (Map.Entry<String, JsonElement> sound : read(ASSETS.resolve("sounds.json")).entrySet()) {
            Map<String, Boolean> files = new TreeMap<>();
            for (JsonElement file : sound.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                boolean plain = file.isJsonPrimitive();
                String name = plain ? file.getAsString() : file.getAsJsonObject().get("name").getAsString();
                assertTrue(name.startsWith("rpgmod:"), sound.getKey() + " plays " + name);
                files.put(name.substring(7), !plain && file.getAsJsonObject().get("stream").getAsBoolean());
            }
            assertTrue(!files.isEmpty(), sound.getKey() + " plays nothing");
            all.put(sound.getKey(), files);
        }
        return all;
    }

    /** Named in the data as {@code "sound"} or {@code "music"}. */
    private static Set<String> named(Path folder) throws IOException {
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                Matcher all = NAMED.matcher(Files.readString(file));
                while (all.find()) found.add(all.group(1));
            }
        }
        return found;
    }

    private static Set<String> own() {
        return Arrays.stream(RpgSounds.values()).map(RpgSounds::path).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void everySoundHasItsFilesAndEveryFileIsUsed() throws IOException {
        Map<String, Map<String, Boolean>> sounds = sounds();
        Set<String> expected = own();
        Set<String> music = named(DATA).stream().filter(name -> name.startsWith("music.")).collect(Collectors.toCollection(TreeSet::new));
        expected.addAll(music);
        assertEquals(expected, sounds.keySet(), "what the code and the data name, and what sounds.json has");
        Set<String> used = new TreeSet<>();
        for (Map.Entry<String, Map<String, Boolean>> sound : sounds.entrySet()) {
            for (Map.Entry<String, Boolean> file : sound.getValue().entrySet()) {
                Path path = ASSETS.resolve("sounds/" + file.getKey() + ".ogg");
                assertTrue(Files.isRegularFile(path), sound.getKey() + " has no " + path);
                assertTrue(used.add(file.getKey()), file.getKey() + " belongs to two sounds");
                boolean long_ = music.contains(sound.getKey());
                assertEquals(long_, file.getValue(), sound.getKey() + ": only music is read bit by bit");
                // The game hears one with two channels from everywhere at once, however far away it is.
                assertEquals(long_ || EVERYWHERE.contains(sound.getKey()) ? 2 : 1, channels(path), "channels of " + path);
            }
        }
        try (Stream<Path> files = Files.walk(ASSETS.resolve("sounds"))) {
            Set<String> there = files.filter(Files::isRegularFile).map(file -> ASSETS.resolve("sounds").relativize(file).toString().replace('\\', '/').replace(".ogg", ""))
                    .collect(Collectors.toCollection(TreeSet::new));
            assertEquals(there, used, "files, and what is played of them");
        }
    }

    /** From the first page of the file. */
    private static int channels(Path ogg) throws IOException {
        byte[] start = Arrays.copyOf(Files.readAllBytes(ogg), 80);
        int at = new String(start, StandardCharsets.ISO_8859_1).indexOf("\u0001vorbis");
        assertTrue(at > 0, ogg + " is no Ogg Vorbis");
        return start[at + 11];
    }

    @Test
    void everySoundOfTheWorldIsWrittenOutForThoseWhoDoNotHearIt() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        for (String language : List.of("ko_kr", "en_us")) {
            JsonObject words = read(ASSETS.resolve("lang/" + language + ".json"));
            Set<String> written = words.keySet().stream().filter(key -> key.startsWith("subtitles.")).collect(Collectors.toCollection(TreeSet::new));
            Set<String> wanted = new TreeSet<>();
            for (Map.Entry<String, JsonElement> sound : sounds.entrySet()) {
                // Whoever presses a button knows it, and music would stand there all the time.
                if (sound.getKey().startsWith("ui.") || sound.getKey().startsWith("music.")) continue;
                assertEquals("subtitles.rpgmod." + sound.getKey(), sound.getValue().getAsJsonObject().get("subtitle").getAsString());
                wanted.add("subtitles.rpgmod." + sound.getKey());
            }
            assertEquals(wanted, written, language);
        }
    }

    @Test
    void theDataNamesOnlySoundsThatThereAre() throws IOException {
        Set<String> known = sounds().keySet();
        for (String name : named(DATA)) assertTrue(known.contains(name), "nothing sounds as " + name);
    }

    /** A piece without a place of that name would never be heard. */
    @Test
    void everyPlaceWithMusicIsOnTheMap() throws IOException {
        String map = Files.readString(DATA.resolve("worldgen/world_preset/rpg.json"));
        try (Stream<Path> files = Files.list(DATA.resolve("music"))) {
            for (Path file : files.toList()) {
                Music music = Music.parse(read(file));
                String place = file.getFileName().toString().replace(".json", "");
                assertTrue(map.contains("\"id\": \"" + place + "\""), "there is no place " + place);
                assertTrue(music.pause() >= 60, place + " would play without a rest");
            }
        }
    }
}
