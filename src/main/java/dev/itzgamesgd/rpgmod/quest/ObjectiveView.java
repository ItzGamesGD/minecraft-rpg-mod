package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * The current objective on the screen.
 *
 * @param x       where it is, as a block column of the overworld
 * @param request it is a request of the guild, not a quest (decision 0054)
 * @param waiting the quest that waits meanwhile
 */
public record ObjectiveView(Component text, int x, int z, boolean request, Optional<Component> waiting) {
    public static final Codec<ObjectiveView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.fieldOf("text").forGetter(ObjectiveView::text),
            Codec.INT.fieldOf("x").forGetter(ObjectiveView::x),
            Codec.INT.fieldOf("z").forGetter(ObjectiveView::z),
            Codec.BOOL.fieldOf("request").forGetter(ObjectiveView::request),
            ComponentSerialization.CODEC.optionalFieldOf("waiting").forGetter(ObjectiveView::waiting)).apply(i, ObjectiveView::new));
}
