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
 * @param look  one of the names below
 * @param ticks for how long from now on, whatever was said before; 0 if it is over
 * @param much  how much of it: heaps of frost, or how far a whirlwind reaches
 */
public record Lasting(int entity, String look, int ticks, float much) implements CustomPacketPayload {
    /** Flames all over them, lightning around them, and a weapon that waits for its next blow. */
    public static final String BURN = "burn";
    public static final String SHOCK = "shock";
    public static final String BLADE = "blade";
    /** Frost that settles on them, a block of ice around them, and a whirlwind they run in (decision 0103). */
    public static final String FROST = "frost";
    public static final String ICE = "ice";
    public static final String GALE = "gale";

    public static final Type<Lasting> TYPE = new Type<>(RpgIds.id("lasting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Lasting> CODEC = StreamCodec.of((buffer, one) -> {
        buffer.writeVarInt(one.entity);
        buffer.writeUtf(one.look, 16);
        buffer.writeVarInt(one.ticks);
        buffer.writeFloat(one.much);
    }, buffer -> new Lasting(buffer.readVarInt(), buffer.readUtf(16), buffer.readVarInt(), buffer.readFloat()));

    /** To everyone who sees them, and to themselves. */
    public static void on(LivingEntity who, String look, int ticks) {
        on(who, look, ticks, 1);
    }

    /** The same, with how much of it there is. */
    public static void on(LivingEntity who, String look, int ticks, float much) {
        Lasting lasting = new Lasting(who.getId(), look, ticks, much);
        if (who instanceof ServerPlayer self && self.connection != null) ServerPlayNetworking.send(self, lasting);
        PlayerLookup.tracking(who).stream().filter(player -> player != who).forEach(player -> ServerPlayNetworking.send(player, lasting));
    }

    @Override
    public Type<Lasting> type() {
        return TYPE;
    }
}
