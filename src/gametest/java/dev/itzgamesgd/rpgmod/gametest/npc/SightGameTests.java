package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Sights;
import dev.itzgamesgd.rpgmod.npc.Solid;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Decision 0081: what the story does to the world, on a real server. */
public final class SightGameTests {
    private static final BlockPos MIDDLE = new BlockPos(4, 1, 2);
    private static final String WHEN = "{\"type\": \"rpgmod:unlocked\", \"unlock\": \"test_sight\"}";
    private static final String STANDS = """
            {"place": "none", "ground": [0, 0], "when": %s,
             "things": [{"prop": "barricade", "at": [0, 0]}],
             "people": {"one": {"name": "npc.rpgmod.merchant", "at": [0, 1], "yaw": 0, "skin": "merchant", "says": ["hello"]},
                        "silent": {"at": [2, 1], "yaw": 0, "skin": "merchant"}}}""".formatted(WHEN);
    private static final String MEETS = """
            {"place": "none", "ground": [0, 0], "people": {"one": {"at": [0, 0], "yaw": 180, "skin": "merchant",
              "does": [{"wait": 2000}], "meets": {"within": 3.5, "does": [{"go": [2, 0], "speed": 0.2}, {"gone": true}]}}}}""";
    /** Someone who gets up and is gone in a swirl of leaves, and who is somewhere else after that. */
    private static final String VANISHES = """
            {"place": "none", "ground": [0, 0], "when": %s, "people": {
              "one": {"at": [0, 0], "yaw": 0, "up": 0.5, "sits": true, "skin": "merchant",
                      "meets": {"within": 3.5, "does": [{"pose": "stands"}, {"wait": 6}, {"go": [2, 0], "speed": 0.2}, {"wait": 6}, {"gone": "leaves"}]}},
              "again": {"at": [-2, 0], "yaw": 0, "skin": "merchant", "after": "one"}}}""".formatted(WHEN);
    private static final String FINDS = """
            {"place": "none", "ground": [0, 0], "things": [{"prop": "barricade", "at": [0, 0], "find": {"text": "found", "when": %s}}]}""".formatted(WHEN);
    private static final String CALLS = """
            {"place": "none", "ground": [0, 0], "people": {"one": {"name": "npc.rpgmod.merchant", "at": [0, 0], "yaw": 0, "skin": "merchant", "calls": %s, "says": ["hello"]}}}""".formatted(WHEN);

    private static Sights sights() {
        return NpcModule.sights();
    }

