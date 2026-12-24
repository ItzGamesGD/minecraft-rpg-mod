package dev.itzgamesgd.rpgmod.zone.barrier;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps players out of regions that are not open to them yet (decision 0039). The server decides by where someone is
 * (decision 0020), so no block is placed and there is nothing to break or climb. Clients are told where the wall runs
 * near them, to draw it and to stop at it; whoever gets past it anyway, by boat, pearl or wings, is put back.
 */
public final class Barriers {
    /** How far around a player the wall is shown. */
    private static final int RADIUS = 40;
    /** The wall is worked out again when the player has come this far from where it was last. */
    private static final int REDO = 4;
    private static final int WALL_EVERY_TICKS = 10;
    private static final int TELL_EVERY_TICKS = 60;

    /** What is remembered about a player. Nothing of this is saved. */
    private static final class State {
        ServerPlayer player;
        Vec3 open;
        int[] center;
        Set<String> closed = Set.of();
        List<BarrierGeometry.Wall> sent = List.of();
        int told = -TELL_EVERY_TICKS;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static DataFolder<Barrier> barriers;

    private Barriers() {
    }

    public static DataFolder<Barrier> folder() {
        return barriers;
    }

    public static void install() {
        barriers = DataFolders.register("barriers", (id, json) -> Barrier.parse(json), (files, problem) -> files.forEach((id, barrier) ->
                barrier.opensOnKill().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob))
                        .ifPresent(mob -> problem.accept("barriers/" + id + ": no mob is called " + mob))));
        PayloadTypeRegistry.clientboundPlay().register(BarrierWallPayload.TYPE, BarrierWallPayload.CODEC);
        RpgEvents.listen(MobKilled.class, e -> killed(e.player(), BuiltInRegistries.ENTITY_TYPE.getKey(e.mob().getType())));
        ServerTickEvents.END_SERVER_TICK.register(Barriers::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> STATES.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
    }

    /** Whoever took part in the kill has the barriers it opens opened. */
    private static void killed(ServerPlayer player, Identifier mob) {
        barriers.all().values().stream().filter(b -> b.opensOnKill().filter(mob::equals).isPresent()).forEach(b -> open(player, b));
    }

    static void open(ServerPlayer player, Barrier barrier) {
        PlayerProfiles profiles = PlayerProfiles.of(player.level().getServer());
        if (profiles.get(player.getUUID()).unlocks().contains(barrier.unlock())) return;
        profiles.update(player.getUUID(), p -> p.withUnlock(barrier.unlock()));
        player.sendSystemMessage(Component.translatable("message.rpgmod.barrier.opened"));
    }

