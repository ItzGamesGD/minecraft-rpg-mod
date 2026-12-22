package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.combat.e1.RunLog;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Experiment E1 played by {@link E1Bot}: both styles, three runs each, run {@code n} with seed {@code 1000 + n} for
 * both styles. The first run of each style is filmed (when the workflow records video) and gets screenshots of each
 * pattern's telegraph, the first groggy or counter, and the result. Each run prints one {@code RPG_E1_BOT_RUN} line
 * that {@code scripts/playloop/e1_summary.py} turns into the summary table. The bot measures the logged criteria; it
 * cannot judge whether the fight is fun or whether a person would want one more run.
 */
final class E1BotStep implements PlayLoopStep {
    static final List<String> STYLES = List.of("parry_groggy", "dodge_counter");
    static final int RUNS = 3;
    private static final long RUN_REAL_TIME_LIMIT_NANOS = 15L * 60 * 1_000_000_000L;

    @Override
    public String id() {
        return "e1";
    }

    @Override
    public String description() {
        return "E1 전투: 봇이 두 방식을 3판씩 같은 시드로 싸우고 판마다 기록을 남긴다 (재미는 판정 못 함)";
    }

    @Override
    public void run(PlayLoop loop) {
        // The elite is a wither skeleton: peaceful difficulty would remove it at once.
        loop.command("difficulty normal");
        loop.command("gamerule immediate_respawn true");
        E1Bot.ensureRegistered();
        for (String style : STYLES) {
            for (int run = 1; run <= RUNS; run++) {
                playOne(loop, style, run);
            }
        }
    }

    private static void playOne(PlayLoop loop, String style, int run) {
        respawnIfDead(loop);
        loop.command("kill @e[type=minecraft:item]");
        loop.command("kill @e[type=minecraft:experience_orb]");
        loop.teleportToPlatform(0.0F);
        boolean capture = run == 1;
        E1Video video = capture ? E1Video.start("e1-" + style + "-run1.mp4") : null;
        E1Bot bot = new E1Bot(style, run, 1000L + run, capture);
        loop.server().runOnServer(s -> E1Bot.activate(bot));
        long deadline = System.nanoTime() + RUN_REAL_TIME_LIMIT_NANOS;
        try {
            while (!bot.finished) {
                loop.client().waitTicks(1);
                String shot;
                while ((shot = bot.shots.poll()) != null) {
                    loop.shot(style + "-" + shot);
                }
                if (System.nanoTime() > deadline) {
                    loop.command("rpgmod e1 stop");
                    throw new AssertionError("E1 " + style + " run " + run + " took over 15 real minutes");
                }
            }
            loop.client().waitTicks(30);
            if (capture) {
                loop.shot(style + "-result");
            }
        } finally {
            if (video != null) {
                video.stop();
            }
        }
        if (bot.failure != null) {
            throw new AssertionError(bot.failure);
        }
        RunLog.Summary r = bot.result;
        if (r == null) {
            throw new AssertionError("E1 " + style + " run " + run + " ended without a summary");
        }
        System.out.println(marker(bot, r));
    }

    private static void respawnIfDead(PlayLoop loop) {
        boolean dead = loop.server().computeOnServer(s -> PlayLoop.player(s).isDeadOrDying());
        if (dead) {
            loop.client().runOnClient(c -> {
                if (c.player != null) {
                    c.player.respawn();
                }
            });
            loop.client().waitTicks(40);
        }
    }

    static String marker(E1Bot bot, RunLog.Summary r) {
        String hits = r.hitsByPattern().entrySet().stream().map(e -> e.getKey() + ":" + e.getValue())
                .collect(Collectors.joining(","));
        return String.format(Locale.ROOT,
                "RPG_E1_BOT_RUN style=%s run=%d seed=%d outcome=%s fight_s=%.1f longest_basic_only_s=%.1f hits=%s "
                        + "death_cause=%s basic=%d skills=%d dodges=%d parry_presses=%d parries=%d perfect_dodges=%d "
                        + "counters=%d groggies=%d damage_dealt=%.1f damage_taken=%.1f "
                        + "plan_on_time=%d plan_early=%d plan_none=%d",
                bot.style, bot.run, bot.seed, r.outcome(), r.fightSeconds(), r.longestBasicOnlySeconds(),
                hits.isEmpty() ? "-" : hits, r.deathCause().isEmpty() ? "-" : r.deathCause(), r.basicAttacks(),
                r.skillsUsed(), r.dodges(), r.parryPresses(), r.parries(), r.perfectDodges(), r.counters(),
                r.groggies(), r.damageDealt(), r.damageTaken(), bot.plannedOnTime, bot.plannedEarly, bot.plannedNone);
    }
}
