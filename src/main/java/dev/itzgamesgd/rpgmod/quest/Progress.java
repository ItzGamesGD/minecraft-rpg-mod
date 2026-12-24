package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.Map;

/**
 * How far a player is with one quest, kept in their profile.
 *
 * @param stage    how many stages are done
 * @param count    how many of what the current stage counts
 * @param finished the rewards were given; it stays finished even if the file gets more stages later
 * @param tried    a fight the current stage waits for was lost, so it asks to try again (decision 0040)
 */
record Progress(int stage, int count, boolean finished, boolean tried) {
    static final Progress NONE = new Progress(0, 0, false, false);

    private static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("stage", 0).forGetter(Progress::stage),
            Codec.INT.optionalFieldOf("count", 0).forGetter(Progress::count),
            Codec.BOOL.optionalFieldOf("finished", false).forGetter(Progress::finished),
            Codec.BOOL.optionalFieldOf("tried", false).forGetter(Progress::tried)).apply(i, Progress::new));

    /** By quest id, without the namespace. */
    static final ProfileSection<Map<String, Progress>> SECTION =
            new ProfileSection<>("quests", Codec.unboundedMap(Codec.STRING, CODEC), Map.of());
}
