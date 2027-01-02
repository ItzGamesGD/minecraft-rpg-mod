package dev.itzgamesgd.rpgmod.gametest.quest;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.core.event.Ambushed;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.Defended;
import dev.itzgamesgd.rpgmod.core.event.DungeonCleared;
import dev.itzgamesgd.rpgmod.core.event.Escorted;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.event.SceneBegun;
import dev.itzgamesgd.rpgmod.core.event.SceneTold;
import dev.itzgamesgd.rpgmod.core.event.LookedInto;
import dev.itzgamesgd.rpgmod.core.event.TalkedTo;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.item.Supplies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.enchant.Enchants;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Decision 0036: the shipped quest from its first stage to its reward, on a real server. */
public final class QuestGameTests {
    private static final BlockPos STAND = new BlockPos(1, 2, 1);

    /** The number of the stage, and how much of it is done. */
    private static String at(ServerPlayer player) {
        return QuestModule.quests().current(player).map(c -> c.index() + ":" + c.count()).orElse("finished");
    }

    private static void expect(GameTestHelper ctx, ServerPlayer player, String where, String why) {
        ctx.assertTrue(at(player).equals(where), why + ": expected " + where + ", got " + at(player));
    }

    static ServerPlayer join(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        player.getInventory().clearContent();
        BlockPos at = ctx.absolutePos(STAND);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
        return player;
    }

    private static void enter(ServerPlayer player, String place) {
        RpgEvents.post(new PlaceEntered(player, place));
    }

