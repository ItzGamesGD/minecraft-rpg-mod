package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.npc.Escorts;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Decision 0071: a cart on its way, on a real server. It goes along a straight line far from the other tests. */
public final class EscortGameTests {
    private static final String ID = "merchant_cart";
    private static final String RIDE = """
            {"trail": "none", "from": 0, "to": 26, "cart": ["cart"], "last": "stone_crate", "driver": {"name": "driver", "skin": "merchant", "horse": "brown"},
             "guards": [{"name": "guard", "skin": "city_guard", "hand": "minecraft:iron_spear", "shield": true, "at": [1, 3]}],
             "holds": %d, "greets": ["greets"], "calls": "calls", "breaks": "breaks", "attacks": [
               {"at": 6, "begins": "first", "won": "won", "parties": [{"from": [10, 3], "mobs": ["rpgmod:bandit"]}]},
               {"at": 16, "begins": "second", "won": "won", "blocked": true, "parties": [{"from": [10, 3], "mobs": ["rpgmod:bandit", "rpgmod:bandit"]}],
                "thief": {"mob": "rpgmod:bandit", "takes": "minecraft:amethyst_block", "to": [2, 18], "says": "thief"}}
             ], "arrives": {"place": "none", "at": [0, 0], "yaw": 0, "cart": [0, 0], "cart_yaw": 0}}""";

    private static Escorts escorts() {
        return NpcModule.escorts();
    }

    private static void phase(GameTestHelper ctx, ServerPlayer player, String phase) {
        String now = escorts().phase(player).orElse("none");
        ctx.assertTrue(now.equals(phase), "waits for " + phase + ", it is " + now);
    }

    private static int stage(ServerPlayer player) {
        return QuestModule.quests().current(player).orElseThrow().index();
    }

