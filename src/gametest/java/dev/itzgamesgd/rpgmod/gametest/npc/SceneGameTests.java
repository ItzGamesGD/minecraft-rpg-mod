package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Scenes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Decision 0057: someone of the story turns up, runs up, brings goblins and talks, on a real server. */
public final class SceneGameTests {
    private static final String CHASED = """
            {"person": "young_man", "move": {"type": "come", "far": 5}, "brings": {"mobs": ["rpgmod:mossear_goblin", "rpgmod:mossear_goblin"], "after": 5},
             "moving": ["help"], "there": ["hides"]}""";
    private static final List<UUID> KILLERS = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(MobKilled.class, killed -> KILLERS.add(killed.player().getUUID()));
    }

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
        return NpcModule.townsfolk().words(player).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse("nothing");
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
                    ctx.assertTrue(NpcModule.npcs().teller(player, "staged").filter(man.blockPosition()::equals).isPresent(), "the arrow points to him");
                    ctx.assertTrue(NpcModule.npcs().teller(player, "young_man_alarm").isEmpty(), "but only while he tells what the quest waits for");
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

    // ---- someone who goes along (decision 0085)

    private static final String ALONG = """
            {"person": "young_man", "move": {"type": "along", "hand": "minecraft:iron_sword", "carries": "violet_stone", "power": %s}, "there": ["joins"],
             "talks": [{"after": 0, "says": ["tells", {"text": "asks", "answers": [{"label": "yes", "says": "good", "effects": [{"type": "rpgmod:unlock", "unlock": "answered"}]},
                                                                                {"label": "no", "says": "a pity"}]}]}, {"after": 0, "says": ["never before"]}]}""";

    private static boolean touch(ServerPlayer player, Entity who) {
        return UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, who, null).consumesAction();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        scenes().unstage(player);
        ctx.getLevel().getServer().getPlayerList().remove(player);
    }

    /** He says what he has to say in passing, and whoever likes answers him. */
    @GameTest(maxTicks = 1200, skyAccess = true)
    public void someoneGoesAlongAndAsksThings(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        // Dark for a moment, so that he need not come from far away.
        Fades.show(player, 0, 40, 10);
        scenes().stage(player, JsonParser.parseString(ALONG.formatted(1)));
        List<String> heard = new ArrayList<>();
        ctx.onEachTick(() -> {
            String now = said(player);
            if (heard.isEmpty() || !heard.getLast().equals(now)) heard.add(now);
        });
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("joins"), "he says " + said(player)))
                .thenExecute(() -> {
                    Mannequin man = scenes().figure(player).orElseThrow();
                    ctx.assertTrue(ItemMarks.keepsake(man.getOffhandItem()).filter("violet_stone"::equals).isPresent(), "his other hand holds " + man.getOffhandItem());
                    // Away from him, as far as the floor goes.
                    Vec3 far = Stream.of(new BlockPos(0, 2, 0), new BlockPos(7, 2, 0), new BlockPos(0, 2, 7), new BlockPos(7, 2, 7)).map(ctx::absolutePos).map(Vec3::atBottomCenterOf)
                            .max(Comparator.comparingDouble(man::distanceToSqr)).orElseThrow();
                    player.snapTo(far.x, far.y, far.z);
                    ctx.assertTrue(man.distanceTo(player) > 5.5, "there is no room to go away from him");
                })
                .thenWaitUntil(() -> ctx.assertTrue(scenes().figure(player).orElseThrow().distanceTo(player) < 5, "he does not come along"))
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("asks"), "he says " + said(player)))
                .thenExecute(() -> {
                    ctx.assertTrue(heard.indexOf("tells") > heard.indexOf("joins"), "he told " + heard);
                    Mannequin man = scenes().figure(player).orElseThrow();
                    ctx.assertTrue(man.getCustomName().getString().contains("("), "above his head one sees that he waits for an answer, but it is " + man.getCustomName().getString());
                    ctx.assertTrue(touch(player, man), "nobody can talk with him");
                    NpcModule.npcs().answer(player, 0);
                    ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains("answered"), "the answer means nothing");
                    ctx.assertTrue(!heard.contains("never before"), "he talks on over his own question");
                })
                .thenExecuteAfter(2, () -> ctx.assertTrue(!scenes().figure(player).orElseThrow().getCustomName().getString().contains("("), "he still waits for it"))
                // Nobody tells the same thing twice, even to someone who has been away.
                .thenWaitUntil(() -> ctx.assertTrue(said(player).equals("never before"), "he says " + said(player)))
                .thenExecute(() -> {
                    heard.clear();
                    scenes().unstage(player);
                    Fades.show(player, 0, 40, 10);
                    scenes().stage(player, JsonParser.parseString(ALONG.formatted(1)));
                })
                .thenWaitUntil(() -> ctx.assertTrue(scenes().arrived(player), "he does not come back"))
                .thenIdle(200)
                .thenExecute(() -> {
                    ctx.assertTrue(!heard.contains("joins") && !heard.contains("tells") && !heard.contains("asks"), "he says it all again: " + heard);
                    leave(ctx, player);
                })
                .thenSucceed();
    }

    /** What he brings down counts for the player, and nobody goes after him who has not gone after them. */
    @GameTest(maxTicks = 900, skyAccess = true)
    public void someoneStandsByThePlayer(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        Fades.show(player, 0, 40, 10);
        scenes().stage(player, JsonParser.parseString(ALONG.formatted(20)));
        Goblin[] goblin = {null};
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(scenes().arrived(player), "he does not come"))
                .thenExecute(() -> {
                    goblin[0] = ctx.spawn(Goblins.type(Goblin.Kind.MOSSEAR), new BlockPos(6, 2, 6));
                    goblin[0].setNoAi(true);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    ctx.assertTrue(goblin[0].getHealth() == goblin[0].getMaxHealth(), "he picks a fight");
                    goblin[0].setTarget(player);
                })
                .thenWaitUntil(() -> ctx.assertTrue(!goblin[0].isAlive(), "he does not help"))
                .thenExecute(() -> {
                    ctx.assertTrue(KILLERS.contains(player.getUUID()), "the player has no part in it");
                    leave(ctx, player);
                })
                .thenSucceed();
    }

    /** Whoever falls beside him wakes up a little way back, with him. */
    @GameTest(maxTicks = 600, skyAccess = true)
    public void whoeverFallsIsCarriedAway(GameTestHelper ctx) {
        ServerPlayer[] player = {player(ctx)};
        Vec3 safe = player[0].position();
        // Far enough away, but only above what belongs to this test.
        BlockPos high = new BlockPos(2, 21, 2);
        ctx.setBlock(high.below(), Blocks.STONE);
        Fades.show(player[0], 0, 40, 10);
        scenes().stage(player[0], JsonParser.parseString(ALONG.formatted(1)));
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(scenes().arrived(player[0]), "he does not come"))
                .thenIdle(25)
                .thenExecute(() -> {
                    BlockPos at = ctx.absolutePos(high);
                    player[0].snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    player[0].kill(ctx.getLevel());
                    ServerPlayer again = ctx.getLevel().getServer().getPlayerList().respawn(player[0], false, Entity.RemovalReason.KILLED);
                    player[0] = again;
                    ctx.assertTrue(again.position().distanceTo(safe) < 1, "the player wakes up " + again.position().distanceTo(safe) + " blocks from where it was safe");
                    ctx.assertTrue(again.getHealth() == again.getMaxHealth(), "still hurt");
                })
                .thenWaitUntil(() -> ctx.assertTrue(said(player[0]).startsWith("say.rpgmod.young_man.fell"), "he says " + said(player[0])))
                .thenExecute(() -> {
                    ctx.assertTrue(scenes().figure(player[0]).orElseThrow().distanceTo(player[0]) < 8, "he is not beside the player");
                    leave(ctx, player[0]);
                })
                .thenSucceed();
    }
}
