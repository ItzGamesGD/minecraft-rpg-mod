package dev.itzgamesgd.rpgmod.combat.e1;

import dev.itzgamesgd.rpgmod.core.AttackPowerSource;
import dev.itzgamesgd.rpgmod.core.CombatInput;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Holds the running E1 sessions and connects them to Fabric events and commands. */
public final class E1Runtime {
    private static final Logger LOGGER = LoggerFactory.getLogger("rpgmod/e1");
    private static final int ARENA_HEIGHT = 6;

    private final RpgServices services;
    private final Map<UUID, E1Session> sessions = new HashMap<>();
    private final Map<UUID, RunLog.Summary> lastResults = new HashMap<>();
    private MinecraftServer server;

    private static volatile E1Runtime current;

    private E1Runtime(RpgServices services) {
        this.services = services;
    }

    /** Registers E1's events and commands. Called once by the combat module. */
    public static E1Runtime install(RpgServices services) {
        E1Runtime runtime = new E1Runtime(services);
        current = runtime;
        ServerTickEvents.END_SERVER_TICK.register(runtime::tick);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            E1Session session = runtime.sessions.get(serverPlayer.getUUID());
            if (session == null || session.ended() || entity != session.elite().mob()) {
                return InteractionResult.PASS;
            }
            // E1 replaces vanilla melee on the elite: every press either becomes a combo hit or is ignored.
            session.basicAttack(serverPlayer, serverPlayer.level().getServer().getTickCount());
            return InteractionResult.FAIL;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, selection) -> E1Commands.register(dispatcher, runtime));
        return runtime;
    }

    /** The installed runtime, for automated play tests (decision 0009's play loop). */
    public static Optional<E1Runtime> current() {
        return Optional.ofNullable(current);
    }

    /** A read-only view of the player's running E1 session, if any. For automated play tests. */
    public Optional<E1Snapshot> snapshot(ServerPlayer player) {
        E1Session session = sessions.get(player.getUUID());
        if (session == null || session.ended()) {
            return Optional.empty();
        }
        return Optional.of(session.snapshot(player, player.level().getServer().getTickCount()));
    }

    /** The summary of the player's last finished run, if any. For automated play tests. */
    public Optional<RunLog.Summary> lastResult(ServerPlayer player) {
        return Optional.ofNullable(lastResults.get(player.getUUID()));
    }

    /**
     * The same basic attack a left click on the elite makes, for automated play tests that cannot aim the client.
     * The caller keeps to melee reach; returns false when the press was ignored.
     */
    public boolean basicAttack(ServerPlayer player) {
        E1Session session = sessions.get(player.getUUID());
        return session != null && !session.ended()
                && session.basicAttack(player, player.level().getServer().getTickCount());
    }

    double attackMultiplier(ServerPlayer player) {
        return services.find(AttackPowerSource.class).map(source -> source.attackMultiplier(player)).orElse(1.0);
    }

    private void tick(MinecraftServer tickingServer) {
        server = tickingServer;
        if (sessions.isEmpty()) {
            return;
        }
        int now = tickingServer.getTickCount();
        for (E1Session session : new ArrayList<>(sessions.values())) {
            session.tick(tickingServer.getPlayerList().getPlayer(session.playerId()), now);
        }
        sessions.values().removeIf(E1Session::ended);
    }

    void input(ServerPlayer player, CombatInput input, int forward, int strafe) {
        E1Session session = sessions.get(player.getUUID());
        if (session != null) {
            session.input(player, input, forward, strafe, player.level().getServer().getTickCount());
        }
    }

    /** Builds the arena around the player, spawns the elite and starts a run. Returns the start message. */
    String start(ServerPlayer player, String requestedStyle, Long seed) {
        MinecraftServer srv = player.level().getServer();
        int now = srv.getTickCount();
        stop(player);
        E1Config config = E1Data.load(srv.getResourceManager());
        List<String> problems = E1Data.checkIds(config);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("E1 data is invalid:\n  " + String.join("\n  ", problems));
        }
        String styleId = requestedStyle == null ? config.settings().defaultStyle() : requestedStyle;
        E1Config.Style style = config.style(styleId).orElseThrow(() -> new IllegalArgumentException(
                "no E1 style '" + styleId + "' (have " + String.join(", ", config.styles().keySet()) + ")"));

        ServerLevel level = (ServerLevel) player.level();
        int radius = config.settings().arenaRadius();
        BlockPos feet = player.blockPosition();
        int floorY = feet.getY() - 1;
        buildArena(level, feet.getX(), floorY, feet.getZ(), radius);
        Vec3 center = new Vec3(feet.getX() + 0.5, floorY + 1, feet.getZ() + 0.5);
        double gap = config.settings().startGap();
        player.teleportTo(level, center.x, center.y, center.z - gap, Set.<Relative>of(), 0.0f, 0.0f, true);
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        giveWeapon(player, config.settings().weaponItem());

        EliteActor elite = EliteActor.spawn(level, config.elite(), new Vec3(center.x, center.y, center.z + gap), 180.0f,
                center, radius);
        int run = logFiles(srv).nextRunNumber(styleId);
        String startedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        long brainSeed = seed != null ? seed : new java.util.Random().nextLong();
        sessions.put(player.getUUID(), new E1Session(this, player, config, styleId, run, startedAt, elite, brainSeed, now));
        LOGGER.info("E1 run started: player={} style={} run={} seed={}", player.getName().getString(), styleId, run,
                seed == null ? "random" : seed);
        return "[E1] " + style.name() + " " + run + "판째를 시작해요. " + (config.settings().countdownTicks() / 20) + "초 뒤 시작.";
    }

    /** Ends the player's run, if any, as aborted. */
    boolean stop(ServerPlayer player) {
        E1Session session = sessions.remove(player.getUUID());
        if (session == null) {
            return false;
        }
        session.end(player, player.level().getServer().getTickCount(), RunLog.Outcome.ABORTED, "");
        return true;
    }

    /** Called by a session when it ends: writes the log files and returns the chat report. */
    List<String> finish(E1Session session, RunLog log, E1Config config, String styleId, E1Config.Style style, int run,
            String startedAt) {
        E1LogFiles files = logFiles(server);
        RunLog.Summary summary = log.summarize();
        lastResults.put(session.playerId(), summary);
        String finishedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        String where;
        try {
            Path file = files.write(log, styleId, run, startedAt, finishedAt);
            where = "rpgmod/e1-logs/" + file.getFileName();
        } catch (IOException e) {
            LOGGER.error("Could not write the E1 log", e);
            where = "(기록 저장 실패: " + e.getMessage() + ")";
        }
        LOGGER.info("E1 run ended: style={} run={} outcome={} fight={}s longestBasicOnly={}s hits={}", styleId, run,
                summary.outcome(), RunLog.round(summary.fightSeconds()), RunLog.round(summary.longestBasicOnlySeconds()),
                summary.hitsByPattern());
        return E1Report.lines(summary, style.name(), run, config.elite(), files.firstRun(styleId), where);
    }

    private static E1LogFiles logFiles(MinecraftServer srv) {
        return new E1LogFiles(srv.getServerDirectory().resolve("rpgmod").resolve("e1-logs"));
    }

    /** A flat smooth-stone floor with air above it and a glowstone ring on the edge. */
    private static void buildArena(ServerLevel level, int cx, int floorY, int cz, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                double d = Math.hypot(x, z);
                if (d > radius + 0.5) {
                    continue;
                }
                BlockPos floor = new BlockPos(cx + x, floorY, cz + z);
                boolean edge = d > radius - 0.5;
                level.setBlockAndUpdate(floor, (edge ? Blocks.GLOWSTONE : Blocks.SMOOTH_STONE).defaultBlockState());
                for (int y = 1; y <= ARENA_HEIGHT; y++) {
                    level.setBlockAndUpdate(floor.above(y), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static void giveWeapon(ServerPlayer player, String itemId) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId));
        if (player.getMainHandItem().is(item) || player.getInventory().contains(new ItemStack(item))) {
            return;
        }
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(item));
        } else {
            player.getInventory().add(new ItemStack(item));
        }
    }
}
