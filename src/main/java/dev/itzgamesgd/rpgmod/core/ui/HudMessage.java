package dev.itzgamesgd.rpgmod.core.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: this part of the display now shows these values, or nothing. */
public record HudMessage(Identifier hud, Optional<Tag> values) implements CustomPacketPayload {
    public static final Type<HudMessage> TYPE = new Type<>(RpgIds.id("hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HudMessage> CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, HudMessage::hud,
            ByteBufCodecs.optional(ByteBufCodecs.TRUSTED_TAG), HudMessage::values, HudMessage::new);

    @Override
    public Type<HudMessage> type() {
        return TYPE;
    }
}
