package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Something of a fight that is seen for a moment; clients near by draw it themselves (decision 0082).
 *
 * @param entity whom it belongs to, or whom a blow has met
 * @param by     whose blow it was
 * @param yaw    which way it goes, and {@code pitch} how far down
 * @param tilt   how far it leans to the side, in degrees; below 0 it goes from the left to the right
 * @param size   how far it reaches, in blocks; of a wave to either side
 * @param spread how wide it is: of a cut in degrees, of a thrust in blocks; of a wave how far it has come in this tick;
 *               of what comes in pieces how many there are
 * @param look   the name of its picture (decision 0087), or empty if it is only light
 */
public record Effect(Kind kind, int entity, int by, Vec3 at, float yaw, float pitch, float tilt, float size, float spread, int color, String look) implements CustomPacketPayload {
    public enum Kind {
        /** A blade drawn through the air. */
        SLASH,
        /** The same, straight ahead. */
        THRUST,
        /** What a blade has thrown off, on its way. */
        WAVE,
        /** Something heavy meets the ground. */
        SLAM,
        /** A weapon flashes before a blow. */
        GLINT,
        /** A blow has met them. */
        HIT,
        /** The same, and it was a strong one. */
        HEAVY_HIT,
        /** A guard has turned one aside. */
        PARRY,
        /** Somebody is suddenly gone, or suddenly there. */
        VANISH,
        /** What a dash has left behind it, from where it was a tick ago to as far as its size. */
        TRAIL,
        /** Something great is about to come down there: a ring as far as it reaches, and one that closes in. */
        FALLS,
        /** Lightning from there as far as its size (decision 0102, as all that follow). */
        BOLT,
        /** Fire that runs around somebody. */
        WHIRL,
        /** Something runs out over the ground to all sides, as far as its size: cracks, or lightning. */
        GROUND,
        /** So many pillars of fire out of the ground around there. */
        PILLARS,
        /** Streaks beside somebody who shoots ahead, from behind them to as far as its size. */
        RUSH,
        /** The air bursts apart around a blade that goes as far as its size. */
        PIERCE,
        /** What burns or crackles on along the way of a dash, as {@link #TRAIL}. */
        WAKE,
        /** So many spikes of ice out of the ground, as far as its size and as many degrees wide as it leans: with 0 all of them on one spot (decision 0103, as all that follow). */
        SPIKES,
        /** Cold that is blown out over the ground, as far as its size and as many degrees wide as it leans. */
        BREATH,
        /** Air that is drawn to this spot from as far as its size. */
        VORTEX,
        /** Wind that goes up around somebody. */
        GALE
    }

    public static final Type<Effect> TYPE = new Type<>(RpgIds.id("effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Effect> CODEC = StreamCodec.of(Effect::write, Effect::read);
    private static final double SEEN = 48;

    public Effect(Kind kind, int entity, int by, Vec3 at, float yaw, float pitch, float tilt, float size, float spread, int color) {
        this(kind, entity, by, at, yaw, pitch, tilt, size, spread, color, "");
    }

    /** One of its own that leans to no side. */
    public static Effect of(Kind kind, Entity from, Vec3 at, double size, int color) {
        return new Effect(kind, from.getId(), from.getId(), at, from.getYRot(), 0, 0, (float) size, 0, color);
    }

    /** To everyone who is near enough to see it. */
    public void show(ServerLevel level) {
        PlayerLookup.around(level, at, SEEN).forEach(player -> ServerPlayNetworking.send(player, this));
    }

    private static void write(RegistryFriendlyByteBuf buffer, Effect effect) {
        buffer.writeByte(effect.kind.ordinal());
        buffer.writeVarInt(effect.entity);
        buffer.writeVarInt(effect.by);
        buffer.writeDouble(effect.at.x);
        buffer.writeDouble(effect.at.y);
        buffer.writeDouble(effect.at.z);
        buffer.writeFloat(effect.yaw);
        buffer.writeFloat(effect.pitch);
        buffer.writeFloat(effect.tilt);
        buffer.writeFloat(effect.size);
        buffer.writeFloat(effect.spread);
        buffer.writeInt(effect.color);
        buffer.writeUtf(effect.look, 64);
    }

    private static Effect read(RegistryFriendlyByteBuf buffer) {
        return new Effect(Kind.values()[buffer.readByte()], buffer.readVarInt(), buffer.readVarInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readInt(), buffer.readUtf(64));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
