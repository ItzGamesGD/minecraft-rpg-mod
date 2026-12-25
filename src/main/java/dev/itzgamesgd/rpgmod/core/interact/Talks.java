package dev.itzgamesgd.rpgmod.core.interact;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * What comes up in a conversation besides the npc's own dialogue file, because of where this player is in the game
 * (decision 0036). The feature that knows adds a {@link Topic}; the npc feature asks here and knows nothing of it.
 */
public final class Talks {
    /** Asked anew for every line that is shown. */
    public interface Topic {
        /** What this npc says first to this player, instead of a greeting, one after the other. Empty if it is nothing. */
        List<Component> opening(ServerPlayer player, String npc);

        /** Something more the player can answer. */
        Optional<Offer> offer(ServerPlayer player, String npc);
    }

    /**
     * @param take runs when the player picks it, on the server thread, and returns what the npc says to it. Time has
     *             passed since it was offered, so it checks again whether it still holds.
     */
    public record Offer(Component label, Function<ServerPlayer, Optional<Component>> take) {
    }

    private static final List<Topic> TOPICS = new CopyOnWriteArrayList<>();

    private Talks() {
    }

    /** Adds a topic. Call it while the mod starts. */
    public static void register(Topic topic) {
        TOPICS.add(topic);
    }

    public static List<Component> opening(ServerPlayer player, String npc) {
        return TOPICS.stream().map(t -> t.opening(player, npc)).filter(said -> !said.isEmpty()).findFirst().orElse(List.of());
    }

    public static List<Offer> offers(ServerPlayer player, String npc) {
        return TOPICS.stream().flatMap(t -> t.offer(player, npc).stream()).toList();
    }
}
