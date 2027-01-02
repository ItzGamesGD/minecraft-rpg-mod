package dev.itzgamesgd.rpgmod.quest;

import com.mojang.brigadier.CommandDispatcher;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * The guild's requests (decision 0054): three on the board, one at a time, reported to the clerk who gave them. One of the
 * three is a favor if somebody has one to ask (decision 0085): whoever takes it goes to them, and whoever meets them first
 * can take it there. Those marked as first fill the board but for one place (decision 0091): whoever has come to the plains
 * mostly finds what is asked for there. Of those, one that sends the player to a dungeon they have never cleared comes up
 * before the others (decision 0095): the board is what tells them of it. For operators, {@code /rpgmod request finish <players>} does what is asked and
 * {@code /rpgmod request new <players>} changes the board.
 */
public final class Requests {
    /** The npc with the board. */
    public static final String CLERK = "guild_clerk";
    public static final int OFFERS = 3;
    /** Presses in the window. The first names the request. */
    public static final String TAKE = "take";
    public static final String GIVE_UP = "give_up";
    public static final String REPORT = "report";

    /** What the screen shows for someone at a request. @param goal empty once it is done and only has to be reported */
    record Tracked(Component text, Quest.Target target, Optional<Quest.Stage> goal) {
    }

    private final DataFolder<Request> files = DataFolders.register("requests", (id, json) -> Request.parse(json), Requests::check);
    private final ScreenType<RequestsView> window = RpgScreens.register(RpgIds.id("requests"), RequestsView.CODEC, this::pressed);
    private final Map<UUID, BooleanSupplier> places = new HashMap<>();
    /** Called when what a player is at has changed. */
    private final Consumer<ServerPlayer> changed;
    /** Whether a player has cleared a dungeon before. */
    private final BiPredicate<ServerPlayer, String> cleared;
    /** Whether a player currently has an accepted main quest. */
    private final Predicate<ServerPlayer> busy;

