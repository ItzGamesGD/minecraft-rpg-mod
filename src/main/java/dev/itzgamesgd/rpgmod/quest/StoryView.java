package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What the window of {@link StoryMenu} shows: every part of the story in its order, what is saved, and where the player is.
 *
 * @param saves one for each place there is to save in, an empty line for one that is free
 * @param stage at which stage of that quest, or -1 once all is done
 */
public record StoryView(List<Entry> quests, List<Component> saves, String quest, int stage) {
    /** @param stages what each asks for, as translation keys */
    public record Entry(String id, String name, List<String> stages) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Codec.STRING.listOf().fieldOf("stages").forGetter(Entry::stages)).apply(i, Entry::new));

        public Entry {
            stages = List.copyOf(stages);
        }
    }

    public static final Codec<StoryView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("quests").forGetter(StoryView::quests),
            ComponentSerialization.CODEC.listOf().fieldOf("saves").forGetter(StoryView::saves),
            Codec.STRING.fieldOf("quest").forGetter(StoryView::quest),
            Codec.INT.fieldOf("stage").forGetter(StoryView::stage)).apply(i, StoryView::new));

    public StoryView {
        quests = List.copyOf(quests);
        saves = List.copyOf(saves);
    }
}
