package dev.itzgamesgd.rpgmod.npc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;

/**
 * What people say in passing (decision 0061): whoever comes near one hears a line, as words over that head. It is each
 * player's own. What someone says depends on where the player is in the game, so nobody else sees it.
 */
final class Speech {
    /** How near, in blocks, a player has to come. */
    static final double HEAR = 5.5;
    private static final int LISTEN_EVERY_TICKS = 10;
    /** After a line nobody else speaks up for this long, and the same one not for that long. */
    private static final int QUIET = 100;
    private static final int SAME_AGAIN = 20 * 90;
    private static final int HUSH = 20 * 15;

    /** @param said told which line it was, to turn that way */
    record Voice(String id, Mannequin figure, List<Line> lines, Consumer<Line> said) {
    }

    private static final class Listener {
        /** Lines with a condition are news, and news only once. */
        private final Set<String> heard = new HashSet<>();
        private final Map<String, Integer> spoken = new HashMap<>();
        private final Map<String, Line> last = new HashMap<>();
        private int quietUntil = Integer.MIN_VALUE;
        private Bubble bubble;
    }

    /** Words only one player sees. Not saved with the world. */
    static final class Bubble extends Display.TextDisplay {
        private final UUID listener;
        private final Mannequin speaker;
        private final int until;

        private Bubble(ServerPlayer listener, Mannequin speaker, Component text, int until) {
            super(EntityTypes.TEXT_DISPLAY, listener.level());
            this.listener = listener.getUUID();
            this.speaker = speaker;
            this.until = until;
            setText(text);
            setLineWidth(200);
            setBillboardConstraints(Display.BillboardConstraints.CENTER);
            setPosRotInterpolationDuration(2);
            follow();
        }

        private void follow() {
            // Someone who sits is as tall as someone who stands, for the game. A name keeps its own place under the words.
            double over = 0.25 + (speaker.hasCustomName() ? 0.45 : 0) - (speaker.isPassenger() ? 0.55 : 0);
            setPos(speaker.getX(), speaker.getY() + speaker.getBbHeight() + over, speaker.getZ());
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return player.getUUID().equals(listener) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private final Map<UUID, Listener> listeners = new HashMap<>();
    private final List<Function<ServerPlayer, Stream<Voice>>> crowds = new ArrayList<>();

    /** Adds people who speak up: whoever of them is around a player. */
    void listenTo(Function<ServerPlayer, Stream<Voice>> crowd) {
        crowds.add(crowd);
    }

    void forget(UUID player) {
        Listener listener = listeners.remove(player);
        if (listener != null && listener.bubble != null) listener.bubble.discard();
    }

    /** Someone talks with this player, so whoever passes by keeps quiet for a while. */
    void hush(ServerPlayer player) {
        Listener listener = listener(player);
        if (listener.bubble != null) listener.bubble.discard();
        listener.bubble = null;
        listener.quietUntil = player.level().getServer().getTickCount() + HUSH;
    }

    void clear() {
        listeners.clear();
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (Listener listener : listeners.values()) {
            Bubble bubble = listener.bubble;
            if (bubble == null) continue;
            if (now >= bubble.until || bubble.speaker.isRemoved() || bubble.isRemoved()) {
                bubble.discard();
                listener.bubble = null;
            } else {
                bubble.follow();
            }
        }
        if (now % LISTEN_EVERY_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || now < listener(player).quietUntil) continue;
            Map<String, Integer> spoken = listener(player).spoken;
            around(player).filter(voice -> now >= spoken.getOrDefault(voice.id(), Integer.MIN_VALUE) && voice.figure().hasLineOfSight(player))
                    .min((a, b) -> Double.compare(a.figure().distanceToSqr(player), b.figure().distanceToSqr(player)))
                    .ifPresent(voice -> say(player, voice));
        }
    }

    private Stream<Voice> around(ServerPlayer player) {
        return crowds.stream().flatMap(crowd -> crowd.apply(player))
                .filter(voice -> !voice.lines().isEmpty() && voice.figure().level() == player.level() && voice.figure().distanceTo(player) <= HEAR);
    }

    private Listener listener(ServerPlayer player) {
        return listeners.computeIfAbsent(player.getUUID(), id -> new Listener());
    }

    /** Has someone say the next thing to this player, whether or not they just did. Empty if they have nothing to say. */
    Optional<Component> say(ServerPlayer player, Voice voice) {
        Listener listener = listener(player);
        Line line = news(player, voice.lines()).or(() -> smallTalk(player, voice)).orElse(null);
        if (line == null) return Optional.empty();
        Component text = line.to(player);
        if (line.when().isPresent()) listener.heard.add(line.text());
        listener.last.put(voice.id(), line);
        int until = show(player, voice.figure(), text);
        listener.spoken.put(voice.id(), until + SAME_AGAIN);
        voice.said().accept(line);
        return Optional.of(text);
    }

    /** Puts words over that head for this player, in place of any other. Returns the tick at which they go. */
    int show(ServerPlayer player, Mannequin figure, Component text) {
        Listener listener = listener(player);
        if (listener.bubble != null) listener.bubble.discard();
        int until = player.level().getServer().getTickCount() + Mth.clamp(40 + 3 * text.getString().length(), 70, 140);
        listener.bubble = new Bubble(player, figure, text, until);
        player.level().addFreshEntity(listener.bubble);
        listener.quietUntil = until + QUIET;
        return until;
    }

    /** The first line whose condition holds and that this player has not heard yet. */
    private Optional<Line> news(ServerPlayer player, List<Line> lines) {
        Set<String> heard = listener(player).heard;
        return lines.stream().filter(line -> line.when().isPresent() && !heard.contains(line.text()) && line.fits(player)).findFirst();
    }

    /** News for the opening of a conversation. It counts as heard. */
    Optional<Component> tell(ServerPlayer player, List<Line> lines) {
        return news(player, lines).map(line -> {
            listener(player).heard.add(line.text());
            return line.to(player);
        });
    }

    /** Anything that fits, but not the same twice in a row if there is something else. */
    private Optional<Line> smallTalk(ServerPlayer player, Voice voice) {
        List<Line> fitting = voice.lines().stream().filter(line -> line.fits(player)).toList();
        Line last = listener(player).last.get(voice.id());
        List<Line> others = fitting.stream().filter(line -> !line.equals(last)).toList();
        List<Line> pool = others.isEmpty() ? fitting : others;
        return pool.isEmpty() ? Optional.empty() : Optional.of(pool.get(player.getRandom().nextInt(pool.size())));
    }

    /** What this player sees over someone's head now. */
    Optional<Bubble> bubble(ServerPlayer player) {
        return Optional.ofNullable(listener(player).bubble);
    }
}
