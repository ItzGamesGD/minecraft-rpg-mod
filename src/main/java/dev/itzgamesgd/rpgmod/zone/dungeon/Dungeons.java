package dev.itzgamesgd.rpgmod.zone.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.DungeonLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.DungeonCleared;
import dev.itzgamesgd.rpgmod.core.event.DungeonLost;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dungeons (decision 0055): their gates in the world, who is inside, and what clearing one gives. Each group gets its own
 * copy of the rooms in a dimension that holds nothing else.
 */
public final class Dungeons implements DungeonLookup {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, RpgIds.id("dungeon"));
    /** Presses in the window. */
    public static final String ENTER = "enter";
    public static final String JOIN = "join";
    private static final double REACH = 6;
    private static final int GATE_EVERY_TICKS = 80;
    /** Blocks: from where on the gate itself is shown, how far off its road one still is on it, and in what steps that leads on. */
    private static final int NEAR = 70;
    private static final int ON_THE_ROAD = 24;
    private static final int AHEAD = 24;
    private static final int WINDOW_EVERY_TICKS = 10;

    public enum Outcome {
        DONE, UNKNOWN, TOO_FAR, FIGHTING, LOCKED, PEACEFUL, BEGUN;

        Component message() {
            return Component.translatable("message.rpgmod.dungeon." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final Supplier<Optional<CombatLookup>> combat;
    private final Supplier<Optional<StoryLookup>> stories;
    private final DataFolder<Dungeon> dungeons = DataFolders.register("dungeons", (id, json) -> Dungeon.parse(json), Dungeons::check);
    private final ScreenType<DungeonView> window = RpgScreens.register(RpgIds.id("dungeon"), DungeonView.CODEC, this::pressed);
    /** Which gate each player last touched, and what its window showed them. */
    private final Map<UUID, Shown> open = new HashMap<>();
    private final List<DungeonRun> runs = new ArrayList<>();
    private final List<Entity> strays = new ArrayList<>();

    private record Shown(String id, DungeonView view) {
    }

    public Dungeons(PlaceLookup places, TrailLookup trails, Supplier<Optional<CombatLookup>> combat, Supplier<Optional<StoryLookup>> stories) {
        this.places = places;
        this.trails = trails;
        this.combat = combat;
        this.stories = stories;
    }

    private static void check(SortedMap<Identifier, Dungeon> files, Consumer<String> problem) {
        files.forEach((id, dungeon) -> {
            dungeon.when().ifPresent(when -> when.check(text -> problem.accept(id + " " + text)));
            Rules.check(dungeon.rewards(), text -> problem.accept(id + " " + text));
            Rules.check(dungeon.first(), text -> problem.accept(id + " " + text));
            dungeon.mobs().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).forEach(mob -> problem.accept(id + " has unknown mob " + mob));
        });
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<DungeonView> window() {
        return window;
    }

    public SortedMap<Identifier, Dungeon> all() {
        return dungeons.all();
    }

    private Optional<Dungeon> dungeon(String id) {
        // It may come from a client, so it need not even be an id.
        return Optional.ofNullable(Identifier.tryBuild(RpgIds.MOD_ID, id)).flatMap(dungeons::get);
    }

    /** The column its gate stands on. */
    private Optional<BlockPos> gate(MinecraftServer server, String id) {
        return dungeon(id).flatMap(dungeon -> places.anchor(server, dungeon.place()).map(anchor -> anchor.column(dungeon.gate().x(), dungeon.gate().z())));
    }

    @Override
    public Optional<BlockPos> way(ServerPlayer player, String id) {
        MinecraftServer server = player.level().getServer();
        BlockPos gate = gate(server, id).orElse(null);
        String road = dungeon(id).flatMap(Dungeon::road).orElse(null);
        if (gate == null || road == null || cleared(player, id) || Math.hypot(gate.getX() - player.getX(), gate.getZ() - player.getZ()) < NEAR) return Optional.ofNullable(gate);
        // To where it begins, and on it a little ahead; past its end there is only the gate.
        OptionalInt along = trails.along(server, road, player.getX(), player.getZ(), ON_THE_ROAD);
        int at = along.isPresent() ? (along.getAsInt() / AHEAD + 2) * AHEAD : 0;
        return trails.column(server, road, at, 0).or(() -> Optional.of(gate));
    }

    @Override
    public boolean cleared(ServerPlayer player, String id) {
        return record(player).times(id) > 0;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    public static DungeonRecord record(ServerPlayer player) {
        return profiles(player).get(player.getUUID()).section(DungeonRecord.SECTION);
    }

    private static void change(ServerPlayer player, DungeonRecord record) {
        profiles(player).update(player.getUUID(), p -> p.withSection(DungeonRecord.SECTION, record));
    }

    /** The run a player is in. */
    public Optional<DungeonRun> run(ServerPlayer player) {
        return runs.stream().filter(run -> run.members.contains(player.getUUID())).findFirst();
    }

    /** Whether this player's quest has them lose in there. */
    boolean losesHere(ServerPlayer player, String id) {
        return stories.get().flatMap(story -> story.losesIn(player)).filter(id::equals).isPresent();
    }

    /** Whether this player is back in there for whom they lost to. */
    boolean paysBackHere(ServerPlayer player, String id) {
        return stories.get().flatMap(story -> story.paysBackIn(player)).filter(id::equals).isPresent();
    }

    private Optional<DungeonRun> waiting(String id) {
        return runs.stream().filter(run -> run.id.equals(id) && run.open()).findFirst();
    }

    // ---- every tick

    public void tick(MinecraftServer server) {
        ServerLevel inside = server.getLevel(DIMENSION);
        if (inside == null) return;
        strays.forEach(Entity::discard);
        strays.clear();
        for (DungeonRun run : List.copyOf(runs)) {
            if (run.tick(inside, this)) continue;
            runs.remove(run);
            for (ServerPlayer player : run.players(inside)) {
                run.leave(player);
                // Whoever lies dead is brought out once they get up.
                if (player.isAlive()) bringOut(player);
            }
            run.end(inside);
        }
        if (server.getTickCount() % WINDOW_EVERY_TICKS == 0) refresh(server);
        if (server.getTickCount() % GATE_EVERY_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        dungeons.all().forEach((file, dungeon) -> places.anchor(server, dungeon.place()).ifPresent(anchor -> {
            BlockPos column = anchor.column(dungeon.gate().x(), dungeon.gate().z());
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            DungeonGate.ensure(level, file.getPath(), dungeon.name(), ground(level, column), anchor.yaw(dungeon.yaw()));
        }));
    }

    private static BlockPos ground(ServerLevel level, BlockPos column) {
        return column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
    }

    /** What was saved with a chunk is nobody's any more. Not taken away while it joins: the game does not expect that. */
    public void loaded(Entity entity, ServerLevel level) {
        if (level.dimension() == DIMENSION && entity.entityTags().contains(DungeonRun.TAG) && runs.stream().noneMatch(run -> run.owns(entity))) strays.add(entity);
    }

    // ---- going in

    /** Someone touched a gate. */
    public void use(ServerPlayer player, String id) {
        if (id.equals(DungeonGate.LEAVE)) {
            leave(player);
            return;
        }
        if (dungeon(id).isEmpty()) return;
        open.put(player.getUUID(), new Shown(id, view(player, id)));
        RpgScreens.open(player, window, view(player, id));
    }

    /** What closed the gate may pass while someone looks at it, a fight above all: then the way in opens by itself. */
    private void refresh(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Shown shown = open.get(player.getUUID());
            if (shown == null || !RpgScreens.isOpen(player, window) || dungeon(shown.id()).isEmpty()) continue;
            DungeonView now = view(player, shown.id());
            if (now.equals(shown.view())) continue;
            open.put(player.getUUID(), new Shown(shown.id(), now));
            RpgScreens.open(player, window, now);
        }
    }

    public DungeonView view(ServerPlayer player, String id) {
        Dungeon dungeon = dungeon(id).orElseThrow();
        MinecraftServer server = player.level().getServer();
        List<String> waiting = waiting(id).stream().flatMap(run -> run.members.stream()).map(member -> server.getPlayerList().getPlayer(member))
                .filter(member -> member != null).map(member -> member.getGameProfile().name()).toList();
        return new DungeonView(dungeon.name(), dungeon.level(), dungeon.fights(), record(player).times(id), Rules.describe(dungeon.rewards()), Rules.describe(dungeon.first()),
                waiting, Optional.of(may(player, dungeon)).filter(outcome -> outcome != Outcome.DONE).map(Outcome::message));
    }

    private Outcome may(ServerPlayer player, Dungeon dungeon) {
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) return Outcome.PEACEFUL;
        if (dungeon.when().filter(when -> !when.test(player)).isPresent()) return Outcome.LOCKED;
        return combat.get().filter(c -> c.fighting(player)).isPresent() ? Outcome.FIGHTING : Outcome.DONE;
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        String id = Optional.ofNullable(open.get(player.getUUID())).map(Shown::id).orElse(null);
        if (!action.equals(ENTER) && !action.equals(JOIN)) return;
        Outcome outcome = id == null || !near(player, id) ? Outcome.TOO_FAR : enter(player, id, action.equals(JOIN));
        if (outcome != Outcome.DONE) player.sendOverlayMessage(outcome.message());
        if (outcome == Outcome.DONE || outcome == Outcome.TOO_FAR) RpgScreens.close(player, window);
        else if (outcome == Outcome.BEGUN) RpgScreens.open(player, window, view(player, id));
    }

    private boolean near(ServerPlayer player, String id) {
        ServerLevel level = player.level().getServer().overworld();
        return player.level() == level && gate(level.getServer(), id)
                .filter(column -> player.position().closerThan(Vec3.atBottomCenterOf(ground(level, column)), REACH)).isPresent();
    }

    /**
     * Takes a player in, wherever they are.
     *
     * @param join to the group that waits inside; otherwise into a new copy
     */
    public Outcome enter(ServerPlayer player, String id, boolean join) {
        Dungeon dungeon = dungeon(id).orElse(null);
        ServerLevel inside = player.level().getServer().getLevel(DIMENSION);
        if (dungeon == null || inside == null) return Outcome.UNKNOWN;
        Outcome may = may(player, dungeon);
        if (may != Outcome.DONE) return may;
        DungeonRun run = join ? waiting(id).orElse(null) : new DungeonRun(id, dungeon, freeSlot());
        if (run == null) return Outcome.BEGUN;
        if (!join) {
            // The room everyone arrives in; the others go up while they look around.
            if (!run.buildNext(inside, this)) return Outcome.UNKNOWN;
            runs.add(run);
        }
        run(player).ifPresent(before -> before.leave(player));
        run.members.add(player.getUUID());
        change(player, record(player).in(id));
        BlockPos at = run.at(dungeon.start());
        player.stopRiding();
        player.teleportTo(inside, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 180, 0, true);
        player.resetFallDistance();
        Notices.large(player, Notice.Look.PLACE, 60, Component.translatable(dungeon.name()));
        inside.playSound(null, at, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.15F, 1.4F);
        return Outcome.DONE;
    }

    private int freeSlot() {
        int slot = 0;
        while (true) {
            int candidate = slot;
            if (runs.stream().noneMatch(run -> run.slot == candidate)) return slot;
            slot++;
        }
    }

    /** Whether this is one of the stones that are woken by a hand, for the client. */
    public static boolean stone(Level level, BlockPos at) {
        return level.dimension() == DIMENSION && RuneStone.looks(level.getBlockState(at));
    }

    /** Somebody touched a block. True if that was a stone of the room they are in. */
    public boolean touched(ServerPlayer player, BlockPos at) {
        return player.isAlive() && !player.isSpectator() && run(player).filter(run -> run.touched(player.level(), at, player)).isPresent();
    }

    void warn(ServerLevel level, List<Device.Stretch> floors, int y, int ticks) {
        combat.get().ifPresent(c -> c.warnOfSpikes(level, boxes(floors, y), ticks));
    }

    void spikes(ServerLevel level, List<Device.Stretch> floors, int y, double damage, List<ServerPlayer> players) {
        combat.get().ifPresent(c -> c.spikes(level, boxes(floors, y), damage, players));
    }

    private static List<AABB> boxes(List<Device.Stretch> floors, int y) {
        return floors.stream().map(floor -> new AABB(floor.x0(), y, floor.z0(), floor.x1() + 1, y + 1, floor.z1() + 1)).toList();
    }

    // ---- the end

    /** Everything in the last room is down: everyone there gets their part. */
    void won(DungeonRun run, List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            // Before the news of what they get, which takes a while.
            Notices.card(player, Notice.Look.LESSON, DungeonRun.lingers(), Component.translatable("message.rpgmod.dungeon.linger.gate"));
            DungeonRecord before = record(player);
            // Counted first, so that nothing the rewards set off can bring the first ones twice.
            change(player, before.clearedOnce(run.id));
            Optional<Component> first = before.times(run.id) == 0 ? Rules.apply(run.dungeon.first(), player) : Optional.empty();
            Component gained = Rules.apply(run.dungeon.rewards(), player).orElse(Component.empty());
            Notices.large(player, Notice.Look.DONE, 100, RpgSounds.DONE, Component.translatable("message.rpgmod.dungeon.cleared"), gained,
                    first.map(more -> Component.translatable("message.rpgmod.dungeon.first.line", more)).orElse(Component.empty()));
            RpgEvents.post(new DungeonCleared(player, run.id));
        }
    }

    /** Out by their own will, or for good once everyone is. */
    public void leave(ServerPlayer player) {
        run(player).ifPresent(run -> run.leave(player));
        if (player.level().dimension() == DIMENSION) bringOut(player);
    }

    /** Puts them down in front of the gate they came in by. */
    private void bringOut(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.overworld();
        Dungeon dungeon = dungeon(record(player).inside()).orElse(null);
        change(player, record(player).in(""));
        PlaceLookup.Anchor anchor = dungeon == null ? null : places.anchor(server, dungeon.place()).orElse(null);
        LevelData.RespawnData spawn = level.getRespawnData();
        BlockPos at = spawn.pos();
        float yaw = spawn.yaw();
        if (anchor != null) {
            // Two steps ahead of it, in the plan: yaw 0 looks south, which is z.
            double ahead = Math.toRadians(dungeon.yaw());
            BlockPos column = anchor.column(dungeon.gate().x() - (int) Math.round(2 * Math.sin(ahead)), dungeon.gate().z() + (int) Math.round(2 * Math.cos(ahead)));
            level.getChunk(column);
            at = ground(level, column);
            yaw = anchor.yaw(dungeon.yaw());
        }
        player.stopRiding();
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, 0, true);
        player.resetFallDistance();
    }

    /** Someone got up again after dying. */
    public void respawned(ServerPlayer before, ServerPlayer player) {
        if (before.level().dimension() != DIMENSION) return;
        DungeonRun lost = run(player).filter(run -> run.story() && losesHere(player, run.id)).orElse(null);
        run(player).ifPresent(run -> run.leave(player));
        if (lost != null) {
            // Without that place there is still the gate.
            if (!wake(player, lost.dungeon.story().orElseThrow().wakes())) bringOut(player);
            RpgEvents.post(new DungeonLost(player, lost.id));
            return;
        }
        bringOut(player);
        Notices.card(player, Notice.Look.DANGER, Component.translatable("message.rpgmod.dungeon.fell"), Component.translatable("message.rpgmod.dungeon.fell.again"));
    }

    /** Somebody has brought them there. False in a world without that place. */
    private boolean wake(ServerPlayer player, Dungeon.Wakes wakes) {
        ServerLevel level = player.level().getServer().overworld();
        PlaceLookup.Anchor anchor = places.anchor(level.getServer(), wakes.place()).orElse(null);
        if (anchor == null) return false;
        change(player, record(player).in(""));
        BlockPos column = anchor.column(wakes.at().x(), wakes.at().z());
        level.getChunk(column);
        BlockPos at = ground(level, column);
        // The connection still belongs to who fell. A client that takes long to load is sent there once more, with the way
        // the new one looks.
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, anchor.yaw(wakes.yaw()), 0);
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), anchor.yaw(wakes.yaw()), 0, true);
        player.resetFallDistance();
        Fades.show(player, 0, 25, 30);
        return true;
    }

    /** Someone is back who was inside when they left, and their group is gone. */
    public void joined(ServerPlayer player) {
        if (player.level().dimension() == DIMENSION && run(player).isEmpty()) bringOut(player);
    }

    public void forgetWindow(UUID player) {
        open.remove(player);
    }

    public void clear() {
        runs.clear();
        strays.clear();
        open.clear();
    }

    /** {@code /rpgmod dungeon enter <player> <id>}, {@code leave <players>} and {@code slay <players>}, for operators. */
    public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("dungeon").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("enter").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, builder) -> SharedSuggestionProvider.suggest(dungeons.all().keySet().stream().map(Identifier::getPath), builder)).executes(c -> {
                                    Outcome outcome = enter(EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "id"), false);
                                    if (outcome == Outcome.DONE) return 1;
                                    c.getSource().sendFailure(outcome.message());
                                    return 0;
                                }))))
                .then(Commands.literal("leave").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(this::leave);
                    return players.size();
                })))
                .then(Commands.literal("slay").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    int runs = 0;
                    for (ServerPlayer player : EntityArgument.getPlayers(c, "players")) {
                        Optional<DungeonRun> run = run(player);
                        run.ifPresent(r -> r.slay(player.level()));
                        if (run.isPresent()) runs++;
                    }
                    return runs;
                })))));
    }
}
