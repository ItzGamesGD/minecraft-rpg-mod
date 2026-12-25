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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Decision 0065: a fight that ends the same way however well one fights, and costs nothing. Each on a floor of its own. */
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
        player.getInventory().add(Materials.stack("iron_scrap", 4));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static List<ItemStack> carried(ServerPlayer player) {
        List<ItemStack> all = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) all.add(player.getInventory().getItem(slot).copy());
        return all;
    }

    private static boolean same(List<ItemStack> before, List<ItemStack> after) {
        for (int i = 0; i < before.size(); i++) if (!ItemStack.matches(before.get(i), after.get(i))) return false;
        return true;
    }

    private static List<Entity> theirs(ServerLevel level, BlockPos middle) {
        return level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(24, 6, 24), e -> e.isAlive() && (e instanceof Boss || e instanceof Goblin || e instanceof ItemEntity));
    }

    private static void over(GameTestHelper ctx, ServerPlayer player, BlockPos middle, List<ItemStack> before) {
        ctx.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "they wake unhurt, with " + player.getHealth());
        ctx.assertTrue(same(before, carried(player)), "nothing is lost: " + carried(player));
        ctx.assertTrue(theirs(ctx.getLevel(), middle).isEmpty(), "everybody is gone, left are " + theirs(ctx.getLevel(), middle));
        ctx.assertTrue(player.getActiveEffects().isEmpty(), "and nothing holds them any more");
    }

    @GameTest(maxTicks = 700)
    public void whoeverStrikesHardLosesAsWell(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 60);
        ServerPlayer player = join(ctx, middle);
        List<ItemStack> before = carried(player);
        ctx.assertTrue(Ambushes.ambushes().begin(List.of(player), "test", plan(2), new Vec3(0, 0, 1)), "someone should stop them");
        Boss boss = Ambushes.ambushes().before(player).orElseThrow();
        ctx.assertTrue(theirs(ctx.getLevel(), middle).size() == 3, "the chief and two men, there are " + theirs(ctx.getLevel(), middle));
        boolean[] seen = {false, false};
        ctx.onEachTick(() -> {
            if (OVER.contains(player.getUUID())) return;
            player.setOnGround(true);
            if (boss.fighting()) {
                boss.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 100_000);
                ctx.assertTrue(boss.isAlive(), "nobody beats him here");
                seen[0] = true;
            }
            if (Ambushes.ambushes().phase(player).equals(java.util.Optional.of("WORDS"))) {
                ctx.assertTrue(player.getMainHandItem().isEmpty(), "the sword is knocked out of the hand");
                ctx.assertTrue(theirs(ctx.getLevel(), middle).stream().anyMatch(ItemEntity.class::isInstance), "and lies on the ground");
                ctx.assertFalse(player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().mobAttack(boss), 5), "nobody is hit while they are down");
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

    @GameTest(maxTicks = 700)
    public void whoeverFallsWakesUpAsWell(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 80);
        ServerPlayer player = join(ctx, middle);
        ServerPlayer friend = join(ctx, middle.east(2));
        List<ItemStack> before = carried(player);
        // Long enough that only the fall can end it.
        Ambushes.ambushes().begin(List.of(player, friend), "test", plan(100), new Vec3(0, 0, 1));
        Boss boss = Ambushes.ambushes().before(player).orElseThrow();
        ctx.onEachTick(() -> {
            player.setOnGround(true);
            friend.setOnGround(true);
            if (boss.fighting() && Ambushes.ambushes().phase(player).equals(java.util.Optional.of("FIGHT"))) {
                player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().mobAttack(boss), 1000);
            }
        });
        ctx.succeedWhen(() -> {
            ctx.assertTrue(OVER.contains(player.getUUID()) && OVER.contains(friend.getUUID()), "not over yet, in " + Ambushes.ambushes().phase(player));
            over(ctx, player, middle, before);
            for (ServerPlayer one : List.of(player, friend)) ctx.getLevel().getServer().getPlayerList().remove(one);
        });
    }

    @GameTest(maxTicks = 300)
    public void whoeverLeavesMeetsThemAgain(GameTestHelper ctx) {
        BlockPos middle = floor(ctx, 100);
        ServerPlayer player = join(ctx, middle);
        Ambushes.ambushes().begin(List.of(player), "test", plan(100), new Vec3(0, 0, 1));
        ctx.runAfterDelay(100, () -> {
            ctx.assertTrue(Ambushes.ambushes().before(player).isPresent(), "they are at it");
            player.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("test")));
            ctx.runAfterDelay(5, () -> {
                ctx.assertTrue(Ambushes.ambushes().before(player).isEmpty(), "nobody fights whoever is gone");
                ctx.assertTrue(theirs(ctx.getLevel(), middle).isEmpty(), "everybody is gone, left are " + theirs(ctx.getLevel(), middle));
                ctx.assertFalse(OVER.contains(player.getUUID()), "and the story has not gone on");
                ctx.succeed();
            });
        });
    }
}
