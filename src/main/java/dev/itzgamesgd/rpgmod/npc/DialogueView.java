package dev.itzgamesgd.rpgmod.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What the dialogue window shows.
 *
 * @param speaker the entity id of whoever talks, for the portrait, or {@link #UNSEEN}
 * @param answers what the player can pick; the window adds the one that ends the talk
 */
public record DialogueView(int speaker, Component name, Component text, List<Component> answers) {
    /** Someone who is only heard. */
    public static final int UNSEEN = -1;

    public static final Codec<DialogueView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("speaker").forGetter(DialogueView::speaker),
            ComponentSerialization.CODEC.fieldOf("name").forGetter(DialogueView::name),
            ComponentSerialization.CODEC.fieldOf("text").forGetter(DialogueView::text),
            ComponentSerialization.CODEC.listOf().fieldOf("answers").forGetter(DialogueView::answers)).apply(i, DialogueView::new));
}
