package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.event.DungeonCleared;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeon;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonGate;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Decision 0055: the shipped dungeon from the gate to the reward, on a real server. */
public final class DungeonGameTests {
    private static final String ID = "goblin_undercroft";
    private static final List<UUID> CLEARED = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(DungeonCleared.class, e -> CLEARED.add(e.player().getUUID()));
    }

    private static Dungeons dungeons() {
        return ZoneModule.dungeons();
    }

    private static ServerPlayer join(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        return player;
    }

    private static void leave(GameTestHelper ctx, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            dungeons().leave(player);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static DungeonRun run(ServerPlayer player) {
        return dungeons().run(player).orElseThrow();
    }

    /**
     * The tests here run side by side and share the one dungeon, and whoever comes along joins the group that waits there
     * first. So a test that is about coming along does that in a tick in which no other test has a group waiting.
     */
    private static void nobodyWaits(GameTestHelper ctx, ServerPlayer player) {
        List<String> waiting = dungeons().view(player, ID).waiting();
        ctx.assertTrue(waiting.isEmpty(), "somebody still waits at the gate, " + waiting);
    }

    /** Puts the player into the middle of a room. Players here do not fall or walk, and nobody hurts them. */
    private static void stand(ServerPlayer player, int room) {
        DungeonRun run = dungeons().run(player).orElseThrow();
        BlockPos at = run.middle(room);
        player.getAbilities().invulnerable = true;
        player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    @GameTest
    public void everyRoomIsInTheMod(GameTestHelper ctx) {
        var templates = ctx.getLevel().getServer().getStructureTemplateManager();
        ctx.assertTrue(!dungeons().all().isEmpty(), "there is a dungeon");
        for (Dungeon dungeon : dungeons().all().values()) {
            for (Dungeon.Room room : dungeon.rooms()) {
                var size = templates.get(room.template()).orElseThrow(() -> ctx.assertionException(room.template() + " is missing")).getSize();
                // A hallway is longer than it is wide.
                ctx.assertTrue(Math.max(size.getX(), size.getZ()) / 2 >= room.reach(), room.template() + " is smaller than its reach");
            }
        }
        ctx.succeed();
    }

    @GameTest(maxTicks = 400)
    public void roomByRoomToTheReward(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        ServerPlayer friend = join(ctx);
        ServerPlayer late = join(ctx);
        ServerLevel level = ctx.getLevel().getServer().getLevel(Dungeons.DIMENSION);
        ctx.startSequence()
                .thenWaitUntil(() -> nobodyWaits(ctx, friend))
                .thenExecute(() -> {
                    Dungeons.Outcome first = dungeons().enter(player, ID, false);
                    ctx.assertTrue(first == Dungeons.Outcome.DONE, "someone goes in, but " + first);
                    ctx.assertTrue(player.level() == level, "and is in the dungeon");
                    ctx.assertTrue(dungeons().view(friend, ID).waiting().equals(List.of(player.getGameProfile().name())), "the gate says who waits");
                    ctx.assertTrue(dungeons().enter(friend, ID, true) == Dungeons.Outcome.DONE, "a friend comes along");
                    ctx.assertTrue(run(friend) == run(player), "into the same rooms");
                })
                .thenExecuteAfter(10, () -> {
                    DungeonRun run = run(player);
                    ctx.assertTrue(run.room() == 1 && run.mobs().isEmpty() && run.open(), "nothing happens in the way in");
                    ctx.assertTrue(level.getBlockState(run.middle(1).offset(0, 1, -12)).is(Blocks.IRON_BARS), "the hall is barred at the far end");
                    ctx.assertTrue(level.getBlockState(run.middle(0).offset(0, 1, -9)).isAir(), "and open at the near one");
                    ctx.assertTrue(level.getBlockState(run.middle(2).below()).isSolid(), "the last room is there");
                    stand(player, 1);
                })
                .thenExecuteAfter(5, () -> ctx.assertTrue(run(player).mobs().size() == 3, "the first wave has 3, not " + run(player).mobs().size()))
                .thenWaitUntil(() -> nobodyWaits(ctx, late))
                .thenExecute(() -> {
                    ctx.assertTrue(dungeons().enter(late, ID, true) == Dungeons.Outcome.BEGUN, "nobody comes along once it has begun");
                    run(player).slay(level);
                })
                .thenExecuteAfter(5, () -> {
                    DungeonRun run = run(player);
                    ctx.assertTrue(run.mobs().size() == 4 && run.room() == 1, "the second wave has 4, not " + run.mobs().size());
                    ctx.assertTrue(level.getBlockState(run.middle(1).offset(0, 1, -12)).is(Blocks.IRON_BARS), "the door is still barred");
                    run.slay(level);
                })
                .thenExecuteAfter(5, () -> {
                    DungeonRun run = run(player);
                    ctx.assertTrue(run.room() == 2 && level.getBlockState(run.middle(1).offset(0, 1, -12)).isAir(), "the door opens");
                    dungeons().leave(friend);
                    ctx.assertTrue(friend.level() != level && dungeons().run(friend).isEmpty(), "one may leave");
                    stand(player, 2);
                })
                .thenExecuteAfter(5, () -> run(player).slay(level))
                .thenExecuteAfter(5, () -> run(player).slay(level))
                .thenExecuteAfter(5, () -> {
                    ctx.assertTrue(run(player).won(), "that was the last of them");
                    ctx.assertTrue(Dungeons.record(player).times(ID) == 1 && Dungeons.record(friend).times(ID) == 0, "it counts for who was there");
                    ctx.assertTrue(CLEARED.stream().filter(player.getUUID()::equals).count() == 1 && !CLEARED.contains(friend.getUUID()), "and is told once");
                    ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money("gold") >= 550, "with the first reward and the usual one");
                    dungeons().leave(player);
                    ctx.assertTrue(player.level() == ctx.getLevel().getServer().overworld(), "and out again");
                    leave(ctx, player, friend, late);
                })
                .thenSucceed();
    }

    @GameTest(maxTicks = 200)
    public void whoFallsIsOut(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        dungeons().enter(player, ID, false);
        DungeonRun run = dungeons().run(player).orElseThrow();
        ServerLevel level = player.level();
        ctx.startSequence()
                .thenExecuteAfter(10, () -> stand(player, 1))
                .thenExecuteAfter(5, () -> {
                    List<? extends Entity> mobs = run.mobs();
                    ctx.assertTrue(mobs.size() == 3, "there is a fight");
                    player.getAbilities().invulnerable = false;
                    player.kill(level);
                    ServerPlayer again = ctx.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
                    ctx.assertTrue(again.level() == ctx.getLevel().getServer().overworld() && dungeons().run(again).isEmpty(), "they get up outside");
                    ctx.runAfterDelay(5, () -> {
                        ctx.assertTrue(mobs.stream().allMatch(Entity::isRemoved), "and with nobody left it is over");
                        leave(ctx, again);
                        ctx.succeed();
                    });
                });
    }

    /** Into the last dungeon, which is open to whoever has taken the mine back. */
    private static DungeonRun ruin(ServerPlayer player) {
        if (dungeons().enter(player, "old_ruin", false) != Dungeons.Outcome.LOCKED) throw new IllegalStateException("the ruin is open before the mine is taken back");
        QuestSkips.over(player);
        Dungeons.Outcome outcome = dungeons().enter(player, "old_ruin", false);
        if (outcome != Dungeons.Outcome.DONE) throw new IllegalStateException("nobody gets into the ruin: " + outcome);
        return run(player);
    }

    /** Whoever has come from another world is safe until their client says that it is there. */
    private static void vulnerable(ServerPlayer player) {
        player.hasChangedDimension();
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.getAbilities().invulnerable = false;
        player.setHealth(player.getMaxHealth());
    }

    /** Through the first rooms, until that one is reached. */
    private static void to(GameTestHelper ctx, ServerPlayer player, DungeonRun run, int room) {
        if (run.room() == room && run.device().isPresent()) return;
        if (run.room() < room) {
            stand(player, Math.max(1, run.room()));
            run.slay(player.level());
        }
        throw ctx.assertionException("it is in room " + run.room());
    }

    /** Decision 0094: in the order in which they light up the stones let one through to the fight; in any other they hurt. */
    @GameTest(maxTicks = 400)
    public void theStonesAreWokenInTheirOrder(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        DungeonRun run = ruin(player);
        ServerLevel level = player.level();
        java.util.function.BiConsumer<Integer, Boolean> lit = (which, is) -> {
            BlockPos stone = run.device().orElseThrow().order().get(which).above();
            ctx.assertTrue(level.getBlockState(stone).is(Blocks.SEA_LANTERN) == is, "stone " + which + (is ? " is dark" : " is lit"));
        };
        ctx.startSequence()
                .thenExecuteAfter(10, () -> stand(player, 1))
                .thenWaitUntil(() -> to(ctx, player, run, 2))
                .thenExecute(() -> {
                    stand(player, 2);
                    ctx.assertTrue(run.device().orElseThrow().order().size() == 4 && run.mobs().isEmpty(), "four stones, and nobody yet");
                })
                // One after the other they show it.
                .thenWaitUntil(() -> lit.accept(0, true))
                .thenWaitUntil(() -> lit.accept(1, true))
                .thenExecute(() -> {
                    lit.accept(0, false);
                    ctx.assertTrue(level.getBlockState(run.middle(2).offset(0, 1, -12)).is(Blocks.IRON_BARS), "the door is barred");
                    List<BlockPos> order = run.device().orElseThrow().order();
                    ctx.assertTrue(dungeons().touched(player, order.get(0).above()), "the first is the right one");
                    lit.accept(0, true);
                    lit.accept(1, false);
                    // Now a wrong one, by somebody who then stays where they are.
                    BlockPos wrong = order.get(2);
                    player.teleportTo(wrong.getX() + 0.5, wrong.getY(), wrong.getZ() + 1.5);
                    vulnerable(player);
                    ctx.assertTrue(dungeons().touched(player, wrong.above()), "it is one of them");
                    lit.accept(0, false);
                })
                .thenExecuteAfter(15, () -> ctx.assertTrue(player.getHealth() == player.getMaxHealth(), "there is time to leave, health " + player.getHealth()))
                .thenExecuteAfter(15, () -> {
                    ctx.assertTrue(player.getHealth() < player.getMaxHealth() && player.getHealth() >= player.getMaxHealth() - 10, "stone shoots up around the wrong one, health " + player.getHealth());
                    player.getAbilities().invulnerable = true;
                    List<BlockPos> order = run.device().orElseThrow().order();
                    order.forEach(stone -> dungeons().touched(player, stone.above()));
                    ctx.assertTrue(run.device().isEmpty(), "in the right order they are awake");
                })
                .thenExecuteAfter(5, () -> {
                    ctx.assertTrue(run.mobs().size() == 3 && run.room() == 2, "and the fight begins, with " + run.mobs().size());
                    leave(ctx, player);
                })
                .thenSucceed();
    }

    /** Decision 0094: the floor hurts whoever does not heed the red, never two stretches side by side at once, and is quiet once the stone is woken. */
    @GameTest(maxTicks = 500)
    public void theFloorIsStillOnceTheStoneAtItsEndIsWoken(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        DungeonRun run = ruin(player);
        ServerLevel level = player.level();
        double[] lost = {0};
        ctx.startSequence()
                .thenExecuteAfter(10, () -> stand(player, 1))
                .thenWaitUntil(() -> to(ctx, player, run, 3))
                .thenExecute(() -> {
                    BlockPos at = run.middle(3);
                    player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 11.5);
                    vulnerable(player);
                })
                .thenWaitUntil(() -> {
                    lost[0] = player.getMaxHealth() - player.getHealth();
                    ctx.assertTrue(lost[0] > 0, "nothing shoots up");
                })
                .thenExecute(() -> {
                    player.getAbilities().invulnerable = true;
                    ctx.assertTrue(lost[0] <= 9.01, "once at a time, not for " + lost[0]);
                    ctx.assertTrue(run.room() == 3 && level.getBlockState(run.middle(3).offset(0, 1, -19)).is(Blocks.IRON_BARS), "the door is barred");
                    BlockPos stone = run.device().orElseThrow().order().getFirst();
                    ctx.assertTrue(dungeons().touched(player, stone.above(2)), "it is the one");
                })
                .thenExecuteAfter(5, () -> {
                    ctx.assertTrue(run.room() == 4 && level.getBlockState(run.middle(3).offset(0, 1, -19)).isAir(), "the door opens");
                    vulnerable(player);
                })
                .thenExecuteAfter(80, () -> {
                    ctx.assertTrue(player.getHealth() == player.getMaxHealth(), "and the floor is still");
                    leave(ctx, player);
                })
                .thenSucceed();
    }

    /** Decision 0094: the one in the last room is freed, not slain, and with that the ruin is won. */
    @GameTest(maxTicks = 500)
    public void theRuinIsWonOnceTheElfIsFree(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        DungeonRun run = ruin(player);
        Requests requests = QuestModule.quests().requests();
        ctx.assertTrue(requests.offers(player).contains("old_ruin") && requests.take(player, "old_ruin"), "the board sends them there: " + requests.offers(player));
        Boss[] elf = {null};
        long had = PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money("sapphire");
        ctx.startSequence()
                .thenExecuteAfter(10, () -> stand(player, 1))
                .thenWaitUntil(() -> to(ctx, player, run, 3))
                .thenExecute(() -> stand(player, 3))
                .thenExecuteAfter(5, () -> run.slay(player.level()))
                .thenExecuteAfter(5, () -> stand(player, 4))
                .thenWaitUntil(() -> ctx.assertTrue(run.mobs().size() == 1 && run.mobs().getFirst() instanceof Boss, "it is there, " + run.mobs()))
                .thenExecute(() -> {
                    elf[0] = (Boss) run.mobs().getFirst();
                    run.slay(player.level());
                })
                .thenExecuteAfter(40, () -> {
                    ctx.assertTrue(run.won(), "it is won");
                    ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money("sapphire") >= had + 14, "with what is there for the first time and each time");
                    ctx.assertTrue(!elf[0].isRemoved() && elf[0].action().animation().equals(Action.SAVED), "and the elf kneels there");
                    // Decision 0095: from then on it is one of the many, and as each of them not twice in a row.
                    ctx.assertTrue(requests.report(player), "the guild pays for it");
                    ctx.assertTrue(!requests.offers(player).contains("old_ruin"), "it makes room for others");
                    String other = requests.offers(player).stream().filter(id -> id.startsWith("orc_") || id.equals("ruin_keepers")).findFirst().orElseThrow();
                    ctx.assertTrue(requests.take(player, other), "one of which is taken");
                    command(ctx.getLevel().getServer(), "rpgmod request finish " + player.getScoreboardName());
                    ctx.assertTrue(requests.report(player), "and that is done too");
                    int came = 0;
                    for (int i = 0; i < 60; i++) {
                        command(ctx.getLevel().getServer(), "rpgmod request new " + player.getScoreboardName());
                        if (requests.offers(player).contains("old_ruin")) came++;
                    }
                    ctx.assertTrue(came > 0 && came < 60, "it comes up again now and then, " + came + " of 60 times");
                    leave(ctx, player);
                })
                .thenSucceed();
    }

    /** Every spot of every device has the room's own floor under it and room above it. */
    @GameTest(maxTicks = 100)
    public void theDevicesOfTheRuinStandOnItsFloor(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        DungeonRun run = ruin(player);
        ServerLevel level = player.level();
        Dungeon ruin = dungeons().all().get(RpgIds.id("old_ruin"));
        ctx.runAfterDelay(20, () -> {
            for (int i = 0; i < ruin.rooms().size(); i++) {
                Dungeon.Room room = ruin.rooms().get(i);
                BlockPos middle = run.middle(i);
                List<BlockPos> spots = new java.util.ArrayList<>();
                room.device().ifPresent(device -> device.stands().forEach(spot -> spots.add(middle.offset(spot.x(), 0, spot.z()))));
                for (BlockPos spot : spots) {
                    ctx.assertTrue(level.getBlockState(spot.below()).isSolid() && level.getBlockState(spot.above(3)).isAir(), room.template() + " has no place at " + spot.subtract(middle));
                    boolean reached = false;
                    for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) reached |= level.getBlockState(spot.relative(side)).isAir() && level.getBlockState(spot.relative(side).above()).isAir();
                    ctx.assertTrue(reached, "nobody gets at " + spot.subtract(middle) + " of " + room.template());
                }
            }
            leave(ctx, player);
            ctx.succeed();
        });
    }

    @GameTest
    public void aGateIsCompleteAndThereIsOnlyOne(GameTestHelper ctx) {
        BlockPos at = ctx.absolutePos(new BlockPos(3, 2, 3));
        for (int i = 0; i < 2; i++) DungeonGate.ensure(ctx.getLevel(), "test", "dungeon.rpgmod.leave", at, 90);
        List<Entity> parts = ctx.getLevel().getEntitiesOfClass(Entity.class, new AABB(at).inflate(2, 6, 2), e -> DungeonGate.idOf(e).filter("test"::equals).isPresent());
        ctx.assertTrue(parts.size() == DungeonGate.PARTS, "not " + parts.size() + " parts");
        parts.forEach(Entity::discard);
        ctx.succeed();
    }

    private static void clear(DungeonRun run, ServerPlayer player, GameTestHelper ctx, Runnable then) {
        ServerLevel level = player.level();
        int[] ticks = {0};
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0] || ++ticks[0] % 5 != 0) return;
            if (!run.won()) {
                if (ticks[0] >= 10) stand(player, run.room());
                run.slay(level);
                return;
            }
            over[0] = true;
            then.run();
        });
    }

    /** Decision 0070: the last room holds the one nobody can beat, and falling to it is what the quest waits for. Others who fall there are not in the story. */
    @GameTest(maxTicks = 200)
    public void theStoryIsLostInTheLastRoom(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        ServerPlayer friend = join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withClass("swordsman"));
        QuestSkips.to(player, "undercroft", 1);
        ServerLevel level = ctx.getLevel().getServer().getLevel(Dungeons.DIMENSION);
        ctx.startSequence()
                .thenWaitUntil(() -> nobodyWaits(ctx, friend))
                .thenExecute(() -> {
                    dungeons().enter(player, ID, false);
                    dungeons().enter(friend, ID, true);
                    ctx.assertTrue(run(friend) == run(player), "they go in together");
                })
                .thenExecuteAfter(10, () -> stand(player, 1))
                .thenExecuteAfter(5, () -> run(player).slay(level))
                .thenExecuteAfter(5, () -> run(player).slay(level))
                .thenExecuteAfter(5, () -> {
                    stand(player, 2);
                    stand(friend, 2);
                })
                .thenExecuteAfter(5, () -> {
                    DungeonRun run = run(player);
                    ctx.assertTrue(run.mobs().size() == 1 && run.mobs().getFirst() instanceof Goblin goblin && goblin.kind() == Goblin.Kind.STONECLAD, "there is one, " + run.mobs());
                    fall(ctx, friend);
                    ctx.assertTrue(QuestModule.quests().current(player).orElseThrow().index() == 1, "it is not over for the other");
                    ServerPlayer again = fall(ctx, player);
                    ctx.assertTrue(again.level() == ctx.getLevel().getServer().overworld() && dungeons().run(again).isEmpty(), "they get up outside");
                    ctx.assertTrue(QuestModule.quests().current(again).orElseThrow().index() == 2, "and the quest goes on");
                    leave(ctx, again);
                })
                .thenSucceed();
    }

    /** Decision 0072: whoever comes back for it finds it there, may fall to it as often as they like, and has paid it back once it is down. */
    @GameTest(maxTicks = 300)
    public void whoComesBackForTheStoneFindsIt(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withClass("swordsman"));
        QuestSkips.to(player, "undercroft_again", 1);
        ServerPlayer[] now = {player};
        dungeons().enter(player, ID, false);
        int[] ticks = {0};
        // Through the other rooms, and then only into the last one.
        ctx.onEachTick(() -> {
            DungeonRun run = dungeons().run(now[0]).orElse(null);
            if (run == null || run.won() || ++ticks[0] % 5 != 0 || run.room() == 0 || run.room() == 2 && !run.mobs().isEmpty()) return;
            stand(now[0], run.room());
            if (run.room() == 1) run.slay(now[0].level());
        });
        Runnable itIsThere = () -> {
            DungeonRun run = dungeons().run(now[0]).orElseThrow();
            ctx.assertTrue(run.room() == 2 && run.mobs().size() == 1 && run.mobs().getFirst() instanceof Goblin goblin && goblin.kind() == Goblin.Kind.STONECLAD,
                    "it is there again, room " + run.room() + " has " + run.mobs());
        };
        ctx.startSequence()
                .thenWaitUntil(itIsThere)
                .thenExecute(() -> {
                    now[0] = fall(ctx, now[0]);
                    ctx.assertTrue(QuestModule.quests().current(now[0]).orElseThrow().index() == 1, "falling changes nothing");
                    dungeons().enter(now[0], ID, false);
                })
                .thenWaitUntil(itIsThere)
                .thenExecute(() -> dungeons().run(now[0]).orElseThrow().slay(now[0].level()))
                .thenExecuteAfter(5, () -> {
                    ctx.assertTrue(dungeons().run(now[0]).orElseThrow().won(), "that was the last of them");
                    ctx.assertTrue(QuestModule.quests().current(now[0]).orElseThrow().index() == 2, "and it is paid back");
                    leave(ctx, now[0]);
                })
                .thenSucceed();
    }

    /** Dies and gets up again. */
    private static ServerPlayer fall(GameTestHelper ctx, ServerPlayer player) {
        player.getAbilities().invulnerable = false;
        player.kill(player.level());
        ServerPlayer again = ctx.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        // As the game does when the client asks to get up; without it the connection moves the one who fell.
        again.connection.player = again;
        return again;
    }

    /** Decision 0064: the guild's request hears of it, and once the story is over the usual ones are in the last room. */
    @GameTest(maxTicks = 300)
    public void clearingItCountsForTheRequest(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        String name = player.getScoreboardName();
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withClass("swordsman"));
        QuestSkips.to(player, "village_nights", 0);
        while (!QuestModule.quests().requests().offers(player).contains("undercroft")) command(server, "rpgmod request new " + name);
        ctx.assertTrue(QuestModule.quests().requests().take(player, "undercroft"), "it is taken");
        dungeons().enter(player, ID, false);
        clear(dungeons().run(player).orElseThrow(), player, ctx, () -> {
            ctx.assertTrue(QuestModule.quests().requests().ready(player), "the request is done");
            leave(ctx, player);
            ctx.succeed();
        });
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
