package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/** Decision 0026: the smith on a real server. */
public final class NpcGameTests {
    private static final String SMITH = "royal_smith";

    private static int smiths(GameTestHelper ctx, BlockPos at) {
        return ctx.getLevel().getEntitiesOfClass(Mannequin.class, new AABB(at).inflate(3),
                m -> Npcs.idOf(m).filter(SMITH::equals).isPresent()).size();
    }

    private static int swords(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (ItemMarks.classWeapon(player.getInventory().getItem(slot)).isPresent()) count++;
        }
        return count;
    }

    private static void ask(ServerPlayer player, int option) {
        var server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "rpgmod npc ask " + SMITH + " " + option);
    }

    private static void remove(GameTestHelper ctx, BlockPos at) {
        ctx.getLevel().getEntitiesOfClass(Mannequin.class, new AABB(at).inflate(3)).forEach(Mannequin::discard);
    }

    /** A swordsman two blocks from where the tests put the smith. */
    private static ServerPlayer player(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
        ClassSelection.give(player, ClassSelection.current().choice()
                .choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman").kit());
        return player;
    }

    @GameTest
    public void thereIsOneSmithHoweverOftenItIsChecked(GameTestHelper ctx) {
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        ctx.assertTrue(smiths(ctx, at) == 1, "one smith, got " + smiths(ctx, at));
        NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0);
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        ctx.runAfterDelay(2, () -> {
            ctx.assertTrue(smiths(ctx, at) == 1, "the extra one should be gone, got " + smiths(ctx, at));
            remove(ctx, at);
            ctx.succeed();
        });
    }

    @GameTest
    public void aLostSwordComesBackOnlyNextToTheSmith(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        var figure = NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0).orElseThrow();
        ask(player, 1);
        ctx.assertTrue(swords(player) == 1, "someone who has the sword gets no second one");
        player.getInventory().clearContent();
        player.snapTo(at.getX() + 40, at.getY(), at.getZ());
        ask(player, 1);
        ctx.assertTrue(swords(player) == 0, "from far away nothing happens");
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
        ask(player, 1);
        ctx.assertTrue(swords(player) == 1, "next to the smith the sword comes back, got " + swords(player));
        figure.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void aSwordForAFullInventoryWaitsForItsOwner(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        ServerPlayer other = ctx.makeMockServerPlayerInLevel();
        other.getInventory().clearContent();
        // Mock players start in creative mode, where a full inventory swallows what does not fit.
        player.setGameMode(GameType.SURVIVAL);
        other.setGameMode(GameType.SURVIVAL);
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        var figure = NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0).orElseThrow();
        ask(player, 1);
        ItemEntity sword = ctx.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(8),
                e -> ItemMarks.classWeapon(e.getItem()).isPresent()).stream().findFirst().orElse(null);
        ctx.assertTrue(sword != null, "with no room the sword should lie on the ground");
        ctx.assertTrue(sword.getAge() < 0, "it must not vanish with time");
        sword.setNoPickUpDelay();
        sword.playerTouch(other);
        ctx.assertTrue(swords(other) == 0 && !sword.isRemoved(), "nobody else may pick it up");
        player.getInventory().setItem(5, ItemStack.EMPTY);
        sword.playerTouch(player);
        ctx.assertTrue(swords(player) == 1, "its owner picks it up");
        figure.discard();
        ctx.getLevel().getServer().getPlayerList().remove(other);
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
