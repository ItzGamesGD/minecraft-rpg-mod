package dev.itzgamesgd.rpgmod.core.ui;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;

/** Words in the world that only one player sees. They always face the reader and are not saved with the world. */
public class PrivateText extends Display.TextDisplay {
    private final UUID reader;

    /** @param glide how many ticks the client takes to draw it moving */
    public PrivateText(ServerPlayer reader, Component text, int glide) {
        super(EntityTypes.TEXT_DISPLAY, reader.level());
        this.reader = reader.getUUID();
        setText(text);
        setBillboardConstraints(Display.BillboardConstraints.CENTER);
        setPosRotInterpolationDuration(glide);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return player.getUUID().equals(reader) && super.broadcastToPlayer(player);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
