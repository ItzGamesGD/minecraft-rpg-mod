package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.zone.barrier.Barrier;
import dev.itzgamesgd.rpgmod.zone.barrier.Barriers;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

/** Decision 0039 on a real server. The test world has no regions, so the wall itself is checked in the client test. */
public final class BarrierGameTests {
    @GameTest
    public void barrierStaysAfterTheBanditChiefAndOpensWithItsUnlock(GameTestHelper ctx) {
        var server = ctx.getLevel().getServer();
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles profiles = PlayerProfiles.of(server);
        profiles.reset(player.getUUID());
        Barrier barrier = Barriers.folder().all().values().stream().findFirst().orElseThrow();
        ctx.assertTrue(Barriers.closedTo(player).containsAll(barrier.regions()), "a new player should be kept out, " + Barriers.closedTo(player));
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        Boss boss = Bosses.type(Bosses.Kind.BANDIT_CHIEF).spawn(ctx.getLevel(), at, EntitySpawnReason.COMMAND);
        // Only whoever is near has a part in a kill.
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 180, 0);
        boss.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 100000);
        ctx.assertTrue(!boss.isAlive(), "the boss should die");
        ctx.assertTrue(profiles.get(player.getUUID()).unlocks().contains("bandit_chief_down"), "the kill should be remembered");
        ctx.assertTrue(Barriers.closedTo(player).containsAll(barrier.regions()), "the regions without a story stay closed, " + Barriers.closedTo(player));
        profiles.update(player.getUUID(), p -> p.withUnlock("outer_regions_open"));
        ctx.assertTrue(Barriers.closedTo(player).isEmpty(), "nothing should be closed any more, " + Barriers.closedTo(player));
        server.getPlayerList().remove(player);
        ctx.succeed();
    }
}
