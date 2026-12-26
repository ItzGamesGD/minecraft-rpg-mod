package dev.itzgamesgd.rpgmod.gear.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ShopTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonObject read(String file) throws IOException {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve(file))).getAsJsonObject();
    }

    private static JsonElement shop(String goods) {
        return JsonParser.parseString("{\"currency\": \"gold\", \"goods\": [" + goods + "]}");
    }

    @Test
    void whatIsWrongIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Shop.parse(shop("")));
        assertThrows(IllegalArgumentException.class, () -> Shop.parse(shop("{\"supply\": \"a\", \"price\": 0}")));
        assertThrows(IllegalArgumentException.class, () -> Shop.parse(shop("{\"supply\": \"a\", \"price\": 1}, {\"supply\": \"a\", \"price\": 2}")));
    }

    /** A potion for free, or nearly, would let everyone drink through every fight; the ten of a hard one must not cost a whole request. */
    @Test
    void tenPotionsCostLessThanTheSmallestRequestPays() throws IOException {
        Shop.Ware potion = Shop.parse(read("data/rpgmod/shops/potion_seller.json")).ware("health_potion").orElseThrow();
        int least = Integer.MAX_VALUE;
        for (String request : new String[] {"outer_goblins", "inner_goblins", "many_goblins", "coin_pouches", "goblin_captain"}) {
            for (JsonElement reward : read("data/rpgmod/requests/" + request + ".json").getAsJsonArray("rewards")) {
                if (reward.getAsJsonObject().get("type").getAsString().equals("rpgmod:give_money")) least = Math.min(least, reward.getAsJsonObject().get("amount").getAsInt());
            }
        }
        assertTrue(10 * potion.price() < least, "ten cost " + 10 * potion.price() + ", a request pays " + least);
    }

    @Test
    void theWindowSaysHowMuchThePotionHeals() throws IOException {
        int amplifier = read("data/rpgmod/supplies/health_potion.json").getAsJsonObject("components").getAsJsonObject("minecraft:potion_contents")
                .getAsJsonArray("custom_effects").get(0).getAsJsonObject().get("amplifier").getAsInt();
        for (String language : new String[] {"ko_kr", "en_us"}) {
            String about = read("assets/rpgmod/lang/" + language + ".json").get("item.rpgmod.health_potion.about").getAsString();
            assertEquals(Integer.toString(4 << amplifier), about.replaceAll("[^0-9]", ""), about);
        }
    }
}
