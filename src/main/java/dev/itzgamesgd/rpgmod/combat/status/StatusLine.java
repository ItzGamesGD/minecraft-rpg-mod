package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What stays at the bottom of the screen. Health is not in it: the client knows its own.
 *
 * @param weapon its name with its level, unless it is not on the player
 */
public record StatusLine(int mana, int maxMana, int money, Optional<Component> weapon, int weaponLevel) {
    public static final Codec<StatusLine> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("mana").forGetter(StatusLine::mana),
            Codec.INT.fieldOf("max_mana").forGetter(StatusLine::maxMana),
            Codec.INT.fieldOf("money").forGetter(StatusLine::money),
            ComponentSerialization.CODEC.optionalFieldOf("weapon").forGetter(StatusLine::weapon),
            Codec.INT.fieldOf("weapon_level").forGetter(StatusLine::weaponLevel)).apply(i, StatusLine::new));
}
