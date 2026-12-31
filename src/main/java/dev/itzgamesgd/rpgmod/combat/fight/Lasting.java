package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Server to client: something is seen on somebody for a while and goes along with them (decision 0102).
 *
 * @param look  {@link #BURN}, {@link #SHOCK} or {@link #BLADE}
 * @param ticks for how long from now on, whatever was said before; 0 if it is over
 */
public record Lasting(int entity, String look, int ticks) implements CustomPacketPayload {
    /** Flames all over them, lightning around them, and a weapon that waits for its next blow. */
    public static final String BURN = "burn";
    public static final String SHOCK = "shock";
    public static final String BLADE = "blade";

    public static final Type<Lasting> TYPE = new Type<>(RpgIds.id("lasting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Lasting> CODEC = StreamCodec.of((buffer, one) -> {
        buffer.writeVarInt(one.entity);
        buffer.writeUtf(one.look, 16);
        buffer.writeVarInt(one.ticks);
    }, buffer -> new Lasting(buffer.readVarInt(), buffer.readUtf(16), buffer.readVarInt()));

    /** To everyone who sees them, and to themselves. */
    public static void on(LivingEntity who, String look, int ticks) {
        Lasting lasting = new Lasting(who.getId(), look, ticks);
        if (who instanceof ServerPlayer self && self.connection != null) ServerPlayNetworking.send(self, lasting);
        PlayerLookup.tracking(who).stream().filter(player -> player != who).forEach(player -> ServerPlayNetworking.send(player, lasting));
    }

    @Override
    public Type<Lasting> type() {
        return TYPE;
    }
}
