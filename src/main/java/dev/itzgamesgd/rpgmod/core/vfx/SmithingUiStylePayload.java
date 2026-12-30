package dev.itzgamesgd.rpgmod.core.vfx;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Tells a single client to switch its local dev setting for the smithing screen proposal
 * ({@code default}, {@code a}..{@code e}). Never stored in player profile data.
 */
public record SmithingUiStylePayload(String proposal) implements CustomPacketPayload {
    public static final Type<SmithingUiStylePayload> TYPE = new Type<>(RpgIds.id("smithing_ui_style"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SmithingUiStylePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUtf(payload.proposal, 16),
            buf -> new SmithingUiStylePayload(buf.readUtf(16)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
