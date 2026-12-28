package dev.itzgamesgd.rpgmod.waypoint;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The network of waypoints (decision 0052). Coming near one for the first time finds it; from then on the player can go
 * there from any other. What has been found is kept in the profile.
 */
public final class Waypoints {
    /** The window's one action. Its argument is the waypoint to go to. */
    public static final String TRAVEL = "travel";
    /** How close, in blocks, a player has to be to use one. */
    private static final double REACH = 6;
    /** And to find one. */
    private static final double FIND = 12;
    private static final int LOOK_EVERY_TICKS = 10;

    static final ProfileSection<Set<String>> FOUND = new ProfileSection<>("waypoints",
            Codec.STRING.listOf().xmap(Set::copyOf, all -> all.stream().sorted().toList()), Set.of());

    public enum Outcome {
        DONE, UNKNOWN, NOT_FOUND, HERE, TOO_FAR, FIGHTING;

        Component message() {
            return Component.translatable("message.rpgmod.waypoint." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final PlaceLookup places;
    private final Supplier<Optional<CombatLookup>> combat;
    private final DataFolder<Waypoint> waypoints = DataFolders.register("waypoints", (id, json) -> Waypoint.parse(json), (all, problem) -> { });
    private final ScreenType<WaypointsView> screen = RpgScreens.register(RpgIds.id("waypoints"), WaypointsView.CODEC, this::pressed);
    /** Which one each player's window was opened at. */
    private final Map<UUID, String> open = new HashMap<>();
    /** Where someone has fallen in the open. */
    private final Map<UUID, Vec3> fallen = new HashMap<>();
    /** Where whoever has just come back to life was put. */
    private final Map<UUID, Vec3> woken = new HashMap<>();

    Waypoints(PlaceLookup places, Supplier<Optional<CombatLookup>> combat) {
        this.places = places;
        this.combat = combat;
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<WaypointsView> screen() {
        return screen;
    }

    /** Every waypoint, in the order of the list. */
    public List<String> ids() {
        return waypoints.all().entrySet().stream().sorted(Comparator.comparingInt(e -> e.getValue().order())).map(e -> e.getKey().getPath()).toList();
    }

    public Set<String> found(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(FOUND);
    }

    private void change(ServerPlayer player, Set<String> found) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withSection(FOUND, Set.copyOf(found)));
    }

    private Optional<BlockPos> column(MinecraftServer server, Waypoint waypoint) {
        return places.anchor(server, waypoint.place()).map(anchor -> anchor.column(waypoint.dx(), waypoint.dz()));
    }

    private static BlockPos ground(ServerLevel level, BlockPos column) {
        return column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
    }

    private static boolean near(ServerPlayer player, BlockPos at, double blocks) {
        return player.position().closerThan(Vec3.atBottomCenterOf(at), blocks);
    }

    void tick(MinecraftServer server) {
        woken.forEach((id, spot) -> Optional.ofNullable(server.getPlayerList().getPlayer(id)).filter(player -> player.level() == server.overworld() && player.position().closerThan(spot, 3)).ifPresent(player -> {
            Fades.show(player, 0, 15, 25);
            Notices.card(player, Notice.Look.DANGER, Component.translatable("message.rpgmod.waypoint.fell"), Component.translatable("message.rpgmod.waypoint.fell.where"));
        }));
        woken.clear();
        boolean turn = server.getTickCount() % WaypointStone.TURN_TICKS == 0;
        boolean look = server.getTickCount() % LOOK_EVERY_TICKS == 0;
        if (!look && !turn || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        waypoints.all().forEach((file, waypoint) -> column(server, waypoint).ifPresent(column -> {
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            BlockPos at = ground(level, column);
            if (turn) {
                WaypointStone.ensure(level, file.getPath(), waypoint.name(), at);
                WaypointStone.turn(level, file.getPath(), at);
            }
            if (!look) return;
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator() && player.isAlive() && near(player, at, FIND)) find(player, file.getPath());
            }
        }));
    }

