package dev.itzgamesgd.rpgmod.gametest;

import dev.itzgamesgd.rpgmod.combat.e1.E1Config;
import dev.itzgamesgd.rpgmod.combat.e1.E1Damage;
import dev.itzgamesgd.rpgmod.combat.e1.E1Data;
import dev.itzgamesgd.rpgmod.combat.e1.EliteActor;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Experiment E1: the data the server actually loaded is valid, and the elite spawns as configured. */
public final class E1GameTests {
    @GameTest
    public void e1DataLoadsWithKnownIds(GameTestHelper ctx) {
        E1Config config = E1Data.load(ctx.getLevel().getServer().getResourceManager());
        List<String> problems = E1Data.checkIds(config);
        ctx.assertTrue(problems.isEmpty(), "E1 ids: " + problems);
        ctx.assertTrue(config.style("parry_groggy").isPresent(), "parry_groggy style is missing");
        ctx.assertTrue(config.style("dodge_counter").isPresent(), "dodge_counter style is missing");
        for (E1Config.Pattern p : config.elite().patterns()) {
            ctx.assertTrue(p.telegraphTicks() == 10, p.id() + " telegraph should be 10 ticks (0.5 s)");
        }
        ctx.succeed();
    }

    @GameTest
    public void eliteSpawnsWithItsOwnAiOff(GameTestHelper ctx) {
        E1Config config = E1Data.load(ctx.getLevel().getServer().getResourceManager());
        Vec3 at = ctx.absoluteVec(new Vec3(1.5, 1.0, 1.5));
        EliteActor elite = EliteActor.spawn(ctx.getLevel(), config.elite(), at, 0.0f, at, 8.0);
        Mob mob = elite.mob();
        ctx.assertTrue(mob.isNoAi(), "the elite's own AI must be off");
        ctx.assertTrue(Math.abs(mob.getMaxHealth() - config.elite().maxHealth()) < 0.01,
                "max health " + mob.getMaxHealth() + " should be " + config.elite().maxHealth());
        ctx.assertTrue(Math.abs(mob.getHealth() - config.elite().maxHealth()) < 0.01, "the elite starts at full health");
        elite.moveForward(3.0);
        ctx.assertTrue(Math.abs(mob.getZ() - (at.z + 3.0)) < 0.01, "yaw 0 moves the elite toward +z");
        elite.remove();
        ctx.succeed();
    }

    /** Combo hits land 6 ticks apart, inside the vanilla hurt cooldown, so E1's damage must skip it. */
    @GameTest
    public void e1DamageSkipsTheHurtCooldown(GameTestHelper ctx) {
        ServerLevel level = ctx.getLevel();
        E1Config config = E1Data.load(level.getServer().getResourceManager());
        Vec3 at = ctx.absoluteVec(new Vec3(1.5, 1, 1.5));
        EliteActor elite = EliteActor.spawn(level, config.elite(), at, 0f, at, 12);
        Mob mob = elite.mob();
        DamageSource strike = E1Damage.source(level, E1Damage.PLAYER_STRIKE, null);
        ctx.assertTrue(strike.is(DamageTypeTags.BYPASSES_COOLDOWN), "player strike must bypass the hurt cooldown");
        ctx.assertTrue(E1Damage.source(level, E1Damage.ELITE_STRIKE, mob).is(DamageTypeTags.BYPASSES_COOLDOWN),
                "elite strike must bypass the hurt cooldown");
        float start = mob.getHealth();
        mob.hurtServer(level, strike, 5f);
        float afterFirst = mob.getHealth();
        mob.hurtServer(level, strike, 5f);
        float afterSecond = mob.getHealth();
        ctx.assertTrue(start - afterFirst > 0, "first hit did no damage");
        ctx.assertTrue(Math.abs((start - afterFirst) - (afterFirst - afterSecond)) < 0.01f,
                "second hit right after the first was cut: " + start + " -> " + afterFirst + " -> " + afterSecond);
        elite.remove();
        ctx.succeed();
    }
}
