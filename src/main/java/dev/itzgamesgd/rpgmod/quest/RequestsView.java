package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What the guild's window shows.
 *
 * @param busy the player is at one of them, and cannot take another
 * @param done how many they have done in all
 */
public record RequestsView(List<Entry> offers, boolean busy, int done) {
    /**
     * @param goal    what to do, with how many are done if it was taken
     * @param rewards each by itself
     * @param taken   the player is at it
     * @param ready   and has done it, so that it can be reported
     */
    public record Entry(String id, String name, Component goal, List<Component> rewards, boolean taken, boolean ready) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                ComponentSerialization.CODEC.fieldOf("goal").forGetter(Entry::goal),
                ComponentSerialization.CODEC.listOf().fieldOf("rewards").forGetter(Entry::rewards),
                Codec.BOOL.fieldOf("taken").forGetter(Entry::taken),
                Codec.BOOL.fieldOf("ready").forGetter(Entry::ready)).apply(i, Entry::new));

        public Entry {
            rewards = List.copyOf(rewards);
        }
    }

    public static final Codec<RequestsView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("offers").forGetter(RequestsView::offers),
            Codec.BOOL.fieldOf("busy").forGetter(RequestsView::busy),
            Codec.INT.fieldOf("done").forGetter(RequestsView::done)).apply(i, RequestsView::new));

    public RequestsView {
        offers = List.copyOf(offers);
    }
}
