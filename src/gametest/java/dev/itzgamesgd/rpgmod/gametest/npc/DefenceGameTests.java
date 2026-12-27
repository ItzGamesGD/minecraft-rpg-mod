package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.sound.Music;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.Defences;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;

/** Decision 0070: a night beside the people of a place, on a real server. */
public final class DefenceGameTests {
    private static final String ID = "forest_village";
    /** Two nights as the quest has them, on a small floor. */
    private static final String NIGHTS = """
            {"place": "none", "people": {
              "one": {"name": "one", "at": [2, 4], "yaw": 0, "skin": "city_guard", "hand": "minecraft:iron_spear", "shield": true, "says": ["idle"]},
              "two": {"name": "two", "at": [4, 2], "yaw": 0, "skin": "young_man", "hand": "minecraft:stone_sword", "follows": true}
            }, "speaker": "one", "wakes": {"at": [0, 0], "yaw": 0}, "music": "rpgmod:music.boss", "nights": [
              {"name": "first", "begins": "begins", "won": "won", "waves": [
                {"says": "wave", "parties": [{"from": [5, 5], "to": [4, 4], "mobs": ["rpgmod:oliveear_goblin"]}]},
                {"says": "more", "parties": [{"from": [5, 5], "to": [4, 4], "mobs": ["rpgmod:mossear_goblin", "rpgmod:mossear_goblin"]}]}
              ]}
            ]}""";

    private static final Optional<Music> FIGHT = Optional.of(Music.round(RpgIds.id("music.boss")));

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

    /** Decision 0083: music while they fight, silence for the rest of the night, and afterwards whatever is heard there else. */
    private static void music(GameTestHelper ctx, ServerPlayer player, Optional<Music> music) {
        ctx.assertTrue(Soundtrack.heard(player).equals(music), "should hear " + music + ", hears " + Soundtrack.heard(player));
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
                .thenExecute(() -> {
                    ctx.assertTrue(said(player[0]).equals("begins"), "their captain says it, not " + said(player[0]));
                    music(ctx, player[0], Optional.of(Music.SILENCE));
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    ctx.assertTrue(goblins(player[0]).size() == 1, "the first wave is one");
                    player[0].kill(ctx.getLevel());
                })
                .thenWaitUntil(() -> ctx.assertTrue(defences().phase(player[0]).isEmpty(), "with nobody left it is over"))
                .thenExecute(() -> {
                    ctx.assertTrue(goblins(player[0]).isEmpty(), "and they are gone");
                    music(ctx, player[0], Optional.empty());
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
                .thenWaitUntil(() -> phase(ctx, player[0], "WAITS"))
                .thenExecute(() -> music(ctx, player[0], FIGHT))
                .thenWaitUntil(() -> ctx.assertTrue(goblins(player[0]).size() == 2, "the second wave is two"))
                .thenExecute(() -> music(ctx, player[0], FIGHT))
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
                .thenExecuteAfter(1, () -> music(ctx, player[1], Optional.of(Music.SILENCE)))
                .thenWaitUntil(() -> ctx.assertTrue(QuestModule.quests().current(player[1]).orElseThrow().index() == 2, "the quest goes on"))
                .thenExecute(() -> ctx.assertTrue(QuestModule.quests().current(player[0]).orElseThrow().index() == 1, "but not for who fell"))
                // Their story goes on without another night.
                .thenExecute(() -> {
                    for (ServerPlayer one : player) {
                        music(ctx, one, Optional.empty());
                        QuestSkips.to(one, "merchant_road", 0);
                        one.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5, -45, 0);
                    }
                })
                .thenExecuteAfter(50, () -> ctx.assertTrue(defences().people(ID).size() == 2, "nobody goes before somebody's eyes"))
                .thenExecute(() -> {
                    for (ServerPlayer one : player) one.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5, 135, 0);
                })
                .thenWaitUntil(() -> ctx.assertTrue(defences().people(ID).isEmpty(), "they are still there, though no night will come"))
                .thenExecute(() -> {
                    defences().breakUp(ID);
                    for (ServerPlayer one : player) ctx.getLevel().getServer().getPlayerList().remove(one);
                })
                .thenSucceed();
    }

    /** A trade with a word from everyone, on a small floor. */
    private static final String TRADE = """
            {"place": "none", "people": {"merchant": {"name": "merchant", "at": [3, 5], "yaw": 0, "skin": "merchant", "hand": "minecraft:air", "fights": false}},
             "speaker": "merchant", "wakes": {"at": [0, 5], "yaw": 180}, "meets": true, "within": 12, "nights": [{"name": "trade", "begins": "begins",
              "opening": {"hides": {"at": [0, 6], "yaw": 180}, "stands": {"merchant": {"at": [2, 2], "yaw": 180}}, "fighter": "mercenary", "strangers": {
                "buyer": {"name": "buyer", "at": [4, 0], "yaw": 0, "skin": "stone_buyer", "hand": "minecraft:air"},
                "mercenary": {"name": "mercenary", "at": [2, 0], "yaw": 0, "skin": "stone_mercenary", "hand": "minecraft:air"}},
               "lines": [{"who": "buyer", "says": "stones"}, {"who": "merchant", "says": "caught"}, {"who": "mercenary", "says": "works"}],
               "again": {"begins": "begins again", "lines": [{"who": "mercenary", "says": "again"}]}},
              "won": "won", "waves": [{"says": "stop him", "parties": [{"from": [2, 0], "to": [2, 2], "mobs": ["rpgmod:stone_mercenary"]}]}]}]}""";

