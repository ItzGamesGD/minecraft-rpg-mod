package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: something of a player's stays there on the ground for a while (decision 0102). It hurts no player.
 *
 * @param at    where it was thrown from, and {@code yaw} which way
 * @param angle how wide it is, in degrees
 * @param ticks how long it stays
 * @param look  {@link #FIRE}, {@link #ICE} or {@link #MIST}
 */
public record GroundField(Vec3 at, float yaw, float reach, float angle, int ticks, String look) implements CustomPacketPayload {
    public static final String FIRE = "fire";
    public static final String ICE = "ice";
    public static final String MIST = "mist";
    public static final Type<GroundField> TYPE = new Type<>(RpgIds.id("ground_field"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GroundField> CODEC = StreamCodec.of((buffer, field) -> {
        buffer.writeDouble(field.at.x);
        buffer.writeDouble(field.at.y);
        buffer.writeDouble(field.at.z);
        buffer.writeFloat(field.yaw);
        buffer.writeFloat(field.reach);
        buffer.writeFloat(field.angle);
        buffer.writeVarInt(field.ticks);
        buffer.writeUtf(field.look, 16);
    }, buffer -> new GroundField(new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readVarInt(), buffer.readUtf(16)));
    private static final double SEEN = 48;

    public void show(ServerLevel level) {
        PlayerLookup.around(level, at, SEEN).forEach(player -> ServerPlayNetworking.send(player, this));
    }

    @Override
    public Type<GroundField> type() {
        return TYPE;
    }
}
