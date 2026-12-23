package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * One screen of the mod: its id, how the values it shows travel, and what a press does on the server. Made with
 * {@link RpgScreens#register}; the client gives the same type a way to draw it.
 *
 * @param <T> the values the screen shows, for example the player's level, cost and owned materials
 */
public record ScreenType<T>(Identifier id, Codec<T> codec, ActionHandler handler) {
    /**
     * What happens when the player presses something, on the server thread. The words come from the client, so check
     * everything again here: a press says what the player wants, never that it is allowed.
     */
    @FunctionalInterface
    public interface ActionHandler {
        void handle(ServerPlayer player, String action, String argument);
    }
}
