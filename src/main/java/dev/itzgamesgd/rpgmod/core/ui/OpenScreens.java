package dev.itzgamesgd.rpgmod.core.ui;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.resources.Identifier;

/**
 * Which mod screen the server has open for each player. Every opening gets its own number, the visit, and a press counts
 * only while its visit is the open one. So a client cannot use a screen the server never opened, and a message that
 * crossed another one on the way (a press or a close from a screen that was already replaced) does nothing.
 */
final class OpenScreens {
    private record Open(Identifier screen, int visit) {
    }

    private final Map<UUID, Open> open = new HashMap<>();
    private int lastVisit;

    /** Marks the screen as open and returns its visit: the same one if it was already open, otherwise a new one. */
    int show(UUID player, Identifier screen) {
        Open now = open.get(player);
        if (now != null && now.screen().equals(screen)) return now.visit();
        int visit = ++lastVisit;
        open.put(player, new Open(screen, visit));
        return visit;
    }

    boolean isOpen(UUID player, Identifier screen, int visit) {
        return new Open(screen, visit).equals(open.get(player));
    }

    /** The visit of this screen if it is the open one. */
    OptionalInt visit(UUID player, Identifier screen) {
        Open now = open.get(player);
        return now != null && now.screen().equals(screen) ? OptionalInt.of(now.visit()) : OptionalInt.empty();
    }

    /** The visit of whichever is open. */
    OptionalInt visit(UUID player) {
        Open now = open.get(player);
        return now == null ? OptionalInt.empty() : OptionalInt.of(now.visit());
    }

    boolean any(UUID player) {
        return open.containsKey(player);
    }

    void forget(UUID player) {
        open.remove(player);
    }

    void clear() {
        open.clear();
    }
}
