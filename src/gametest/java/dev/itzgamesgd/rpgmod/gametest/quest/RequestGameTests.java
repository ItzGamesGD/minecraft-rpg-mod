package dev.itzgamesgd.rpgmod.gametest.quest;

import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/** Decision 0054: the guild's requests, on a real server and with the shipped files. */
public final class RequestGameTests {
    private static Requests requests() {
        return QuestModule.quests().requests();
    }

    /** Changes the board until this is on it. */
    private static void offer(GameTestHelper ctx, ServerPlayer player, String request) {
        for (int i = 0; i < 200 && !requests().offers(player).contains(request); i++) QuestGameTests.command(ctx, "rpgmod request new " + player.getScoreboardName());
        ctx.assertTrue(requests().offers(player).contains(request), request + " never came up");
    }

    private static RequestsView.Entry entry(ServerPlayer player, String request) {
        return requests().view(player).offers().stream().filter(e -> e.id().equals(request)).findFirst().orElseThrow();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void aRequestIsTakenDoneAndPaidOnce(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        offer(ctx, player, "coin_pouches");
        List<String> board = requests().offers(player);
        ctx.assertTrue(board.size() == Requests.OFFERS && new HashSet<>(board).size() == Requests.OFFERS, "three different ones, not " + board);
        ctx.assertTrue(requests().offers(player).equals(board), "looking again changes nothing");
        QuestGameTests.kill(ctx, "rpgmod:coinpouch_goblin", player);
        ctx.assertTrue(requests().take(player, "coin_pouches"), "it can be taken");
        ctx.assertFalse(requests().take(player, board.stream().filter(id -> !id.equals("coin_pouches")).findFirst().orElseThrow()), "one at a time");
        ctx.assertFalse(requests().report(player), "what was killed before does not count");
        QuestGameTests.kill(ctx, "rpgmod:mossear_goblin", player);
        for (int i = 0; i < 2; i++) QuestGameTests.kill(ctx, "rpgmod:coinpouch_goblin", player);
        ctx.assertFalse(requests().report(player), "two are not three");
        for (int i = 0; i < 2; i++) QuestGameTests.kill(ctx, "rpgmod:coinpouch_goblin", player);
        ctx.assertTrue(requests().ready(player) && entry(player, "coin_pouches").ready(), "done, and the window shows it");

        player.getInventory().clearContent();
        int before = QuestGameTests.money(ctx, player);
        ctx.assertTrue(requests().report(player), "it is reported");
        ctx.assertTrue(QuestGameTests.money(ctx, player) == before + 350 && QuestGameTests.scrap(player) == 10, "and pays 350 gold and 10 scrap, got "
                + (QuestGameTests.money(ctx, player) - before) + " and " + QuestGameTests.scrap(player));
        ctx.assertFalse(requests().report(player), "only once");
        RequestsView view = requests().view(player);
        ctx.assertTrue(view.done() == 1 && !view.busy() && view.offers().size() == Requests.OFFERS, "the board is full again: " + view);
        ctx.assertFalse(requests().offers(player).contains("coin_pouches"), "with something else than the one just done");
        leave(ctx, player);
    }

    @GameTest
    public void givingUpLosesWhatWasDone(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        offer(ctx, player, "outer_goblins");
        List<String> board = requests().offers(player);
        requests().take(player, "outer_goblins");
        QuestGameTests.kill(ctx, "rpgmod:mossear_goblin", player);
        ctx.assertTrue(requests().giveUp(player) && !requests().giveUp(player), "it is given up once");
        ctx.assertTrue(requests().offers(player).equals(board), "and stays on the board");
        requests().take(player, "outer_goblins");
        for (int i = 0; i < 11; i++) QuestGameTests.kill(ctx, "rpgmod:mossear_goblin", player);
        ctx.assertFalse(requests().ready(player), "it starts from nothing again");
        QuestGameTests.kill(ctx, "rpgmod:mossear_goblin", player);
        ctx.assertTrue(requests().ready(player), "twelve are twelve");
        leave(ctx, player);
    }

    @GameTest
    public void someAreOnlyForThoseWhoGotThatFar(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            QuestGameTests.command(ctx, "rpgmod request new " + player.getScoreboardName());
            seen.addAll(requests().offers(player));
        }
        ctx.assertTrue(seen.size() >= 5 && !seen.contains("bandit_chief"), "the chief has not been met yet: " + seen);
        ctx.assertFalse(requests().take(player, "bandit_chief") || requests().take(player, "No such: thing!"), "nor can it be taken anyway");
        for (int i = 0; i < 13; i++) QuestGameTests.command(ctx, "rpgmod quest skip " + player.getScoreboardName());
        offer(ctx, player, "bandit_chief");
        requests().take(player, "bandit_chief");
        QuestGameTests.command(ctx, "rpgmod request finish " + player.getScoreboardName());
        int steel = Materials.count(player.getInventory(), "steel");
        ctx.assertTrue(requests().report(player) && Materials.count(player.getInventory(), "steel") == steel + 15, "the command does what was asked");
        leave(ctx, player);
    }
}