    /** Someone who stands that far south of the middle and looks north, on a floor of their own. */
    private static ServerPlayer player(GameTestHelper ctx, double away) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) ctx.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        player.getAbilities().invulnerable = true;
        at(ctx, player, away, 180);
        return player;
    }

    private static void at(GameTestHelper ctx, ServerPlayer player, double away, float yaw) {
        BlockPos middle = ctx.absolutePos(MIDDLE);
        player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5 + away, yaw, 0);
        player.setYHeadRot(yaw);
    }

    private static void story(GameTestHelper ctx, ServerPlayer player, boolean on) {
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        if (on) profiles.update(player.getUUID(), profile -> profile.withUnlock("test_sight"));
        else profiles.reset(player.getUUID());
    }

    private static List<Solid> walls(GameTestHelper ctx, ServerPlayer player) {
        return ctx.getLevel().getEntitiesOfClass(Solid.class, player.getBoundingBox().inflate(16), wall -> wall.canBeCollidedWith(player));
    }

    private static void there(GameTestHelper ctx, ServerPlayer player, boolean there, String why) {
        ctx.assertTrue(sights().figures(player).size() == (there ? 2 : 0) && walls(ctx, player).size() == (there ? 3 : 0), why);
    }

    private static void end(GameTestHelper ctx, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            sights().breakUp(player);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        }
        ctx.succeed();
    }

    /** Nothing pops up or is gone before one's eyes; behind the back or in the dark it does. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void nothingChangesWhileItIsLookedAt(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 5);
        sights().camp(player, "test/stands", JsonParser.parseString(STANDS), ctx.absolutePos(MIDDLE));
        ctx.startSequence()
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, false, "the story is not there yet");
                    story(ctx, player, true);
                })
                .thenExecuteAfter(25, () -> {
                    there(ctx, player, false, "nothing comes while they look");
                    at(ctx, player, 5, 0);
                })
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, true, "it comes behind their back");
                    at(ctx, player, 5, 180);
                    story(ctx, player, false);
                })
                .thenExecuteAfter(25, () -> {
                    there(ctx, player, true, "nothing goes while they look");
                    Fades.show(player, 2, 20, 2);
                })
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, false, "in the dark it does");
                    end(ctx, player);
                });
    }

    /** Whoever comes from afar, or by a waypoint, finds everything as it is. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void whoeverArrivesFindsItThere(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 200);
        ServerPlayer other = player(ctx, 3);
        story(ctx, player, true);
        sights().camp(player, "test/stands", JsonParser.parseString(STANDS), ctx.absolutePos(MIDDLE));
        ctx.startSequence()
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, false, "nobody is near");
                    at(ctx, player, 3, 180);
                })
                .thenExecuteAfter(2, () -> {
                    ctx.assertTrue(sights().figures(player).size() == 2, "it is there at once");
                    ctx.assertTrue(walls(ctx, player).size() == 3, "and stands in the way");
                    ctx.assertTrue(walls(ctx, other).isEmpty(), "but not in the way of someone else");
                    Mannequin one = sights().figures(player).getFirst();
                    ctx.assertTrue(one.broadcastToPlayer(player) && !one.broadcastToPlayer(other), "who does not even see it");
                })
                .thenExecute(() -> {
                    ctx.assertTrue(sights().figures(player).stream().filter(one -> sights().touched(player, one)).count() == 1, "one of the two has something to say");
                    ctx.assertTrue(NpcModule.townsfolk().words(player).filter(words -> ((TranslatableContents) words.getContents()).getKey().equals("hello")).isPresent(), "and says it");
                    ctx.assertTrue(sights().figures(player).stream().noneMatch(one -> sights().touched(other, one)), "to no one else");
                    at(ctx, player, 200, 180);
                })
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, false, "nothing stays behind");
                    end(ctx, player, other);
                });
    }

    /** What someone does once the player comes near, and that they do not come back afterwards. */
    @GameTest(maxTicks = 300, skyAccess = true)
    public void theyMeetWhoeverComesNear(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 6);
        sights().camp(player, "test/meets", JsonParser.parseString(MEETS), ctx.absolutePos(MIDDLE));
        double x = ctx.absolutePos(MIDDLE).getX() + 0.5;
        ctx.startSequence()
                .thenExecuteAfter(30, () -> {
                    ctx.assertTrue(sights().figures(player).size() == 1, "someone stands there");
                    ctx.assertTrue(Math.abs(sights().figures(player).getFirst().getX() - x) < 0.1, "and waits");
                    at(ctx, player, 3, 180);
                })
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).stream().anyMatch(one -> one.getX() > x + 0.5), "then they walk"))
                .thenExecuteAfter(20, () -> at(ctx, player, 3, 0))
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).isEmpty(), "and are gone once nobody looks"))
                .thenExecuteAfter(30, () -> {
                    ctx.assertTrue(sights().figures(player).isEmpty(), "for good");
                    end(ctx, player);
                });
    }

    /** Decision 0085. Whoever goes in a swirl of leaves is gone before one's eyes, and nobody is in two places at once. */
    @GameTest(maxTicks = 300, skyAccess = true)
    public void someoneGetsUpAndVanishesAndIsSomewhereElseLater(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 6);
        story(ctx, player, true);
        sights().camp(player, "test/vanishes", JsonParser.parseString(VANISHES), ctx.absolutePos(MIDDLE));
        double x = ctx.absolutePos(MIDDLE).getX() + 0.5;
        double floor = ctx.absolutePos(MIDDLE).getY();
        ctx.startSequence()
                .thenExecuteAfter(20, () -> {
                    ctx.assertTrue(sights().figures(player).size() == 1, "there is one of them, not two");
                    ctx.assertTrue(sights().figures(player).getFirst().isPassenger(), "who sits");
                    at(ctx, player, 3, 180);
                })
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).stream().anyMatch(one -> !one.isPassenger() && one.getX() > x + 0.5 && Math.abs(one.getY() - floor) < 0.1),
                        "then they get up and walk on the ground"))
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).isEmpty(), "and are gone while the player looks"))
                .thenExecuteAfter(20, () -> {
                    ctx.assertTrue(sights().figures(player).isEmpty(), "nobody comes back while they look");
                    at(ctx, player, 3, 0);
                })
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).size() == 1 && Math.abs(sights().figures(player).getFirst().getX() - x + 2) < 0.1, "later they are where they are after that"))
                .thenExecute(() -> story(ctx, player, false))
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).isEmpty(), "until the story goes on"))
                .thenExecute(() -> {
                    at(ctx, player, 6, 0);
                    story(ctx, player, true);
                })
                .thenWaitUntil(() -> ctx.assertTrue(sights().figures(player).size() == 1 && sights().figures(player).getFirst().isPassenger(), "if it begins again, so do they"))
                .thenExecute(() -> end(ctx, player));
    }

    /** What is to be found is always there. Only its name, and that a hand meets it, come and go. */
    @GameTest(maxTicks = 100, skyAccess = true)
    public void whatIsToBeFoundHasANameOnlyThen(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 3);
        sights().camp(player, "test/finds", JsonParser.parseString(FINDS), ctx.absolutePos(MIDDLE));
        ctx.startSequence()
                .thenExecuteAfter(15, () -> {
                    ctx.assertTrue(walls(ctx, player).size() == 3 && hands(ctx, player).isEmpty(), "it stands there without a name");
                    story(ctx, player, true);
                })
                .thenExecuteAfter(12, () -> {
                    ctx.assertTrue(hands(ctx, player).size() == 1, "it gets one before their eyes");
                    ctx.assertTrue(sights().touched(player, hands(ctx, player).getFirst()), "and can be looked into");
                    story(ctx, player, false);
                })
                .thenExecuteAfter(12, () -> {
                    ctx.assertTrue(walls(ctx, player).size() == 3 && hands(ctx, player).isEmpty(), "until that is over");
                    end(ctx, player);
                });
    }

    private static List<Interaction> hands(GameTestHelper ctx, ServerPlayer player) {
        return ctx.getLevel().getEntitiesOfClass(Interaction.class, player.getBoundingBox().inflate(8), one -> one.broadcastToPlayer(player));
    }

    /** Whoever has something to ask waves at the one who comes by, but does not go on and on. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void whoeverHasSomethingToAskWavesOnce(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 4);
        sights().camp(player, "test/calls", JsonParser.parseString(CALLS), ctx.absolutePos(MIDDLE));
        int[] waved = {0};
        ctx.onEachTick(() -> {
            if (sights().figures(player).stream().anyMatch(Mannequin::isSwinging)) waved[0]++;
        });
        ctx.startSequence()
                .thenExecuteAfter(30, () -> {
                    ctx.assertTrue(sights().figures(player).size() == 1 && waved[0] == 0, "nobody waves for nothing");
                    story(ctx, player, true);
                })
                .thenExecuteAfter(50, () -> {
                    ctx.assertTrue(waved[0] > 5, "they wave");
                    waved[0] = 0;
                })
                .thenExecuteAfter(60, () -> {
                    ctx.assertTrue(waved[0] == 0, "and leave it at that");
                    end(ctx, player);
                });
    }

    @GameTest(skyAccess = true)
    public void nobodyWalksThroughIt(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 3);
        story(ctx, player, true);
        at(ctx, player, 3, 0);
        sights().camp(player, "test/stands", JsonParser.parseString(STANDS), ctx.absolutePos(MIDDLE));
        ctx.startSequence()
                .thenExecuteAfter(15, () -> {
                    there(ctx, player, true, "a barricade");
                    Vec3 before = player.position();
                    player.move(MoverType.SELF, new Vec3(0, 0, -6));
                    ctx.assertTrue(before.z - player.getZ() < 3, "nobody walks through it, moved " + (before.z - player.getZ()));
                    end(ctx, player);
                });
    }
}
