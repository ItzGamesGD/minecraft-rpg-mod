package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Loads the real E1 data files from {@code src/main/resources}, the same way {@link E1Data} groups them. */
final class E1TestData {
    static final Path ROOT = Path.of("src/main/resources/data/rpgmod/combat/e1");

    private E1TestData() {
    }

    static E1Config load() {
        return E1Config.parse(read(ROOT.resolve("settings.json")), folder("styles"), folder("elites"));
    }

    static JsonElement read(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Map<String, JsonElement> folder(String name) {
        Map<String, JsonElement> out = new TreeMap<>();
        try (Stream<Path> files = Files.list(ROOT.resolve(name))) {
            files.filter(f -> f.toString().endsWith(".json")).forEach(f -> {
                String file = f.getFileName().toString();
                out.put(file.substring(0, file.length() - ".json".length()), read(f));
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }
}
