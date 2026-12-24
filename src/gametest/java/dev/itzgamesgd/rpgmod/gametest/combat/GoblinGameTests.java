package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

/** Decision 0028: goblins on a real server. A cow stands in for the player, who cannot be hurt in a game test. */
public final class GoblinGameTests {
    private static void floor(GameTestHelper ctx) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
    }

    @GameTest(maxTicks = 200)
    public void everyKindFinallyLandsABlow(GameTestHelper ctx) {
        floor(ctx);
        var cows = new java.util.ArrayList<net.minecraft.world.entity.LivingEntity>();
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            int x = 1 + kind.ordinal() * 3 / 2;
            var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, x, 2, 5);
            Goblin goblin = ctx.spawn(Goblins.type(kind), new BlockPos(x, 2, 1));
            goblin.setPersistenceRequired();
            goblin.setTarget(cow);
            cows.add(cow);
        }
        ctx.succeedWhen(() -> cows.forEach(cow -> ctx.assertTrue(cow.getHealth() < cow.getMaxHealth(), "still waiting for a blow")));
    }

    @GameTest(maxTicks = 200)
    public void steppingBackDuringTheWindUpAvoidsTheBlow(GameTestHelper ctx) {
        floor(ctx);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 1, 2, 4);
        Goblin goblin = ctx.spawn(Goblins.type(Goblin.Kind.OLIVEEAR), new BlockPos(1, 2, 1));
        goblin.setTarget(cow);
        int[] steppedAt = {-1};
        ctx.onEachTick(() -> {
            if (steppedAt[0] < 0 && goblin.windingUp()) {
                steppedAt[0] = (int) ctx.getTick();
                BlockPos away = ctx.absolutePos(new BlockPos(6, 2, 6));
                cow.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
            }
            // The swing is over before it can have run after the cow.
            if (steppedAt[0] >= 0 && ctx.getTick() == steppedAt[0] + 20) {
                ctx.assertTrue(cow.getHealth() == cow.getMaxHealth(), "the blow should miss someone who stepped back");
                ctx.succeed();
            }
        });
    }

    @GameTest
    public void everyKindPaysTheOneWhoKillsIt(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX(), at.getY(), at.getZ());
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            int before = profiles.get(player.getUUID()).money(Currencies.GOLD);
            Goblin goblin = ctx.spawnWithNoFreeWill(Goblins.type(kind), 2, 2, 2);
            goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
            ctx.assertTrue(profiles.get(player.getUUID()).money(Currencies.GOLD) > before, kind.id() + " should pay money");
        }
        ctx.assertTrue(Materials.exists("iron_scrap"), "goblins pay in iron scrap");
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
