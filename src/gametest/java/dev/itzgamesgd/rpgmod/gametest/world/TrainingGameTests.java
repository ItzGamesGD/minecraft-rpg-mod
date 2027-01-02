package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.training.Training;
import dev.itzgamesgd.rpgmod.zone.training.TrainingRun;
import dev.itzgamesgd.rpgmod.zone.training.TrainingView;
import dev.itzgamesgd.rpgmod.zone.training.Trainings;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Decision 0063: the shipped exercises on a real server, from the door to the record. */
public final class TrainingGameTests {
    private static final String TRIAL = "knight_trial";
    private static final String HOLD = "goblin_hold";
    private static final String DODGE = "knight_dodge";
    private static final String PARRY = "knight_parry";
    /** The name, and the count from three. */
    private static final int READY = 125;
    private static final List<UUID> KILLERS = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(MobKilled.class, e -> KILLERS.add(e.player().getUUID()));
    }

    private static Trainings trainings() {
        return ZoneModule.trainings();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    /** Someone whom the knight lets in. */
    private static ServerPlayer join(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        profiles.update(player.getUUID(), p -> p.withUnlock(MoveLessons.MOVES));
        for (int i = 0; i < 5; i++) goblin(ctx, player);
        return player;
    }

    /** One goblin more in the profile. */
    private static void goblin(GameTestHelper ctx, ServerPlayer player) {
        Mob mob = Goblins.type(Goblin.Kind.MOSSEAR).create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        RpgEvents.post(new MobKilled(player, mob));
    }

    private static TrainingRun begin(GameTestHelper ctx, ServerPlayer player, String id) {
        trainings().start(player, id).ifPresent(why -> {
            throw ctx.assertionException("not in: " + why.getString());
        });
        // What a client says once it is there. Until then nothing hurts the player.
        player.hasChangedDimension();
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return trainings().run(player).orElseThrow();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        trainings().leave(player);
        ctx.getLevel().getServer().getPlayerList().remove(player);
    }

    @GameTest
    public void everyRoomIsInTheMod(GameTestHelper ctx) {
        ctx.assertTrue(trainings().all().size() == 4, "there are four exercises, not " + trainings().all().size());
        for (Training training : trainings().all().values()) {
            var size = ctx.getLevel().getServer().getStructureTemplateManager().get(training.room())
                    .orElseThrow(() -> ctx.assertionException(training.room() + " is missing")).getSize();
            ctx.assertTrue(size.getX() / 2 >= training.reach() && size.getZ() / 2 >= training.reach(), training.room() + " is smaller than its reach");
        }
        ctx.succeed();
    }

    @GameTest
    public void aBeginnerIsToldWhatIsMissing(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        List<TrainingView.Entry> closed = trainings().view(player, "royal_knight").entries();
        List<String> order = closed.stream().map(TrainingView.Entry::id).toList();
        ctx.assertTrue(order.equals(List.of(DODGE, PARRY, TRIAL, HOLD)), "the lessons come first, then the trial: " + order);
        ctx.assertTrue(closed.stream().allMatch(entry -> entry.closed().isPresent()), "all are closed");
        ctx.assertTrue(trainings().start(player, TRIAL).isPresent() && trainings().start(player, DODGE).isPresent() && player.level() == ctx.getLevel(), "and nobody gets in");
        for (int i = 0; i < 5; i++) goblin(ctx, player);
        List<TrainingView.Entry> open = trainings().view(player, "royal_knight").entries();
        ctx.assertTrue(open.get(2).closed().isPresent() && open.get(3).closed().isEmpty(), "five goblins open the hold, but not the trial without the moves");
        // Decision 0111: the first lesson waits for the skill on the straw man, the second for the first.
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withUnlock(Skills.ON_DUMMY));
        open = trainings().view(player, "royal_knight").entries();
        ctx.assertTrue(open.get(0).closed().isEmpty() && open.get(1).closed().isPresent(), "the dodging lesson is open, not the parrying one");
        leave(ctx, player);
        ctx.succeed();
    }

    /** Presses just before each blow of the knight. */
    @GameTest(maxTicks = 1500)
    public void tenAnswersPassTheTrialAndPayOnce(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Vec3 from = player.position();
        TrainingRun run = begin(ctx, player, TRIAL);
        ServerLevel inside = player.level();
        int gold = profile(player).money("gold");
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0]) return;
            if (!run.over() && run.running()) {
                var knight = (Boss) run.mobs().getFirst();
                player.setOnGround(true);
                if (knight.attackTicks() >= 0 && knight.action().strikes().contains(knight.attackTicks() + 2)) {
                    // Players here do not move by themselves, so the red one is stepped out of by hand.
                    CombatMoves.current().press(player, new MovePress(!knight.action().animation().equals("smash"), 0, 0));
                }
                ctx.assertTrue(run.hits() < 3, "too many got through: " + run.hits() + ", answered " + run.count());
                return;
            }
            if (run.over()) {
                over[0] = true;
                ctx.assertTrue(run.count() == 10, "ten answers end it, not " + run.count());
                ctx.assertTrue(profile(player).money("gold") == gold + 300, "it pays 300 gold");
                ctx.assertTrue(profile(player).unlocks().contains("knight_trial"), "and is remembered");
                ctx.assertTrue(Trainings.record(player).best(TRIAL) == 10, "with the record");
                ctx.assertTrue(trainings().view(player, "royal_knight").entries().stream().filter(e -> e.id().equals(TRIAL)).findFirst().orElseThrow().mark().isEmpty(), "and there is nothing more to get");
                ctx.runAfterDelay(110, () -> {
                    ctx.assertTrue(player.level() == ctx.getLevel() && player.position().distanceTo(from) < 1, "then one is back where one was");
                    ctx.assertTrue(run.mobs().isEmpty(), "and the knight is gone");
                    begin(ctx, player, TRIAL);
                    ctx.assertTrue(player.level() == inside, "one may do it again");
                    leave(ctx, player);
                    ctx.succeed();
                });
            }
        });
    }

    /** Decision 0111: the knight teaches one move at a time, and its key opens as the lesson begins. */
    @GameTest(maxTicks = 1500)
    public void theKnightTeachesDodgeThenParry(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        profiles.update(player.getUUID(), p -> p.withUnlock(Skills.ON_DUMMY));
        TrainingRun[] run = {begin(ctx, player, DODGE)};
        ctx.assertTrue(trainings().run(player).isPresent(), "the first lesson lets them in");
        boolean[] parrying = {false};
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0]) return;
            TrainingRun now = run[0];
            if (now.running()) {
                ctx.assertTrue(MoveLessons.knows(profile(player), parrying[0] ? MoveLessons.PARRY : MoveLessons.DODGE), "the key is open while it is taught");
                var knight = (Boss) now.mobs().getFirst();
                player.setOnGround(true);
                if (knight.attackTicks() >= 0 && knight.action().strikes().contains(knight.attackTicks() + 2)) {
                    // In the second lesson the red one is still stepped out of, which does not count.
                    boolean parry = parrying[0] && !knight.action().animation().equals("smash");
                    CombatMoves.current().press(player, new MovePress(parry, 0, 0));
                }
                ctx.assertTrue(now.hits() < 5, "too many got through: " + now.hits() + ", answered " + now.count());
                return;
            }
            if (!now.over()) return;
            ctx.assertTrue(now.count() == 3, "three answers end a lesson, not " + now.count());
            if (!parrying[0]) {
                ctx.assertTrue(profile(player).unlocks().contains("lesson_dodge"), "the dodging lesson is remembered");
                ctx.assertTrue(!MoveLessons.knows(profile(player), MoveLessons.PARRY) && !profile(player).unlocks().contains(MoveLessons.MOVES), "and parrying is not taught yet");
                parrying[0] = true;
                over[0] = true;
                ctx.runAfterDelay(110, () -> {
                    run[0] = begin(ctx, player, PARRY);
                    over[0] = false;
                });
                return;
            }
            over[0] = true;
            ctx.assertTrue(profile(player).unlocks().contains("lesson_parry") && profile(player).unlocks().contains(MoveLessons.MOVES), "both are open after the second");
            ctx.runAfterDelay(110, () -> {
                leave(ctx, player);
                ctx.succeed();
            });
        });
    }

    /** The room of the last one is taken out of the world a moment after, and once took the next knight with it. */
    @GameTest(maxTicks = 9000)
    public void theKnightIsThereHoweverSoonOneComesBack(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        TrainingRun[] run = {null};
        int[] rounds = {0};
        int[] pause = {0};
        int[] there = {0};
        int[] waited = {0};
        ctx.onEachTick(() -> {
            if (rounds[0] < 0 || pause[0]-- > 0) return;
            if (run[0] == null) {
                run[0] = begin(ctx, player, TRIAL);
                there[0] = 0;
                waited[0] = 0;
                return;
            }
            String after = " after a pause of " + rounds[0] % 45 + " ticks";
            if (run[0].mobs().isEmpty()) {
                // He comes once the room is there, and that is soon.
                ctx.assertTrue(there[0] == 0 && ++waited[0] < 100, "no knight came" + after);
                return;
            }
            ctx.assertTrue(run[0].mobs().getFirst().isAlive(), "the knight is gone" + after + ": " + run[0].mobs().getFirst().getRemovalReason());
            if (++there[0] < 30) return;
            trainings().leave(player);
            run[0] = null;
            pause[0] = ++rounds[0] % 45;
            if (rounds[0] < 90) return;
            rounds[0] = -1;
            leave(ctx, player);
            ctx.succeed();
        });
    }

    @GameTest(maxTicks = 700)
    public void threeHitsEndTheTrialWithoutAReward(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        TrainingRun run = begin(ctx, player, TRIAL);
        int gold = profile(player).money("gold");
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0] || !run.over()) return;
            over[0] = true;
            ctx.assertTrue(run.hits() == 3 && run.count() == 0, "it ends at the third, not after " + run.hits());
            ctx.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "nobody is hurt by it");
            ctx.assertTrue(profile(player).money("gold") == gold && !profile(player).unlocks().contains("knight_trial"), "and it pays nothing");
            leave(ctx, player);
            ctx.succeed();
        });
    }

    @GameTest(maxTicks = 900)
    public void theHoldCountsWhoFallsAndPaysOnlyForMarks(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        TrainingRun run = begin(ctx, player, HOLD);
        ServerLevel inside = player.level();
        int gold = profile(player).money("gold");
        long kills = KILLERS.stream().filter(player.getUUID()::equals).count();
        boolean[] over = {false};
        ctx.runAfterDelay(READY - 15, () -> ctx.assertTrue(run.mobs().isEmpty(), "nobody comes before the count is over"));
        ctx.onEachTick(() -> {
            if (over[0] || !run.running()) return;
            // The test server only moves what is in the player's own chunk, so they stand where they came out.
            run.mobs().stream().filter(Mob::isAlive).forEach(mob -> {
                ctx.assertTrue(mob.entityTags().contains(KillCredits.PRACTICE), "they are there to practise on");
                mob.hurtServer(inside, inside.damageSources().playerAttack(player), 1000);
            });
            player.setHealth(20);
            if (run.count() < 17) return;
            over[0] = true;
            player.setHealth(1);
            player.hurtServer(inside, inside.damageSources().generic(), 1000);
            ctx.assertTrue(player.isAlive() && run.over(), "whoever would die only loses");
            ctx.assertTrue(player.getHealth() == player.getMaxHealth(), "and is on their feet again");
            ctx.assertTrue(KILLERS.stream().filter(player.getUUID()::equals).count() == kills, "none of them counts as hunted");
            ctx.assertTrue(profile(player).money("gold") == gold + 200, "but the first mark is paid, " + (profile(player).money("gold") - gold));
            ctx.assertTrue(Trainings.record(player).best(HOLD) == run.count(), "and the record kept");
            ctx.runAfterDelay(110, () -> {
                ctx.assertTrue(player.level() == ctx.getLevel(), "then one is out");
                leave(ctx, player);
                ctx.succeed();
            });
        });
    }

    @GameTest(maxTicks = 200)
    public void whoeverLeavesTheGameInsideComesBackOutside(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Vec3 from = player.position();
        TrainingRun run = begin(ctx, player, HOLD);
        ServerPlayer other = join(ctx);
        TrainingRun beside = begin(ctx, other, HOLD);
        ctx.assertTrue(run != beside && player.position().distanceTo(other.position()) > 100, "everyone has a room of their own");
        ctx.runAfterDelay(5, () -> ctx.getLevel().getServer().getPlayerList().remove(player));
        ctx.runAfterDelay(8, () -> {
            ctx.assertTrue(trainings().run(player).isEmpty(), "the room is given up");
            ServerPlayer again = SurvivalPlayer.join(ctx, player.getGameProfile());
            ctx.assertTrue(again.level() == ctx.getLevel() && again.position().distanceTo(from) < 1.5, "and they are back outside, at " + again.position());
            ctx.assertTrue(trainings().run(other).orElseThrow() == beside, "which does not disturb the other one");
            leave(ctx, again);
            leave(ctx, other);
            ctx.succeed();
        });
    }
}
