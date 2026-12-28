package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.TrailLookup;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Looks for where someone of the story turns up around a player, who is not to see them appear (decision 0057). */
final class Arrival {
    /** After looking this many times for a spot out of sight one in sight has to do. */
    private static final int PATIENCE = 4;
    /** Looking for a way takes its time, so only so many of them at once, and others the next time. */
    private static final int WAYS = 4;
    private static final double BESIDE = 3;
    /** Whoever is no farther from a road is on it. */
    private static final double NEAR = 24;

    private final TrailLookup trails;
    /** Which way along which road they come from, or 0 as long as they have not. */
    private int side;
    private String road = "";
    private int looked;

    Arrival(TrailLookup trails) {
        this.trails = trails;
    }

    /** The next search is a new one. */
    void again() {
        looked = 0;
    }

    /** On the road a little ahead of the player, who is that far along it, and not past its end. */
    Optional<Vec3> ahead(ServerPlayer player, String trail, int along, int end) {
        ServerLevel level = player.level();
        List<Vec3> ahead = new ArrayList<>();
        for (int at = Math.min(end, along + 10); at <= Math.min(end, along + 40); at += 5) {
            trails.column(level.getServer(), trail, at, 0).flatMap(column -> Ground.at(level, column, player.getY())).ifPresent(ahead::add);
        }
        return ahead.stream().filter(spot -> !Ground.sees(player, spot)).findFirst()
                .or(() -> ++looked < PATIENCE ? Optional.empty() : ahead.stream().findFirst());
    }

    /** Beside a player who sees nothing at the moment. */
    Optional<Vec3> next(ServerPlayer player) {
        for (int turn : new int[] {35, -35, 70, -70, 110, -110, 180}) {
            Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(BESIDE));
            Optional<Vec3> at = Ground.at(player.level(), BlockPos.containing(to), player.getY()).filter(spot -> Math.abs(spot.y - player.getY()) < 2);
            if (at.isPresent()) return at;
        }
        return Optional.empty();
    }

    /** Behind the player, where they do not look, with a way to them. */
    Optional<Vec3> behind(ServerPlayer player) {
        List<Vec3> spots = new ArrayList<>();
        for (int far = 13; far <= 19; far += 3) {
            for (int turn : new int[] {180, 155, -155, 130, -130, 105, -105}) {
                Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(far));
                Ground.at(player.level(), BlockPos.containing(to), player.getY()).filter(spot -> !Sights.notices(player, spot)).ifPresent(spots::add);
            }
        }
        looked++;
        return withAWay(player, spots);
    }

    /** Somewhere the player does not see, from where there is a way to them: along the road, or else in front of them. */
    Optional<Vec3> outOfSight(ServerPlayer player, int far, Optional<String> trail) {
        List<Vec3> spots = new ArrayList<>(alongTheRoad(player, far, trail));
        spots.addAll(around(player, far));
        return reachable(player, spots);
    }

    /** The same for those who come after them: always the side they themselves came from, as long as there is a road. */
    Optional<Vec3> fromThere(ServerPlayer player, int far, Optional<String> trail) {
        List<Vec3> spots = alongTheRoad(player, far, trail);
        return reachable(player, spots.isEmpty() ? around(player, far) : spots);
    }

    private List<Vec3> alongTheRoad(ServerPlayer player, int far, Optional<String> trail) {
        ServerLevel level = player.level();
        List<Vec3> spots = new ArrayList<>();
        trail.ifPresent(road -> trails.along(level.getServer(), road, player.getX(), player.getZ(), NEAR).ifPresent(along -> {
            this.road = road;
            if (side == 0) {
                Vec3 look = player.getForward();
                Vec3 on = trails.column(level.getServer(), road, along + 8, 0).map(Vec3::atBottomCenterOf).orElse(player.position()).subtract(player.position());
                side = on.x * look.x + on.z * look.z >= 0 ? 1 : -1;
            }
            for (int more = 0; more <= 16; more += 8) {
                for (int beside : new int[] {0, 5, -5, 9, -9}) {
                    int at = along + side * (far + more);
                    if (at >= 0) trails.column(level.getServer(), road, at, beside).flatMap(column -> Ground.at(level, column, player.getY())).ifPresent(spots::add);
                }
            }
        }));
        return spots;
    }

    /** Whether the player has gone past that spot of the road, on their way to the side from which they come. */
    boolean past(ServerPlayer player, Vec3 spot) {
        if (side == 0) return false;
        OptionalInt at = trails.along(player.level().getServer(), road, player.getX(), player.getZ(), NEAR);
        OptionalInt there = trails.along(player.level().getServer(), road, spot.x, spot.z, NEAR);
        return at.isPresent() && there.isPresent() && side * (there.getAsInt() - at.getAsInt()) <= 0;
    }

    private static List<Vec3> around(ServerPlayer player, int far) {
        List<Vec3> spots = new ArrayList<>();
        for (int more = 0; more <= 8; more += 8) {
            for (int turn : new int[] {0, 20, -20, 45, -45, 75, -75, 110, -110, 150, -150}) {
                Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(far + more));
                Ground.at(player.level(), BlockPos.containing(to), player.getY()).ifPresent(spots::add);
            }
        }
        return spots;
    }

    private Optional<Vec3> reachable(ServerPlayer player, List<Vec3> spots) {
        boolean anywhere = ++looked >= PATIENCE;
        return withAWay(player, anywhere ? spots : spots.stream().filter(spot -> !Ground.sees(player, spot)).toList());
    }

    private Optional<Vec3> withAWay(ServerPlayer player, List<Vec3> spots) {
        for (int i = 0; i < Math.min(WAYS, spots.size()); i++) {
            Vec3 spot = spots.get(((looked - 1) * WAYS + i) % spots.size());
            if (Ground.way(player.level(), spot, player.position()).whole()) return Optional.of(spot);
        }
        return Optional.empty();
    }
}
