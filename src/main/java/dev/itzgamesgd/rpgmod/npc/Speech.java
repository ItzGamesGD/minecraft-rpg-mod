package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;

/**
 * What people say in passing (decision 0061): whoever comes near one hears a line, at the bottom of the screen and with
 * their face (decision 0065). It is each player's own. What someone says depends on where the player is in the game, so
 * nobody else sees it. Whoever is spoken to answers in the window every conversation has.
 */
final class Speech implements VoiceLookup {
    /** How near, in blocks, a player has to come. */
    static final double HEAR = 5.5;
    private static final int LISTEN_EVERY_TICKS = 10;
    /** After a line nobody else speaks up for this long, and the same one not for that long. */
    private static final int QUIET = 100;
    private static final int SAME_AGAIN = 20 * 90;
    private static final int HUSH = 20 * 15;

    /** @param said told which line it was, to turn that way */
    record Voice(String id, Mannequin figure, Component name, List<Line> lines, Consumer<Line> said) {
    }

    /** What a player hears, until that tick. */
    private record Said(Optional<LivingEntity> speaker, Component text, int until) {
    }

    private static final class Listener {
        /** Lines with a condition are news, and news only once. */
        private final Set<String> heard = new HashSet<>();
        private final Map<String, Integer> spoken = new HashMap<>();
        private final Map<String, Line> last = new HashMap<>();
        private int quietUntil = Integer.MIN_VALUE;
        private Said now;
    }

    private final Map<UUID, Listener> listeners = new HashMap<>();
    private final List<Function<ServerPlayer, Stream<Voice>>> crowds = new ArrayList<>();
    private final HudType<DialogueView> hud = RpgHuds.register(RpgIds.id("speech"), DialogueView.CODEC);
    private BiConsumer<ServerPlayer, DialogueView> window = (player, view) -> { };

    /** For the client, to say how it is drawn. */
    HudType<DialogueView> hud() {
        return hud;
    }

    /** Says who opens the window of a conversation. */
    void answersIn(BiConsumer<ServerPlayer, DialogueView> window) {
        this.window = window;
    }

    /** Adds people who speak up: whoever of them is around a player. */
    void listenTo(Function<ServerPlayer, Stream<Voice>> crowd) {
        crowds.add(crowd);
    }

    void forget(UUID player) {
        listeners.remove(player);
    }

    /** Someone talks with this player, so whoever passes by keeps quiet for a while. */
    void hush(ServerPlayer player) {
        Listener listener = listener(player);
        quiet(player, listener);
        listener.quietUntil = player.level().getServer().getTickCount() + HUSH;
    }

    void clear() {
        listeners.clear();
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        listeners.forEach((id, listener) -> {
            if (listener.now == null || now < listener.now.until && listener.now.speaker.filter(Speech::left).isEmpty()) return;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) listener.now = null;
            else quiet(player, listener);
        });
        if (now % LISTEN_EVERY_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || now < listener(player).quietUntil) continue;
            Map<String, Integer> spoken = listener(player).spoken;
            around(player).filter(voice -> now >= spoken.getOrDefault(voice.id(), Integer.MIN_VALUE) && voice.figure().hasLineOfSight(player))
                    .min((a, b) -> Double.compare(a.figure().distanceToSqr(player), b.figure().distanceToSqr(player)))
                    .ifPresent(voice -> say(player, voice));
        }
    }

    /** Someone's last words stay after the fall. */
    private static boolean left(LivingEntity speaker) {
        return speaker.isRemoved() && !speaker.isDeadOrDying();
    }

    private Stream<Voice> around(ServerPlayer player) {
        return crowds.stream().flatMap(crowd -> crowd.apply(player))
                .filter(voice -> !voice.lines().isEmpty() && voice.figure().level() == player.level() && voice.figure().distanceTo(player) <= HEAR);
    }

    private Listener listener(ServerPlayer player) {
        return listeners.computeIfAbsent(player.getUUID(), id -> new Listener());
    }

    /** Has someone say the next thing to this player in passing, whether or not they just did. Empty if they have nothing to say. */
    Optional<Component> say(ServerPlayer player, Voice voice) {
        Optional<Component> text = next(player, voice);
        text.ifPresent(words -> listener(player).spoken.put(voice.id(), show(player, voice.figure(), voice.name(), words) + SAME_AGAIN));
        return text;
    }

    /** The same in the window, for whoever was spoken to. */
    Optional<Component> answer(ServerPlayer player, Voice voice) {
        Optional<Component> text = next(player, voice);
        text.ifPresent(words -> {
            listener(player).spoken.put(voice.id(), player.level().getServer().getTickCount() + SAME_AGAIN);
            answer(player, voice.figure(), voice.name(), words);
        });
        return text;
    }

    void answer(ServerPlayer player, Mannequin figure, Component name, Component text) {
        hush(player);
        listener(player).now = new Said(Optional.of(figure), text, until(player, text));
        window.accept(player, new DialogueView(figure.getId(), name, text, List.of()));
    }

    private Optional<Component> next(ServerPlayer player, Voice voice) {
        Listener listener = listener(player);
        Line line = news(player, voice.lines()).or(() -> smallTalk(player, voice)).orElse(null);
        if (line == null) return Optional.empty();
        if (line.when().isPresent()) listener.heard.add(line.text());
        listener.last.put(voice.id(), line);
        voice.said().accept(line);
        return Optional.of(line.to(player));
    }

    /** Lets this player hear it, in place of anyone else. Returns the tick at which it is over. */
    int show(ServerPlayer player, LivingEntity figure, Component name, Component text) {
        return show(player, Optional.of(figure), name, text);
    }

    private int show(ServerPlayer player, Optional<LivingEntity> figure, Component name, Component text) {
        Listener listener = listener(player);
        listener.now = new Said(figure, text, until(player, text));
        listener.quietUntil = listener.now.until + QUIET;
        RpgHuds.show(player, hud, Optional.of(new DialogueView(figure.map(LivingEntity::getId).orElse(DialogueView.UNSEEN), name, text, List.of())));
        return listener.now.until;
    }

    /** Long enough to read it. */
    private static int until(ServerPlayer player, Component text) {
        return player.level().getServer().getTickCount() + Mth.clamp(50 + 3 * text.getString().length(), 80, 160);
    }

    private void quiet(ServerPlayer player, Listener listener) {
        if (listener.now != null) RpgHuds.show(player, hud, Optional.empty());
        listener.now = null;
    }

    @Override
    public int speak(ServerPlayer player, LivingEntity speaker, Component text) {
        return show(player, speaker, speaker.getDisplayName(), text) - player.level().getServer().getTickCount();
    }

    @Override
    public void call(ServerPlayer player, Component name, Component text) {
        show(player, Optional.empty(), name, text);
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

    /** What this player hears now. */
    Optional<Component> heard(ServerPlayer player) {
        return Optional.ofNullable(listener(player).now).map(Said::text);
    }
}
