package dev.itzgamesgd.rpgmod.gametest;

import dev.itzgamesgd.rpgmod.quest.QuestModule;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Brings a player to where a test begins, however many stages are before that. */
public final class QuestSkips {
    private QuestSkips() {
    }

    /** Ends stages with the operators' command until the player is at this one. */
    public static void to(ServerPlayer player, String quest, int stage) {
        skip(player, () -> QuestModule.quests().current(player).filter(now -> now.quest().getPath().equals(quest) && now.index() == stage).isPresent(), "stage " + stage + " of " + quest);
    }

    /** The same for a stage by its name, as in {@code merchant_road.chaser}. */
    public static void to(ServerPlayer player, String stage) {
        skip(player, () -> QuestModule.quests().reached(player, stage), "stage " + stage);
    }

    /** Ends all there is. */
    public static void over(ServerPlayer player) {
        skip(player, () -> QuestModule.quests().current(player).isEmpty(), "the end");
    }

    private static void skip(ServerPlayer player, BooleanSupplier there, String where) {
        MinecraftServer server = player.level().getServer();
        for (int i = 0; i < 120; i++) {
            if (there.getAsBoolean()) return;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod quest skip " + player.getScoreboardName());
        }
        throw new AssertionError("never got to " + where);
    }
}
