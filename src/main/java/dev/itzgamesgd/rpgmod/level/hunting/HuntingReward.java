package dev.itzgamesgd.rpgmod.level.hunting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * What a group of mobs gives when killed, read from {@code data/rpgmod/hunting/<group>.json}.
 *
 * <pre>{@code
 * {
 *   "mobs": [ "minecraft:zombie", "minecraft:skeleton" ],
 *   "money": { "min": 6, "max": 10 },
 *   "materials": { "iron_scrap": { "chance": 0.7, "min": 1, "max": 2 } }
 * }
 * }</pre>
 */
public record HuntingReward(Set<Identifier> mobs, Amount money, Map<String, Amount> materials) {
    /** From {@code min} to {@code max}, each as likely, but only with this chance; otherwise nothing. */
    public record Amount(double chance, int min, int max) {
        static Amount parse(JsonElement element, String where) {
            if (!element.isJsonObject()) throw new IllegalArgumentException(where + " must be an object");
            JsonObject json = element.getAsJsonObject();
            if (!json.has("min") || !json.has("max")) throw new IllegalArgumentException(where + " needs min and max");
            Amount amount = new Amount(json.has("chance") ? json.get("chance").getAsDouble() : 1.0,
                    Json.integer(json.get("min"), where + ".min"), Json.integer(json.get("max"), where + ".max"));
            if (amount.chance <= 0 || amount.chance > 1) throw new IllegalArgumentException(where + ": chance must be above 0 and at most 1");
            if (amount.min < 1 || amount.max < amount.min) throw new IllegalArgumentException(where + ": 1 <= min <= max is needed");
            return amount;
        }

        int roll(RandomSource random) {
            if (chance < 1 && random.nextDouble() >= chance) return 0;
            return min + random.nextInt(max - min + 1);
        }
    }

    /** What one kill gave one player. Materials that did not come up are left out. */
    public record Loot(int money, Map<String, Integer> materials) {
    }

    public HuntingReward {
        mobs = Collections.unmodifiableSet(new LinkedHashSet<>(mobs));
        materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
    }

    public Loot roll(RandomSource random) {
        Map<String, Integer> found = new LinkedHashMap<>();
        materials.forEach((id, amount) -> {
            int count = amount.roll(random);
            if (count > 0) found.put(id, count);
        });
        return new Loot(money.roll(random), found);
    }

    /** Reads a group. Throws {@link IllegalArgumentException} with a readable reason. */
    public static HuntingReward parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        for (String field : new String[] {"mobs", "money", "materials"}) {
            if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        }
        Set<Identifier> mobs = new LinkedHashSet<>();
        for (JsonElement entry : json.getAsJsonArray("mobs")) {
            Identifier mob = Identifier.parse(entry.getAsString());
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(mob)) throw new IllegalArgumentException("there is no mob " + mob);
            mobs.add(mob);
        }
        if (mobs.isEmpty()) throw new IllegalArgumentException("mobs must not be empty");
        Map<String, Amount> materials = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> material : json.getAsJsonObject("materials").entrySet()) {
            materials.put(material.getKey(), Amount.parse(material.getValue(), "materials." + material.getKey()));
        }
        return new HuntingReward(mobs, Amount.parse(json.get("money"), "money"), materials);
    }
}
