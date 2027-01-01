package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.bosscore.BossCores;
import dev.itzgamesgd.rpgmod.gear.bosscore.BossCores.Outcome;
import dev.itzgamesgd.rpgmod.gear.smithing.Piece;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Decision 0097: how a boss core is come by, when the armor can carry it, and what each of them does in a fight. */
public final class BossCoreGameTests {
    private static final String HORN = "goblin_horn";
    private static final String PAULDRON = "bandit_pauldron";
    private static final String HEART = "stone_heart";
    private static final String STONE = "broken_stone";

    private static BossCores cores() {
        return GearModule.cores();
    }

    private static ServerPlayer swordsman(GameTestHelper ctx) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        ServerPlayer player = SurvivalPlayer.join(ctx);
        ClassSelection.give(player, ClassSelection.current().choice().choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman").kit());
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withUnlock(MoveLessons.MOVES));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 2, 5));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        player.setOnGround(true);
        return player;
    }

    private static ServerPlayer wearing(GameTestHelper ctx, String core) {
        ServerPlayer player = swordsman(ctx);
        for (Piece piece : List.of(Piece.HELMET, Piece.CHEST, Piece.LEGS)) GearModule.armor().piece(piece).set(player, new WeaponState(1, 0, false));
        cores().giveForged(player, core);
        Outcome outcome = cores().set(player, Optional.of(core));
        ctx.assertTrue(outcome == Outcome.DONE, core + " should go into armor of grade D: " + outcome);
        return player;
    }

    private static Goblin goblin(GameTestHelper ctx, boolean still) {
        Goblin goblin = ctx.spawn(Goblins.type(Goblin.Kind.MOSSEAR), new BlockPos(3, 2, 3));
        goblin.setPersistenceRequired();
        goblin.keepPlain();
        goblin.setNoAi(still);
        return goblin;
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob mob) {
        if (mob != null) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static int gold(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).money("gold");
    }

    @GameTest
    public void theFirstWinGivesItAndEveryLaterOneGold(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        String[][] all = {{"goblin_leader", HORN}, {"bandit_chief", PAULDRON}, {"stone_mercenary", HEART}};
        for (String[] each : all) {
            Mob boss = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("rpgmod:" + each[0])).create(ctx.getLevel(), EntitySpawnReason.COMMAND);
            ctx.assertTrue(!cores().owned(player).contains(each[1]), "nobody has " + each[1] + " before");
            RpgEvents.post(new MobKilled(player, boss));
            ctx.assertTrue(cores().owned(player).contains(each[1]), each[0] + " should leave " + each[1]);
            int before = gold(player);
            int kept = cores().owned(player).size();
            RpgEvents.post(new MobKilled(player, boss));
            ctx.assertTrue(cores().owned(player).size() == kept && gold(player) > before, "a second one becomes gold");
            boss.discard();
        }
        leave(ctx, player, null);
    }

    @GameTest
    public void whoeverHadBeatenABossBeforeGetsItsCore(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        cores().giveEarned(player);
        ctx.assertTrue(cores().owned(player).isEmpty(), "a new player has earned none, has " + cores().owned(player));
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withUnlock("bandit_chief_down"));
        cores().giveEarned(player);
        ctx.assertTrue(cores().owned(player).equals(List.of(PAULDRON)), "the chief is down, so his pauldron is theirs: " + cores().owned(player));
        leave(ctx, player, null);
    }

    /** What of them is in the inventory (decision 0104). */
    private static Set<String> carried(ServerPlayer player) {
        return player.getInventory().getNonEquipmentItems().stream().flatMap(item -> ItemMarks.keepsake(item).stream()).filter(id -> id.startsWith("core_")).collect(Collectors.toSet());
    }

    @GameTest
    public void theLowestPieceDecidesWhatTheArmorCarries(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ctx.assertTrue(cores().set(player, Optional.of(HORN)) == Outcome.NOT_OWNED, "it has to be owned");
        cores().give(player, HORN);
        ctx.assertTrue(cores().set(player, Optional.of(HORN)) == Outcome.NOT_FORGED, "and worked by the smith");
        cores().giveForged(player, HORN);
        cores().giveForged(player, HEART);
        ctx.assertTrue(carried(player).equals(Set.of("core_" + HORN + "_forged", "core_" + HEART + "_forged")), "both are in the inventory: " + carried(player));
        ctx.assertTrue(cores().set(player, Optional.of(HORN)) == Outcome.DONE, "E carries E");
        ctx.assertTrue(carried(player).equals(Set.of("core_" + HEART + "_forged")), "and what is in the armor is no more: " + carried(player));
        for (Piece piece : List.of(Piece.HELMET, Piece.CHEST)) GearModule.armor().piece(piece).set(player, new WeaponState(1, 0, false));
        ctx.assertTrue(cores().set(player, Optional.of(HEART)) == Outcome.TOO_HIGH, "the leggings are still E");
        ctx.assertTrue(cores().inArmor(player).equals(Optional.of(HORN)), "the one before stays");
        GearModule.armor().piece(Piece.LEGS).set(player, new WeaponState(1, 0, false));
        ctx.assertTrue(cores().set(player, Optional.of(HEART)) == Outcome.DONE, "now all three are D");
        ctx.assertTrue(cores().set(player, Optional.empty()) == Outcome.DONE && cores().inArmor(player).isEmpty(), "and it comes out again");
        ctx.assertTrue(cores().owned(player).size() == 2, "without being lost");
        leave(ctx, player, null);
    }

    @GameTest
    public void theSmithWorksEachCoreOnce(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ctx.assertTrue(cores().cores(player).isEmpty(), "before the first core the smith shows none");
        ctx.assertTrue(cores().forge(player, HORN) == Smithing.Outcome.OUT_OF_DATE, "it has to be owned");
        cores().give(player, HORN);
        cores().give(player, HEART);
        int before = gold(player);
        ctx.assertTrue(cores().forge(player, HORN) == Smithing.Outcome.DONE && gold(player) == before, "a core of grade E costs nothing");
        ctx.assertTrue(cores().forge(player, HORN) == Smithing.Outcome.MAX_LEVEL, "and is worked once");
        ctx.assertTrue(cores().forge(player, HEART) == Smithing.Outcome.NOT_ENOUGH, "one of grade D costs something");
        SmithingTrack.Cost cost = cores().cost(HEART);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.addMoney("gold", cost.money().get("gold") - before));
        ctx.assertTrue(cores().forge(player, HEART) == Smithing.Outcome.NOT_ENOUGH, "gold alone is not enough");
        Materials.add(player, "steel", cost.materials().get("steel"));
        ctx.assertTrue(cores().forge(player, HEART) == Smithing.Outcome.DONE, "with the steel it is");
        ctx.assertTrue(gold(player) == 0 && Materials.count(player, "steel") == 0, "and all of it is paid");
        ctx.assertTrue(cores().cores(player).stream().filter(SmithingView.Core::forged).map(SmithingView.Core::id).toList().equals(List.of(HORN, HEART)), "the window shows both as worked");
        ctx.assertTrue(cores().cores(player).stream().filter(core -> core.known().isEmpty()).count() == 2, "and says nothing of the others");
        leave(ctx, player, null);
    }

    private static Optional<String> seen(ServerPlayer player) {
        cores().showOnArmor(player);
        return GearModule.armor().piece(Piece.CHEST).item(player).flatMap(ItemMarks::bossCore);
    }

    @GameTest
    public void theCoreRestsUntilTheWholeArmorIsWorn(GameTestHelper ctx) {
        ServerPlayer player = wearing(ctx, HORN);
        ctx.assertTrue(cores().counter(player) > 1 && seen(player).equals(Optional.of(HORN)), "it works, and its ornament is seen");
        ctx.assertTrue(ItemMarks.classArmor(player.getItemBySlot(Piece.CHEST.slot())).isPresent(), "the chestplate is still what it was");
        for (Piece piece : List.of(Piece.HELMET, Piece.CHEST, Piece.LEGS)) {
            ItemStack off = player.getItemBySlot(piece.slot());
            player.setItemSlot(piece.slot(), ItemStack.EMPTY);
            player.getInventory().add(off);
            ctx.assertTrue(cores().counter(player) == 1 && seen(player).isEmpty(), "without the " + piece + " it rests");
            ctx.assertTrue(cores().inArmor(player).equals(Optional.of(HORN)), "but stays in the armor");
            ctx.assertTrue(cores().of(player).filter(core -> !core.works()).isPresent(), "and the status window says so");
            ItemStack back = GearModule.armor().piece(piece).item(player).orElseThrow();
            player.setItemSlot(piece.slot(), back.copy());
            back.setCount(0);
            ctx.assertTrue(cores().counter(player) > 1 && seen(player).equals(Optional.of(HORN)), "with the " + piece + " on it works again");
        }
        cores().set(player, Optional.empty());
        ctx.assertTrue(seen(player).isEmpty(), "taken out, its ornament is gone");
        leave(ctx, player, null);
    }

    /** Runs {@code atBlow} as the goblin's first swing has come down, after pressing {@code early} ticks before. */
    private static void swing(GameTestHelper ctx, ServerPlayer player, MovePress press, int early, Consumer<Goblin> atBlow) {
        swing(ctx, player, press, early, () -> {
        }, atBlow);
    }

    /** The same, and runs {@code beforePress} just before the press. */
    private static void swing(GameTestHelper ctx, ServerPlayer player, MovePress press, int early, Runnable beforePress, Consumer<Goblin> atBlow) {
        Goblin goblin = goblin(ctx, false);
        goblin.setTarget(player);
        int[] winding = {0};
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0]) return;
            player.setOnGround(true);
            if (goblin.windingUp()) {
                winding[0]++;
                if (winding[0] == goblin.strikeTicks() - early) {
                    beforePress.run();
                    CombatMoves.current().press(player, press);
                }
            } else if (winding[0] > 0) {
                over[0] = true;
                atBlow.accept(goblin);
            }
        });
    }

    @GameTest(maxTicks = 200)
    public void theHornMakesTheCounterStronger(GameTestHelper ctx) {
        ServerPlayer player = wearing(ctx, HORN);
        double usual = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        swing(ctx, player, new MovePress(false, 0, 0), 4, goblin -> {
            double counter = CombatMoves.current().rules(player).counter().damage() * 1.25;
            double now = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
            ctx.assertTrue(CombatMoves.current().counterOpen(player), "the blow was dodged");
            ctx.assertTrue(Math.abs(now / usual - counter) < 1.0E-6, "the counter should be " + counter + " times as strong, is " + now / usual);
            leave(ctx, player, goblin);
        });
    }

    @GameTest(maxTicks = 200)
    public void theBrokenStoneTurnsAParryIntoMana(GameTestHelper ctx) {
        ServerPlayer player = wearing(ctx, STONE);
        // How long the goblin takes to come and wind up does not count (decision 0110): the mana is set just before the parry.
        swing(ctx, player, new MovePress(true, 0, 0), 2, () -> Status.current().vitals().setMana(player, 1), goblin -> {
            int gained = Status.current().vitals().mana(player) - 1;
            ctx.assertTrue(goblin.staggered(), "the blow was parried");
            // Some comes back by itself in the few ticks between.
            ctx.assertTrue(gained >= 10 && gained <= 16, "a parry should give 10 mana, gave " + gained);
            leave(ctx, player, goblin);
        });
    }

    private static float lost(ServerPlayer player, DamageSource source, float amount) {
        player.setHealth(player.getMaxHealth());
        player.hurtServer(player.level(), source, amount);
        return player.getMaxHealth() - player.getHealth();
    }

    @GameTest(maxTicks = 200)
    public void theStoneHeartHardensAfterAHardBlow(GameTestHelper ctx) {
        ServerPlayer player = wearing(ctx, HEART);
        Goblin goblin = goblin(ctx, true);
        DamageSource blow = ctx.getLevel().damageSources().mobAttack(goblin);
        float[] light = {0};
        ctx.runAfterDelay(25, () -> light[0] = lost(player, blow, 2));
        ctx.runAfterDelay(50, () -> ctx.assertTrue(lost(player, blow, 12) > light[0] * 5.9, "the hard blow itself counts in full"));
        ctx.runAfterDelay(75, () -> {
            float after = lost(player, blow, 2);
            ctx.assertTrue(Math.abs(after - light[0] * 0.7) < 0.01, "then 30% less than " + light[0] + ", is " + after);
        });
        ctx.runAfterDelay(125, () -> {
            float later = lost(player, blow, 2);
            ctx.assertTrue(Math.abs(later - light[0]) < 0.01, "and after three seconds as before, is " + later);
            leave(ctx, player, goblin);
        });
    }

    private static double pushed(ServerPlayer player, Goblin goblin) {
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtServer(player.level(), player.level().damageSources().mobAttack(goblin), 1);
        return player.getDeltaMovement().horizontalDistance();
    }

    @GameTest(maxTicks = 200)
    public void thePauldronHoldsWhoeverIsStruckWhileStriking(GameTestHelper ctx) {
        ServerPlayer player = wearing(ctx, PAULDRON);
        // Nobody is connected, so nothing else recharges the sword.
        ctx.onEachTick(player::doTick);
        Goblin goblin = goblin(ctx, true);
        ctx.runAfterDelay(25, () -> ctx.assertTrue(pushed(player, goblin) > 0.05, "standing about, a blow pushes"));
        ctx.runAfterDelay(50, () -> {
            Techniques.current().struck(player);
            ctx.assertTrue(pushed(player, goblin) == 0, "in the middle of a strike it does not");
        });
        ctx.runAfterDelay(75, () -> {
            Techniques.current().struck(player);
            ctx.assertTrue(pushed(player, goblin) > 0.05, "but only once in a while");
            leave(ctx, player, goblin);
        });
    }
}
