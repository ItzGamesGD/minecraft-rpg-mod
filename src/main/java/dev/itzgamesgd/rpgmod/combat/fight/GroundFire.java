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
 * Server to client: a player's fire burns there on the ground (decision 0102). It hurts no player.
 *
 * @param at    where it was thrown from, and {@code yaw} which way
 * @param angle how wide it is, in degrees
 * @param ticks how long it burns
 */
public record GroundFire(Vec3 at, float yaw, float reach, float angle, int ticks) implements CustomPacketPayload {
    public static final Type<GroundFire> TYPE = new Type<>(RpgIds.id("ground_fire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GroundFire> CODEC = StreamCodec.of((buffer, fire) -> {
        buffer.writeDouble(fire.at.x);
        buffer.writeDouble(fire.at.y);
        buffer.writeDouble(fire.at.z);
        buffer.writeFloat(fire.yaw);
        buffer.writeFloat(fire.reach);
        buffer.writeFloat(fire.angle);
        buffer.writeVarInt(fire.ticks);
    }, buffer -> new GroundFire(new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readVarInt()));
    private static final double SEEN = 48;

    public void show(ServerLevel level) {
        PlayerLookup.around(level, at, SEEN).forEach(player -> ServerPlayNetworking.send(player, this));
    }

    @Override
    public Type<GroundFire> type() {
        return TYPE;
    }
}
