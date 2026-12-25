package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What stays at the bottom of the screen. Health is not in it: the client knows its own.
 *
 * @param needed experience for the next level; 0 at the highest one
 * @param points stat and skill points not spent yet
 * @param money  the first currency, and every other one the player has any of
 * @param materials every one there is, for the inventory window
 * @param weapon its name with its level, unless it is not on the player
 */
public record StatusLine(int mana, int maxMana, int level, int experience, int needed, int points, List<Good> money, List<Good> materials, Optional<Component> weapon, int weaponLevel) {
    public static final Codec<StatusLine> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("mana").forGetter(StatusLine::mana),
            Codec.INT.fieldOf("max_mana").forGetter(StatusLine::maxMana),
            Codec.INT.fieldOf("level").forGetter(StatusLine::level),
            Codec.INT.fieldOf("experience").forGetter(StatusLine::experience),
            Codec.INT.fieldOf("needed").forGetter(StatusLine::needed),
            Codec.INT.fieldOf("points").forGetter(StatusLine::points),
            Good.CODEC.listOf().fieldOf("money").forGetter(StatusLine::money),
            Good.CODEC.listOf().fieldOf("materials").forGetter(StatusLine::materials),
            ComponentSerialization.CODEC.optionalFieldOf("weapon").forGetter(StatusLine::weapon),
            Codec.INT.fieldOf("weapon_level").forGetter(StatusLine::weaponLevel)).apply(i, StatusLine::new));

    public StatusLine {
        money = List.copyOf(money);
        materials = List.copyOf(materials);
    }
}
