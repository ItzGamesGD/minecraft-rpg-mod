package dev.itzgamesgd.rpgmod.quest;

import com.mojang.brigadier.CommandDispatcher;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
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
 * The guild's requests (decision 0054): three on the board, one at a time, reported to the clerk who gave them. For
 * operators, {@code /rpgmod request finish <players>} does what is asked and {@code /rpgmod request new <players>}
 * changes the board.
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

    Requests(Consumer<ServerPlayer> changed) {
        this.changed = changed;
        Interactions.register(RpgIds.id("requests"), this::openFromTalk);
        Talks.register(new Talks.Topic() {
            @Override
            public List<Component> opening(ServerPlayer player, String npc) {
                return npc.equals(CLERK) && ready(player) ? List.of(Component.translatable("dialogue.rpgmod.guild_clerk.ready")) : List.of();
            }

            @Override
            public Optional<Talks.Offer> offer(ServerPlayer player, String npc) {
                return Optional.empty();
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> commands(dispatcher));
    }

    private static void check(SortedMap<Identifier, Request> files, Consumer<String> problem) {
        if (!DataFolders.has("npcs", RpgIds.id(CLERK))) problem.accept("there is no npc " + CLERK + " to report to");
        files.forEach((id, request) -> {
            Quests.checkGoal(request.goal(), text -> problem.accept(id + " " + text));
            request.when().ifPresent(when -> when.check(text -> problem.accept(id + " " + text)));
            Rules.check(request.rewards(), text -> problem.accept(id + " " + text));
        });
        // Everyone always finds a full board, whatever they have done.
        if (files.values().stream().filter(request -> request.when().isEmpty()).count() <= OFFERS) problem.accept("fewer than " + (OFFERS + 1) + " requests are for everyone");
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

    /** What is on the player's board, by id. */
    public List<String> offers(ServerPlayer player) {
        RequestBoard board = board(player);
        // One whose file is gone frees its place, and the hands.
        if (!board.taken().isEmpty() && file(board.taken()).isEmpty()) board = board.taking("");
        String taken = board.taken();
        List<String> offers = new ArrayList<>(board.offers().stream().filter(id -> id.equals(taken) || open(player, id)).toList());
        if (!taken.isEmpty() && !offers.contains(taken)) offers.addFirst(taken);
        List<String> others = new ArrayList<>(files.all().keySet().stream().map(Identifier::getPath).filter(id -> !offers.contains(id) && open(player, id)).toList());
        String last = board.last();
        if (others.size() > OFFERS - offers.size()) others.remove(last);
        while (offers.size() < OFFERS && !others.isEmpty()) offers.add(others.remove(player.getRandom().nextInt(others.size())));
        RequestBoard now = board.withOffers(offers);
        if (!now.equals(board(player))) put(player, now);
        return now.offers();
    }

    private boolean open(ServerPlayer player, String id) {
        return file(id).filter(request -> request.when().map(when -> when.test(player)).orElse(true)).isPresent();
    }

    /** Whether the player has done what they took and only has to report it. */
    public boolean ready(ServerPlayer player) {
        return taken(player).filter(request -> board(player).count() >= request.goal().count()).isPresent();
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
        Request request = taken(player).orElseThrow();
        // Off the board first, so that nothing the rewards set off can bring them a second time.
        put(player, board(player).finished());
        Component gained = Rules.apply(request.rewards(), player).orElse(Component.empty());
        Notices.large(player, Notice.Look.DONE, 80, Component.translatable("message.rpgmod.request.finished"), Component.translatable(request.name()), gained);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.0F);
        return true;
    }

    /** As if the player had been paid for so many. */
    void have(ServerPlayer player, int count) {
        put(player, board(player).having(count));
    }

    /** Counts it for the request the player is at, if that waits for this. */
    void happened(ServerPlayer player, Predicate<Quest.Stage> waited) {
        Request request = taken(player).orElse(null);
        RequestBoard board = board(player);
        if (request == null || board.count() >= request.goal().count() || !waited.test(request.goal())) return;
        put(player, board.counted(board.count() + 1));
        if (!ready(player)) return;
        Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.request.ready"), Component.translatable("message.rpgmod.request.ready.report"));
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
    }

    Optional<Tracked> tracked(ServerPlayer player) {
        return taken(player).map(request -> ready(player)
                ? new Tracked(Component.translatable("hud.rpgmod.objective.report"), new Quest.Target.Npc(CLERK), Optional.empty())
                : new Tracked(goal(request, board(player).count()), request.goal().target(), Optional.of(request.goal())));
    }

    private static Component goal(Request request, int count) {
        Component text = Component.translatable(request.goal().text());
        return request.goal().count() == 1 ? text : Component.translatable("hud.rpgmod.objective.count", text, count, request.goal().count());
    }

    private static Component offered(Request request) {
        Component text = Component.translatable(request.goal().text());
        return request.goal().count() == 1 ? text : Component.translatable("screen.rpgmod.requests.times", text, request.goal().count());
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
            return new RequestsView.Entry(id, request.name(), taken ? goal(request, board.count()) : offered(request),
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
                    players.forEach(player -> put(player, board(player).counted(taken(player).orElseThrow().goal().count())));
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
