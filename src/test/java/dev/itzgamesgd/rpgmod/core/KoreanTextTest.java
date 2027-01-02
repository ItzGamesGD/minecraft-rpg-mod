package dev.itzgamesgd.rpgmod.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0041: what is written in Korean fits where it is shown. Widths are those of the game's own font. */
class KoreanTextTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    /** A sign's line, and four lines of the dialogue window with something left over for words that do not break. */
    private static final int SIGN = 90;
    private static final int DIALOGUE = 4 * 280 - 90;

    private static int width(String text) {
        return text.codePoints().map(c -> c == ' ' ? 4 : c < 0x250 ? 6 : 9).sum();
    }

    @Test
    void signsDialoguesAndClassesHaveRoom() throws IOException {
        JsonObject words = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/ko_kr.json"))).getAsJsonObject();
        words.entrySet().forEach(e -> {
            String text = e.getValue().getAsString();
            if (e.getKey().startsWith("sign.")) assertTrue(width(text) <= SIGN, e.getKey() + " is " + width(text) + " wide: " + text);
            // Two lines beside the figure; a third runs into the weapon once the choice is asked about.
            if (e.getKey().matches("class\\..*\\.about")) assertTrue(width(text) <= 260, e.getKey() + " is " + width(text) + " wide: " + text);
            boolean said = e.getKey().startsWith("dialogue.") || e.getKey().startsWith("quest.") && e.getKey().matches(".*\\.(done|ask|lacking)(\\.\\d+)?");
            if (said) assertTrue(width(text) <= DIALOGUE, e.getKey() + " is " + width(text) + " wide: " + text);
        });
    }

    /** A particle that depends on the word before it cannot follow a word that is put in. */
    @Test
    void noParticleHangsOnAWordThatIsPutIn() throws IOException {
        try (Stream<String> lines = Files.lines(RESOURCES.resolve("assets/rpgmod/lang/ko_kr.json"))) {
            lines.forEach(line -> assertTrue(!line.matches(".*%(\\d\\$)?s(은|는|이|가|을|를|과|와|로|으로)[ .,\"].*"), line));
        }
    }
}
