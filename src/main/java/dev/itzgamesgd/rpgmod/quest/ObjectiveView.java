package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * The current objective on the screen.
 *
 * @param x      where it is, as a block column of the overworld
 */
public record ObjectiveView(Component text, int x, int z) {
    public static final Codec<ObjectiveView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("text").forGetter(ObjectiveView::text),
            Codec.INT.fieldOf("x").forGetter(ObjectiveView::x),
            Codec.INT.fieldOf("z").forGetter(ObjectiveView::z)).apply(i, ObjectiveView::new));
}
