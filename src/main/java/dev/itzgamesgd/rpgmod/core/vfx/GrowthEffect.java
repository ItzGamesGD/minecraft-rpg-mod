package dev.itzgamesgd.rpgmod.core.vfx;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Broadcast from server to nearby clients whenever a player triggers a growth moment so both the player
 * and onlookers see the world-space particles and 3D effect models (~1 s).
 */
public record GrowthEffect(Kind kind, int entityId, Vec3 at, int color, String variant) implements CustomPacketPayload {
    public enum Kind {
        ENHANCE,
        BREAKTHROUGH,
        RUNE_EQUIP,
        RUNE_UNEQUIP,
        RUNE_COMBINE,
        LEVEL_UP
    }

    public static final Type<GrowthEffect> TYPE = new Type<>(RpgIds.id("growth_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GrowthEffect> CODEC = StreamCodec.of(GrowthEffect::write, GrowthEffect::read);

    private static void write(RegistryFriendlyByteBuf buffer, GrowthEffect effect) {
        buffer.writeByte(effect.kind.ordinal());
        buffer.writeVarInt(effect.entityId);
        buffer.writeDouble(effect.at.x);
        buffer.writeDouble(effect.at.y);
        buffer.writeDouble(effect.at.z);
        buffer.writeInt(effect.color);
        buffer.writeUtf(effect.variant == null ? "" : effect.variant, 32);
    }

    private static GrowthEffect read(RegistryFriendlyByteBuf buffer) {
        int ordinal = buffer.readByte();
        Kind[] kinds = Kind.values();
        Kind kind = ordinal >= 0 && ordinal < kinds.length ? kinds[ordinal] : Kind.ENHANCE;
        return new GrowthEffect(kind, buffer.readVarInt(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readInt(), buffer.readUtf(32));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
