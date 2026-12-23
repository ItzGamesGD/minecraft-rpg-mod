package dev.itzgamesgd.rpgmod.core.event;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The event bus. An event is a small record; listeners run at once, on the server thread, in the order they were added. */
public final class RpgEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/event");
    private static final Map<Class<?>, List<Consumer<Object>>> LISTENERS = new ConcurrentHashMap<>();

    private RpgEvents() {
    }

    /** Adds a listener. Call it while the mod starts. */
    public static <E extends Record> void listen(Class<E> type, Consumer<E> listener) {
        LISTENERS.computeIfAbsent(type, t -> new CopyOnWriteArrayList<>()).add(event -> listener.accept(type.cast(event)));
    }

    /** Tells every listener. One that fails is logged and does not keep the others, or the game, from going on. */
    public static void post(Record event) {
        for (Consumer<Object> listener : LISTENERS.getOrDefault(event.getClass(), List.of())) {
            try {
                listener.accept(event);
            } catch (RuntimeException e) {
                LOGGER.error("a listener failed on {}", event, e);
            }
        }
    }
}
