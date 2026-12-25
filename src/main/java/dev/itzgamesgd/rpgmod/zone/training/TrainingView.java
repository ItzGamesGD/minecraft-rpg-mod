package dev.itzgamesgd.rpgmod.zone.training;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/** What the window of the training yard shows. */
public record TrainingView(List<Entry> entries) {
    /**
     * One exercise.
     *
     * @param about   what to do
     * @param best    the player's record
     * @param mark    what the next reward is for; empty once all are paid
     * @param rewards and what it is
     * @param closed  why this player cannot begin
     */
    public record Entry(String id, Component name, Component about, Component best, Optional<Component> mark, List<Component> rewards, Optional<Component> closed) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                ComponentSerialization.CODEC.fieldOf("name").forGetter(Entry::name),
                ComponentSerialization.CODEC.fieldOf("about").forGetter(Entry::about),
                ComponentSerialization.CODEC.fieldOf("best").forGetter(Entry::best),
                ComponentSerialization.CODEC.optionalFieldOf("mark").forGetter(Entry::mark),
                ComponentSerialization.CODEC.listOf().fieldOf("rewards").forGetter(Entry::rewards),
                ComponentSerialization.CODEC.optionalFieldOf("closed").forGetter(Entry::closed)).apply(i, Entry::new));

        public Entry {
            rewards = List.copyOf(rewards);
        }
    }

    public static final Codec<TrainingView> CODEC = Entry.CODEC.listOf().xmap(TrainingView::new, TrainingView::entries);

    public TrainingView {
        entries = List.copyOf(entries);
    }
}
