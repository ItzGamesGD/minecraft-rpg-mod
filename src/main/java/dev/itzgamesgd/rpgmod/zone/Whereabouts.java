package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;

/** Conditions on where in the world a player is, for what is said on the way (decision 0085). */
final class Whereabouts {
    private Whereabouts() {
    }

    static void register(PlaceLookup places, TrailLookup trails) {
        Rules.condition("rpgmod:near", fields -> new Near(places, fields.text("place"), fields.whole("blocks", 1, 1000)));
        Rules.condition("rpgmod:on_trail", fields -> OnTrail.parse(trails, fields));
    }

    /** {@code {"type": "rpgmod:near", "place": "forest_clearing", "blocks": 60}}: that near the middle of a place. */
    private record Near(PlaceLookup places, String place, int blocks) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return outside(player) && places.anchor(player.level().getServer(), place)
                    .filter(at -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < blocks).isPresent();
        }
    }

    /**
     * {@code {"type": "rpgmod:on_trail", "trail": "forest_road", "from": 480, "to": 600, "within": 24}}: beside that stretch
     * of a road, no farther from it than {@code within}, 24 blocks if left out.
     */
    private record OnTrail(TrailLookup trails, String trail, int from, int to, int within) implements Condition {
        private static OnTrail parse(TrailLookup trails, Fields fields) {
            OnTrail on = new OnTrail(trails, fields.text("trail"), fields.whole("from", 0, 100000), fields.whole("to", 0, 100000), fields.has("within") ? fields.whole("within", 1, 200) : 24);
            if (on.from >= on.to) throw new IllegalArgumentException(fields.at("from") + " must be before to");
            return on;
        }

        @Override
        public boolean test(ServerPlayer player) {
            if (!outside(player)) return false;
            OptionalInt along = trails.along(player.level().getServer(), trail, player.getX(), player.getZ(), within);
            return along.isPresent() && along.getAsInt() >= from && along.getAsInt() <= to;
        }
    }

    private static boolean outside(ServerPlayer player) {
        return player.level() == player.level().getServer().overworld();
    }
}
