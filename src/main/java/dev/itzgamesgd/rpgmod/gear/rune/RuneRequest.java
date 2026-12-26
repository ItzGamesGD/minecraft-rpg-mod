package dev.itzgamesgd.rpgmod.gear.rune;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player wants to change the rune on the weapon they hold. */
public record RuneRequest() implements CustomPacketPayload {
    public static final Type<RuneRequest> TYPE = new Type<>(RpgIds.id("rune_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RuneRequest> CODEC = StreamCodec.unit(new RuneRequest());

    @Override
    public Type<RuneRequest> type() {
        return TYPE;
    }
}
