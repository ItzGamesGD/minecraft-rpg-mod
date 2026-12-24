package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * The current objective on the screen.
 *
 * @param x      where it is, as a block column of the overworld
 * @param travel getting there is the objective itself, so the tracker shows the way (decision 0037)
 */
public record ObjectiveView(Component text, int x, int z, boolean travel) {
    public static final Codec<ObjectiveView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("text").forGetter(ObjectiveView::text),
            Codec.INT.fieldOf("x").forGetter(ObjectiveView::x),
            Codec.INT.fieldOf("z").forGetter(ObjectiveView::z),
            Codec.BOOL.fieldOf("travel").forGetter(ObjectiveView::travel)).apply(i, ObjectiveView::new));
}
