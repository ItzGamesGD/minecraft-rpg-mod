package dev.itzgamesgd.rpgmod.gametest.quest;

import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.quest.Guide;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/** Decision 0034: the objective moves on when its place is reached, and is kept in the profile. */
public final class GuidanceGameTests {
    private static String target(ServerPlayer player) {
        return QuestModule.guidance().current(player).map(Guide.Stage::target).orElse("none");
    }

    @GameTest
    public void questObjectiveFollowsThePlaces(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        ctx.assertTrue(target(player).equals("forest_village"), "first the village, got " + target(player));
        RpgEvents.post(new PlaceEntered(player, "plains_town"));
        ctx.assertTrue(target(player).equals("forest_village"), "the capital first does not skip the village, got " + target(player));
        RpgEvents.post(new PlaceEntered(player, "forest_village"));
        ctx.assertTrue(target(player).equals("plains_town"), "then the capital, got " + target(player));
        RpgEvents.post(new PlaceEntered(player, "forest_village"));
        ctx.assertTrue(target(player).equals("plains_town"), "coming back changes nothing, got " + target(player));
        RpgEvents.post(new PlaceEntered(player, "plains_town"));
        ctx.assertTrue(target(player).equals("none"), "then nothing is left, got " + target(player));
        ctx.getLevel().getServer().getCommands().performPrefixedCommand(
                ctx.getLevel().getServer().createCommandSourceStack().withSuppressedOutput(), "rpgmod quest reset " + player.getScoreboardName());
        ctx.assertTrue(target(player).equals("forest_village"), "the command starts over, got " + target(player));
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
