package dev.itzgamesgd.rpgmod.zone.training;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;

/**
 * What the profile remembers of training.
 *
 * @param best the most blows answered or enemies beaten, by exercise
 * @param back where a player who is inside came from; empty outside
 */
public record TrainingRecord(Map<String, Integer> best, Optional<Back> back) {
    /** A spot of the overworld. */
    public record Back(Vec3 at, float yaw) {
        private static final Codec<Back> CODEC = RecordCodecBuilder.create(i -> i.group(
                Vec3.CODEC.fieldOf("at").forGetter(Back::at), Codec.FLOAT.fieldOf("yaw").forGetter(Back::yaw)).apply(i, Back::new));
    }

    static final ProfileSection<TrainingRecord> SECTION = new ProfileSection<>("training", RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("best", Map.of()).forGetter(TrainingRecord::best),
            Back.CODEC.optionalFieldOf("back").forGetter(TrainingRecord::back)).apply(i, TrainingRecord::new)), new TrainingRecord(Map.of(), Optional.empty()));

    public TrainingRecord {
        best = Map.copyOf(best);
    }

    public int best(String training) {
        return best.getOrDefault(training, 0);
    }

    TrainingRecord reached(String training, int count) {
        if (count <= best(training)) return this;
        Map<String, Integer> now = new HashMap<>(best);
        now.put(training, count);
        return new TrainingRecord(now, back);
    }

    TrainingRecord from(Optional<Back> spot) {
        return new TrainingRecord(best, spot);
    }
}
