package dev.itzgamesgd.rpgmod.waypoint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * What the waypoint window shows.
 *
 * @param found   every waypoint the player has found
 * @param missing how many are left to find
 */
public record WaypointsView(List<Entry> found, int missing) {
    /**
     * @param name     translation key
     * @param distance in blocks
     * @param here     the one the window was opened at
     */
    public record Entry(String id, String name, int distance, boolean here) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Codec.INT.fieldOf("distance").forGetter(Entry::distance),
                Codec.BOOL.fieldOf("here").forGetter(Entry::here)).apply(i, Entry::new));
    }

    public static final Codec<WaypointsView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("found").forGetter(WaypointsView::found),
            Codec.INT.fieldOf("missing").forGetter(WaypointsView::missing)).apply(i, WaypointsView::new));

    public WaypointsView {
        found = List.copyOf(found);
    }
}
