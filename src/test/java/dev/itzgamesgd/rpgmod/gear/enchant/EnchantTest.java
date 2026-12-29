package dev.itzgamesgd.rpgmod.gear.enchant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Decision 0089: the shipped enchants, strict parsing, state codec, and backwards-compatible profile reads. */
class EnchantTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void everyShippedEnchantLoadsAndHasWordsInBothLanguages() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(RESOURCES.resolve("data/rpgmod/enchants"))) {
            files = found.filter(path -> path.toString().endsWith(".json")).toList();
        }
        assertEquals(3, files.size(), "expected the three shipped enchant files");

        Map<String, Enchant> loaded = new HashMap<>();
        for (Path file : files) {
            String id = file.getFileName().toString().replace(".json", "");
            Enchant enchant = Enchant.parse(JsonParser.parseString(Files.readString(file)));
            loaded.put(id, enchant);
            for (String lang : List.of("ko_kr", "en_us")) {
                JsonObject words = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
                assertTrue(words.has(enchant.name()) && !words.get(enchant.name()).getAsString().isBlank(), enchant.name() + " in " + lang);
                assertTrue(words.has(enchant.about()) && !words.get(enchant.about()).getAsString().isBlank(), enchant.about() + " in " + lang);
            }
        }

        assertEquals(new Enchant(1, "enchant.rpgmod.clear_eye", Enchant.Trigger.PARRIED, new Enchant.Reward.Mana(15)), loaded.get("clear_eye"));
        assertEquals(new Enchant(2, "enchant.rpgmod.light_step", Enchant.Trigger.DODGED, new Enchant.Reward.Speed(0.15, 60)), loaded.get("light_step"));
        assertEquals(new Enchant(3, "enchant.rpgmod.gathering_hand", Enchant.Trigger.KILLED, new Enchant.Reward.Health(1)), loaded.get("gathering_hand"));
    }

    @Test
    void brokenEnchantsAreRefused() {
        List<String> invalid = List.of(
                "{}",
                "{\"order\": 0, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 15}",
                "{\"order\": -1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 15}",
                "{\"order\": 1, \"name\": \"\", \"on\": \"parried\", \"mana\": 15}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"blocked\", \"mana\": 15}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\"}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 0}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": -5}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"killed\", \"health\": 0}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"killed\", \"health\": -1}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"dodged\", \"speed\": {\"by\": 0, \"ticks\": 60}}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"dodged\", \"speed\": {\"by\": -0.1, \"ticks\": 60}}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"dodged\", \"speed\": {\"by\": 0.15, \"ticks\": 0}}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"dodged\", \"speed\": {\"by\": 0.15, \"ticks\": 60, \"extra\": 1}}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 15, \"health\": 1}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 15, \"speed\": {\"by\": 0.15, \"ticks\": 60}}",
                "{\"order\": 1, \"name\": \"enchant.rpgmod.a\", \"on\": \"parried\", \"mana\": 15, \"unknown\": true}");
        for (String raw : invalid) {
            assertThrows(IllegalArgumentException.class, () -> Enchant.parse(JsonParser.parseString(raw)), raw);
        }
    }

    @Test
    void stateCodecRoundTripsAndOldProfilesReadWithoutSection() {
        for (EnchantState state : List.of(
                EnchantState.NONE,
                new EnchantState(Optional.of("clear_eye"), true),
                new EnchantState(Optional.of("light_step"), false),
                new EnchantState(Optional.empty(), true))) {
            JsonElement asJson = EnchantState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
            assertEquals(state, EnchantState.CODEC.parse(JsonOps.INSTANCE, asJson).getOrThrow());
            Tag asNbt = EnchantState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
            assertEquals(state, EnchantState.CODEC.parse(NbtOps.INSTANCE, asNbt).getOrThrow());
        }

        PlayerProfile old = PlayerProfile.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"version\": 3, \"class\": \"swordsman\", \"kit_given\": true}")).getOrThrow();
        assertEquals(EnchantState.NONE, old.section(EnchantState.SECTION));
        assertFalse(old.section(EnchantState.SECTION).usedFree());

        EnchantState saved = new EnchantState(Optional.of("gathering_hand"), true);
        PlayerProfile withEnchant = old.withSection(EnchantState.SECTION, saved);
        PlayerProfile reloaded = PlayerProfile.CODEC.parse(JsonOps.INSTANCE,
                PlayerProfile.CODEC.encodeStart(JsonOps.INSTANCE, withEnchant).getOrThrow()).getOrThrow();
        assertEquals(saved, reloaded.section(EnchantState.SECTION));
    }
}
