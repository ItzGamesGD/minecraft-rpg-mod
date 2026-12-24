package dev.itzgamesgd.rpgmod.zone.barrier;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The wall around a player, to draw and to walk into. An empty one takes it away. */
public record BarrierWallPayload(List<BarrierGeometry.Wall> wall) implements CustomPacketPayload {
    public static final Type<BarrierWallPayload> TYPE = new Type<>(RpgIds.id("barrier_wall"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BarrierWallPayload> CODEC = StreamCodec.of(BarrierWallPayload::write, BarrierWallPayload::read);
    /** More than any wall within reach has. */
    private static final int MOST = 4096;

    private static void write(RegistryFriendlyByteBuf buffer, BarrierWallPayload payload) {
        buffer.writeVarInt(Math.min(MOST, payload.wall.size()));
        payload.wall.stream().limit(MOST).forEach(w -> {
            buffer.writeVarInt(w.x());
            buffer.writeVarInt(w.z());
            buffer.writeByte(w.faces());
        });
    }

    private static BarrierWallPayload read(RegistryFriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MOST) throw new IllegalArgumentException("a wall of " + count + " columns");
        List<BarrierGeometry.Wall> wall = new ArrayList<>(count);
        for (int i = 0; i < count; i++) wall.add(new BarrierGeometry.Wall(buffer.readVarInt(), buffer.readVarInt(), buffer.readByte()));
        return new BarrierWallPayload(List.copyOf(wall));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