    Requests(Consumer<ServerPlayer> changed, BiPredicate<ServerPlayer, String> cleared, Predicate<ServerPlayer> busy) {
        this.changed = changed;
        this.cleared = cleared;
        this.busy = busy;
        Interactions.register(RpgIds.id("requests"), this::openFromTalk);
        Talks.register(new Talks.Topic() {
            @Override
            public List<Saying> opening(ServerPlayer player, String npc) {
                if (npc.equals(CLERK) && ready(player)) return List.of(Saying.of("dialogue.rpgmod.guild_clerk.ready"));
                Optional<String> asked = asked(player, npc);
                if (asked.isPresent()) return file(asked.get()).orElseThrow().at(0).sayings(Quest.ASK);
                return stage(player).filter(stage -> stage.waitsFor(Quest.TALKED_TO, "npc", npc)).map(stage -> stage.sayings(Quest.DONE)).orElse(List.of());
            }

            @Override
            public Optional<Talks.Offer> offer(ServerPlayer player, String npc) {
                return asked(player, npc).map(favor -> new Talks.Offer(file(favor).orElseThrow().at(0).said(Quest.OFFER).getFirst(), helper -> agree(helper, favor, npc)));
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> commands(dispatcher));
    }

    private static void check(SortedMap<Identifier, Request> files, Consumer<String> problem) {
        if (!DataFolders.has("npcs", RpgIds.id(CLERK))) problem.accept("there is no npc " + CLERK + " to report to");
        files.forEach((id, request) -> {
            request.stages().forEach(stage -> Quests.checkGoal(stage, text -> problem.accept(id + " " + text)));
            request.when().ifPresent(when -> when.check(text -> problem.accept(id + " " + text)));
            Rules.check(request.rewards(), text -> problem.accept(id + " " + text));
        });
        // Everyone always finds a full board, whatever they have done.
        if (files.values().stream().filter(request -> request.when().isEmpty() && !request.favor()).count() <= OFFERS) problem.accept("fewer than " + (OFFERS + 1) + " requests are for everyone");
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<RequestsView> window() {
        return window;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    private static RequestBoard board(ServerPlayer player) {
        return profiles(player).get(player.getUUID()).section(RequestBoard.SECTION);
    }

    /** How many the player has been paid for. */
    static int done(ServerPlayer player) {
        return board(player).done();
    }

    /** Whether the player is at one or has been paid for one. */
    static boolean any(ServerPlayer player) {
        return !board(player).taken().isEmpty() || done(player) > 0;
    }

    private void put(ServerPlayer player, RequestBoard board) {
        profiles(player).update(player.getUUID(), p -> p.withSection(RequestBoard.SECTION, board));
        changed.accept(player);
    }

    private Optional<Request> file(String id) {
        return files.get(RpgIds.id(id));
    }

    /** The one the player is at, if there still is such a request. */
    private Optional<Request> taken(ServerPlayer player) {
        String taken = board(player).taken();
        return taken.isEmpty() ? Optional.empty() : file(taken);
    }

    /** What the player is at of the one they have taken, unless they only have to report it. */
    private Optional<Quest.Stage> stage(ServerPlayer player) {
        return taken(player).filter(request -> !ready(player)).map(request -> request.at(board(player).stage()));
    }

    /** Whether the player is at this one, and at that stage of it if one is named. */
    boolean at(ServerPlayer player, String request, Optional<String> stage) {
        return board(player).taken().equals(request) && (stage.isEmpty() || stage(player).filter(now -> now.name().equals(stage.get())).isPresent());
    }

    /** The favor this somebody asks of the player: the one they have taken for it, or one they could take right there. */
    private Optional<String> asked(ServerPlayer player, String npc) {
        RequestBoard board = board(player);
        if (taken(player).isPresent()) return Optional.of(board.taken()).filter(id -> board.stage() == 0 && file(id).orElseThrow().askedBy(npc));
        return files.all().keySet().stream().map(Identifier::getPath).filter(id -> file(id).orElseThrow().askedBy(npc) && waits(player, id)).findFirst();
    }

    /** They say they will do it. Time has passed since they were asked. */
    private Optional<Component> agree(ServerPlayer player, String favor, String npc) {
        if (!asked(player, npc).equals(Optional.of(favor))) return Optional.empty();
        if (taken(player).isEmpty()) put(player, board(player).taking(favor));
        count(player, 1);
        return file(favor).orElseThrow().at(0).said(Quest.DONE).stream().findFirst();
    }

    /** Whether somebody still waits for the player to take this up, which is only when no main quest is active. */
    boolean waits(ServerPlayer player, String favor) {
        return waits(busy.test(player), favor(favor), favor, board(player), open(player, favor));
    }

    static boolean waits(boolean busy, boolean isFavor, String favor, RequestBoard board, boolean open) {
        return !busy && isFavor && !board.taken().equals(favor) && open;
    }

    /** Whether the player has done somebody this favor. */
    static boolean over(ServerPlayer player, String favor) {
        return board(player).over().contains(favor);
    }

    /** Whether there is such a request, with a stage of that name if one is given. */
    boolean knows(String request, Optional<String> stage) {
        return file(request).filter(one -> stage.isEmpty() || one.stages().stream().anyMatch(each -> each.name().equals(stage.get()))).isPresent();
    }

    private boolean favor(String id) {
        return file(id).filter(Request::favor).isPresent();
    }

    private boolean first(String id) {
        return file(id).filter(Request::first).isPresent();
    }

    /** What is on the player's board, by id. */
    public List<String> offers(ServerPlayer player) {
        RequestBoard board = board(player);
        // One whose file is gone frees its place, and the hands.
        if (!board.taken().isEmpty() && file(board.taken()).isEmpty()) board = board.taking("");
        String taken = board.taken();
        List<String> offers = new ArrayList<>(board.offers().stream().filter(id -> id.equals(taken) || open(player, id)).toList());
        if (!taken.isEmpty() && !offers.contains(taken)) offers.addFirst(taken);
        List<String> others = new ArrayList<>(files.all().keySet().stream().map(Identifier::getPath).filter(id -> !offers.contains(id) && open(player, id)).toList());
        // Whoever has something to ask does not wait until a place is free.
        if (offers.stream().noneMatch(this::favor)) others.stream().filter(this::favor).findFirst().ifPresent(offers::addFirst);
        if (offers.size() > OFFERS) offers.remove(offers.getLast().equals(taken) ? offers.size() - 2 : offers.size() - 1);
        others.removeIf(this::favor);
        String last = board.last();
        if (others.size() > OFFERS - offers.size()) others.remove(last);
        List<String> first = new ArrayList<>(others.stream().filter(this::first).toList());
        while (!first.isEmpty() && offers.stream().filter(this::first).count() < OFFERS - 1) {
            // They do not wait for a place either.
            if (offers.size() == OFFERS) {
                String gives = offers.stream().filter(id -> !id.equals(taken) && !first(id) && !favor(id)).findFirst().orElse(null);
                if (gives == null) break;
                offers.remove(gives);
            }
            String next = first.stream().filter(id -> unseen(player, id)).findFirst().orElseGet(() -> first.get(player.getRandom().nextInt(first.size())));
            first.remove(next);
            others.remove(next);
            offers.add(next);
        }
        while (offers.size() < OFFERS && !others.isEmpty()) offers.add(others.remove(player.getRandom().nextInt(others.size())));
        RequestBoard now = board.withOffers(offers);
        if (!now.equals(board(player))) put(player, now);
        return now.offers();
    }

    /** Whether it asks the player to clear a dungeon they have never cleared. */
    private boolean unseen(ServerPlayer player, String id) {
        return file(id).map(request -> request.at(0)).filter(goal -> goal.event().equals(Quest.DUNGEON_CLEARED))
                .filter(goal -> !cleared.test(player, goal.match().get("dungeon"))).isPresent();
    }

    private boolean open(ServerPlayer player, String id) {
        return !over(player, id) && file(id).filter(request -> request.when().map(when -> when.test(player)).orElse(true)).isPresent();
    }

    /** Whether the player has done what they took and only has to report it. */
    public boolean ready(ServerPlayer player) {
        return taken(player).filter(request -> !request.favor() && board(player).count() >= request.at(0).count()).isPresent();
    }

    /** False, and nothing changes, if it is not on the board or the player is at one already. */
    public boolean take(ServerPlayer player, String id) {
        if (!offers(player).contains(id) || taken(player).isPresent()) return false;
        put(player, board(player).taking(id));
        return true;
    }

    /** It stays on the board; what was done for it is lost. */
    public boolean giveUp(ServerPlayer player) {
        if (taken(player).isEmpty()) return false;
        put(player, board(player).taking(""));
        return true;
    }

    /** Pays for the one that is done. */
    public boolean report(ServerPlayer player) {
        if (!ready(player)) return false;
        pay(player, taken(player).orElseThrow());
        return true;
    }

    private void pay(ServerPlayer player, Request request) {
        // Off the board first, so that nothing the rewards set off can bring them a second time.
        put(player, board(player).finished(request.favor()));
        Component gained = Rules.apply(request.rewards(), player).orElse(Component.empty());
        Notices.large(player, Notice.Look.DONE, 80, RpgSounds.DONE, Component.translatable("message.rpgmod.request.finished"), Component.translatable(request.name()), gained);
    }

    /** As if the player had been paid for so many. */
    void have(ServerPlayer player, int count) {
        put(player, board(player).having(count));
    }

    /** Counts it for the request the player is at, if that waits for this. */
    void happened(ServerPlayer player, Predicate<Quest.Stage> waited) {
        if (stage(player).filter(waited).isPresent()) count(player, board(player).count() + 1);
    }

    /** So many are done of what the stage asks for. */
    private void count(ServerPlayer player, int count) {
        Request request = taken(player).orElseThrow();
        RequestBoard board = board(player);
        Quest.Stage stage = request.at(board.stage());
        if (!request.favor() || count < stage.count()) {
            put(player, board.counted(count));
            if (!ready(player)) return;
            Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.request.ready"), Component.translatable("message.rpgmod.request.ready.report"));
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
            return;
        }
        boolean last = board.stage() + 1 >= request.stages().size();
        if (!last) put(player, board.further());
        Rules.apply(stage.effects(), player).ifPresent(gained -> Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.quest.gained"), gained));
        if (last) pay(player, request);
        else player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
    }

    /** What the player finds in it, if they have been asked to look there. */
    Optional<List<Component>> searched(ServerPlayer player, String find) {
        Quest.Stage stage = stage(player).filter(at -> at.waitsFor(Quest.SEARCHED, "find", find)).orElse(null);
        if (stage == null) return Optional.empty();
        List<Component> said = stage.said(Quest.DONE);
        count(player, 1);
        return Optional.of(said);
    }

    Optional<Tracked> tracked(ServerPlayer player) {
        if (ready(player)) return Optional.of(new Tracked(Component.translatable("hud.rpgmod.objective.report"), new Quest.Target.Npc(CLERK), Optional.empty()));
        return stage(player).map(stage -> new Tracked(goal(stage, board(player).count()), stage.target(), Optional.of(stage)));
    }

    private static Component goal(Quest.Stage stage, int count) {
        Component text = Component.translatable(stage.text());
        return stage.count() == 1 ? text : Component.translatable("hud.rpgmod.objective.count", text, count, stage.count());
    }

    private static Component offered(Request request) {
        if (request.favor()) return Component.translatable("screen.rpgmod.requests.favor", Component.translatable(request.asks().orElseThrow()));
        Quest.Stage goal = request.at(0);
        Component text = Component.translatable(goal.text());
        return goal.count() == 1 ? text : Component.translatable("screen.rpgmod.requests.times", text, goal.count());
    }

    // ---- the window

    /** Asked for in a conversation; every press first asks {@code stillThere}. */
    public Optional<Component> openFromTalk(ServerPlayer player, BooleanSupplier stillThere) {
        places.put(player.getUUID(), stillThere);
        RpgScreens.open(player, window, view(player));
        return Optional.empty();
    }

    /** What the window shows this player now. */
    public RequestsView view(ServerPlayer player) {
        List<String> offers = offers(player);
        RequestBoard board = board(player);
        boolean ready = ready(player);
        return new RequestsView(offers.stream().map(id -> {
            Request request = file(id).orElseThrow();
            boolean taken = id.equals(board.taken());
            return new RequestsView.Entry(id, request.name(), taken ? goal(request.at(board.stage()), board.count()) : offered(request),
                    Rules.describe(request.rewards()), taken, taken && ready);
        }).toList(), !board.taken().isEmpty(), board.done());
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!places.getOrDefault(player.getUUID(), () -> false).getAsBoolean()) {
            RpgScreens.close(player, window);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.request.too_far"));
            return;
        }
        boolean done = switch (action) {
            case TAKE -> take(player, argument);
            case GIVE_UP -> giveUp(player);
            case REPORT -> report(player);
            default -> false;
        };
        // Off to it: the screen says where. Otherwise there is more to look at.
        if (done && action.equals(TAKE)) RpgScreens.close(player, window);
        else RpgScreens.open(player, window, view(player));
    }

    // ---- commands

    private void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("request").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("finish").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players").stream().filter(player -> taken(player).isPresent()).toList();
                    players.forEach(player -> count(player, taken(player).orElseThrow().at(board(player).stage()).count()));
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.request.done_for", players.size()), true);
                    return players.size();
                })))
                .then(Commands.literal("new").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(player -> put(player, board(player).taking("").withOffers(List.of())));
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.request.renewed", players.size()), true);
                    return players.size();
                })))));
    }
}