    static void command(GameTestHelper ctx, String command) {
        ctx.getLevel().getServer().getCommands().performPrefixedCommand(ctx.getLevel().getServer().createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** A mob that everyone given hit once, the first of them for good. */
    static void kill(GameTestHelper ctx, String type, ServerPlayer killer, ServerPlayer... helpers) {
        EntityType<?> entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(type));
        Mob mob = (Mob) entity.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        BlockPos at = ctx.absolutePos(STAND);
        mob.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        ctx.getLevel().addFreshEntity(mob);
        for (ServerPlayer helper : helpers) {
            mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(helper), 1);
        }
        mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(killer), 1000);
        ctx.assertTrue(mob.isDeadOrDying(), type + " should be dead");
    }

    static Entity stand(GameTestHelper ctx, String npc) {
        return NpcModule.npcs().spawn(ctx.getLevel(), npc, ctx.absolutePos(STAND), 0).orElseThrow();
    }

    /** Takes every material away, so that what comes next can be counted. */
    static void emptyPouch(ServerPlayer player) {
        Materials.ids().forEach(id -> Materials.take(player, id, Materials.count(player, id)));
    }

    static int scrap(ServerPlayer player) {
        return Materials.count(player, "iron_scrap");
    }

    static int money(GameTestHelper ctx, ServerPlayer player) {
        return PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money(Currencies.GOLD);
    }

    @GameTest
    public void theFirstQuestRunsThroughEveryKindOfStageAndPaysOnce(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withClass("swordsman"));
        Entity chief = stand(ctx, "village_chief");
        expect(ctx, player, "0:0", "the road comes first");
        enter(player, "forest_village");
        NpcModule.npcs().talk(player, "village_chief");
        kill(ctx, "rpgmod:mossear_goblin", player);
        expect(ctx, player, "0:0", "what comes later does not count yet");
        // Decision 0057: a young man comes running, with goblins after him.
        ctx.assertTrue(QuestModule.quests().current(player).orElseThrow().stage().scene().equals(Optional.of("young_man_chased")), "the scene it waits for is on");
        RpgEvents.post(new SceneBegun(player, "young_man_home"));
        expect(ctx, player, "0:0", "another scene is not the one");
        RpgEvents.post(new SceneBegun(player, "young_man_chased"));
        expect(ctx, player, "1:0", "he turns up");
        // Decision 0111: the moves are the knight's to teach, after the chief.
        ctx.assertTrue(!MoveLessons.knowsAny(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID())), "the first fight teaches nothing");
        for (int i = 0; i < 3; i++) kill(ctx, "rpgmod:mossear_goblin", player);
        expect(ctx, player, "2:0", "three goblins are after him");
        // Decision 0058: their leader comes last, and the blow that ends it cracks the sword.
        enter(player, "forest_village");
        kill(ctx, "rpgmod:goblin_captain", player);
        expect(ctx, player, "2:0", "the leader is still there");
        ctx.assertFalse(GearModule.smithing().state(player).cracked(), "nothing has struck the stone yet");
        kill(ctx, "rpgmod:goblin_leader", player);
        expect(ctx, player, "3:0", "the leader has fallen");
        ctx.assertTrue(GearModule.smithing().state(player).cracked(), "the sword is cracked");
        enter(player, "forest_village");
        expect(ctx, player, "4:0", "he leads to the village");

        // Decision 0079: he gives what he promises as he says it, and his father hears the rest.
        ctx.assertTrue(potions(player) == 0, "nothing before he has spoken, got " + potions(player));
        RpgEvents.post(new SceneBegun(player, "young_man_gift"));
        expect(ctx, player, "4:0", "he has only begun");
        RpgEvents.post(new SceneTold(player, "young_man_leads"));
        expect(ctx, player, "4:0", "that was about something else");
        RpgEvents.post(new SceneTold(player, "young_man_gift"));
        expect(ctx, player, "5:0", "he has said all");
        ctx.assertTrue(potions(player) == 2, "his potions, got " + potions(player));
        NpcModule.npcs().talk(player, "village_guard");
        expect(ctx, player, "5:0", "the guard is not the chief");
        NpcModule.npcs().talk(player, "village_chief");
        expect(ctx, player, "5:0", "he has only begun");
        NpcModule.npcs().answer(player, 1);
        NpcModule.npcs().answer(player, 0);
        NpcModule.npcs().talk(player, "village_chief");
        for (int page = 1; page < 5; page++) {
            NpcModule.npcs().answer(player, 0);
            expect(ctx, player, "5:0", "whoever asks again hears it from the start");
        }
        PlayerProfile kept = PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID());
        PlayerProfile read = PlayerProfile.CODEC.encodeStart(NbtOps.INSTANCE, kept)
                .flatMap(saved -> PlayerProfile.CODEC.parse(NbtOps.INSTANCE, saved)).getOrThrow();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> read);
        expect(ctx, player, "5:0", "the stage is saved");
        NpcModule.npcs().answer(player, 0);
        expect(ctx, player, "6:0", "the letter is on its way");
        ctx.assertTrue(potions(player) == 5, "two potions and three, got " + potions(player));
        ctx.assertTrue(Keepsakes.has(player, "chief_letter"), "the letter is theirs");

        // Decision 0053: with this the goblins stay away from the road once the quest is done.
        Condition finished = Rules.condition(JsonParser.parseString("{\"type\": \"rpgmod:quest_finished\", \"quest\": \"first_road\"}"), "test");
        ctx.assertFalse(finished.test(player), "not finished yet");
        // Decision 0067: nobody gets there with it. The guard who found them says what to do next.
        int before = money(ctx, player), metal = scrap(player);
        enter(player, "plains_town");
        expect(ctx, player, "6:0", "whoever slipped past them is still waited for");
        ctx.assertTrue(QuestModule.quests().ambush(player).equals(Optional.of("bandit_chief")), "someone lies in wait");
        RpgEvents.post(new Ambushed(player, "bandit_chief"));
        expect(ctx, player, "7:0", "the letter is gone");
        ctx.assertFalse(Keepsakes.has(player, "chief_letter"), "really gone");
        ctx.assertTrue(QuestModule.quests().ambush(player).isEmpty(), "and only once");
        Entity guard = stand(ctx, "city_guard");
        NpcModule.npcs().talk(player, "city_guard");
        for (int page = 1; page < 6; page++) {
            expect(ctx, player, "7:0", "the guard is not through yet");
            NpcModule.npcs().answer(player, 0);
        }
        guard.discard();
        ctx.assertTrue(finished.test(player), "finished");
        expect(ctx, player, "finished", "the guard ends the quest, and the next one waits");
        ctx.assertTrue(QuestModule.quests().guidance(player).isPresent(), "guidance points to the smith");
        ctx.assertTrue(money(ctx, player) == before + 100 && scrap(player) == metal + 5, "it pays 100 and 5 scrap, got "
                + (money(ctx, player) - before) + " and " + (scrap(player) - metal));
        RpgEvents.post(new Ambushed(player, "bandit_chief"));
        ctx.assertTrue(money(ctx, player) == before + 100 && scrap(player) == metal + 5, "it pays only once");

        Entity smith = stand(ctx, "royal_smith");
        NpcModule.npcs().talk(player, "royal_smith");
        for (int i = 0; i < 6 && QuestModule.quests().current(player).isEmpty(); i++) {
            NpcModule.npcs().answer(player, 0);
        }
        expect(ctx, player, "0:0", "talking to the smith starts the next quest");
        ctx.assertTrue(QuestModule.quests().current(player).orElseThrow().quest().getPath().equals("guild_start"), "guild_start has begun");

        smith.discard();
        chief.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** Decisions 0056, 0068 and 0111: smith, the knight's lessons, guild, a request and +3 come before the bandits, and each says why the next. */
    @GameTest(maxTicks = 420)
    public void oneThingLeadsToTheNextInTheKingdom(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Entity clerk = stand(ctx, "guild_clerk");
        Entity smith = stand(ctx, "royal_smith");
        Entity knight = stand(ctx, "royal_knight");
        QuestSkips.to(player, "guild_start", 0);
        NpcModule.npcs().talk(player, "guild_clerk");
        expect(ctx, player, "0:0", "the smith comes first");
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        // What the first quest paid is enough for the first step.
        Smithing.Outcome outcome = GearModule.smithing().smith(player, 1);
        ctx.assertTrue(outcome == Smithing.Outcome.DONE, "the first step should be affordable, " + outcome);
        Requests requests = QuestModule.quests().requests();
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        ctx.runAfterDelay(25, () -> expect(ctx, player, "1:0", "the upgrade ends the first stage"));
        ctx.runAfterDelay(70, () -> {
            // Nobody asked him.
            pages(ctx, player, 4, "1:0");
            expect(ctx, player, "2:0", "the smith sends them to the knight before the guild");
            ctx.assertTrue(!MoveLessons.knowsAny(profiles.get(player.getUUID())), "nothing is open before the knight teaches it");
            NpcModule.npcs().talk(player, "royal_knight");
            pages(ctx, player, 3, "2:0");
            expect(ctx, player, "3:0", "the knight has taught the first skill");
            ctx.assertTrue(profiles.get(player.getUUID()).unlocks().contains("first_skill"), "which is open now");
            profiles.update(player.getUUID(), p -> p.withUnlock(Skills.ON_DUMMY));
        });
        ctx.runAfterDelay(95, () -> {
            expect(ctx, player, "4:0", "the skill struck a straw man");
            profiles.update(player.getUUID(), p -> p.withUnlock("lesson_dodge"));
        });
        ctx.runAfterDelay(120, () -> {
            expect(ctx, player, "5:0", "the dodging lesson is done");
            ctx.assertTrue(MoveLessons.knows(profiles.get(player.getUUID()), MoveLessons.DODGE) && !MoveLessons.knows(profiles.get(player.getUUID()), MoveLessons.PARRY), "one move at a time");
            profiles.update(player.getUUID(), p -> p.withUnlock("lesson_parry"));
        });
        ctx.runAfterDelay(145, () -> {
            expect(ctx, player, "6:0", "the parrying lesson is done");
            ctx.assertTrue(profiles.get(player.getUUID()).unlocks().contains(MoveLessons.MOVES), "both are open");
            NpcModule.npcs().talk(player, "royal_knight");
            pages(ctx, player, 4, "6:0");
            expect(ctx, player, "7:0", "the knight sends them to the guild");
            NpcModule.npcs().talk(player, "guild_clerk");
            pages(ctx, player, 4, "7:0");
            expect(ctx, player, "8:0", "the clerk has said what helps");
            ctx.assertTrue(requests.offers(player).stream().noneMatch("undercroft"::equals), "nobody knows of the ruins yet, on the board are " + requests.offers(player));
            ctx.assertTrue(requests.take(player, requests.offers(player).getFirst()), "there is something to take");
        });
        ctx.runAfterDelay(170, () -> {
            expect(ctx, player, "9:0", "taking one ends that stage");
            WaypointModule.waypoints().find(player, "forest_village");
        });
        ctx.runAfterDelay(195, () -> {
            expect(ctx, player, "9:0", "the village is not the hunting ground");
            WaypointModule.waypoints().find(player, "goblin_ground");
        });
        ctx.runAfterDelay(220, () -> {
            expect(ctx, player, "10:0", "the waypoint is found");
            command(ctx, "rpgmod request finish " + player.getScoreboardName());
            ctx.assertTrue(requests.report(player), "there is something to be paid for");
            GearModule.smithing().set(player, new WeaponState(2, false));
        });
        ctx.runAfterDelay(245, () -> {
            expect(ctx, player, "11:0", "one request is done, and +2 is not +3");
            GearModule.smithing().set(player, new WeaponState(3, false));
        });
        ctx.runAfterDelay(315, () -> {
            expect(ctx, player, "0:0", "+3 ends the quest");
            ctx.assertTrue(objective(player).contains("bandit_chief.ask"), "the bandits come next, says " + objective(player));
            pages(ctx, player, 3, "0:0");
            expect(ctx, player, "1:0", "the smith says by himself that it is time to pay him back");
            ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains("bandit_request"), "that opens the chief's place");
            knight.discard();
            smith.discard();
            clerk.discard();
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    /** Hears all of these pages, the first of which is open. */
    private static void pages(GameTestHelper ctx, ServerPlayer player, int pages, String at) {
        for (int page = 1; page < pages; page++) {
            expect(ctx, player, at, "there is more to hear than " + page);
            NpcModule.npcs().answer(player, 0);
        }
    }

    @GameTest
    public void theBanditQuestAsksToTryAgainAndPaysOnce(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Entity clerk = stand(ctx, "guild_clerk");
        QuestSkips.to(player, "bandit_chief", 1);
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains("bandit_request"), "the chief's place is open");
        enter(player, "forest_clearing");
        expect(ctx, player, "2:0", "walking in ends the second");

        Mob chief = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("rpgmod:bandit_chief")).create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        String asked = objective(player);
        RpgEvents.post(new BossFightLost(player, chief));
        ctx.assertTrue(!objective(player).equals(asked) && objective(player).contains("bandit_chief.again"), "a lost fight should ask to try again, says " + objective(player));
        expect(ctx, player, "2:0", "losing ends nothing");

        int before = money(ctx, player);
        int had = scrap(player);
        // Decision 0068: the letter is in the chest, and there is nothing in it for whoever has not beaten him.
        Entity chest = chest(ctx, "bandit_box");
        touch(player, chest);
        expect(ctx, player, "2:0", "he still stands in the way");
        kill(ctx, "rpgmod:bandit_chief", player);
        expect(ctx, player, "3:0", "the kill ends the third");
        NpcModule.npcs().talk(player, "guild_clerk");
        expect(ctx, player, "3:0", "there is no letter to hand over yet");
        touch(player, chest);
        expect(ctx, player, "4:0", "the letter is back");
        touch(player, chest);
        chest.discard();
        // Decision 0085: whoever does not wait for the cart of the patrol goes back on foot.
        enter(player, "forest_village");
        expect(ctx, player, "4:0", "that is not where the clerk is");
        enter(player, "plains_town");
        expect(ctx, player, "5:0", "they are back");
        NpcModule.npcs().talk(player, "guild_clerk");
        pages(ctx, player, 4, "5:0");
        expect(ctx, player, "finished", "handing it over ends the quest");
        ctx.assertTrue(objective(player).contains("undercroft.hint"), "the ruins come next, says " + objective(player));
        int got = money(ctx, player) - before;
        ctx.assertTrue(got >= 1000 + 60 && got <= 1000 + 90 && scrap(player) - had >= 60 + 12, "1000 and 60 scrap on top of the chief's own, got " + got + " and " + (scrap(player) - had));
        NpcModule.npcs().talk(player, "guild_clerk");
        for (int i = 0; i < 6 && QuestModule.quests().current(player).isEmpty(); i++) NpcModule.npcs().answer(player, 0);
        expect(ctx, player, "1:0", "talking to the clerk starts the ruins");
        clerk.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static int potions(ServerPlayer player) {
        int potions = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.POTION)) potions += player.getInventory().getItem(slot).getCount();
        }
        return potions;
    }

    /** Decision 0069: a potion somebody gives is the same as those from the start. */
    @GameTest
    public void givenPotionsLieWithTheOthers(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        int before = potions(player);
        int free = player.getInventory().getFreeSlot();
        Supplies.give(player, "health_potion", 3);
        ctx.assertTrue(potions(player) == before + 3 && player.getInventory().getFreeSlot() == free, "three more on the same pile, got " + (potions(player) - before));
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        Supplies.give(player, "health_potion", 3);
        int dropped = ctx.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4), item -> item.getItem().is(Items.POTION)).stream().mapToInt(item -> item.getItem().getCount()).sum();
        ctx.assertTrue(dropped == 3, "with full hands they lie at the feet, there are " + dropped);
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** Decision 0071: the cart, what the merchant thinks of it, the smith, and the ledger in the hideout. */
    @GameTest(maxTicks = 300)
    public void theBrokenRoadLeadsToTheLedger(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Entity chief = stand(ctx, "village_chief");
        QuestSkips.to(player, "merchant_road", 0);
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        GearModule.smithing().set(player, new WeaponState(5, false));
        Set<Entity> there = new HashSet<>(Set.of(chief));
        ctx.runAfterDelay(50, () -> {
            // Nobody asked him. What is answered to him is one more to hear, and his son is not there.
            pages(ctx, player, 4, "0:0");
            expect(ctx, player, "1:0", "the chief has asked for one more thing");
            chief.discard();
            RpgEvents.post(new Escorted(player, "merchant_cart", false));
            expect(ctx, player, "1:0", "a lost cart ends nothing");
            ctx.assertTrue(objective(player).contains("ride.again"), "it asks to try again, says " + objective(player));
            RpgEvents.post(new Escorted(player, "another", true));
            expect(ctx, player, "1:0", "it is about this cart");
            RpgEvents.post(new Escorted(player, "merchant_cart", true));
            expect(ctx, player, "2:0", "the cart has arrived");
            ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains("merchant_arrived"), "and so has the merchant");
            there.add(stand(ctx, "merchant"));
        });
        ctx.runAfterDelay(110, () -> {
            int before = money(ctx, player);
            pages(ctx, player, 3, "2:0");
            expect(ctx, player, "3:0", "the merchant speaks first as well");
            ctx.assertTrue(money(ctx, player) - before == 700, "and pays, " + (money(ctx, player) - before));
            // Decision 0085: whoever went after the thief comes and tells it.
            RpgEvents.post(new SceneTold(player, "patrolman_returns"));
            expect(ctx, player, "4:0", "the patrolman sends them to the smith");
            GearModule.smithing().set(player, new WeaponState(7, false));
        });
        ctx.runAfterDelay(140, () -> {
            expect(ctx, player, "5:0", "+7 is enough");
            enter(player, "forest_hideout");
            expect(ctx, player, "6:0", "the hideout is found");
            Entity chest = chest(ctx, "hideout_box");
            touch(player, chest);
            expect(ctx, player, "6:0", "the deputy still stands in the way");
            kill(ctx, "rpgmod:bandit", player);
            expect(ctx, player, "6:0", "it is not about his men");
            kill(ctx, "rpgmod:bandit_deputy", player);
            expect(ctx, player, "7:0", "the deputy is down");
            touch(player, chest);
            expect(ctx, player, "8:0", "the ledger is found");
            chest.discard();
            ctx.assertTrue(QuestModule.quests().requests().offers(player).stream().noneMatch("bandits"::equals), "nobody asks for the rest of them yet");
            enter(player, "plains_town");
            ctx.assertTrue(QuestModule.quests().finished(player, "merchant_road"), "that is all of it");
            expect(ctx, player, "finished", "stone_buyer waits for the merchant");
            int before = money(ctx, player);
            NpcModule.npcs().talk(player, "merchant");
            pages(ctx, player, 5, "finished");
            NpcModule.npcs().answer(player, 0);
            expect(ctx, player, "1:0", "accepting moves past the first stage");
            ctx.assertTrue(money(ctx, player) - before == 1200, "the merchants have thanked them, " + (money(ctx, player) - before));
            there.forEach(Entity::discard);
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    /** Decision 0072: the mark, the trade, the crystal, the stones that spread, and what the armor's shard says. */
    @GameTest(maxTicks = 300)
    public void theBuyerOfStonesLeadsToTheTower(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Entity merchant = stand(ctx, "merchant");
        Entity clerk = stand(ctx, "guild_clerk");
        Entity smith = stand(ctx, "royal_smith");
        QuestSkips.to(player, "stone_buyer", 0);
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        ctx.assertTrue(QuestModule.quests().watch(player).filter(watch -> watch.defence().equals("trading_stones") && !watch.now()).isPresent(), "the trade is not on yet");
        ctx.assertTrue(Keepsakes.has(player, "bandit_ledger"), "the ledger comes along");
        NpcModule.npcs().talk(player, "merchant");
        pages(ctx, player, 5, "0:0");
        expect(ctx, player, "1:0", "the merchant has a plan");
        ctx.assertFalse(Keepsakes.has(player, "bandit_ledger") || unlocked(ctx, player, "trade_planned"), "he keeps the ledger and waits for the player");
        // Decision 0079: nobody walks there. The answer below what he says takes them along.
        NpcModule.npcs().talk(player, "merchant");
        NpcModule.npcs().answer(player, 0);
        ctx.assertFalse(RpgScreens.anyOpen(player), "the window is gone");
        expect(ctx, player, "1:0", "it gets dark first");
        ctx.runAfterDelay(40, () -> theTradeAndWhatFollows(ctx, player, merchant, clerk, smith));
    }

    private void theTradeAndWhatFollows(GameTestHelper ctx, ServerPlayer player, Entity merchant, Entity clerk, Entity smith) {
        expect(ctx, player, "2:0", "they are there");
        BlockPos at = ctx.absolutePos(STAND);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
        ctx.assertTrue(unlocked(ctx, player, "trade_planned") && !unlocked(ctx, player, "trade_over"), "he has left the market for it");
        RpgEvents.post(new Defended(player, "trading_stones", 1, false));
        expect(ctx, player, "2:0", "a lost fight ends nothing");
        ctx.assertTrue(objective(player).contains("trade.again"), "it asks to try again, says " + objective(player));
        RpgEvents.post(new Defended(player, "trading_stones", 1, true));
        expect(ctx, player, "3:0", "the mercenary is down");
        ctx.assertTrue(unlocked(ctx, player, "trade_over"), "and the merchant is back at the market");
        ctx.assertTrue(Materials.count(player, "violet_crystal") == 1, "and leaves the crystal");
        int before = money(ctx, player);
        NpcModule.npcs().talk(player, "merchant");
        pages(ctx, player, 3, "3:0");
        expect(ctx, player, "4:0", "the merchant has been to the guild for them");
        ctx.assertTrue(money(ctx, player) - before == 2200, "and pays, " + (money(ctx, player) - before));
        ctx.assertTrue(!QuestModule.quests().finished(player, "stone_buyer"), "nothing spreads before the smith has seen it");
        NpcModule.npcs().talk(player, "royal_smith");
        pages(ctx, player, 3, "4:0");
        ctx.assertTrue(QuestModule.quests().finished(player, "stone_buyer") && objective(player).contains("spreading_stones.hint"), "somebody is looking for them, says " + objective(player));
        NpcModule.npcs().talk(player, "guild_clerk");
        for (int i = 0; i < 6 && QuestModule.quests().current(player).isEmpty(); i++) NpcModule.npcs().answer(player, 0);
        RpgScreens.close(player);
        expect(ctx, player, "0:0", "accepting starts spreading_stones");
        ctx.assertTrue(QuestModule.quests().requests().offers(player).stream().noneMatch("stonetouched_goblins"::equals), "nobody posts a request for it yet");
        RpgEvents.post(new SceneTold(player, "young_man_alarm"));
        expect(ctx, player, "1:0", "off to the hunting ground");
        kill(ctx, "rpgmod:mossear_goblin", player);
        expect(ctx, player, "1:0", "it is about those with stone in them");
        for (int i = 0; i < 8; i++) kill(ctx, "rpgmod:stonetouched_goblin", player);
        expect(ctx, player, "2:0", "that is enough of them");
        // Decision 0085: he has kept a splinter, and hands it over himself.
        RpgEvents.post(new TalkedTo(player, "young_man"));
        expect(ctx, player, "3:0", "he has said it");
        ctx.assertTrue(Keepsakes.has(player, "violet_stone"), "and laid it down");
        before = money(ctx, player);
        NpcModule.npcs().talk(player, "guild_clerk");
        pages(ctx, player, 4, "3:0");
        ctx.assertFalse(Keepsakes.has(player, "violet_stone"), "the guild keeps it");
        ctx.assertTrue(money(ctx, player) - before == 1800, "the guild pays well, " + (money(ctx, player) - before));
        ctx.assertTrue(objective(player).contains("breakthrough.hint"), "now for the sword, says " + objective(player));
        NpcModule.npcs().talk(player, "royal_smith");
        for (int i = 0; i < 6 && QuestModule.quests().current(player).isEmpty(); i++) NpcModule.npcs().answer(player, 0);
        RpgScreens.close(player);
        ctx.assertTrue(objective(player).contains("breakthrough.highest"), "accepted breakthrough, says " + objective(player));
        GearModule.smithing().set(player, new WeaponState(10, false));
        ctx.runAfterDelay(30, () -> {
            ctx.assertTrue(objective(player).contains("breakthrough.through"), "+10, says " + objective(player));
            GearModule.smithing().set(player, new WeaponState(1, 0, false));
        });
        // Nobody speaks up while the player has only just killed something.
        ctx.runAfterDelay(200, () -> {
            ctx.assertTrue(objective(player).contains("undercroft_again.hint"), "the sword has broken through, says " + objective(player));
            NpcModule.npcs().talk(player, "royal_smith");
            pages(ctx, player, 2, "finished");
            NpcModule.npcs().answer(player, 0);
            expect(ctx, player, "1:0", "the smith says where to take it");
            RpgEvents.post(new DungeonCleared(player, "goblin_undercroft"));
            expect(ctx, player, "2:0", "the armor is broken");
            RpgEvents.post(new SceneTold(player, "young_man_dark"));
            expect(ctx, player, "3:0", "outside somebody has seen the stones go dark");
            NpcModule.npcs().talk(player, "guild_clerk");
            pages(ctx, player, 4, "3:0");
            ctx.assertTrue(QuestModule.quests().finished(player, "undercroft_again") && Keepsakes.has(player, "armor_shard"), "the shard is for the tower");
            for (Entity one : List.of(merchant, clerk, smith)) one.discard();
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    /** Decision 0090: the answer, the way there, the mage's word for the stone, the first enchant and the hand that wrote in the armor. */
    @GameTest(maxTicks = 300)
    public void theTowerNamesTheStoneAndEnchantsTheSword(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        command(ctx, "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        QuestSkips.to(player, "mage_tower", 0);
        Entity mage = stand(ctx, "tower_mage");
        // Whoever is up there before the story is has to come back.
        NpcModule.npcs().talk(player, "tower_mage");
        NpcModule.npcs().answer(player, 0);
        ctx.assertFalse(unlocked(ctx, player, Enchants.UNLOCK), "nobody gets an enchant before the mage knows them");
        RpgScreens.close(player);
        RpgEvents.post(new SceneTold(player, "courier_returns"));
        expect(ctx, player, "1:0", "the answer is there");
        RpgEvents.post(new SceneTold(player, "young_man_road"));
        expect(ctx, player, "2:0", "they go together");
        enter(player, "mage_tower");
        expect(ctx, player, "2:0", "he wants to rest first");
        enter(player, "forest_rest");
        expect(ctx, player, "3:0", "halfway");
        RpgEvents.post(new TalkedTo(player, "young_man"));
        expect(ctx, player, "4:0", "on to the tower");
        enter(player, "mage_tower");
        expect(ctx, player, "5:0", "there it is");
        NpcModule.npcs().talk(player, "tower_mage");
        // The young man, who has a word in it, is not in this world: seven of the mage and what the answer brings.
        pages(ctx, player, 8, "5:0");
        expect(ctx, player, "6:0", "the stone has a name");
        ctx.assertTrue(unlocked(ctx, player, Enchants.UNLOCK), "and the mage enchants");
        ctx.assertTrue(GearModule.enchants().currentId(player).isEmpty() && GearModule.enchants().cost(player) == 0, "the first one is free");
        ItemStack sword = GearModule.smithing().weapon(player).orElseThrow();
        ctx.assertTrue(!sword.isEmpty(), "with a sword");
        ctx.assertTrue(GearModule.enchants().set(player, "clear_eye"), "it is put on");
        ctx.runAfterDelay(200, () -> {
            // The mage has spoken up without being asked.
            expect(ctx, player, "7:0", "a sword with an enchant is all it takes");
            pages(ctx, player, 6, "7:0");
            expect(ctx, player, "8:0", "the mage has read the shard");
            ctx.assertFalse(Keepsakes.has(player, "armor_shard"), "and keeps it");
            int before = money(ctx, player);
            RpgEvents.post(new TalkedTo(player, "young_man"));
            ctx.assertTrue(QuestModule.quests().finished(player, "mage_tower"), "that is all of it for now");
            ctx.assertTrue(money(ctx, player) - before == 1500, "it pays, " + (money(ctx, player) - before));
            mage.discard();
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    /** Decision 0091: who has the mine, the way there with the foreman, their leader, what they were after, and what she kept quiet about. */
    @GameTest(maxTicks = 100)
    public void theMineIsTakenBackFromTheOrcs(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        QuestSkips.to(player, "sapphire_mine", 0);
        Entity clerk = stand(ctx, "guild_clerk");
        NpcModule.npcs().talk(player, "guild_clerk");
        pages(ctx, player, 5, "0:0");
        expect(ctx, player, "1:0", "the foreman waits at the gate");
        ctx.assertTrue(QuestModule.quests().current(player).orElseThrow().stage().scene().equals(Optional.of("foreman_waits")), "and is there");
        RpgEvents.post(new TalkedTo(player, "foreman"));
        kill(ctx, "rpgmod:orc_centurion", player);
        expect(ctx, player, "2:0", "nobody has been there yet");
        enter(player, "plains_mine");
        kill(ctx, "rpgmod:orc_warrior", player);
        expect(ctx, player, "3:0", "it is their leader who counts");
        kill(ctx, "rpgmod:orc_centurion", player);
        expect(ctx, player, "4:0", "he is down");
        RpgEvents.post(new LookedInto(player, "mine_boxes"));
        expect(ctx, player, "5:0", "that is what they were after");
        RpgEvents.post(new TalkedTo(player, "foreman"));
        expect(ctx, player, "6:0", "she has told what she knew");
        int before = PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money("sapphire");
        RpgEvents.post(new TalkedTo(player, "royal_banker"));
        ctx.assertTrue(QuestModule.quests().finished(player, "sapphire_mine"), "that is all of it for now");
        ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).money("sapphire") - before == 40, "it pays in sapphires");
        clerk.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** What a hand meets where that chest stands. The test world has no such place. */
    private static Entity chest(GameTestHelper ctx, String find) {
        return new Fixture("find").touch(ctx.getLevel(), find, ctx.absolutePos(STAND), 1, 1);
    }

    private static void touch(ServerPlayer player, Entity what) {
        UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, what, null);
    }

    private static boolean unlocked(GameTestHelper ctx, ServerPlayer player, String unlock) {
        return PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains(unlock);
    }

    /** What the quest says on the screen. The test world has no places, so it is read from the quest itself. */
    private static String objective(ServerPlayer player) {
        return QuestModule.quests().objective(player).or(() -> QuestModule.quests().guidance(player)).map(Component::toString).orElse("");
    }

    @GameTest
    public void whoFightsTogetherCountsTogether(GameTestHelper ctx) {
        ServerPlayer killer = join(ctx);
        ServerPlayer helper = join(ctx);
        ServerPlayer onlooker = join(ctx);
        for (ServerPlayer player : new ServerPlayer[] {killer, helper, onlooker}) {
            QuestSkips.to(player, "first_road", 1);
            expect(ctx, player, "1:0", "the command skips stages");
        }
        kill(ctx, "rpgmod:mossear_goblin", killer, helper);
        expect(ctx, killer, "1:1", "the one who killed it");
        expect(ctx, helper, "1:1", "the one who helped");
        expect(ctx, onlooker, "1:0", "the one who watched");
        command(ctx, "rpgmod quest reset " + killer.getScoreboardName());
        expect(ctx, killer, "0:0", "the command starts over");
        for (ServerPlayer player : new ServerPlayer[] {killer, helper, onlooker}) ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** What the story hands out is seen, is there once, and comes back to whoever has lost it (decision 0079). */
    @GameTest(maxTicks = 200)
    public void whatTheStoryHandsOutIsInTheInventory(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        for (int i = 0; i < 2; i++) Keepsakes.give(player, "chief_letter");
        ctx.runAfterDelay(25, () -> {
            ctx.assertTrue(letters(player) == 1, "it is in the inventory, there are " + letters(player));
            player.getInventory().clearContent();
        });
        ctx.runAfterDelay(50, () -> {
            ctx.assertTrue(letters(player) == 1, "it cannot be lost, there are " + letters(player));
            ctx.assertTrue(Keepsakes.take(player, "chief_letter") && !Keepsakes.has(player, "chief_letter"), "the story takes it back");
        });
        ctx.runAfterDelay(75, () -> {
            ctx.assertTrue(letters(player) == 0, "and it is gone, there are " + letters(player));
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    private static int letters(ServerPlayer player) {
        int found = 0;
        for (ItemStack stack : player.getInventory()) if (ItemMarks.keepsake(stack).filter("chief_letter"::equals).isPresent()) found += stack.getCount();
        return found;
    }

    @GameTest(maxTicks = 100)
    public void nobodyGoesAlongFromAfar(GameTestHelper ctx) {
        ServerPlayer player = join(ctx);
        Entity merchant = stand(ctx, "merchant");
        QuestSkips.to(player, "stone_buyer", 1);
        NpcModule.npcs().talk(player, "merchant");
        BlockPos at = ctx.absolutePos(STAND);
        player.snapTo(at.getX() + 40, at.getY(), at.getZ());
        NpcModule.npcs().answer(player, 0);
        ctx.runAfterDelay(40, () -> {
            expect(ctx, player, "1:0", "the merchant is far away");
            merchant.discard();
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }
}