    /** Remembers it for good. False if there is no such waypoint or the player had already found it. */
    public boolean find(ServerPlayer player, String id) {
        Waypoint waypoint = waypoints.get(RpgIds.id(id)).orElse(null);
        Set<String> found = new HashSet<>(found(player));
        if (waypoint == null || !found.add(id)) return false;
        change(player, found);
        Notices.large(player, Notice.Look.PLACE, 60, Component.translatable(waypoint.name()), Component.translatable("message.rpgmod.waypoint.found"));
        // What it is for, and once there is somewhere to go, that one can (decision 0065).
        if (found.size() == 1) {
            Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.waypoint.lesson"), Component.translatable("message.rpgmod.waypoint.lesson.what"),
                    Component.translatable("message.rpgmod.waypoint.lesson.more"));
        } else if (found.size() == 2) {
            Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.waypoint.lesson"), Component.translatable("message.rpgmod.waypoint.lesson.use"));
        }
        if (!Notices.quiet(player)) player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7F, 1.4F);
        return true;
    }

    public void forget(ServerPlayer player) {
        change(player, Set.of());
    }

    /** Someone used the waypoint: it opens the window. */
    void use(ServerPlayer player, String at) {
        find(player, at);
        open.put(player.getUUID(), at);
        RpgScreens.open(player, screen, view(player, at));
    }

    public WaypointsView view(ServerPlayer player, String at) {
        Set<String> found = found(player);
        List<WaypointsView.Entry> entries = new ArrayList<>();
        for (String id : ids()) {
            if (!found.contains(id)) continue;
            Waypoint waypoint = waypoints.get(RpgIds.id(id)).orElseThrow();
            int distance = column(player.level().getServer(), waypoint).map(c -> (int) Math.hypot(c.getX() + 0.5 - player.getX(), c.getZ() + 0.5 - player.getZ())).orElse(0);
            entries.add(new WaypointsView.Entry(id, waypoint.name(), distance, id.equals(at)));
        }
        return new WaypointsView(entries, ids().size() - entries.size());
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!action.equals(TRAVEL)) return;
        String from = open.get(player.getUUID());
        Outcome outcome = from == null ? Outcome.TOO_FAR : travel(player, from, argument);
        if (outcome != Outcome.DONE) player.sendOverlayMessage(outcome.message());
        if (outcome == Outcome.DONE || outcome == Outcome.TOO_FAR) RpgScreens.close(player, screen);
    }

    /** Takes a player who stands at one to another. Anything but {@link Outcome#DONE} leaves them where they are. */
    public Outcome travel(ServerPlayer player, String from, String to) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.overworld();
        Waypoint start = waypoint(from).orElse(null);
        Waypoint goal = waypoint(to).orElse(null);
        if (start == null || goal == null) return Outcome.UNKNOWN;
        if (from.equals(to)) return Outcome.HERE;
        if (!found(player).contains(to)) return Outcome.NOT_FOUND;
        if (combat.get().filter(c -> c.fighting(player)).isPresent()) return Outcome.FIGHTING;
        Optional<BlockPos> here = column(server, start);
        Optional<PlaceLookup.Anchor> there = places.anchor(server, goal.place());
        if (here.isEmpty() || there.isEmpty()) return Outcome.UNKNOWN;
        if (player.level() != level || !near(player, ground(level, here.get()), REACH)) return Outcome.TOO_FAR;
        BlockPos spot = before(level, goal, there.get());
        leave(level, player);
        player.stopRiding();
        player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), there.get().yaw(goal.yaw()), 0, true);
        player.resetFallDistance();
        leave(level, player);
        return Outcome.DONE;
    }

    /** Two steps ahead of it, in the plan: yaw 0 looks south, which is z. */
    private static BlockPos before(ServerLevel level, Waypoint waypoint, PlaceLookup.Anchor place) {
        double ahead = Math.toRadians(waypoint.yaw());
        BlockPos column = place.column(waypoint.dx() - (int) Math.round(2 * Math.sin(ahead)), waypoint.dz() + (int) Math.round(2 * Math.cos(ahead)));
        level.getChunk(column);
        return ground(level, column);
    }

    // ---- whoever falls (decision 0085)

    void fell(ServerPlayer player) {
        if (player.level() == player.level().getServer().overworld()) fallen.put(player.getUUID(), player.position());
    }

    /** Wakes up by the nearest one they know. Whoever has to be somewhere else is taken there after this. */
    void respawned(ServerPlayer player) {
        Vec3 at = fallen.remove(player.getUUID());
        ServerLevel level = player.level().getServer().overworld();
        if (at == null || player.level() != level) return;
        found(player).stream().flatMap(id -> waypoint(id).stream()).min(Comparator.comparingDouble(one -> column(level.getServer(), one).map(column -> Vec3.atBottomCenterOf(column).subtract(at).horizontalDistance())
                .orElse(Double.MAX_VALUE))).ifPresent(nearest -> places.anchor(level.getServer(), nearest.place()).ifPresent(place -> {
            BlockPos spot = before(level, nearest, place);
            // The connection still belongs to who fell, see the npc feature's Defences: the teleport alone would come too late for it.
            player.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, place.yaw(nearest.yaw()), 0);
            player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), place.yaw(nearest.yaw()), 0, true);
            player.resetFallDistance();
            // They are told only if they are still here a moment later.
            woken.put(player.getUUID(), player.position());
        }));
    }

    private Optional<Waypoint> waypoint(String id) {
        // It may come from a client, so it need not even be an id.
        return Optional.ofNullable(Identifier.tryBuild(RpgIds.MOD_ID, id)).flatMap(waypoints::get);
    }

    private static void leave(ServerLevel level, ServerPlayer player) {
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 30, 0.3, 0.7, 0.3, 0.05);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.5F, 1.3F);
    }

    void forget(UUID player) {
        open.remove(player);
        fallen.remove(player);
        woken.remove(player);
    }

    /** {@code /rpgmod waypoint find <players> <id|all>} and {@code forget <players>}, for operators. */
    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("waypoint").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("find").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("id", StringArgumentType.word()).suggests((c, builder) -> {
                            builder.suggest("all");
                            return SharedSuggestionProvider.suggest(ids(), builder);
                        }).executes(c -> {
                            String id = StringArgumentType.getString(c, "id");
                            if (!id.equals("all") && !ids().contains(id)) {
                                c.getSource().sendFailure(Outcome.UNKNOWN.message());
                                return 0;
                            }
                            var players = EntityArgument.getPlayers(c, "players");
                            for (ServerPlayer player : players) (id.equals("all") ? ids() : List.of(id)).forEach(each -> find(player, each));
                            return players.size();
                        }))))
                .then(Commands.literal("forget").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(this::forget);
                    return players.size();
                })))));
    }
}
