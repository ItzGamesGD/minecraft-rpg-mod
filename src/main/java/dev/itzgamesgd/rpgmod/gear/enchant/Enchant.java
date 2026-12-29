package dev.itzgamesgd.rpgmod.gear.enchant;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;

/**
 * One weapon enchant, read from {@code data/rpgmod/enchants/<id>.json} (decision 0089):
 *
 * <pre>{@code
 * {
 *   "order": 1,
 *   "name": "enchant.rpgmod.clear_eye",
 *   "on": "parried",
 *   "mana": 15
 * }
 * }</pre>
 *
 * Or with {@code "health": 1} or {@code "speed": {"by": 0.15, "ticks": 60}}. Exactly one reward must be given.
 */
public record Enchant(int order, String name, Trigger on, Reward reward) {
    /** When the enchant triggers. New combat events can be added here without changing existing files. */
    public enum Trigger {
        PARRIED("parried"),
        DODGED("dodged"),
        KILLED("killed");

        private final String key;

        Trigger(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        static Trigger parse(String raw, String where) {
            for (Trigger trigger : values()) {
                if (trigger.key.equals(raw)) return trigger;
            }
            throw new IllegalArgumentException(where + " has unknown trigger " + raw);
        }
    }

    /** What the enchant gives when triggered. Kept sealed so new reward kinds plug in cleanly later. */
    public sealed interface Reward permits Reward.Mana, Reward.Health, Reward.Speed {
        record Mana(int amount) implements Reward {
            public Mana {
                if (amount <= 0) throw new IllegalArgumentException("mana must be above 0");
            }
        }

        record Health(double amount) implements Reward {
            public Health {
                if (!(amount > 0)) throw new IllegalArgumentException("health must be above 0");
            }
        }

        record Speed(double by, int ticks) implements Reward {
            public Speed {
                if (!(by > 0)) throw new IllegalArgumentException("speed.by must be above 0");
                if (ticks <= 0) throw new IllegalArgumentException("speed.ticks must be above 0");
            }
        }
    }

    /** Translation key of the one-line description shown in the enchant window. */
    public String about() {
        return name + ".about";
    }

    static Enchant parse(JsonElement json) {
        Fields fields = Fields.of(json, "enchant");
        int order = fields.whole("order", 1, 1000);
        String name = fields.text("name");
        Trigger on = Trigger.parse(fields.text("on"), fields.at("on"));

        boolean hasMana = fields.has("mana");
        boolean hasHealth = fields.has("health");
        boolean hasSpeed = fields.has("speed");
        int count = (hasMana ? 1 : 0) + (hasHealth ? 1 : 0) + (hasSpeed ? 1 : 0);
        if (count != 1) {
            throw new IllegalArgumentException("enchant must have exactly one of mana, health or speed");
        }

        Reward reward;
        if (hasMana) {
            reward = new Reward.Mana(fields.whole("mana", 1, 10_000));
        } else if (hasHealth) {
            double amount = fields.number("health", 0, 1000);
            if (!(amount > 0)) throw new IllegalArgumentException(fields.at("health") + " must be above 0");
            reward = new Reward.Health(amount);
        } else {
            Fields speed = Fields.of(fields.get("speed"), fields.at("speed"));
            double by = speed.number("by", 0, 10);
            if (!(by > 0)) throw new IllegalArgumentException(speed.at("by") + " must be above 0");
            int ticks = speed.whole("ticks", 1, 12_000);
            speed.end();
            reward = new Reward.Speed(by, ticks);
        }

        fields.end();
        return new Enchant(order, name, on, reward);
    }
}
