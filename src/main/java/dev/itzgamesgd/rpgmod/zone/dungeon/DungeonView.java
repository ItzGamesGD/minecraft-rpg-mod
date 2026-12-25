package dev.itzgamesgd.rpgmod.zone.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * What the window at a dungeon's gate shows.
 *
 * @param fights  rooms with a fight
 * @param cleared how often this player has cleared it
 * @param first   what the first time gives besides
 * @param waiting the names of a group that is inside and has not begun
 * @param closed  why this player cannot go in
 */
public record DungeonView(String name, int level, int fights, int cleared, List<Component> rewards, List<Component> first, List<String> waiting, Optional<Component> closed) {
    public static final Codec<DungeonView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(DungeonView::name),
            Codec.INT.fieldOf("level").forGetter(DungeonView::level),
            Codec.INT.fieldOf("fights").forGetter(DungeonView::fights),
            Codec.INT.fieldOf("cleared").forGetter(DungeonView::cleared),
            ComponentSerialization.CODEC.listOf().fieldOf("rewards").forGetter(DungeonView::rewards),
            ComponentSerialization.CODEC.listOf().fieldOf("first").forGetter(DungeonView::first),
            Codec.STRING.listOf().fieldOf("waiting").forGetter(DungeonView::waiting),
            ComponentSerialization.CODEC.optionalFieldOf("closed").forGetter(DungeonView::closed)).apply(i, DungeonView::new));

    public DungeonView {
        rewards = List.copyOf(rewards);
        first = List.copyOf(first);
        waiting = List.copyOf(waiting);
    }
}
