package dev.itzgamesgd.rpgmod.combat.moves;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player pressed a move's key. The server decides whether anything comes of it.
 *
 * @param forward 1 while walking ahead, -1 back, 0 neither; only a dodge reads it
 * @param right   1 while walking right, -1 left, 0 neither
 */
public record MovePress(boolean parry, int forward, int right) implements CustomPacketPayload {
    public static final Type<MovePress> TYPE = new Type<>(RpgIds.id("move_press"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MovePress> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, MovePress::parry, ByteBufCodecs.VAR_INT, MovePress::forward,
            ByteBufCodecs.VAR_INT, MovePress::right, MovePress::new);

    public MovePress {
        forward = Integer.signum(forward);
        right = Integer.signum(right);
    }

    @Override
    public Type<MovePress> type() {
        return TYPE;
    }
}
