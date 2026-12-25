package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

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

    /** Decision 0070: only a weapon that has broken through its limit gets through, and until then every blow pushes back who strikes it. */
    @GameTest(maxTicks = 60)
    public void theStoneHoldsUntilTheWeaponHasBrokenThrough(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Goblin goblin = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.STONECLAD), 1, 2, 3);
        for (WeaponState weapon : new WeaponState[] {new WeaponState(0, false), new WeaponState(10, false)}) {
            GearModule.smithing().set(player, weapon);
            player.setDeltaMovement(Vec3.ZERO);
            ctx.assertTrue(!goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000) && goblin.getHealth() == goblin.getMaxHealth(),
                    "nothing gets through with " + weapon);
            ctx.assertTrue(player.getDeltaMovement().z < -0.3, "who strikes it is pushed back, not by " + player.getDeltaMovement());
        }
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        ctx.assertTrue(goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 10) && goblin.getHealth() < goblin.getMaxHealth(), "now it is hurt");
        ctx.assertTrue(!goblin.broken(), "the first blow does not break it");
        goblin.damageCooldownTime = 0;
        goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), goblin.getMaxHealth() * 0.5F);
        ctx.assertTrue(goblin.isAlive() && goblin.broken() && goblin.staggered(), "at half its health the armor bursts and leaves it open");
        // Decision 0072: then it is a goblin like the others, for everybody.
        GearModule.smithing().set(player, new WeaponState(10, false));
        goblin.damageCooldownTime = 0;
        float before = goblin.getHealth();
        ctx.assertTrue(goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1) && goblin.getHealth() < before, "nothing holds any more");
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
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
            // Nobody can kill it yet.
            if (kind == Goblin.Kind.STONECLAD) continue;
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
