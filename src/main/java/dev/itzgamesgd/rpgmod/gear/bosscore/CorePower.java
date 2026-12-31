package dev.itzgamesgd.rpgmod.gear.bosscore;

import dev.itzgamesgd.rpgmod.core.data.Fields;

/** The one thing a core does by itself: it guards or it answers, and never adds to an attack of its own accord (decision 0076). */
sealed interface CorePower {
    /** What stands in its description. */
    Object[] numbers();

    /** The blow after a dodge is so much stronger. */
    record Counter(double more) implements CorePower {
        @Override
        public Object[] numbers() {
            return new Object[] {percent(more)};
        }
    }

    /** Whoever is struck in the middle of an attack stands firm, once in so many seconds. */
    record Steady(int every) implements CorePower {
        @Override
        public Object[] numbers() {
            return new Object[] {every};
        }
    }

    /** After a blow that took this share of all their health, further ones take less for a while. */
    record Stone(double blow, double less, int seconds) implements CorePower {
        @Override
        public Object[] numbers() {
            return new Object[] {percent(blow), seconds, percent(less)};
        }
    }

    /** A parry gives mana. */
    record ParryMana(int mana) implements CorePower {
        @Override
        public Object[] numbers() {
            return new Object[] {mana};
        }
    }

    private static int percent(double share) {
        return (int) Math.round(share * 100);
    }

    static CorePower parse(Fields fields) {
        String type = fields.text("type");
        CorePower power = switch (type) {
            case "counter" -> new Counter(fields.number("more", 0.01, 5));
            case "steady" -> new Steady(fields.whole("every", 1, 600));
            case "stone" -> new Stone(fields.number("blow", 0.01, 1), fields.number("less", 0.01, 0.9), fields.whole("seconds", 1, 60));
            case "parry_mana" -> new ParryMana(fields.whole("mana", 1, 1000));
            default -> throw new IllegalArgumentException(fields.at("type") + " is unknown: " + type);
        };
        fields.end();
        return power;
    }
}