    static void close(ServerPlayer player, Barrier barrier) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withoutUnlock(barrier.unlock()));
    }

    /** The regions this player cannot go into. */
    public static Set<String> closedTo(ServerPlayer player) {
        Set<String> unlocks = PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).unlocks();
        Set<String> closed = new TreeSet<>();
        barriers.all().values().stream().filter(b -> !unlocks.contains(b.unlock())).forEach(b -> closed.addAll(b.regions()));
        return closed;
    }

    private static BarrierGeometry.Columns columns(RegionLayout layout, Set<String> closed) {
        return (x, z) -> {
            RegionHit hit = layout.at(x + 0.5, z + 0.5);
            return hit.inside() && closed.contains(hit.region());
        };
    }

    private static void tick(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        RegionLayout layout = RpgWorld.layout(server).orElse(null);
        if (layout == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive()) continue;
            State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
            if (player.level() != server.overworld()) {
                state.open = null;
                show(player, state, List.of());
                // Back in the overworld it is told again: the client's world is a new one by then.
                state.center = null;
                state.sent = List.of();
                continue;
            }
            // Come back to life: the same.
            if (state.player != player) {
                state.player = player;
                state.center = null;
                state.sent = List.of();
            }
            Set<String> closed = closedTo(player);
            BarrierGeometry.Columns columns = columns(layout, closed);
            // Creative and spectating players are not kept out; they still see where the wall is.
            if (player.gameMode.isSurvival()) keepOut(server, player, state, columns);
            boolean changed = !closed.equals(state.closed);
            if (changed || server.getTickCount() % WALL_EVERY_TICKS == 0) {
                wall(player, state, layout, columns, closed, changed);
                if (player.gameMode.isSurvival() && near(state.sent, player)) tell(server, player, state, closed);
            }
        }
    }

    private static void keepOut(MinecraftServer server, ServerPlayer player, State state, BarrierGeometry.Columns columns) {
        int x = player.getBlockX();
        int z = player.getBlockZ();
        if (columns.closed(x, z)) {
            putBack(server, player, state, columns);
            return;
        }
        // Somewhere to be put back to: firm, or afloat, and not right at the wall.
        if (!player.onGround() && !player.isInWater()) return;
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dz = -2; dz <= 2; dz += 2) if (columns.closed(x + dx, z + dz)) return;
        }
        state.open = player.position();
    }

    private static void putBack(MinecraftServer server, ServerPlayer player, State state, BarrierGeometry.Columns columns) {
        var level = server.overworld();
        Vec3 to = state.open;
        // Someone who was already inside when this began, or who came a long way, goes to the nearest open ground inwards.
        if (to == null || columns.closed((int) Math.floor(to.x), (int) Math.floor(to.z)) || to.distanceToSqr(player.position()) > 96 * 96) {
            Optional<int[]> column = BarrierGeometry.retreat(columns, player.getX(), player.getZ(), 6);
            if (column.isEmpty()) return;
            level.getChunk(column.get()[0] >> 4, column.get()[1] >> 4);
            BlockPos spot = RpgWorld.standingSpot(level, column.get()[0], column.get()[1], 4);
            to = Vec3.atBottomCenterOf(spot);
        }
        player.stopRiding();
        player.teleportTo(level, to.x, to.y, to.z, Set.<Relative>of(), player.getYRot(), player.getXRot(), true);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        tell(server, player, state, closedTo(player));
    }

    private static void wall(ServerPlayer player, State state, RegionLayout layout, BarrierGeometry.Columns columns, Set<String> closed, boolean changed) {
        int x = player.getBlockX();
        int z = player.getBlockZ();
        if (!changed && state.center != null && Math.max(Math.abs(x - state.center[0]), Math.abs(z - state.center[1])) < REDO) return;
        state.closed = closed;
        // The regions change only at borders, so far from every border there is no wall to work out.
        boolean far = closed.isEmpty() || layout.at(x + 0.5, z + 0.5).borderDistance() > RADIUS * 1.5 + REDO;
        // If it cannot be sent yet, it is worked out again the next time.
        state.center = show(player, state, far ? List.of() : BarrierGeometry.wall(columns, x, z, RADIUS)) ? new int[] {x, z} : null;
    }

    /** False if the client should know of this wall and cannot be told yet. */
    private static boolean show(ServerPlayer player, State state, List<BarrierGeometry.Wall> wall) {
        if (wall.equals(state.sent)) return true;
        if (!ServerPlayNetworking.canSend(player, BarrierWallPayload.TYPE)) return false;
        state.sent = wall;
        ServerPlayNetworking.send(player, new BarrierWallPayload(wall));
        return true;
    }

    private static boolean near(List<BarrierGeometry.Wall> wall, ServerPlayer player) {
        return wall.stream().anyMatch(w -> Math.abs(w.x() + 0.5 - player.getX()) < 3.5 && Math.abs(w.z() + 0.5 - player.getZ()) < 3.5);
    }

    /** Says why, but not every moment. */
    private static void tell(MinecraftServer server, ServerPlayer player, State state, Set<String> closed) {
        if (server.getTickCount() - state.told < TELL_EVERY_TICKS) return;
        state.told = server.getTickCount();
        Set<String> unlocks = PlayerProfiles.of(server).get(player.getUUID()).unlocks();
        barriers.all().values().stream().filter(b -> !unlocks.contains(b.unlock()) && b.regions().stream().anyMatch(closed::contains)).findFirst()
                .ifPresent(b -> player.sendOverlayMessage(Component.translatable(b.message())));
    }
}
