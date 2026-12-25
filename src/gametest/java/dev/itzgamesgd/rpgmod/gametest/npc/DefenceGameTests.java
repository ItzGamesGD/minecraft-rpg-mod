package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.Defences;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;

/** Decision 0069: a night beside the people of a place, on a real server. */
public final class DefenceGameTests {
    private static final String ID = "forest_village";
    /** Two nights as the quest has them, on a small floor. */
    private static final String NIGHTS = """
            {"place": "none", "people": {
              "one": {"name": "one", "at": [2, 4], "yaw": 0, "skin": "city_guard", "hand": "minecraft:iron_spear", "shield": true, "says": ["idle"]},
              "two": {"name": "two", "at": [4, 2], "yaw": 0, "skin": "young_man", "hand": "minecraft:stone_sword", "follows": true}
            }, "speaker": "one", "wakes": {"at": [0, 0], "yaw": 0}, "nights": [
              {"name": "first", "begins": "begins", "won": "won", "waves": [
                {"says": "wave", "parties": [{"from": [5, 5], "to": [4, 4], "mobs": ["rpgmod:oliveear_goblin"]}]},
                {"says": "more", "parties": [{"from": [5, 5], "to": [4, 4], "mobs": ["rpgmod:mossear_goblin", "rpgmod:mossear_goblin"]}]}
              ]}
            ]}""";

    private static Defences defences() {
        return NpcModule.defences();
    }

    private static List<Goblin> goblins(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(16), goblin -> goblin.isAlive() && goblin.storms());
    }

    private static String said(ServerPlayer player) {
        return NpcModule.townsfolk().words(player).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse("nothing");
    }

    private static void phase(GameTestHelper ctx, ServerPlayer player, String phase) {
        String now = defences().phase(player).orElse("none");
        ctx.assertTrue(now.equals(phase), "waits for " + phase + ", it is " + now);
    }

    private static String quest(ServerPlayer player) {
        return QuestModule.quests().objective(player).map(Object::toString).orElse("");
    }

    @GameTest(maxTicks = 2400, skyAccess = true)
    public void theyFightTogetherAndWhoFallsBeginsAgain(GameTestHelper ctx) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        BlockPos middle = ctx.absolutePos(new BlockPos(1, 2, 1));
        ServerPlayer[] player = {come(ctx, middle), null};
        defences().camp(ID, JsonParser.parseString(NIGHTS), ctx.getLevel(), middle);
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(defences().people(ID).size() == 2, "its people are there before the first night"))
                .thenExecute(() -> {
                    ctx.assertTrue(defences().phase(player[0]).isEmpty(), "nothing begins before the chief has asked");
                    defences().people(ID).values().forEach(figure -> ctx.assertTrue(!figure.shouldBeSaved(), "nobody is saved"));
                    QuestSkips.to(player[0], "village_nights", 1);
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "BEGINS"))
                .thenExecute(() -> ctx.assertTrue(said(player[0]).equals("begins"), "their captain says it, not " + said(player[0])))
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    ctx.assertTrue(goblins(player[0]).size() == 1, "the first wave is one");
                    player[0].kill(ctx.getLevel());
                })
                .thenWaitUntil(() -> ctx.assertTrue(defences().phase(player[0]).isEmpty(), "with nobody left it is over"))
                .thenExecute(() -> {
                    ctx.assertTrue(goblins(player[0]).isEmpty(), "and they are gone");
                    player[0] = ctx.getLevel().getServer().getPlayerList().respawn(player[0], false, Entity.RemovalReason.KILLED);
                    ctx.assertTrue(player[0].blockPosition().closerThan(middle, 3), "who fell gets up in the middle, not at " + player[0].blockPosition());
                    ctx.assertTrue(quest(player[0]).contains("night_1.again"), "the quest asks to try again, says " + quest(player[0]));
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> player[0].getAbilities().invulnerable = true)
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[0]).stream().anyMatch(goblin -> goblin.getHealth() < goblin.getMaxHealth()), "nobody strikes the goblin"))
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[0]).stream().anyMatch(goblin -> goblin.getTarget() instanceof Mannequin), "nobody goes for the people"))
                .thenWaitUntil(() -> ctx.assertTrue(defences().people(ID).get("one").isUsingItem(), "nobody takes cover"))
                .thenExecuteAfter(200, () -> {
                    ctx.assertTrue(goblins(player[0]).size() == 1, "they leave the last blow to the player");
                    slay(ctx, player[0]);
                })
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[0]).size() == 2, "the second wave is two"))
                // Lost on the way, not killed: another one comes.
                .thenExecute(() -> goblins(player[0]).getFirst().discard())
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[0]).size() == 2, "another one comes for it"))
                // Someone else whose night it is comes along, and goes on when the first falls.
                .thenExecute(() -> {
                    player[1] = come(ctx, middle);
                    player[1].getAbilities().invulnerable = true;
                    QuestSkips.to(player[1], "village_nights", 1);
                })
                .thenWaitUntil(() -> phase(ctx, player[1], "FIGHT"))
                .thenExecute(() -> {
                    phase(ctx, player[0], "FIGHT");
                    // Without a client, whoever has got up again counts as still loading, and nothing hurts them.
                    player[0].setHealth(0);
                    player[0].die(ctx.getLevel().damageSources().genericKill());
                })
                .thenWaitUntil(() -> ctx.assertTrue(defences().phase(player[0]).isEmpty(), "who fell is out of it"))
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[1]).size() == 2, "the others still have them to fight, there are " + goblins(player[1]).size()))
                .thenExecute(() -> {
                    phase(ctx, player[1], "FIGHT");
                    slay(ctx, player[1]);
                })
                .thenWaitUntil(() -> phase(ctx, player[1], "WON"))
                .thenWaitUntil(() -> ctx.assertTrue(QuestModule.quests().current(player[1]).orElseThrow().index() == 2, "the quest goes on"))
                .thenExecute(() -> ctx.assertTrue(QuestModule.quests().current(player[0]).orElseThrow().index() == 1, "but not for who fell"))
                .thenExecute(() -> {
                    List<Mannequin> people = List.copyOf(defences().people(ID).values());
                    defences().breakUp(ID);
                    ctx.assertTrue(people.size() == 2 && people.stream().allMatch(Entity::isRemoved), "they go with it");
                    for (ServerPlayer one : player) ctx.getLevel().getServer().getPlayerList().remove(one);
                })
                .thenSucceed();
    }

    /** Someone in the middle of it who has yet to speak to the chief. */
    private static ServerPlayer come(GameTestHelper ctx, BlockPos middle) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        profiles.update(player.getUUID(), p -> p.withClass("swordsman"));
        player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        QuestSkips.to(player, "village_nights", 0);
        return player;
    }

    private static void slay(GameTestHelper ctx, ServerPlayer player) {
        for (LivingEntity goblin : goblins(player)) {
            goblin.damageCooldownTime = 0;
            goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        }
    }
}
