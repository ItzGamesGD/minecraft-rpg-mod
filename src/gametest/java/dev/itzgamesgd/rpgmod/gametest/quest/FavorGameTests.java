package dev.itzgamesgd.rpgmod.gametest.quest;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Townsfolk;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;

/** Decision 0085: somebody's own story as a request, on a real server and with the shipped files. The people stand next to each other here. */
public final class FavorGameTests {
    private static final BlockPos MIDDLE = new BlockPos(4, 1, 2);
    private static final String PARK = """
            {"place": "none", "ground": [0, 0], "people": {
              "mother": {"name": "sight.rpgmod.who.mother", "at": [0, 0], "yaw": 0, "skin": "mother", "calls": {"type": "rpgmod:favor_open", "request": "hide_and_seek"},
                         "says": [{"text": "later", "when": {"type": "rpgmod:favor_open", "request": "hide_and_seek"}}, "nothing"]},
              "elf": {"who": "sight.rpgmod.who.first_child", "at": [1.2, 0], "yaw": 0, "skin": "child_elf", "child": true, "says": ["nothing"]},
              "dwarf": {"who": "sight.rpgmod.who.second_child", "at": [2.4, 0], "yaw": 0, "skin": "child_dwarf", "child": true, "says": ["nothing"]},
              "demon": {"who": "sight.rpgmod.who.youngest_child", "at": [-1.2, 0], "yaw": 0, "skin": "child_demon", "child": true, "says": ["nothing"]}
            }}""";
    private static final String HERBS = """
            {"place": "none", "ground": [0, 0], "people": {
              "herbalist": {"who": "townsfolk.rpgmod.herbalist", "at": [0, 0], "yaw": 0, "skin": "townsfolk_old_woman",
                            "calls": {"type": "rpgmod:favor_open", "request": "withered_flowers"}, "says": ["nothing"]}
            }}""";
    private static final String FLOWERS = """
            {"place": "none", "ground": [0, 0], "things": [
              {"prop": "flowers_withered", "at": [-2, 0], "find": {"text": "find.rpgmod.withered", "when": {"type": "rpgmod:request_at", "request": "withered_flowers", "stage": "first"}}}
            ]}""";

    private static Requests requests() {
        return QuestModule.quests().requests();
    }

