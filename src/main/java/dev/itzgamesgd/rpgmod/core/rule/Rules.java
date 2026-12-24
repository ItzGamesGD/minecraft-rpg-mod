package dev.itzgamesgd.rpgmod.core.rule;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Reads conditions and effects from JSON and carries effects out (decisions 0018 and 0047). Each is an object whose
 * {@code type} names a part; the other fields are that part's own:
 *
 * <pre>{@code
 * "open_when": {"type": "rpgmod:unlocked", "unlock": "bandit_chief_down"}
 * "rewards": [{"type": "rpgmod:give_money", "amount": 100},
 *             {"type": "rpgmod:give_material", "material": "iron_scrap", "amount": {"min": 1, "max": 2}, "chance": 0.7}]
 * }</pre>
 *
 * Any effect can have a {@code chance}. The parts here need nothing but core; a feature adds its own while the mod starts.
 */
public final class Rules {
    /** Makes a part from its fields. {@link Fields#end} is called afterwards. */
    @FunctionalInterface
    public interface Parser<T> {
        T parse(Fields fields);
    }

    private static final Map<String, Parser<? extends Condition>> CONDITIONS = new ConcurrentHashMap<>();
    private static final Map<String, Parser<? extends Effect>> EFFECTS = new ConcurrentHashMap<>();

    static {
        CoreRules.register();
    }

    private Rules() {
    }

    public static void condition(String type, Parser<? extends Condition> parser) {
        if (CONDITIONS.putIfAbsent(type, parser) != null) throw new IllegalStateException("condition " + type + " is already registered");
    }

    public static void effect(String type, Parser<? extends Effect> parser) {
        if (EFFECTS.putIfAbsent(type, parser) != null) throw new IllegalStateException("effect " + type + " is already registered");
    }

    public static Condition condition(JsonElement element, String where) {
        return part(CONDITIONS, Fields.of(element, where), where, "condition");
    }

    /** A list of effects, carried out in this order. */
    public static List<Effect> effects(List<JsonElement> elements, String where) {
        List<Effect> effects = new ArrayList<>();
        for (JsonElement element : elements) {
            String at = where + "[" + effects.size() + "]";
            Fields fields = Fields.of(element, at);
            double chance = fields.has("chance") ? fields.number("chance", 0, 1) : 1;
            if (chance <= 0) throw new IllegalArgumentException(at + ".chance must be above 0");
            Effect effect = part(EFFECTS, fields, at, "effect");
            effects.add(chance < 1 ? new CoreRules.Sometimes(chance, effect) : effect);
        }
        return List.copyOf(effects);
    }

    private static <T> T part(Map<String, Parser<? extends T>> parts, Fields fields, String where, String kind) {
        String type = fields.text("type");
        Parser<? extends T> parser = parts.get(type);
        if (parser == null) throw new IllegalArgumentException(where + ": there is no " + kind + " " + type);
        T part = parser.parse(fields);
        fields.end();
        return part;
    }

    public static void check(List<Effect> effects, Consumer<String> problem) {
        effects.forEach(effect -> effect.check(problem));
    }

    /** What they surely give, each by itself. */
    public static List<Component> describe(List<Effect> effects) {
        return effects.stream().flatMap(effect -> effect.describe().stream()).toList();
    }

    /** Carries them out one after the other and returns what the player got, to be shown to them. */
    public static Optional<Component> apply(List<Effect> effects, ServerPlayer player) {
        RuleContext ctx = new RuleContext(player);
        effects.forEach(effect -> effect.apply(ctx));
        return ctx.gains();
    }
}
