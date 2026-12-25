package dev.itzgamesgd.rpgmod.level.hunting;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * What a group of mobs gives when killed, read from {@code data/rpgmod/hunting/<group>.json}. The effects are those of
 * {@link Rules}.
 *
 * <pre>{@code
 * {
 *   "mobs": [ "minecraft:zombie", "minecraft:skeleton" ],
 *   "effects": [
 *     { "type": "rpgmod:give_money", "amount": { "min": 6, "max": 10 } },
 *     { "type": "rpgmod:give_material", "material": "iron_scrap", "amount": { "min": 1, "max": 2 }, "chance": 0.7 }
 *   ]
 * }
 * }</pre>
 */
public record HuntingReward(Set<Identifier> mobs, List<Effect> effects) {
    public HuntingReward {
        mobs = Collections.unmodifiableSet(new LinkedHashSet<>(mobs));
        effects = List.copyOf(effects);
    }

    /** Reads a group. Throws {@link IllegalArgumentException} with a readable reason. */
    public static HuntingReward parse(JsonElement element) {
        Fields fields = Fields.of(element, "the file");
        Set<Identifier> mobs = new LinkedHashSet<>();
        for (JsonElement entry : fields.list("mobs")) {
            Identifier mob = Identifier.parse(entry.getAsString());
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(mob)) throw new IllegalArgumentException("there is no mob " + mob);
            mobs.add(mob);
        }
        HuntingReward reward = new HuntingReward(mobs, Rules.effects(fields.list("effects"), "effects"));
        fields.end();
        return reward;
    }
}
