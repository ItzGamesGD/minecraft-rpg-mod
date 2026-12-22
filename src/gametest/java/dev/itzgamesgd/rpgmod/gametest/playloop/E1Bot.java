package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.combat.e1.E1Runtime;
import dev.itzgamesgd.rpgmod.combat.e1.E1Snapshot;
import dev.itzgamesgd.rpgmod.combat.e1.RunLog;
import dev.itzgamesgd.rpgmod.core.CombatInput;
import java.util.HashSet;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

/**
 * A scripted player for one E1 run, ticked on the server after the E1 session. It reads the run through
 * {@link E1Runtime#snapshot} and acts only through what a player has: the {@code /rpgmod input} command the keys send,
 * and the same basic attack a left click makes, kept to melee reach.
 *
 * <p>Its rule is simple and fixed, so every run plays the same way for the same seed: walk up to the elite and face
 * it; on each telegraph decide (seeded) to defend on time, too early or not at all; parry or dodge on time just
 * before the hit lands; use the counter window, the skills when they are ready and the heavy strike when the elite is
 * open; otherwise basic attack. It does not learn between runs and cannot say whether the fight was fun.
 */
final class E1Bot {
    /** Six minutes of fight: past the agreed five-minute ceiling, so a stuck run still ends and shows as too long. */
    static final int MAX_FIGHT_TICKS = 6 * 60 * 20;
    static final double ON_TIME = 0.70;
    static final double EARLY = 0.12;

    private static final double REACH = 3.0;
    private static final double STOP_AT = 2.2;
    private static final double WALK_PER_TICK = 0.22;
    private static final int BASIC_EVERY = 7;

    private enum Plan { ON_TIME, EARLY, NONE }

    private static boolean registered;
    private static volatile E1Bot active;

    final String style;
    final int run;
    final long seed;
    final boolean capture;
    final ConcurrentLinkedQueue<String> shots = new ConcurrentLinkedQueue<>();
    volatile boolean finished;
    volatile String failure;
    volatile RunLog.Summary result;
    int plannedOnTime;
    int plannedEarly;
    int plannedNone;

    private final Random random;
    private final Set<String> shotsTaken = new HashSet<>();
    private boolean commandSent;
    private boolean sawSession;
    private int waitedForStart;
    private String lastPhase = "";
    private Plan plan = Plan.NONE;
    private boolean defended;
    private int dodgeStrafe = 1;
    private int lastBasicTick = -100;
    private boolean stopSent;

    E1Bot(String style, int run, long seed, boolean capture) {
        this.style = style;
        this.run = run;
        this.seed = seed;
        this.capture = capture;
        this.random = new Random(seed * 31 + style.hashCode());
    }

    /** Hooks the bot into the server tick once. Fabric runs E1's own tick first, since the mod registered it first. */
    static synchronized void ensureRegistered() {
        if (!registered) {
            ServerTickEvents.END_SERVER_TICK.register(server -> {
                E1Bot bot = active;
                if (bot != null) {
                    bot.tick(server);
                }
            });
            registered = true;
        }
    }

    static void activate(E1Bot bot) {
        active = bot;
    }

    private void finish() {
        finished = true;
        if (active == this) {
            active = null;
        }
    }

