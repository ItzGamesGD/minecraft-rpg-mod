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
 * Where on the ground a blow that cannot be parried will fall. It fills up until it does (decision 0082).
 *
 * @param entity whose it is: once they are stopped, it is gone
 * @param line   whether it is a line that begins there, or else a circle around it
 * @param yaw    which way the line runs
 * @param reach  how long the line is, or the circle's radius
 * @param width  of the line
 * @param ticks  until the blow falls
 * @param stays  for how many ticks something still runs or flies along it from then on
 */
public record GroundMark(int entity, boolean line, Vec3 at, float yaw, float reach, float width, int ticks, int stays) implements CustomPacketPayload {
    public static final Type<GroundMark> TYPE = new Type<>(RpgIds.id("ground_mark"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GroundMark> CODEC = StreamCodec.of(GroundMark::write, GroundMark::read);
    private static final double SEEN = 48;

    public void show(ServerLevel level) {
        PlayerLookup.around(level, at, SEEN).forEach(player -> ServerPlayNetworking.send(player, this));
    }

    private static void write(RegistryFriendlyByteBuf buffer, GroundMark mark) {
        buffer.writeVarInt(mark.entity);
        buffer.writeBoolean(mark.line);
        buffer.writeDouble(mark.at.x);
        buffer.writeDouble(mark.at.y);
        buffer.writeDouble(mark.at.z);
        buffer.writeFloat(mark.yaw);
        buffer.writeFloat(mark.reach);
        buffer.writeFloat(mark.width);
        buffer.writeVarInt(mark.ticks);
        buffer.writeVarInt(mark.stays);
    }

    private static GroundMark read(RegistryFriendlyByteBuf buffer) {
        return new GroundMark(buffer.readVarInt(), buffer.readBoolean(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readVarInt(), buffer.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
