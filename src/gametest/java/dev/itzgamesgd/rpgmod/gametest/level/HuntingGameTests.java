package dev.itzgamesgd.rpgmod.gametest.level;

import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;

/** Decision 0023: real mobs killed by real server players. */
public final class HuntingGameTests {
    private static ServerPlayer hunter(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        var at = ctx.absolutePos(net.minecraft.core.BlockPos.ZERO);
        player.snapTo(at.getX(), at.getY(), at.getZ());
        return player;
    }

    private static int money(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).money(Currencies.GOLD);
    }

    private static <M extends Mob> M spawn(GameTestHelper ctx, EntityType<M> type) {
        return ctx.spawnWithNoFreeWill(type, 1, 2, 1);
    }

    private static void hit(GameTestHelper ctx, Mob mob, ServerPlayer by, float damage) {
        mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(by), damage);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer... players) {
        for (ServerPlayer player : players) ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void aKillPaysMoneyAndMaterialsIntoTheInventory(GameTestHelper ctx) {
        ServerPlayer player = hunter(ctx);
        // An evoker always gives scrap, so this does not depend on luck.
        hit(ctx, spawn(ctx, EntityTypes.EVOKER), player, 1000);
        ctx.assertTrue(money(player) >= 60 && money(player) <= 90, "an evoker should pay 60 to 90, paid " + money(player));
        int scrap = Materials.count(player.getInventory(), "iron_scrap");
        ctx.assertTrue(scrap >= 12 && scrap <= 16, "an evoker should give 12 to 16 scrap, gave " + scrap);
        leave(ctx, player);
    }

    @GameTest
    public void everyoneWhoFoughtIsPaidAndBystandersAreNot(GameTestHelper ctx) {
        ServerPlayer first = hunter(ctx);
        ServerPlayer last = hunter(ctx);
        ServerPlayer bystander = hunter(ctx);
        Mob mob = spawn(ctx, EntityTypes.EVOKER);
        hit(ctx, mob, first, 2);
        hit(ctx, mob, last, 1000);
        for (ServerPlayer player : new ServerPlayer[] {first, last}) {
            ctx.assertTrue(money(player) >= 60, "both fighters should be paid in full");
            ctx.assertTrue(Materials.count(player.getInventory(), "iron_scrap") >= 12, "both fighters should get their own scrap");
        }
        ctx.assertTrue(money(bystander) == 0, "someone who did nothing should get nothing");
        leave(ctx, first, last, bystander);
    }

    @GameTest
    public void aWoundedMobThatFallsToItsDeathStillPays(GameTestHelper ctx) {
        ServerPlayer player = hunter(ctx);
        Mob mob = spawn(ctx, EntityTypes.EVOKER);
        hit(ctx, mob, player, 2);
        mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().fall(), 1000);
        ctx.assertTrue(money(player) > 0, "the last blow should not have to be the player's");
        Mob untouched = spawn(ctx, EntityTypes.EVOKER);
        int before = money(player);
        untouched.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().fall(), 1000);
        ctx.assertTrue(money(player) == before, "a mob no player touched should pay nobody");
        leave(ctx, player);
    }

    @GameTest
    public void harmlessMobsAndFarAwayFightersPayNothing(GameTestHelper ctx) {
        ServerPlayer player = hunter(ctx);
        hit(ctx, spawn(ctx, EntityTypes.COW), player, 1000);
        ctx.assertTrue(money(player) == 0, "a cow should pay nothing");
        Mob mob = spawn(ctx, EntityTypes.EVOKER);
        hit(ctx, mob, player, 2);
        player.snapTo(mob.getX() + KillCredits.RANGE + 5, mob.getY(), mob.getZ());
        mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().fall(), 1000);
        ctx.assertTrue(money(player) == 0, "a fighter who went far away should get nothing");
        leave(ctx, player);
    }
}
