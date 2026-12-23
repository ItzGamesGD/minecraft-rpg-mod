package dev.itzgamesgd.rpgmod.core.interact;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * The things a conversation can do, by id. The feature that does the work registers it, and whoever offers it (an NPC's
 * dialogue) only names the id, so neither has to know the other.
 */
public final class Interactions {
    /**
     * One action, on the server thread. It returns what the one who was asked says to it, or empty if something else
     * happened that speaks for itself, such as a window opening.
     * {@code stillThere} says whether the player is still where the action was offered; anything the player can keep
     * using afterwards, such as a window, has to ask again before it acts.
     */
    @FunctionalInterface
    public interface Action {
        Optional<Component> run(ServerPlayer player, BooleanSupplier stillThere);
    }

    private static final Map<Identifier, Action> ACTIONS = new ConcurrentHashMap<>();

    private Interactions() {
    }

    /** Adds an action. Call it while the mod starts. */
    public static void register(Identifier id, Action action) {
        if (ACTIONS.putIfAbsent(id, action) != null) throw new IllegalStateException("interaction " + id + " is already registered");
    }

    public static boolean exists(Identifier id) {
        return ACTIONS.containsKey(id);
    }

    /** Runs a registered action and returns its answer. */
    public static Optional<Component> run(Identifier id, ServerPlayer player, BooleanSupplier stillThere) {
        Action action = ACTIONS.get(id);
        return action == null ? Optional.empty() : action.run(player, stillThere);
    }
}
