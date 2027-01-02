package dev.itzgamesgd.rpgmod.gametest.level;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.StatusLine;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Decision 0048: experience from content, what a level and a point give, and that both stay with the player. */
public final class GrowthGameTests {
    /** A swordsman, so high up that the mobs of other tests do not come after them. */
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight at the training yard has taught the first skill (decision 0111), so a skill point has somewhere to go.
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 80, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static void run(GameTestHelper ctx, String command) {
        MinecraftServer server = ctx.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static StatusLine line(ServerPlayer player) {
        return Status.current().line(player).orElseThrow();
    }

    private static double shown(ServerPlayer player, Stat stat) {
        return Status.current().view(player).orElseThrow().growth().stats().stream().filter(s -> s.stat() == stat).findFirst().orElseThrow().value();
    }

    /** As a press on the plus button does. */
    private static void spend(ServerPlayer player, Stat stat) {
        Status.current().screen().handler().handle(player, Status.SPEND, stat.id());
    }

    @GameTest
    public void aKillGivesExperienceAndEnoughOfItALevel(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        player.setHealth(12);
        var mob = EntityTypes.EVOKER.create(ctx.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        mob.snapTo(player.getX() + 2, player.getY(), player.getZ(), 0, 0);
        ctx.getLevel().addFreshEntity(mob);
        mob.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        // 60 from an evoker: 30 for level 2, and 30 of the 50 for level 3. Three points for stats and one for skills.
        StatusLine line = line(player);
        ctx.assertTrue(line.level() == 2 && line.experience() == 30 && line.needed() == 50 && line.points() == 4, "the line is " + line);
        ctx.assertTrue(player.getMaxHealth() == 22 && player.getHealth() == 14, "a level gives 2 health to use, is " + player.getHealth() + " of " + player.getMaxHealth());
        ctx.assertTrue(line.maxMana() == 105, "a level gives 5 mana, is " + line.maxMana());
        leave(ctx, player);
    }

    @GameTest
    public void pointsGoWhereThePlayerPutsThem(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        double attack = shown(player, Stat.ATTACK);
        double swing = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        spend(player, Stat.ATTACK);
        ctx.assertTrue(shown(player, Stat.ATTACK) == attack, "there is no point to spend yet");
        run(ctx, "rpgmod level set " + player.getScoreboardName() + " 3");
        for (Stat stat : Stat.values()) spend(player, stat);
        spend(player, Stat.ATTACK);
        StatusView view = Status.current().view(player).orElseThrow();
        ctx.assertTrue(view.growth().points() == 0, "six points at level 3 and all are spent, left " + view.growth().points());
        ctx.assertTrue(Math.abs(shown(player, Stat.ATTACK) - attack - 0.7) < 0.001, "two levels and one point of attack, is " + shown(player, Stat.ATTACK));
        ctx.assertTrue(Math.abs(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - swing - 0.7) < 0.001, "the blow has to be as strong as it says");
        ctx.assertTrue(player.getMaxHealth() == 25 && view.body().maxMana() == 115, "health and mana are " + view.body());
        ctx.assertTrue(Math.abs(shown(player, Stat.HEALTH_REGEN) - 1.1) < 0.001 && Math.abs(shown(player, Stat.MANA_REGEN) - 4.2) < 0.001, "the recoveries are " + view.growth());
        ctx.assertTrue(player.getAttribute(Attributes.ARMOR).getModifiers().stream().anyMatch(m -> Math.abs(m.amount() - 0.3) < 0.001), "a point of defense is on the player");
        leave(ctx, player);
    }

    @GameTest
    public void growthStaysThroughLeavingAndDying(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        run(ctx, "rpgmod level set " + player.getScoreboardName() + " 5");
        ctx.assertTrue(player.getMaxHealth() == 28 && player.getHealth() == 28, "level 5 has 28 health, is " + player.getHealth());
        // What the game writes down when someone leaves and reads when they come back.
        TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        player.saveWithoutId(saved);
        server.getPlayerList().remove(player);
        ServerPlayer back = SurvivalPlayer.join(ctx, player.getGameProfile());
        back.load(TagValueInput.create(ProblemReporter.DISCARDING, back.registryAccess(), saved.buildResult()));
        ctx.assertTrue(back.getMaxHealth() == 28 && back.getHealth() == 28, "back with " + back.getHealth() + " of " + back.getMaxHealth());
        ctx.assertTrue(line(back).level() == 5, "the level is " + line(back).level());
        ServerPlayer again = server.getPlayerList().respawn(back, false, Entity.RemovalReason.KILLED);
        ctx.assertTrue(again.getMaxHealth() == 28 && again.getHealth() == 28, "after death " + again.getHealth() + " of " + again.getMaxHealth());
        leave(ctx, again);
    }

    @GameTest
    public void contentCanAskForALevelAndTheHighestTakesNoMore(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        var third = Rules.condition(JsonParser.parseString("{\"type\": \"rpgmod:level_at_least\", \"level\": 3}"), "when");
        var much = Rules.effects(List.of(JsonParser.parseString("{\"type\": \"rpgmod:give_experience\", \"amount\": 1000000}")), "effects");
        ctx.assertTrue(!third.test(player), "a new player is not level 3");
        ctx.assertTrue(Rules.apply(much, player).isPresent(), "the player should read what they got");
        ctx.assertTrue(third.test(player) && line(player).needed() == 0, "everything at once leads to the top, is " + line(player));
        ctx.assertTrue(Rules.apply(much, player).isEmpty(), "there is nothing more to gather experience for");
        leave(ctx, player);
    }
}
