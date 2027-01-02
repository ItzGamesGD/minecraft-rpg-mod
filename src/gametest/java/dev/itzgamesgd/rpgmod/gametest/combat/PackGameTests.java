package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.pack.Pack;
import dev.itzgamesgd.rpgmod.combat.pack.PackKeeper;
import dev.itzgamesgd.rpgmod.combat.pack.PackMemory;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.Toughness;
import java.util.List;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Decision 0035: when a pack stands beside its road and when it does not. The players are only distances here. */
public final class PackGameTests {
    private static final Pack PACK = new Pack(new Pack.Roadside("none", 0, 0), 2, List.of(RpgIds.id("mossear_goblin"), RpgIds.id("mossear_goblin"),
            RpgIds.id("oliveear_goblin")), Toughness.USUAL, 2, java.util.Optional.empty());

    /** A pack with a keeper of its own. The real one knows nothing about it, so its deaths are told by hand. */
    private record Scene(GameTestHelper ctx, String id, PackKeeper keeper, BlockPos home) {
        static Scene of(GameTestHelper ctx, String id) {
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
            }
            return new Scene(ctx, "test:" + id, new PackKeeper(), ctx.absolutePos(new BlockPos(4, 2, 4)));
        }

        /** Someone this many blocks away, for one round. */
        List<Mob> with(int blocks) {
            keeper.tend(ctx.getLevel(), id, PACK, home, home, List.of(Vec3.atBottomCenterOf(home).add(blocks, 0, 0)));
            return keeper.standing(id);
        }

        long fallen() {
            PackMemory memory = PackMemory.of(ctx.getLevel().getServer());
            return java.util.stream.IntStream.range(0, 3).filter(i -> memory.hasFallen(id, i)).count();
        }

