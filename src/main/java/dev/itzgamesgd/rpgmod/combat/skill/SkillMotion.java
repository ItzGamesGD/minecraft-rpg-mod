package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.core.RpgIds;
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
 * @param strike ticks until the weapon lands
 * @param ticks  until it is over
 */
public record SkillMotion(int entity, Kind kind, int strike, int ticks) implements CustomPacketPayload {
    /** In files by their names in lower case. */
    public enum Kind {
        /** Up over the head with both hands, and straight down. */
        SMASH,
        /** From one side to the other, level. */
        SWEEP,
        /** The weapon is held up at the sky, and pulled down. */
        CALL;

        static Optional<Kind> of(String name) {
            return Stream.of(values()).filter(kind -> kind.name().toLowerCase(Locale.ROOT).equals(name)).findFirst();
        }
    }

    public static final Type<SkillMotion> TYPE = new Type<>(RpgIds.id("skill_motion"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillMotion> CODEC = StreamCodec.of((buffer, motion) -> {
        buffer.writeVarInt(motion.entity);
        buffer.writeEnum(motion.kind);
        buffer.writeVarInt(motion.strike);
        buffer.writeVarInt(motion.ticks);
    }, buffer -> new SkillMotion(buffer.readVarInt(), buffer.readEnum(Kind.class), buffer.readVarInt(), buffer.readVarInt()));

    /** To the player and to everyone who sees them. */
    static void show(ServerPlayer player, SkillPart.Motion motion) {
        SkillMotion shown = new SkillMotion(player.getId(), motion.kind(), motion.strike() - motion.at(), motion.ticks());
        ServerPlayNetworking.send(player, shown);
        PlayerLookup.tracking(player).stream().filter(other -> other != player).forEach(other -> ServerPlayNetworking.send(other, shown));
    }

    @Override
    public Type<SkillMotion> type() {
        return TYPE;
    }
}