    /** Someone at that stage of the story, a few steps before them and with their eyes on them. */
    private static ServerPlayer player(GameTestHelper ctx, String quest, int stage) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) ctx.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        // The story begins with a class.
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), profile -> profile.withClass("swordsman"));
        player.getAbilities().invulnerable = true;
        BlockPos middle = ctx.absolutePos(MIDDLE);
        player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 3.5, 180, 0);
        player.setYHeadRot(180);
        QuestSkips.to(player, quest, stage);
        return player;
    }

    private static void camp(GameTestHelper ctx, ServerPlayer player, String id, String json) {
        NpcModule.sights().camp(player, id, JsonParser.parseString(json), ctx.absolutePos(MIDDLE));
    }

    /** Whoever stands so many blocks east of the middle. */
    private static Mannequin person(GameTestHelper ctx, ServerPlayer player, double east) {
        double x = ctx.absolutePos(MIDDLE).getX() + 0.5 + east;
        return NpcModule.sights().figures(player).stream().filter(one -> Math.abs(one.getX() - x) < 0.3).findFirst().orElseThrow(() -> new AssertionError("nobody stands " + east + " east of the middle"));
    }

    /** How many marks this player sees over somebody's head. */
    private static long marks(GameTestHelper ctx, ServerPlayer player, Entity over) {
        return ctx.getLevel().getEntitiesOfClass(Display.TextDisplay.class, over.getBoundingBox().inflate(0.3, 1.5, 0.3), words -> words.broadcastToPlayer(player)).size();
    }

    /** What the player is to do now: the end of the key it is written under. */
    private static String at(ServerPlayer player) {
        return requests().view(player).offers().stream().filter(RequestsView.Entry::taken).findFirst()
                .map(entry -> ((TranslatableContents) entry.goal().getContents()).getKey()).map(key -> key.substring(key.lastIndexOf('.') + 1)).orElse("nothing");
    }

    private static void expect(GameTestHelper ctx, ServerPlayer player, String stage) {
        ctx.assertTrue(at(player).equals(stage), "should be at " + stage + " and is at " + at(player));
    }

    /** Goes through all somebody has to say, with the first answer to whatever they ask. */
    private static void hear(ServerPlayer player, Runnable touch) {
        String before = at(player);
        touch.run();
        for (int page = 0; page < 8 && at(player).equals(before); page++) NpcModule.npcs().answer(player, 0);
    }

    private static void hear(GameTestHelper ctx, ServerPlayer player, double east) {
        hear(player, () -> ctx.assertTrue(NpcModule.sights().touched(player, person(ctx, player, east)), "someone answers"));
    }

    private static String said(ServerPlayer player) {
        return NpcModule.townsfolk().words(player).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse("silence");
    }

    private static boolean unlocked(ServerPlayer player, String unlock) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).unlocks().contains(unlock);
    }

    private static void end(GameTestHelper ctx, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            NpcModule.sights().breakUp(player);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        }
        ctx.succeed();
    }

    /** Whoever comes by is called over, without having been at the guild, and does it once, once no main quest is active. */
    @GameTest(maxTicks = 250, skyAccess = true)
    public void aFavorIsAskedInPassingAndPaidOnce(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, "undercroft", 3);
        ServerPlayer early = player(ctx, "undercroft", 1);
        camp(ctx, player, "lost_children", PARK);
        camp(ctx, early, "lost_children", PARK);
        ctx.startSequence()
                .thenExecuteAfter(25, () -> {
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 0, "she waits while a main quest is active");
                    hear(ctx, player, 0);
                    expect(ctx, player, "nothing");
                    QuestGameTests.command(ctx, "rpgmod quest skip " + player.getScoreboardName());
                })
                .thenExecuteAfter(25, () -> {
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 1, "she has something to ask, and it shows");
                    ctx.assertTrue(marks(ctx, early, person(ctx, early, 0)) == 0, "but not to someone she has nothing to ask of yet");
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 1.2)) == 0, "nobody else has");
                    hear(ctx, player, 1.2);
                    expect(ctx, player, "nothing");
                    hear(ctx, player, 0);
                    expect(ctx, player, "elf");
                })
                .thenExecuteAfter(12, () -> {
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 0, "once it is agreed on, nothing shows any more");
                    hear(ctx, player, 2.4);
                    expect(ctx, player, "elf");
                    hear(ctx, player, 1.2);
                    expect(ctx, player, "dwarf");
                    hear(ctx, player, 2.4);
                    expect(ctx, player, "demon");
                    ctx.assertFalse(unlocked(player, "plays_demon_king"), "nobody has promised anything yet");
                    hear(ctx, player, -1.2);
                    expect(ctx, player, "thanks");
                    ctx.assertTrue(unlocked(player, "plays_demon_king"), "the first answer is a promise");
                    int gold = QuestGameTests.money(ctx, player);
                    int steel = Materials.count(player, "steel");
                    int done = requests().view(player).done();
                    hear(ctx, player, 0);
                    expect(ctx, player, "nothing");
                    ctx.assertTrue(QuestGameTests.money(ctx, player) == gold + 600 && Materials.count(player, "steel") == steel + 10, "it pays 600 gold and 10 steel");
                    ctx.assertTrue(requests().view(player).done() == done + 1, "and is one more the guild knows of");
                    ctx.assertFalse(requests().offers(player).contains("hide_and_seek") || requests().take(player, "hide_and_seek"), "it is there only once");
                    hear(ctx, player, 0);
                    ctx.assertTrue(at(player).equals("nothing") && said(player).equals("nothing"), "she has nothing more to ask");
                    end(ctx, player, early);
                });
    }

    /** Taken from the board it begins with them all the same, and it can be given up and begun again. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void aFavorFromTheBoardLeadsToWhoeverAsks(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, "undercroft", 3);
        QuestGameTests.command(ctx, "rpgmod quest skip " + player.getScoreboardName());
        camp(ctx, player, "lost_children", PARK);
        List<String> board = requests().offers(player);
        ctx.assertTrue(board.size() == Requests.OFFERS && board.getFirst().equals("hide_and_seek"), "a favor is the first on the board: " + board);
        ctx.assertTrue(requests().take(player, "hide_and_seek"), "it can be taken there");
        expect(ctx, player, "mother");
        ctx.startSequence()
                .thenExecuteAfter(15, () -> {
                    hear(ctx, player, 0);
                    expect(ctx, player, "elf");
                    hear(ctx, player, 1.2);
                    expect(ctx, player, "dwarf");
                    ctx.assertTrue(requests().giveUp(player), "it can be given up");
                    expect(ctx, player, "nothing");
                    ctx.assertTrue(requests().offers(player).getFirst().equals("hide_and_seek"), "and is still there");
                })
                .thenExecuteAfter(12, () -> {
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 1, "she asks again");
                    hear(ctx, player, 0);
                    expect(ctx, player, "elf");
                    end(ctx, player);
                });
    }

    /** Even while a main quest is active, taking a favor from the board still leads to whoever asked for it. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void aFavorFromTheBoardWorksDuringAMainQuest(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, "undercroft", 3);
        camp(ctx, player, "lost_children", PARK);
        ctx.startSequence()
                .thenExecuteAfter(25, () -> {
                    ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 0, "she does not call out uninvited while a main quest is active");
                    ctx.assertTrue(requests().offers(player).contains("hide_and_seek") && requests().take(player, "hide_and_seek"), "it can still be taken from the board");
                    expect(ctx, player, "mother");
                    hear(ctx, player, 0);
                    expect(ctx, player, "elf");
                })
                .thenExecuteAfter(12, () -> {
                    hear(ctx, player, 1.2);
                    expect(ctx, player, "dwarf");
                    hear(ctx, player, 2.4);
                    expect(ctx, player, "demon");
                    hear(ctx, player, -1.2);
                    expect(ctx, player, "thanks");
                    int gold = QuestGameTests.money(ctx, player);
                    int steel = Materials.count(player, "steel");
                    int done = requests().view(player).done();
                    hear(ctx, player, 0);
                    expect(ctx, player, "nothing");
                    ctx.assertTrue(QuestGameTests.money(ctx, player) == gold + 600 && Materials.count(player, "steel") == steel + 10, "it pays 600 gold and 10 steel");
                    ctx.assertTrue(requests().view(player).done() == done + 1, "and counts as completed");
                    ctx.assertTrue(QuestModule.quests().current(player).filter(now -> now.quest().getPath().equals("undercroft") && now.index() == 3).isPresent(), "main quest remained active");
                    end(ctx, player);
                });
    }

    /** One thing after the other: whoever is at something else is only told that there is something. */
    @GameTest(maxTicks = 100, skyAccess = true)
    public void whoeverIsAtSomethingElseIsNotAskedYet(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, "undercroft", 3);
        QuestGameTests.command(ctx, "rpgmod quest skip " + player.getScoreboardName());
        camp(ctx, player, "lost_children", PARK);
        String other = requests().offers(player).stream().filter(id -> !id.equals("hide_and_seek")).findFirst().orElseThrow();
        requests().take(player, other);
        String before = at(player);
        ctx.startSequence().thenExecuteAfter(25, () -> {
            ctx.assertTrue(marks(ctx, player, person(ctx, player, 0)) == 1, "there is something");
            ctx.assertTrue(NpcModule.sights().touched(player, person(ctx, player, 0)), "she answers");
            ctx.assertTrue(said(player).equals("later"), "but only says so, heard " + said(player));
            NpcModule.npcs().answer(player, 0);
            ctx.assertTrue(at(player).equals(before), "nothing else was taken");
            end(ctx, player);
        });
    }

    /** Somebody of the town asks, and what they ask for is found with one's hands. What was looked into stays where it is. */
    @GameTest(maxTicks = 200, skyAccess = true)
    public void aFavorIsDoneWithOnesHands(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, "village_nights", 6);
        QuestGameTests.command(ctx, "rpgmod quest skip " + player.getScoreboardName());
        ServerPlayer other = player(ctx, "undercroft", 1);
        Townsfolk.Settlement town = NpcModule.townsfolk().camp("forest_village", JsonParser.parseString(HERBS), ctx.getLevel(), ctx.absolutePos(MIDDLE));
        camp(ctx, player, "withered_first", FLOWERS);
        ctx.startSequence()
                .thenExecuteAfter(45, () -> {
                    Mannequin herbalist = town.figure("herbalist").orElseThrow();
                    ctx.assertTrue(marks(ctx, player, herbalist) == 1 && marks(ctx, other, herbalist) == 0, "only whoever she would ask sees the mark");
                    ctx.assertTrue(hands(ctx, player).isEmpty(), "there is nothing to look for yet");
                    hear(player, () -> ctx.assertTrue(NpcModule.townsfolk().touched(player, herbalist), "she answers"));
                    expect(ctx, player, "first");
                })
                .thenExecuteAfter(12, () -> {
                    List<Interaction> flowers = hands(ctx, player);
                    ctx.assertTrue(flowers.size() == 1 && marks(ctx, player, flowers.getFirst()) == 1, "now there is, and it has a name");
                    ctx.assertTrue(!NpcModule.sights().touched(other, flowers.getFirst()), "for nobody else");
                    ctx.assertTrue(NpcModule.sights().touched(player, flowers.getFirst()), "they are looked into");
                    expect(ctx, player, "second");
                })
                .thenExecuteAfter(12, () -> {
                    ctx.assertTrue(hands(ctx, player).isEmpty(), "which is done with once");
                    ctx.assertTrue(!ctx.getLevel().getEntitiesOfClass(Display.BlockDisplay.class, player.getBoundingBox().inflate(8), part -> part.broadcastToPlayer(player)).isEmpty(), "and the flowers are still there");
                    NpcModule.townsfolk().breakUp(town);
                    end(ctx, player, other);
                });
    }

    private static List<Interaction> hands(GameTestHelper ctx, ServerPlayer player) {
        return ctx.getLevel().getEntitiesOfClass(Interaction.class, player.getBoundingBox().inflate(8), one -> one.broadcastToPlayer(player));
    }
}
