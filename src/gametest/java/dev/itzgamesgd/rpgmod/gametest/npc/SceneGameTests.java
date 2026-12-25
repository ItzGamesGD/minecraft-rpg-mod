package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Scenes;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;

/** Decision 0057: someone of the story turns up, runs up, brings goblins and talks, on a real server. */
public final class SceneGameTests {
    private static final String CHASED = """
            {"person": "young_man", "move": {"type": "come", "far": 5}, "brings": {"mobs": ["rpgmod:mossear_goblin", "rpgmod:mossear_goblin"], "after": 5},
             "moving": ["help"], "there": ["hides"]}""";

    private static Scenes scenes() {
        return NpcModule.scenes();
    }

    /** Someone in the corner of a floor wide enough to be run up to. */
    private static ServerPlayer player(GameTestHelper ctx) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        // Unhurt, but still someone to go after.
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
        return player;
    }

    private static List<Goblin> goblins(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(24), goblin -> goblin.isAlive() && goblin.getTarget() == player);
    }

    private static String said(ServerPlayer player) {
        return NpcModule.townsfolk().words(player).map(words -> ((TranslatableContents) words.getText().getContents()).getKey()).orElse("nothing");
    }

    @GameTest(maxTicks = 600, skyAccess = true)
    public void someoneRunsUpWithGoblinsAfterThem(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        ServerPlayer other = SurvivalPlayer.join(ctx);
        scenes().stage(player, JsonParser.parseString(CHASED));
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(scenes().figure(player).isPresent(), "nobody turned up"))
                .thenExecute(() -> {
                    Mannequin man = scenes().figure(player).orElseThrow();
                    ctx.assertTrue(man.distanceTo(player) > 3.5, "he turned up in front of the player, " + man.distanceTo(player) + " away");
                    ctx.assertTrue(man.broadcastToPlayer(player) && !man.broadcastToPlayer(other), "only this player sees him");
                    ctx.assertTrue(!man.shouldBeSaved() && man.isInvulnerable(), "he is neither saved nor hurt");
                })
                .thenWaitUntil(() -> ctx.assertTrue(scenes().arrived(player), "he never arrived"))
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("hides"), "he says " + said(player)))
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player).size() == 2, "after the player are " + goblins(player).size()))
                .thenExecute(() -> {
                    ctx.assertTrue(scenes().figure(player).orElseThrow().distanceTo(player) < 14, "he stays with the player");
                    goblins(player).forEach(goblin -> goblin.discard());
                })
                // The story has not gone on, so they are sent once more.
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player).size() == 2, "nobody came again"))
                .thenExecute(() -> {
                    goblins(player).forEach(goblin -> goblin.discard());
                    Mannequin man = scenes().figure(player).orElseThrow();
                    scenes().unstage(player);
                    ctx.assertTrue(man.isRemoved() && scenes().figure(player).isEmpty(), "he goes with his scene");
                    for (ServerPlayer one : List.of(player, other)) ctx.getLevel().getServer().getPlayerList().remove(one);
                })
                .thenSucceed();
    }

    /** As when the player comes back into the game and they are at home already: there is nothing to say on the way. */
    @GameTest(maxTicks = 400, skyAccess = true)
    public void someoneMayHaveNothingToSayOnTheWay(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        scenes().stage(player, JsonParser.parseString(CHASED.replaceAll("\"brings.*},\n", "\n").replace("\"moving\": [\"help\"], ", "")));
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("hides"), "he says " + said(player)))
                .thenExecute(() -> {
                    scenes().unstage(player);
                    ctx.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** The next scene goes on with the same person from where he is, and someone who leaves the game takes him along. */
    @GameTest(maxTicks = 400, skyAccess = true)
    public void theSamePersonGoesOn(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        String next = CHASED.replace("\"help\"", "\"never\"").replace("\"hides\"", "\"again\"").replaceAll("\"brings.*},\n", "\n");
        scenes().stage(player, JsonParser.parseString(CHASED.replaceAll("\"brings.*},\n", "\n")));
        Mannequin[] first = {null};
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(scenes().arrived(player), "he never arrived"))
                .thenExecute(() -> {
                    first[0] = scenes().figure(player).orElseThrow();
                    scenes().stage(player, JsonParser.parseString(next));
                })
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("again"), "he says " + said(player)))
                .thenExecute(() -> {
                    ctx.assertTrue(scenes().figure(player).orElseThrow() == first[0] && scenes().arrived(player), "it is the same one, and he need not come again");
                    ctx.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenWaitUntil(() -> ctx.assertTrue(first[0].isRemoved(), "he is still there"))
                .thenExecute(() -> scenes().unstage(player))
                .thenSucceed();
    }
}
