package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * The current objective on the screen: one thing at a time, whether a request, an active quest, or where to go next.
 *
 * @param x       where it is, as a block column of the overworld
 * @param rest    how many blocks it still is from there: on the way to somewhere far off it is the next bend of the road (decision 0104)
 * @param request it is a request of the guild, not a quest (decision 0054)
 */
public record ObjectiveView(Component text, int x, int z, int rest, boolean request) {
    public static final Codec<ObjectiveView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("text").forGetter(ObjectiveView::text),
            Codec.INT.fieldOf("x").forGetter(ObjectiveView::x),
            Codec.INT.fieldOf("z").forGetter(ObjectiveView::z),
            Codec.INT.fieldOf("rest").forGetter(ObjectiveView::rest),
            Codec.BOOL.fieldOf("request").forGetter(ObjectiveView::request)).apply(i, ObjectiveView::new));
}
