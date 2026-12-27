package dev.itzgamesgd.rpgmod.core.sound;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Which music each player hears (decision 0083). Features only say what belongs to a place, a night or a fight; of all
 * that is said for a player the last {@link Layer} counts, and their client fades from one piece into the other. Nothing
 * of it is saved. Server thread only.
 */
public final class Soundtrack {
    /** Each covers the ones before it. */
    public enum Layer {
        /** Where they are. */
        PLACE,
        /** What goes on there. */
        EVENT,
        /** Whom they fight. */
        BOSS
    }

    private static final class State {
        private final Map<Layer, Music> layers = new EnumMap<>(Layer.class);
        /** What their client has last been asked for. */
        private Optional<Music> asked = Optional.empty();

        private Optional<Music> heard() {
            Music last = null;
            for (Music music : layers.values()) last = music;
            return Optional.ofNullable(last);
        }
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private Soundtrack() {
    }

    /** Called once by the mod. */
    public static void install() {
        PayloadTypeRegistry.clientboundPlay().register(Music.Asked.TYPE, Music.Asked.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(Soundtrack::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> STATES.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
    }

    /** From now on this belongs to the layer: a piece, silence, or nothing, which leaves it to the ones before. */
    public static void set(ServerPlayer player, Layer layer, Optional<Music> music) {
        // Their client has forgotten all of it as well.
        if (player.hasDisconnected()) return;
        State state = STATES.get(player.getUUID());
        if (state == null && music.isEmpty()) return;
        if (state == null) STATES.put(player.getUUID(), state = new State());
        if (music.isPresent()) state.layers.put(layer, music.get());
        else state.layers.remove(layer);
    }

    /** What the player hears of the mod's music, if any. */
    public static Optional<Music> heard(ServerPlayer player) {
        return Optional.ofNullable(STATES.get(player.getUUID())).flatMap(State::heard);
    }

    /** Only once everything has been said, so that what is taken away and given again in the same tick is not heard. */
    private static void tick(MinecraftServer server) {
        STATES.forEach((id, state) -> {
            Optional<Music> now = state.heard();
            if (now.equals(state.asked)) return;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            // While they join, their client cannot be told yet.
            if (player == null || !ServerPlayNetworking.canSend(player, Music.Asked.TYPE)) return;
            state.asked = now;
            ServerPlayNetworking.send(player, new Music.Asked(now));
        });
    }
}