    private void tick(MinecraftServer server) {
        if (finished || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = PlayLoop.player(server);
        E1Runtime runtime = E1Runtime.current().orElse(null);
        if (runtime == null) {
            failure = "E1 is not installed";
            finish();
            return;
        }
        if (!commandSent) {
            commandSent = true;
            command(server, player, "rpgmod e1 start " + style + " " + seed);
            return;
        }
        Optional<E1Snapshot> found = runtime.snapshot(player);
        if (found.isEmpty()) {
            if (sawSession) {
                result = runtime.lastResult(player).orElse(null);
                finish();
            } else if (++waitedForStart > 40) {
                failure = "/rpgmod e1 start " + style + " did not start a run";
                finish();
            }
            return;
        }
        sawSession = true;
        E1Snapshot s = found.get();
        if (!s.fighting()) {
            face(player, s, 0);
            request("countdown");
            return;
        }
        if (s.fightTicks() > MAX_FIGHT_TICKS) {
            if (!stopSent) {
                stopSent = true;
                command(server, player, "rpgmod e1 stop");
            }
            return;
        }
        if (player.isDeadOrDying()) {
            return;
        }
        int now = server.getTickCount();
        boolean newAttack = s.phase().equals("TELEGRAPH") && !lastPhase.equals("TELEGRAPH");
        lastPhase = s.phase();
        if (newAttack) {
            double roll = random.nextDouble();
            plan = roll < ON_TIME ? Plan.ON_TIME : roll < ON_TIME + EARLY ? Plan.EARLY : Plan.NONE;
            switch (plan) {
                case ON_TIME -> plannedOnTime++;
                case EARLY -> plannedEarly++;
                case NONE -> plannedNone++;
            }
            defended = false;
            dodgeStrafe = random.nextBoolean() ? 1 : -1;
        }
        if (s.phase().equals("TELEGRAPH") && s.phaseTicksLeft() == 7) {
            request("telegraph-" + s.pattern());
        }
        if (s.phase().equals("GROGGY")) {
            request("groggy");
        }
        if (s.counterOpen()) {
            request("counter");
        }

        if (!defended && plan != Plan.NONE && defendNow(s)) {
            defended = true;
            boolean parry = style.equals("parry_groggy");
            if (parry ? s.parryReady() : s.dodgeReady()) {
                input(server, player, parry ? CombatInput.PARRY : CombatInput.DODGE, 0, parry ? 0 : dodgeStrafe);
            }
            return;
        }
        if (s.gliding()) {
            return;
        }
        double d = s.distance();
        face(player, s, s.phase().equals("ACTIVE") || d <= STOP_AT + 0.2 ? 0 : Math.min(WALK_PER_TICK, d - STOP_AT));
        if (s.skillPending()) {
            return;
        }
        boolean open = s.phase().equals("GROGGY") || s.phase().equals("STUNNED")
                || (s.phase().equals("RECOVERY") && s.phaseTicksLeft() >= 10);
        if (s.counterOpen() && d <= REACH + 0.2) {
            runtime.basicAttack(player);
        } else if (s.skillReady(2) && open && d <= 3.3) {
            input(server, player, CombatInput.SKILL_3, 0, 0);
        } else if (s.skillReady(1) && d <= REACH) {
            input(server, player, CombatInput.SKILL_2, 0, 0);
        } else if (s.skillReady(0) && d > REACH && d <= 4.8 && !s.phase().equals("ACTIVE")) {
            input(server, player, CombatInput.SKILL_1, 0, 0);
        } else if (d <= REACH && now - lastBasicTick >= BASIC_EVERY) {
            lastBasicTick = now;
            runtime.basicAttack(player);
        }
    }

    /**
     * When to press for this telegraph. Thrust and slam land on the first active tick: a parry (5-tick window) goes
     * two ticks before it, a dodge (4-tick perfect window) one tick before. The charge lands when it reaches the
     * player, about 1.7 blocks out, closing 0.75 blocks a tick. Too early means three ticks early, or from twice as far
     * for the charge.
     */
    private boolean defendNow(E1Snapshot s) {
        boolean parry = style.equals("parry_groggy");
        boolean early = plan == Plan.EARLY;
        if (s.pattern().equals("charge")) {
            if (!s.phase().equals("ACTIVE")) {
                return false;
            }
            double at = parry ? 3.6 : 2.45;
            return s.distance() <= (early ? at * 2 : at);
        }
        if (!s.phase().equals("TELEGRAPH")) {
            return false;
        }
        int at = parry ? 1 : 0;
        return s.phaseTicksLeft() == (early ? at + 3 : at);
    }

    /** Turns the player toward the elite and walks {@code step} blocks toward it, by a small teleport. */
    private static void face(ServerPlayer player, E1Snapshot s, double step) {
        Vec3 p = player.position();
        double dx = s.eliteX() - p.x;
        double dz = s.eliteZ() - p.z;
        double d = Math.max(1.0e-6, Math.hypot(dx, dz));
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        if (step <= 0 && Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - player.getYRot())) < 2.0f) {
            return;
        }
        double x = p.x + dx / d * Math.max(0, step);
        double z = p.z + dz / d * Math.max(0, step);
        player.teleportTo((ServerLevel) player.level(), x, p.y, z, Set.<Relative>of(), yaw, 12.0f, true);
    }

    private void request(String what) {
        if (capture && shotsTaken.add(what)) {
            shots.add(what);
        }
    }

    private static void input(MinecraftServer server, ServerPlayer player, CombatInput input, int forward, int strafe) {
        command(server, player, input.command(forward, strafe));
    }

    private static void command(MinecraftServer server, ServerPlayer player, String command) {
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }
}
