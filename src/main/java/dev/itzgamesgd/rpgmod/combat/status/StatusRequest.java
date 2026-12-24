package dev.itzgamesgd.rpgmod.combat.status;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player wants to see the status window. */
public record StatusRequest() implements CustomPacketPayload {
    public static final Type<StatusRequest> TYPE = new Type<>(RpgIds.id("status_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatusRequest> CODEC = StreamCodec.unit(new StatusRequest());

    @Override
    public Type<StatusRequest> type() {
        return TYPE;
    }
}
