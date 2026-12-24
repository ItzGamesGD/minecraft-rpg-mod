package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player pressed the key of a skill slot, counted from 0. The server decides whether anything comes of it. */
public record SkillPress(int slot) implements CustomPacketPayload {
    public static final Type<SkillPress> TYPE = new Type<>(RpgIds.id("skill_press"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillPress> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SkillPress::slot, SkillPress::new);

    @Override
    public Type<SkillPress> type() {
        return TYPE;
    }
}