    /** Someone at the stage of the quest at which the cart waits, on open ground of their own. */
    private static ServerPlayer come(GameTestHelper ctx, Vec3 at) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        profiles.update(player.getUUID(), p -> p.withClass("swordsman"));
        player.snapTo(at.x, at.y, at.z);
        player.getAbilities().invulnerable = true;
        QuestSkips.to(player, "merchant_road", 1);
        return player;
    }

    private static Vec3 field(GameTestHelper ctx, int number, boolean on) {
        ServerLevel level = ctx.getLevel();
        BlockPos column = ctx.absolutePos(BlockPos.ZERO).offset(4000, 0, 200 * number);
        for (int x = -2; x <= 5; x++) for (int z = -3; z <= 3; z++) level.setChunkForced(SectionPos.blockToSectionCoord(column.getX()) + x, SectionPos.blockToSectionCoord(column.getZ()) + z, on);
        return Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column));
    }

    private static void slay(GameTestHelper ctx, LivingEntity bandit, ServerPlayer player) {
        bandit.damageCooldownTime = 0;
        bandit.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
    }

    private static List<Mob> thieves(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48), mob -> mob.getMainHandItem().is(Items.AMETHYST_BLOCK));
    }

    /** Goes along beside the horse. */
    private static void walk(ServerPlayer player) {
        escorts().horse(player).ifPresent(horse -> player.snapTo(horse.getX(), horse.getY(), horse.getZ() + 3));
    }

    @GameTest(maxTicks = 2400)
    public void aCartIsSeenHome(GameTestHelper ctx) {
        Vec3 start = field(ctx, 0, true);
        ServerPlayer player = come(ctx, start);
        Entity[] horse = {null};
        boolean[] walks = {true};
        double[] at = {0};
        ctx.onEachTick(() -> {
            if (walks[0]) walk(player);
        });
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(ctx.getLevel().isPositionEntityTicking(BlockPos.containing(start.add(40, 0, 0))), "the field is there"))
                .thenExecute(() -> {
                    escorts().ride(player, ID, JsonParser.parseString(RIDE.formatted(1000)), start, new Vec3(1, 0, 0));
                    horse[0] = escorts().horse(player).orElseThrow();
                    phase(ctx, player, "GREETS");
                })
                .thenWaitUntil(() -> phase(ctx, player, "ROLLS"))
                .thenWaitUntil(() -> ctx.assertTrue(horse[0].getX() > start.x + 6, "it sets off"))
                // Whoever stays behind is waited for.
                .thenExecute(() -> {
                    walks[0] = false;
                    player.snapTo(start.x - 24, start.y, start.z);
                })
                .thenExecuteAfter(40, () -> at[0] = horse[0].getX())
                .thenExecuteAfter(40, () -> {
                    ctx.assertTrue(Math.abs(horse[0].getX() - at[0]) < 0.1, "it does not go on alone");
                    phase(ctx, player, "ROLLS");
                    walks[0] = true;
                })
                .thenWaitUntil(() -> phase(ctx, player, "FIGHT"))
                .thenExecute(() -> ctx.assertTrue(escorts().attackers(player).size() == 1, "one comes first"))
                .thenWaitUntil(() -> ctx.assertTrue(escorts().blows(player) > 0, "he goes for the cart"))
                .thenExecute(() -> slay(ctx, escorts().attackers(player).getFirst(), player))
                .thenWaitUntil(() -> phase(ctx, player, "ROLLS"))
                .thenExecute(() -> ctx.assertTrue(escorts().blows(player) == 0, "it is mended after a fight"))
                .thenWaitUntil(() -> phase(ctx, player, "FIGHT"))
                .thenExecute(() -> {
                    ctx.assertTrue(escorts().attackers(player).size() == 2, "then two");
                    ctx.assertTrue(thieves(player).isEmpty(), "nobody has the stones yet");
                    slay(ctx, escorts().attackers(player).getFirst(), player);
                })
                .thenWaitUntil(() -> ctx.assertTrue(thieves(player).size() == 1, "while they fight, one takes the stones"))
                .thenExecute(() -> {
                    slay(ctx, thieves(player).getFirst(), player);
                    ctx.assertTrue(thieves(player).getFirst().isAlive(), "he gets away");
                    slay(ctx, escorts().attackers(player).getFirst(), player);
                })
                .thenWaitUntil(() -> ctx.assertTrue(thieves(player).isEmpty(), "he is gone into the woods"))
                .thenWaitUntil(() -> phase(ctx, player, "ROLLS"))
                .thenExecute(() -> ctx.assertTrue(stage(player) == 1, "it is not there yet"))
                .thenWaitUntil(() -> ctx.assertTrue(escorts().phase(player).isEmpty(), "it arrives"))
                .thenExecute(() -> {
                    ctx.assertTrue(stage(player) == 2, "the quest goes on");
                    ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains("merchant_arrived"), "the merchant is at the market from now on");
                    escorts().stop(player);
                    ctx.assertTrue(horse[0].isRemoved(), "nothing of it stays");
                    ctx.getLevel().getServer().getPlayerList().remove(player);
                    field(ctx, 0, false);
                })
                .thenSucceed();
    }

    @GameTest(maxTicks = 2400)
    public void whoeverFailsBeginsBeforeTheAttack(GameTestHelper ctx) {
        Vec3 start = field(ctx, 1, true);
        ServerPlayer[] player = {come(ctx, start)};
        ctx.onEachTick(() -> walk(player[0]));
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(ctx.getLevel().isPositionEntityTicking(BlockPos.containing(start.add(40, 0, 0))), "the field is there"))
                .thenExecute(() -> escorts().ride(player[0], ID, JsonParser.parseString(RIDE.formatted(2)), start, new Vec3(1, 0, 0)))
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    List<Mannequin> people = ctx.getLevel().getEntitiesOfClass(Mannequin.class, player[0].getBoundingBox().inflate(12));
                    ctx.assertTrue(people.size() == 2 && people.stream().noneMatch(Entity::shouldBeSaved), "the driver and the guard, and neither is saved: " + people.size());
                })
                // Nobody helps the cart.
                .thenWaitUntil(() -> phase(ctx, player[0], "BREAKS"))
                .thenWaitUntil(() -> ctx.assertTrue(escorts().phase(player[0]).isEmpty(), "it is over"))
                .thenExecute(() -> {
                    ctx.assertTrue(stage(player[0]) == 1, "the quest does not go on");
                    ctx.assertTrue(QuestModule.quests().objective(player[0]).orElseThrow().toString().contains("ride.again"), "it asks to try again");
                    ctx.assertTrue(Math.abs(player[0].getX() - start.x) < 8, "back to before the attack, not " + player[0].position());
                    ctx.assertTrue(ctx.getLevel().getEntitiesOfClass(Mannequin.class, player[0].getBoundingBox().inflate(24)).isEmpty(), "everyone is gone with it");
                    escorts().ride(player[0], ID, JsonParser.parseString(RIDE.formatted(1000)), start, new Vec3(1, 0, 0));
                })
                .thenWaitUntil(() -> phase(ctx, player[0], "FIGHT"))
                .thenExecute(() -> {
                    player[0].getAbilities().invulnerable = false;
                    player[0].setHealth(0);
                    player[0].die(ctx.getLevel().damageSources().genericKill());
                })
                .thenWaitUntil(() -> ctx.assertTrue(escorts().phase(player[0]).isEmpty(), "with nobody left it is over"))
                .thenExecute(() -> {
                    player[0] = ctx.getLevel().getServer().getPlayerList().respawn(player[0], false, Entity.RemovalReason.KILLED);
                    ctx.assertTrue(player[0].position().distanceTo(start) < 8, "who fell gets up beside the road, not at " + player[0].position());
                    escorts().stop(player[0]);
                    ctx.getLevel().getServer().getPlayerList().remove(player[0]);
                    field(ctx, 1, false);
                })
                .thenSucceed();
    }

    /** Whoever comes along with someone rides with them, and goes on without them. */
    @GameTest(maxTicks = 2400)
    public void twoSeeOneCartHome(GameTestHelper ctx) {
        Vec3 start = field(ctx, 2, true);
        ServerPlayer first = come(ctx, start), second = come(ctx, start);
        boolean[] fell = {false};
        ctx.onEachTick(() -> {
            if (!fell[0]) walk(first);
            escorts().horse(second).or(() -> escorts().horse(first)).ifPresent(horse -> second.snapTo(horse.getX(), horse.getY(), horse.getZ() - 3));
            // One blow each, as they come.
            if (fell[0]) escorts().attackers(second).forEach(bandit -> slay(ctx, bandit, second));
        });
        ctx.startSequence()
                .thenWaitUntil(() -> ctx.assertTrue(ctx.getLevel().isPositionEntityTicking(BlockPos.containing(start.add(40, 0, 0))), "the field is there"))
                .thenExecute(() -> escorts().ride(first, ID, JsonParser.parseString(RIDE.formatted(1000)), start, new Vec3(1, 0, 0)))
                .thenWaitUntil(() -> ctx.assertTrue(escorts().phase(second).isPresent(), "the second one joins them"))
                .thenExecute(() -> ctx.assertTrue(escorts().horse(first).equals(escorts().horse(second)), "it is the same cart"))
                .thenWaitUntil(() -> phase(ctx, second, "FIGHT"))
                .thenExecute(() -> {
                    fell[0] = true;
                    first.getAbilities().invulnerable = false;
                    first.setHealth(0);
                    first.die(ctx.getLevel().damageSources().genericKill());
                })
                .thenExecuteAfter(2, () -> {
                    ctx.assertTrue(escorts().phase(first).isEmpty(), "the first one is out of it");
                    ctx.assertTrue(escorts().phase(second).isPresent(), "the second one goes on");
                })
                .thenWaitUntil(() -> ctx.assertTrue(escorts().phase(second).isEmpty(), "it arrives, it is " + escorts().phase(second)))
                .thenExecute(() -> {
                    ctx.assertTrue(stage(second) == 2 && stage(first) == 1, "only the second one has seen it home: " + stage(second) + " and " + stage(first));
                    escorts().stop(second);
                    ctx.getLevel().getServer().getPlayerList().remove(first);
                    ctx.getLevel().getServer().getPlayerList().remove(second);
                    field(ctx, 2, false);
                })
                .thenSucceed();
    }
}
