package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.mob.WarBanner;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
        landABlow(ctx, 0);
    }

    @GameTest(maxTicks = 200)
    public void everyKindFinallyLandsABlowSecondEight(GameTestHelper ctx) {
        landABlow(ctx, 8);
    }

    @GameTest(maxTicks = 200)
    public void everyKindFinallyLandsABlowThirdEight(GameTestHelper ctx) {
        ctx.assertTrue(Goblin.Kind.values().length <= 24, "the kinds beyond the twenty-fourth need a test of their own");
        landABlow(ctx, 16);
    }

    /**
     * Eight kinds from the given one on: four from one side, four from the other, all of them on the test's own ground,
     * as nothing moves beyond it. No two share a place, or the broad ones shove the others and their cows away.
     */
    private static void landABlow(GameTestHelper ctx, int first) {
        floor(ctx);
        var cows = new java.util.EnumMap<Goblin.Kind, LivingEntity>(Goblin.Kind.class);
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            int place = kind.ordinal() - first;
            if (place < 0 || place >= 8) continue;
            int x = place % 4 * 2;
            boolean south = place >= 4;
            var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, x, 2, south ? 4 : 3);
            Goblin goblin = ctx.spawn(Goblins.type(kind), new BlockPos(x, 2, south ? 7 : 0));
            goblin.setPersistenceRequired();
            goblin.setTarget(cow);
            cows.put(kind, cow);
        }
        ctx.succeedWhen(() -> cows.forEach((kind, cow) -> ctx.assertTrue(cow.getHealth() < cow.getMaxHealth(), "still waiting for a blow of the " + kind.id())));
    }

    @GameTest(maxTicks = 200)
    public void steppingBackDuringTheWindUpAvoidsTheBlow(GameTestHelper ctx) {
        floor(ctx);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 1, 2, 4);
        Goblin goblin = ctx.spawn(Goblins.type(Goblin.Kind.OLIVEEAR), new BlockPos(1, 2, 1));
        goblin.keepPlain();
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

    // ---- what only one kind does (decision 0082)

    /** One of a kind and a cow as far away as it says, both back in their places until it does what only it does. */
    private static Goblin habit(GameTestHelper ctx, Goblin.Kind kind, double distance, boolean rooted, java.util.function.BiConsumer<Goblin, LivingEntity> atItsEnd) {
        floor(ctx);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 3, 2, 6);
        Goblin goblin = ctx.spawn(Goblins.type(kind), new BlockPos(3, 2, 1));
        goblin.setPersistenceRequired();
        if (rooted) goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        Vec3 there = cow.position();
        boolean[] seen = {false, false};
        ctx.onEachTick(() -> {
            if (seen[1]) return;
            if (goblin.doing().isEmpty()) {
                if (seen[0]) {
                    seen[1] = true;
                    atItsEnd.accept(goblin, cow);
                    return;
                }
                cow.setHealth(40);
                cow.snapTo(there);
                goblin.snapTo(there.x, there.y, there.z - distance, 0, 0);
                goblin.setTarget(cow);
            } else seen[0] = true;
        });
        return goblin;
    }

    /** Every blow of it meets, for as much as its file says. */
    private static void hurts(GameTestHelper ctx, Goblin.Kind kind, double distance, boolean rooted) {
        double[] times = {0};
        Goblin one = habit(ctx, kind, distance, rooted, (goblin, cow) -> {
            double damage = goblin.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) * times[0];
            ctx.assertTrue(damage > 0 && Math.abs(40 - cow.getHealth() - damage) < 0.01, kind.id() + " should hurt for " + damage + ", did " + (40 - cow.getHealth()));
            goblin.discard();
            ctx.succeed();
        });
        ctx.onEachTick(() -> one.doing().ifPresent(doing -> times[0] = doing.attack().blows().stream().mapToDouble(blow -> blow.damage()).sum()));
    }

    @GameTest(maxTicks = 300)
    public void theMossearLeapsAtWhoeverIsAFewStepsAway(GameTestHelper ctx) {
        hurts(ctx, Goblin.Kind.MOSSEAR, 4, false);
    }

    @GameTest(maxTicks = 300)
    public void theOliveearStrikesTwice(GameTestHelper ctx) {
        hurts(ctx, Goblin.Kind.OLIVEEAR, 1.8, false);
    }

    @GameTest(maxTicks = 300)
    public void theCoinpouchHopsBackAndStrikesFarther(GameTestHelper ctx) {
        habit(ctx, Goblin.Kind.COINPOUCH, 1.8, false, (goblin, cow) -> {
            ctx.assertTrue(goblin.distanceTo(cow) > 3, "it has hopped back, it is " + goblin.distanceTo(cow) + " away");
            ctx.assertTrue(cow.getHealth() < 40, "and reaches them from there");
            goblin.discard();
            ctx.succeed();
        });
    }

    @GameTest(maxTicks = 400)
    public void theBanditThrowsAKnife(GameTestHelper ctx) {
        hurts(ctx, Goblin.Kind.BANDIT, 5, true);
    }

    @GameTest(maxTicks = 400)
    public void everyThirdBlowOfTheDeputyIsHeavy(GameTestHelper ctx) {
        floor(ctx);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 3, 2, 4);
        Goblin deputy = ctx.spawn(Goblins.type(Goblin.Kind.BANDIT_DEPUTY), new BlockPos(3, 2, 2));
        Vec3 there = cow.position();
        StringBuilder all = new StringBuilder();
        boolean[] was = {false, false};
        ctx.onEachTick(() -> {
            cow.setHealth(cow.getMaxHealth());
            cow.snapTo(there);
            deputy.setTarget(cow);
            if (deputy.windingUp() && !was[0]) all.append('a');
            if (deputy.doing().isPresent() && !was[1]) {
                all.append('H');
                ctx.assertFalse(deputy.doing().get().next().orElseThrow().parryable(), "nobody turns the heavy one aside");
            }
            was[0] = deputy.windingUp();
            was[1] = deputy.doing().isPresent();
            if (all.length() < 6) return;
            ctx.assertTrue(all.toString().equals("aaHaaH"), "two usual ones and a heavy one, not " + all);
            deputy.discard();
            ctx.succeed();
        });
    }

    /** It takes a moment, and whoever strikes it meanwhile stops it. */
    @GameTest(maxTicks = 800)
    public void theCaptainCallsTheOthersUnlessItIsStruck(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(7, 2, 7));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setPermanentlyInvulnerable(true);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 1, 2, 6);
        Goblin captain = ctx.spawn(Goblins.type(Goblin.Kind.CAPTAIN), new BlockPos(5, 2, 1));
        captain.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        Goblin other = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.MOSSEAR), 2, 2, 1);
        other.setHealth(4);
        int[] calls = {0};
        boolean[] was = {false};
        ctx.onEachTick(() -> {
            captain.setTarget(cow);
            boolean now = captain.doing().isPresent();
            if (now && !was[0]) calls[0]++;
            was[0] = now;
            if (calls[0] == 1 && now && captain.doing().get().into() == 20) {
                captain.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1);
                ctx.assertTrue(captain.staggered() && captain.doing().isEmpty(), "whoever strikes it stops it");
            }
            if (calls[0] == 1) ctx.assertTrue(other.getHealth() == 4 && other.getActiveEffects().isEmpty(), "and nobody has heard it");
            if (calls[0] < 2 || now) return;
            ctx.assertTrue(other.getHealth() > 8 && !other.getActiveEffects().isEmpty(), "the second time it gets through: " + other.getHealth() + ", " + other.getActiveEffects());
            ctx.getLevel().getServer().getPlayerList().remove(player);
            captain.discard();
            ctx.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void theStoneInItBurstsOnceItHasFallen(GameTestHelper ctx) {
        floor(ctx);
        List<ServerPlayer> players = new ArrayList<>();
        for (int z : new int[] {3, 7}) {
            ServerPlayer player = SurvivalPlayer.join(ctx);
            PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
            BlockPos at = ctx.absolutePos(new BlockPos(2, 2, z));
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            player.setHealth(20);
            players.add(player);
        }
        Goblin goblin = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.STONETOUCHED), 2, 2, 2);
        goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(players.getFirst()), 1000);
        ctx.runAfterDelay(12, () -> ctx.assertTrue(players.getFirst().getHealth() == 20, "there is time to leave"));
        ctx.runAfterDelay(24, () -> {
            ctx.assertTrue(Math.abs(20 - players.getFirst().getHealth() - 4) < 0.01, "whoever stays is hurt for 4, was for " + (20 - players.getFirst().getHealth()));
            ctx.assertTrue(players.getLast().getHealth() == 20, "whoever is a few steps away is not");
            players.forEach(player -> ctx.getLevel().getServer().getPlayerList().remove(player));
            ctx.succeed();
        });
    }

    @GameTest(maxTicks = 500)
    public void withoutItsArmorTheStonecladLeaps(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        BlockPos at = ctx.absolutePos(new BlockPos(7, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setPermanentlyInvulnerable(true);
        Goblin goblin = ctx.spawn(Goblins.type(Goblin.Kind.STONECLAD), new BlockPos(2, 2, 1));
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 2, 2, 6);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        cow.setHealth(40);
        Vec3 there = cow.position();
        Vec3 from = goblin.position();
        boolean[] leapt = {false};
        double[] high = {0};
        ctx.onEachTick(() -> {
            goblin.setTarget(cow);
            if (goblin.doing().isEmpty() && !leapt[0]) {
                cow.snapTo(there);
                goblin.snapTo(from);
                if (goblin.tickCount < 40) return;
                if (!goblin.broken()) {
                    goblin.damageCooldownTime = 0;
                    goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), goblin.getMaxHealth() * 0.7F);
                    ctx.assertTrue(goblin.broken(), "its armor should burst");
                    cow.setHealth(40);
                }
                return;
            }
            ctx.assertTrue(goblin.broken(), "not before its armor is gone");
            leapt[0] = true;
            high[0] = Math.max(high[0], goblin.getY() - from.y);
            if (goblin.doing().isPresent()) return;
            ctx.assertTrue(high[0] > 1.5, "it leaps, " + high[0] + " blocks high");
            ctx.assertTrue(goblin.distanceTo(cow) < 3, "and comes down beside them, " + goblin.distanceTo(cow) + " away");
            ctx.assertTrue(40 - cow.getHealth() > 7, "which hurts, for " + (40 - cow.getHealth()));
            ctx.getLevel().getServer().getPlayerList().remove(player);
            goblin.discard();
            ctx.succeed();
        });
    }

    // ---- what the orcs do (decision 0091)

    @GameTest(maxTicks = 400)
    public void theWarriorOfTheOrcsSwingsAxeWithBothHands(GameTestHelper ctx) {
        hurts(ctx, Goblin.Kind.ORC_WARRIOR, 3, false);
    }

    @GameTest(maxTicks = 400)
    public void theJavelinFlies(GameTestHelper ctx) {
        hurts(ctx, Goblin.Kind.ORC_JAVELIN, 5, true);
    }

    @GameTest(maxTicks = 60)
    public void nothingPushesTheWarriorOfTheOrcs(GameTestHelper ctx) {
        floor(ctx);
        Goblin orc = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.ORC_WARRIOR), 3, 2, 3);
        orc.knockback(1, 1, 0, ctx.getLevel().damageSources().genericKill(), 1);
        ctx.assertTrue(orc.getDeltaMovement().horizontalDistance() < 0.01, "it stays where it is, not " + orc.getDeltaMovement());
        ctx.succeed();
    }

    /** From the front nearly nothing gets past the shield, until a parry has lowered it; from behind everything does. */
    @GameTest(maxTicks = 60)
    public void theShieldStopsWhatComesFromTheFront(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        player.setPermanentlyInvulnerable(true);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 3, 2, 7);
        Goblin orc = ctx.spawn(Goblins.type(Goblin.Kind.ORC_SHIELD), new BlockPos(3, 2, 3));
        orc.setNoAi(true);
        orc.setTarget(cow);
        double plain = struck(ctx, orc, player, 1, 20);
        double front = struck(ctx, orc, player, 5, 20);
        ctx.assertTrue(plain > 15, "from behind it is hurt for " + plain);
        ctx.assertTrue(front < plain * 0.2, "from the front only for " + front);
        orc.stagger(dev.itzgamesgd.rpgmod.combat.moves.Staggers.Cause.PARRY, 40, 1);
        double open = struck(ctx, orc, player, 5, 20);
        ctx.assertTrue(open > plain * 0.9, "after a parry the shield is down: " + open);
        ctx.getLevel().getServer().getPlayerList().remove(player);
        orc.discard();
        ctx.succeed();
    }

    /** Decision 0094: nothing gets through its front unless a parry has shaken it, but whoever goes round it is behind it before it has turned. */
    @GameTest(maxTicks = 100)
    public void oneGoesRoundTheKeeper(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        player.setPermanentlyInvulnerable(true);
        Goblin keeper = ctx.spawn(Goblins.type(Goblin.Kind.RUIN_KEEPER), new BlockPos(3, 2, 3));
        keeper.setNoAi(true);
        double behind = struck(ctx, keeper, player, 1, 20);
        double front = struck(ctx, keeper, player, 5, 20);
        ctx.assertTrue(behind > 15 && front < behind * 0.2, "from behind " + behind + ", from the front " + front);
        keeper.stagger(dev.itzgamesgd.rpgmod.combat.moves.Staggers.Cause.PARRY, 40, 1);
        double open = struck(ctx, keeper, player, 5, 20);
        ctx.assertTrue(open > behind * 0.9, "after a parry its front is open for a moment: " + open);
        keeper.discard();
        Goblin other = ctx.spawn(Goblins.type(Goblin.Kind.RUIN_KEEPER), new BlockPos(3, 2, 3));
        other.keepPlain();
        Vec3 stands = other.position();
        int[] ticks = {0};
        double[] most = {0};
        ctx.onEachTick(() -> {
            other.setPos(stands);
            other.setTarget(player);
            // Round it as fast as somebody walks, two and a half blocks away.
            double angle = ++ticks[0] * 4.3 / 20 / 2.5;
            player.snapTo(stands.x + Math.sin(angle) * 2.5, stands.y, stands.z + Math.cos(angle) * 2.5);
            double to = Math.toDegrees(Math.atan2(-(player.getX() - stands.x), player.getZ() - stands.z));
            double off = Math.abs(net.minecraft.util.Mth.wrapDegrees(to - other.yBodyRot));
            if (other.striking() == 1) ctx.assertTrue(off < 60, "it strikes at whoever is behind it, " + off);
            if (ticks[0] > 20) most[0] = Math.max(most[0], off);
            if (ticks[0] < 70) return;
            ctx.assertTrue(most[0] > 95, "nobody gets behind it: at most " + most[0] + " degrees from where it faces");
            ctx.getLevel().getServer().getPlayerList().remove(player);
            other.discard();
            ctx.succeed();
        });
    }

    /** What a blow from that row takes from it while it faces south. */
    private static double struck(GameTestHelper ctx, Goblin orc, ServerPlayer player, int z, float damage) {
        BlockPos at = ctx.absolutePos(new BlockPos(3, 2, z));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        orc.setYRot(0);
        orc.setYBodyRot(0);
        orc.damageCooldownTime = 0;
        float before = orc.getHealth();
        orc.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), damage);
        return before - orc.getHealth();
    }

    /** It rouses those around it until a few blows have brought it down, and is not set up twice. */
    @GameTest(maxTicks = 700)
    public void theBannerOfTheCenturionRousesTheOthersUntilItFalls(GameTestHelper ctx) {
        floor(ctx);
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(7, 2, 7));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setPermanentlyInvulnerable(true);
        var cow = ctx.spawnWithNoFreeWill(EntityTypes.COW, 0, 2, 7);
        // One of its other blows would be the end of a usual cow, and of the fight.
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        Goblin centurion = ctx.spawn(Goblins.type(Goblin.Kind.ORC_CENTURION), new BlockPos(5, 2, 1));
        centurion.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        Goblin other = ctx.spawnWithNoFreeWill(Goblins.type(Goblin.Kind.ORC_WARRIOR), 1, 2, 1);
        int[] fellAt = {-1};
        ctx.onEachTick(() -> {
            centurion.setTarget(cow);
            cow.setHealth(cow.getMaxHealth());
            if (fellAt[0] < 0 && centurion.banner().isPresent() && other.roused()) {
                ctx.assertTrue(centurion.roused(), "it stands under it as well");
                var banner = centurion.banner().get();
                for (int i = 0; i < WarBanner.BLOWS; i++) {
                    ctx.assertTrue(banner.isAlive(), "it takes " + WarBanner.BLOWS + " blows, not " + i);
                    banner.damageCooldownTime = 0;
                    banner.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 500);
                }
                ctx.assertTrue(centurion.banner().isEmpty(), "then it is down");
                fellAt[0] = (int) ctx.getTick();
            }
            if (fellAt[0] < 0 || ctx.getTick() < fellAt[0] + 20) return;
            ctx.assertTrue(!other.roused() && !centurion.roused(), "and nobody is roused any more");
            ctx.getLevel().getServer().getPlayerList().remove(player);
            centurion.discard();
            ctx.succeed();
        });
    }
}