    /** Who of the trade is there. Another test may have its own people beside it. */
    private static List<String> figures(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(12)).stream().filter(Entity::isAlive)
                .map(one -> ((TranslatableContents) one.getCustomName().getContents()).getKey())
                .filter(List.of("merchant", "buyer", "mercenary")::contains).sorted().toList();
    }

    private static List<Boss> bosses(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Boss.class, player.getBoundingBox().inflate(12), LivingEntity::isAlive);
    }

    /** Decision 0072: the player listens in on a trade, the buyer is gone with the last word, and the other one fights. The second time there is no talk. */
    @GameTest(maxTicks = 2400, skyAccess = true)
    public void aTradeTurnsIntoAFight(GameTestHelper ctx) {
        String id = "trading_stones";
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        BlockPos middle = ctx.absolutePos(new BlockPos(1, 2, 1));
        ServerPlayer[] player = {come(ctx, middle, "stone_buyer")};
        defences().camp(id, JsonParser.parseString(TRADE), ctx.getLevel(), middle);
        List<String> heard = new ArrayList<>();
        ctx.onEachTick(() -> {
            String words = player[0].isRemoved() ? "nothing" : said(player[0]);
            if (!words.equals("nothing") && (heard.isEmpty() || !heard.getLast().equals(words))) heard.add(words);
        });
        ctx.startSequence()
                .thenExecute(() -> QuestSkips.to(player[0], "stone_buyer", 2))
                .thenWaitUntil(() -> phase(ctx, player[0], "BEGINS"))
                .thenExecute(() -> ctx.assertTrue(figures(player[0]).equals(List.of("merchant")), "only the merchant is there yet, " + figures(player[0])))
                .thenWaitUntil(() -> phase(ctx, player[0], "TALK"))
                .thenExecute(() -> {
                    ctx.assertTrue(figures(player[0]).equals(List.of("buyer", "mercenary", "merchant")), "then all three, " + figures(player[0]));
                    ctx.assertTrue(player[0].blockPosition().closerThan(middle.offset(0, 0, 6), 1.5), "the player hides, not at " + player[0].blockPosition());
                    ctx.assertTrue(defences().people(id).get("merchant").blockPosition().closerThan(middle.offset(2, 0, 2), 1.5), "the merchant stands in the middle");
                    ctx.assertTrue(bosses(player[0]).isEmpty(), "nobody fights yet");
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    ctx.assertTrue(heard.equals(List.of("begins", "stones", "caught", "works", "stop him")), "everyone has had their word, " + heard);
                    ctx.assertTrue(figures(player[0]).equals(List.of("merchant")), "the buyer is gone, " + figures(player[0]));
                    ctx.assertTrue(bosses(player[0]).size() == 1 && bosses(player[0]).getFirst().blockPosition().closerThan(middle.offset(2, 0, 0), 1.5), "and the other fights from where he stood");
                    heard.clear();
                    player[0].kill(ctx.getLevel());
                })
                .thenWaitUntil(() -> ctx.assertTrue(defences().phase(player[0]).isEmpty(), "with nobody left it is over"))
                .thenExecute(() -> {
                    ctx.assertTrue(bosses(player[0]).isEmpty(), "and he is gone");
                    player[0] = ctx.getLevel().getServer().getPlayerList().respawn(player[0], false, Entity.RemovalReason.KILLED);
                    ctx.assertTrue(quest(player[0]).contains("trade.again"), "the quest asks to try again, says " + quest(player[0]));
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    ctx.assertTrue(heard.subList(heard.indexOf("begins again"), heard.size()).equals(List.of("begins again", "again")), "they know why they are here, " + heard);
                    player[0].getAbilities().invulnerable = true;
                    Boss boss = bosses(player[0]).getFirst();
                    boss.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player[0]), 10000);
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "WON"))
                .thenWaitUntil(() -> ctx.assertTrue(QuestModule.quests().current(player[0]).orElseThrow().index() == 3, "the quest goes on"))
                .thenExecute(() -> {
                    ctx.assertTrue(Materials.count(player[0], "violet_crystal") == 1, "with the crystal");
                    defences().breakUp(id);
                    ctx.assertTrue(figures(player[0]).isEmpty(), "the merchant goes with it");
                    ctx.getLevel().getServer().getPlayerList().remove(player[0]);
                })
                .thenSucceed();
    }

    /** Someone in the middle of it who has yet to speak to the chief. */
    private static ServerPlayer come(GameTestHelper ctx, BlockPos middle) {
        return come(ctx, middle, "village_nights");
    }

    private static ServerPlayer come(GameTestHelper ctx, BlockPos middle, String quest) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        profiles.update(player.getUUID(), p -> p.withClass("swordsman"));
        player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        QuestSkips.to(player, quest, 0);
        return player;
    }

    private static void slay(GameTestHelper ctx, ServerPlayer player) {
        for (LivingEntity goblin : goblins(player)) {
            goblin.damageCooldownTime = 0;
            goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        }
    }
}