        void kill(Mob mob) {
            mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().genericKill(), 1000);
            keeper.fell(mob, java.util.Map.of(net.minecraft.resources.Identifier.parse(id), PACK));
        }
    }

    @GameTest
    public void aPackStandsOnlyWhileSomeoneIsAround(GameTestHelper ctx) {
        Scene scene = Scene.of(ctx, "around");
        ctx.assertTrue(scene.with(80).isEmpty(), "nobody is near enough yet");
        ctx.assertTrue(scene.with(20).isEmpty(), "they must not appear in front of someone");
        List<Mob> pack = scene.with(50);
        ctx.assertTrue(pack.size() == 3, "all three should stand, not " + pack.size());
        for (Mob mob : pack) {
            ctx.assertTrue(mob.isPersistenceRequired(), "they must not count towards the limit on monsters");
            ctx.assertTrue(mob.hasHome() && mob.isWithinHome(), "each stands at its spot, not at " + mob.blockPosition());
        }
        ctx.assertTrue(scene.with(50).equals(pack), "a second round changes nothing");
        ctx.assertTrue(scene.with(5).size() == 3, "they stay as someone comes closer");
        ctx.assertTrue(scene.with(90).size() == 3, "and while someone is only a little away");
        ctx.assertTrue(scene.with(100).isEmpty() && pack.stream().allMatch(Mob::isRemoved), "they go once everybody left");
        ctx.assertTrue(scene.with(50).size() == 3, "and are there again for the next one");
        scene.with(100);
        ctx.succeed();
    }

    /** Decision 0042: someone who left the game beside a pack finds it again when they come back. */
    @GameTest
    public void whoJoinsInTheMiddleOfAPackFindsIt(GameTestHelper ctx) {
        Scene scene = Scene.of(ctx, "joined");
        ctx.assertTrue(scene.with(10).isEmpty() && scene.with(10).isEmpty(), "not at once");
        ctx.assertTrue(scene.with(10).size() == 3, "but soon");
        scene.kill(scene.with(10).getFirst());
        for (int i = 0; i < 5; i++) scene.with(10);
        ctx.assertTrue(scene.with(10).size() == 2, "a fallen one does not come back in front of someone");
        scene.with(100);
        ctx.succeed();
    }

    @GameTest(maxTicks = 100)
    public void theFallenComeBackAfterAWhile(GameTestHelper ctx) {
        Scene scene = Scene.of(ctx, "fallen");
        scene.kill(scene.with(50).getFirst());
        ctx.assertTrue(scene.fallen() == 1, "the fallen one should be remembered");
        ctx.assertTrue(scene.with(50).size() == 2, "one is missing");
        scene.with(100);
        ctx.assertTrue(scene.with(50).size() == 2, "walking away and back does not bring it back");
        ctx.runAfterDelay(45, () -> {
            // By now the real keeper has taken these away, as it does not know them; what is remembered counts.
            scene.with(10);
            ctx.assertTrue(scene.fallen() == 1, "it does not come back in front of someone");
            ctx.assertTrue(scene.with(50).size() == 3, "its time has come");
            scene.with(100);
            ctx.succeed();
        });
    }

    @GameTest
    public void oneThatWasSavedWithItsChunkIsTakenAway(GameTestHelper ctx) {
        Goblin saved = Goblins.type(Goblin.Kind.MOSSEAR).create(ctx.getLevel(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
        saved.snapTo(Vec3.atBottomCenterOf(ctx.absolutePos(new BlockPos(1, 2, 1))));
        saved.addTag(PackKeeper.TAG);
        ctx.getLevel().addFreshEntity(saved);
        ctx.succeedWhen(() -> ctx.assertTrue(saved.isRemoved(), "still there"));
    }

    /** Decision 0042: it used to stop at every other step, because the game's goals drop whoever is outside of a mob's home. */
    @GameTest(maxTicks = 400)
    public void oneOfAPackRunsAllTheWayAndGoesHomeAfterwards(GameTestHelper ctx) {
        var level = ctx.getLevel();
        // Within the test's own ground: the chunks beyond may stand still, and a goblin that enters one with them.
        BlockPos home = ctx.absolutePos(new BlockPos(3, 40, 1));
        for (BlockPos at : BlockPos.betweenClosed(home.offset(-3, -1, -1), home.offset(4, -1, 6))) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        ServerPlayer player = SurvivalPlayer.join(ctx);
        player.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 6.5, 180, 0);
        Goblin goblin = Goblins.type(Goblin.Kind.MOSSEAR).spawn(level, home, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        goblin.setPersistenceRequired();
        goblin.belongTo(home, 1);
        int[] seen = {-1};
        int[] there = {-1};
        ctx.onEachTick(() -> {
            player.setHealth(20);
            int now = (int) ctx.getTick();
            if (seen[0] < 0 && goblin.getTarget() == player) seen[0] = now;
            if (there[0] >= 0 || goblin.distanceTo(player) > 2) return;
            there[0] = now;
            ctx.assertTrue(now - seen[0] < 60, "a few blocks should take it less than 3 seconds, took " + (now - seen[0]) + " ticks");
            player.snapTo(home.getX() + 0.5, home.getY() + 60, home.getZ() + 0.5);
            player.setNoGravity(true);
        });
        ctx.succeedWhen(() -> {
            ctx.assertTrue(there[0] >= 0, "it is still on its way, " + goblin.distanceTo(player) + " off");
            ctx.assertTrue(ctx.getTick() > there[0] + 40 && Math.hypot(goblin.getX() - home.getX() - 0.5, goblin.getZ() - home.getZ() - 0.5) < 3.5, "it should go home");
            level.getServer().getPlayerList().remove(player);
            goblin.discard();
        });
    }

    @GameTest
    public void oneOfAPackLetsGoOfWhoeverGotAway(GameTestHelper ctx) {
        Goblin goblin = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.MOSSEAR), 1, 2, 1);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 3, 2, 1);
        ctx.assertTrue(goblin.canAttack(cow), "one without a home goes after anyone");
        goblin.setHomeTo(cow.blockPosition().east(Goblin.CHASE - 2), 6);
        ctx.assertTrue(goblin.canAttack(cow), "still near enough to its home");
        goblin.setHomeTo(cow.blockPosition().east(Goblin.CHASE + 2), 6);
        ctx.assertFalse(goblin.canAttack(cow), "too far from its home");
        ctx.succeed();
    }

    /** Decision 0056: the same goblin, but stronger in one place. */
    @GameTest
    public void someAreTougherThanUsual(GameTestHelper ctx) {
        Goblin goblin = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.MOSSEAR), 1, 2, 1);
        double health = goblin.getMaxHealth();
        double damage = goblin.getAttributeValue(Attributes.ATTACK_DAMAGE);
        new Toughness(2, 1.5).apply(goblin);
        ctx.assertTrue(goblin.getMaxHealth() == 2 * health && goblin.getHealth() == 2 * health, "twice the health, all of it: " + goblin.getHealth() + " of " + goblin.getMaxHealth());
        ctx.assertTrue(Math.abs(goblin.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1.5 * damage) < 1e-6, "half as much damage again");
        ctx.succeed();
    }

    /** Decisions 0105 and 0108: no wolves on the road to the mage tower. */
    @GameTest
    public void noWolvesOnTheMageTowerRoad(GameTestHelper ctx) {
        for (String beast : List.of("shade_wolf", "one_eyed_wolf", "stoneback_boar")) {
            ctx.assertFalse(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(RpgIds.id(beast)), beast + " must not be registered");
        }
        dev.itzgamesgd.rpgmod.combat.pack.Packs.all().forEach((id, pack) -> {
            if (pack.spot() instanceof Pack.Roadside(String trail, int at, int side) && trail.equals("tower_road")) {
                for (net.minecraft.resources.Identifier mob : pack.members()) {
                    ctx.assertFalse(mob.getPath().contains("wolf") || mob.getPath().contains("boar"), id + " on tower_road has beast " + mob);
                }
            }
        });
        ctx.succeed();
    }

    /** Decision 0105: goblins occupy forest_clearing once the bandit chief is beaten. */
    @GameTest
    public void goblinsTakeOverTheClearingOnceTheChiefIsBeaten(GameTestHelper ctx) {
        Pack clearing = dev.itzgamesgd.rpgmod.combat.pack.Packs.all().get(RpgIds.id("clearing_goblins"));
        ctx.assertTrue(clearing != null, "clearing_goblins pack must exist");
        ServerPlayer player = SurvivalPlayer.join(ctx);
        ctx.assertFalse(clearing.when().orElseThrow().test(player), "no clearing goblins before the chief is beaten");
        dev.itzgamesgd.rpgmod.gametest.QuestSkips.to(player, "mage_tower", 0);
        ctx.assertTrue(clearing.when().orElseThrow().test(player), "clearing goblins open once bandit_chief is finished");
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        BlockPos home = ctx.absolutePos(new BlockPos(5, 2, 5));
        PackKeeper keeper = new PackKeeper();
        keeper.tend(ctx.getLevel(), "test:clearing", clearing, home, home, List.of(Vec3.atBottomCenterOf(home).add(50, 0, 0)));
        List<Mob> spawned = keeper.standing("test:clearing");
        ctx.assertTrue(spawned.size() == clearing.members().size() && spawned.stream().allMatch(Goblin.class::isInstance),
                "goblins should spawn in the clearing, got " + spawned.size());
        keeper.tend(ctx.getLevel(), "test:clearing", clearing, home, home, List.of(Vec3.atBottomCenterOf(home).add(100, 0, 0)));
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
