package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server to client: somebody begins a skill, and this is how their body and their weapon go through it (decision 0101).
 *
 * @param strikes ticks until the weapon lands, each time that it does
 * @param ticks   until it is over
 */
public record SkillMotion(int entity, Kind kind, List<Integer> strikes, int ticks) implements CustomPacketPayload {
    /** In files by their names in lower case. */
    public enum Kind {
        /** Up over the head with both hands, and straight down. */
        SMASH,
        /** From one side to the other, level. */
        SWEEP,
        /** The weapon is held up at the sky, and pulled down. */
        CALL,
        /** Drawn back beside the hip, and straight ahead with the whole arm (decision 0102, as all that follow). */
        THRUST,
        /** From low behind them up across, the point along the ground. */
        SCOOP,
        /** Around with the whole body and the arm stretched out, once for every strike. */
        WHIRL,
        /** With both hands into the ground; at a second strike it is torn out again. */
        PLANT,
        /** The blade upright before the face, and the other hand goes along it. */
        KINDLE,
        /** Quick cuts, there and back, once for every strike. */
        DOUBLE,
        /** A crouch, and up into the air with the weapon held high; there it waits (decision 0103, as all that follow). */
        RISE,
        /** Headlong down after the point of the weapon. */
        DIVE,
        /** Into the ground with it, and up again from one knee. */
        LAND;

        static Optional<Kind> of(String name) {
            return Stream.of(values()).filter(kind -> kind.name().toLowerCase(Locale.ROOT).equals(name)).findFirst();
        }
    }

    public static final Type<SkillMotion> TYPE = new Type<>(RpgIds.id("skill_motion"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillMotion> CODEC = StreamCodec.of((buffer, motion) -> {
        buffer.writeVarInt(motion.entity);
        buffer.writeEnum(motion.kind);
        buffer.writeVarInt(motion.strikes.size());
        motion.strikes.forEach(buffer::writeVarInt);
        buffer.writeVarInt(motion.ticks);
    }, buffer -> new SkillMotion(buffer.readVarInt(), buffer.readEnum(Kind.class), strikes(buffer), buffer.readVarInt()));

    private static List<Integer> strikes(RegistryFriendlyByteBuf buffer) {
        int many = buffer.readVarInt();
        List<Integer> strikes = new ArrayList<>();
        for (int i = 0; i < many; i++) strikes.add(buffer.readVarInt());
        return List.copyOf(strikes);
    }

    /** The first time. */
    public int strike() {
        return strikes.getFirst();
    }

    /** To the player and to everyone who sees them. */
    static void show(ServerPlayer player, SkillPart.Motion motion) {
        SkillMotion shown = new SkillMotion(player.getId(), motion.kind(), motion.strikes().stream().map(strike -> strike - motion.at()).toList(), motion.ticks());
        ServerPlayNetworking.send(player, shown);
        PlayerLookup.tracking(player).stream().filter(other -> other != player).forEach(other -> ServerPlayNetworking.send(other, shown));
    }

    @Override
    public Type<SkillMotion> type() {
        return TYPE;
    }
}
