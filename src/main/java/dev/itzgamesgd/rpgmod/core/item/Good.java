package dev.itzgamesgd.rpgmod.core.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Something a player has or pays, as windows show it: a currency or a material.
 *
 * @param item  drawn if there is no icon; empty for a currency
 * @param icon  a sprite of 16 x 16
 * @param count how many the player has
 */
public record Good(Component name, ItemStack item, Optional<Identifier> icon, int count) {
    public static final Codec<Good> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("name").forGetter(Good::name),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("item", ItemStack.EMPTY).forGetter(Good::item),
            Identifier.CODEC.optionalFieldOf("icon").forGetter(Good::icon),
            Codec.INT.fieldOf("count").forGetter(Good::count)).apply(i, Good::new));

    /** Item stacks do not compare by themselves. */
    @Override
    public boolean equals(Object other) {
        return other instanceof Good g && count == g.count && name.equals(g.name) && icon.equals(g.icon) && ItemStack.matches(item, g.item);
    }

    @Override
    public int hashCode() {
        return 31 * name.hashCode() + count;
    }
}
