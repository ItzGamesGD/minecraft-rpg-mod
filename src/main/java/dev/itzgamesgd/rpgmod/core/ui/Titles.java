package dev.itzgamesgd.rpgmod.core.ui;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;

/** Large words in the middle of the screen. They stand in front of a fight, so each says how long it needs. */
public final class Titles {
    private Titles() {
    }

    /** @param stay ticks at full strength; it fades for half a second on either side */
    public static void show(ServerPlayer player, Component title, Optional<Component> below, int stay) {
        // The client keeps the times of the last title, so every one brings its own.
        player.connection.send(new ClientboundSetTitlesAnimationPacket(5, stay, 10));
        player.connection.send(new ClientboundSetSubtitleTextPacket(below.orElse(Component.empty())));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}
