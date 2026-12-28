package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;

/**
 * What people say (decision 0061). Whoever is spoken to answers with one line in the window every conversation has, and
 * nobody speaks up in passing (decision 0079). What the story has someone say is at the bottom of the screen, with their
 * face (decision 0065). It is each player's own: what someone says depends on where the player is in the game.
 */
final class Speech implements VoiceLookup {
    /** @param said told which line it was, to turn that way */
    record Voice(String id, Mannequin figure, Component name, List<Line> lines, Consumer<Line> said) {
    }

    /** What a player hears, until that tick. */
    private record Said(Optional<LivingEntity> speaker, Component text, int until) {
    }

    private static final class Listener {
        /** Lines with a condition are news, and news only once. */
        private final Set<String> heard = new HashSet<>();
        private final Map<String, Line> last = new HashMap<>();
        private Said now;
    }

    private final Map<UUID, Listener> listeners = new HashMap<>();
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

    void forget(UUID player) {
        listeners.remove(player);
    }

    /** Someone talks with this player: what was said before is over. */
    void quiet(ServerPlayer player) {
        quiet(player, listener(player));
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
    }

    /** Someone's last words stay after the fall. */
    private static boolean left(LivingEntity speaker) {
        return speaker.isRemoved() && !speaker.isDeadOrDying();
    }

    private Listener listener(ServerPlayer player) {
        return listeners.computeIfAbsent(player.getUUID(), id -> new Listener());
    }

    /** Has someone who was spoken to say the next thing. Empty if they have nothing to say. */
    Optional<Component> answer(ServerPlayer player, Voice voice) {
        Optional<Component> text = next(player, voice);
        text.ifPresent(words -> answer(player, voice.figure(), voice.name(), words));
        return text;
    }

    void answer(ServerPlayer player, Mannequin figure, Component name, Component text) {
        quiet(player);
        listener(player).now = new Said(Optional.of(figure), text, until(player, text));
        window.accept(player, new DialogueView(figure.getId(), name, text, List.of()));
    }

    private Optional<Component> next(ServerPlayer player, Voice voice) {
        Listener listener = listener(player);
        Line line = news(player, voice.lines()).or(() -> smallTalk(player, voice.id(), voice.lines())).orElse(null);
        if (line == null) return Optional.empty();
        if (line.when().isPresent()) listener.heard.add(line.text());
        listener.last.put(voice.id(), line);
        voice.said().accept(line);
        return Optional.of(line.to(player));
    }

    /** Lets this player hear it, in place of anyone else. Returns the tick at which it is over. */
    int show(ServerPlayer player, LivingEntity figure, Component name, Component text) {
        return show(player, Optional.of(figure), name, text, List.of());
    }

    /** The same for something they can answer: how to do that stands below it (decision 0085). */
    int ask(ServerPlayer player, LivingEntity figure, Component name, Component text) {
        return show(player, Optional.of(figure), name, text, List.of(Component.translatable("hud.rpgmod.speech.answer")));
    }

    private int show(ServerPlayer player, Optional<LivingEntity> figure, Component name, Component text, List<Component> hint) {
        Listener listener = listener(player);
        listener.now = new Said(figure, text, until(player, text));
        RpgHuds.show(player, hud, Optional.of(new DialogueView(figure.map(LivingEntity::getId).orElse(DialogueView.UNSEEN), name, text, hint)));
        return listener.now.until;
    }

    /** Long enough to read it twice. */
    private static int until(ServerPlayer player, Component text) {
        return player.level().getServer().getTickCount() + Mth.clamp(60 + 3 * text.getString().length(), 100, 180);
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
        show(player, Optional.empty(), name, text, List.of());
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
    private Optional<Line> smallTalk(ServerPlayer player, String who, List<Line> lines) {
        List<Line> fitting = lines.stream().filter(line -> line.fits(player)).toList();
        Line last = listener(player).last.get(who);
        List<Line> others = fitting.stream().filter(line -> !line.equals(last)).toList();
        List<Line> pool = others.isEmpty() ? fitting : others;
        return pool.isEmpty() ? Optional.empty() : Optional.of(pool.get(player.getRandom().nextInt(pool.size())));
    }

    /** One of these for someone who has a word for the same thing again and again: of those with a condition that holds if there are any. */
    Optional<Line> pick(ServerPlayer player, String who, List<Line> lines) {
        List<Line> meant = lines.stream().filter(line -> line.when().isPresent() && line.fits(player)).toList();
        Optional<Line> line = smallTalk(player, who, meant.isEmpty() ? lines : meant);
        line.ifPresent(one -> listener(player).last.put(who, one));
        return line;
    }

    /** What this player hears now. */
    Optional<Component> heard(ServerPlayer player) {
        return Optional.ofNullable(listener(player).now).map(Said::text);
    }
}
