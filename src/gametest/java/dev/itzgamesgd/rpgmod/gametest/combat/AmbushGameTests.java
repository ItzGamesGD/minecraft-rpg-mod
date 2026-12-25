package dev.itzgamesgd.rpgmod.gametest.combat;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.boss.Ambush;
import dev.itzgamesgd.rpgmod.combat.boss.Ambushes;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.event.Ambushed;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Decision 0067: a fight that ends the same way however well one fights, and costs nothing. Each on a floor of its own. */
public final class AmbushGameTests {
    private static final List<UUID> OVER = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(Ambushed.class, e -> {
            if (e.ambush().equals("test")) OVER.add(e.player().getUUID());
        });
    }

    private static Ambush plan(int seconds) {
        return Ambush.parse(JsonParser.parseString("""
                {"boss": "rpgmod:bandit_chief", "trail": "none", "at": 0, "men": {"mob": "rpgmod:bandit", "count": 2}, "seconds": %d,
                 "stops": "stops", "wins": ["wins"], "rescue": {"npc": "city_guard", "shouts": "shouts", "place": "none", "offset": [0, 0], "yaw": 0}}
                """.formatted(seconds)));
    }

    /** Above every floor of {@link BossGameTests}, whose chiefs would be counted here otherwise. */
    private static BlockPos floor(GameTestHelper ctx, int floor) {
        BlockPos middle = ctx.absolutePos(new BlockPos(4, floor, 4));
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-14, -1, -14), middle.offset(14, -1, 14))) ctx.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        return middle;
    }

    private static ServerPlayer join(GameTestHelper ctx, BlockPos at) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        player.getInventory().clearContent();
        ctx.getLevel().getServer().getCommands().performPrefixedCommand(ctx.getLevel().getServer().createCommandSourceStack().withSuppressedOutput(),
                "execute as " + player.getScoreboardName() + " run rpgmod class choose swordsman");
        Materials.add(player, "iron_scrap", 4);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static List<ItemStack> carried(ServerPlayer player) {
        List<ItemStack> all = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) all.add(player.getInventory().getItem(slot).copy());
        return all;
    }

    private static List<Entity> theirs(ServerLevel level, BlockPos middle) {
        return level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(24, 6, 24), e -> e.isAlive() && (e instanceof Boss || e instanceof Goblin || e instanceof ItemEntity));
    }

    private static void over(GameTestHelper ctx, ServerPlayer player, BlockPos middle, List<ItemStack> before) {
        ctx.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "they wake unhurt, with " + player.getHealth());
        List<ItemStack> now = carried(player);
        ctx.assertTrue(Materials.count(player, "iron_scrap") == 4, "nothing is lost: of 4 scrap there are " + Materials.count(player, "iron_scrap"));
        for (int i = 0; i < before.size(); i++) {
            // What the smithing writes on the sword comes a moment after the class.
            ctx.assertTrue(ItemStack.isSameItem(before.get(i), now.get(i)) && before.get(i).getCount() == now.get(i).getCount(), "nothing is lost: slot " + i + " had " + before.get(i) + ", has " + now.get(i));
        }
        ctx.assertTrue(theirs(ctx.getLevel(), middle).isEmpty(), "everybody is gone, left are " + theirs(ctx.getLevel(), middle));
        ctx.assertFalse(player.getMainHandItem().isEmpty(), "the sword is in the hand again");
        ctx.assertTrue(player.getActiveEffects().isEmpty(), "and nothing holds them any more");
    }

    /** They come from beyond a test's own ground, so that has to be there as well. */
    private static void whenTheGroundIsThere(GameTestHelper ctx, BlockPos middle, Runnable then) {
        ServerLevel level = ctx.getLevel();
        // Every chunk of the floor: seven blocks apart, none is stepped over.
        List<BlockPos> around = new ArrayList<>();
        for (int x = -14; x <= 14; x += 7) for (int z = -14; z <= 14; z += 7) around.add(middle.offset(x, 0, z));
        around.forEach(at -> level.setChunkForced(SectionPos.blockToSectionCoord(at.getX()), SectionPos.blockToSectionCoord(at.getZ()), true));
        boolean[] begun = {false};
        ctx.onEachTick(() -> {
            if (begun[0] || !around.stream().allMatch(level::isPositionEntityTicking)) return;
            begun[0] = true;
            then.run();
        });
    }

    private static Boss begin(GameTestHelper ctx, List<ServerPlayer> players, int seconds, BlockPos middle) {
        ctx.assertTrue(Ambushes.ambushes().begin(players, "test", plan(seconds), new Vec3(0, 0, 1)), "someone should stop them");
        List<Entity> theirs = theirs(ctx.getLevel(), middle);
        ctx.assertTrue(theirs.size() == 3, "the chief and two men, there are " + theirs);
        return Ambushes.ambushes().before(players.getFirst()).orElseThrow();
    }

    private static boolean in(ServerPlayer player, String phase) {
        return Ambushes.ambushes().phase(player).filter(phase::equals).isPresent();
    }

    @GameTest(maxTicks = 1200)
    public void whoeverStrikesHardLosesAsWell(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 200);
        ServerPlayer player = join(ctx, middle);
        List<ItemStack> before = carried(player);
        Boss[] boss = {null};
        boolean[] seen = {false, false};
        whenTheGroundIsThere(ctx, middle, () -> boss[0] = begin(ctx, List.of(player), 2, middle));
        ctx.onEachTick(() -> {
            player.setOnGround(true);
            if (boss[0] == null || OVER.contains(player.getUUID())) return;
            if (in(player, "FIGHT") && boss[0].fighting()) {
                boss[0].hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 100_000);
                ctx.assertTrue(boss[0].isAlive(), "nobody beats him here");
                seen[0] = true;
            }
            if (in(player, "WORDS")) {
                ctx.assertTrue(player.getMainHandItem().isEmpty(), "the sword is knocked out of the hand");
                ctx.assertTrue(theirs(ctx.getLevel(), middle).stream().anyMatch(ItemEntity.class::isInstance), "and lies on the ground");
                ctx.assertFalse(player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().mobAttack(boss[0]), 5), "nobody is hit while they are down");
                seen[1] = true;
            }
        });
        ctx.succeedWhen(() -> {
            ctx.assertTrue(OVER.contains(player.getUUID()), "not over yet, in " + Ambushes.ambushes().phase(player));
            ctx.assertTrue(seen[0] && seen[1], "they fought and lost");
            over(ctx, player, middle, before);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    @GameTest(maxTicks = 1200)
    public void whoeverFallsWakesUpAsWell(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 220);
        ServerPlayer player = join(ctx, middle);
        ServerPlayer friend = join(ctx, middle.east(2));
        List<ItemStack> before = carried(player);
        Boss[] boss = {null};
        // Long enough that only the fall can end it.
        whenTheGroundIsThere(ctx, middle, () -> boss[0] = begin(ctx, List.of(player, friend), 100, middle));
        ctx.onEachTick(() -> {
            player.setOnGround(true);
            friend.setOnGround(true);
            if (boss[0] != null && boss[0].fighting() && in(player, "FIGHT")) player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().mobAttack(boss[0]), 60);
        });
        ctx.succeedWhen(() -> {
            ctx.assertTrue(OVER.contains(player.getUUID()) && OVER.contains(friend.getUUID()), "not over yet, in " + Ambushes.ambushes().phase(player));
            over(ctx, player, middle, before);
            for (ServerPlayer one : List.of(player, friend)) ctx.getLevel().getServer().getPlayerList().remove(one);
        });
    }

    @GameTest(maxTicks = 900)
    public void whoeverLeavesMeetsThemAgain(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 240);
        ServerPlayer player = join(ctx, middle);
        whenTheGroundIsThere(ctx, middle, () -> {
            begin(ctx, List.of(player), 100, middle);
            ctx.runAfterDelay(20, () -> {
                ctx.getLevel().getServer().getPlayerList().remove(player);
                ctx.runAfterDelay(3, () -> {
                    ctx.assertTrue(Ambushes.ambushes().before(player).isEmpty(), "nobody fights whoever is gone");
                    ctx.assertTrue(theirs(ctx.getLevel(), middle).isEmpty(), "everybody is gone, left are " + theirs(ctx.getLevel(), middle));
                    ctx.assertFalse(OVER.contains(player.getUUID()), "and the story has not gone on");
                    ctx.succeed();
                });
            });
        });
    }
}
