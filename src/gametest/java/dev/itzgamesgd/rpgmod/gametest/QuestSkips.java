package dev.itzgamesgd.rpgmod.gametest;

import dev.itzgamesgd.rpgmod.quest.QuestModule;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Brings a player to where a test begins, however many stages are before that. */
public final class QuestSkips {
    private QuestSkips() {
    }

    /** Ends stages with the operators' command until the player is at this one. */
    public static void to(ServerPlayer player, String quest, int stage) {
        MinecraftServer server = player.level().getServer();
        for (int i = 0; i < 60; i++) {
            if (QuestModule.quests().current(player).filter(now -> now.quest().getPath().equals(quest) && now.index() == stage).isPresent()) return;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod quest skip " + player.getScoreboardName());
        }
        throw new AssertionError("never got to stage " + stage + " of " + quest);
    }
}
