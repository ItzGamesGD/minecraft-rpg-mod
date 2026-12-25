package dev.itzgamesgd.rpgmod.zone.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.HashMap;
import java.util.Map;

/**
 * What the profile remembers of dungeons.
 *
 * @param cleared how often, by dungeon
 * @param inside  the one the player went into last and has not left; empty outside
 */
public record DungeonRecord(Map<String, Integer> cleared, String inside) {
    static final ProfileSection<DungeonRecord> SECTION = new ProfileSection<>("dungeons", RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("cleared", Map.of()).forGetter(DungeonRecord::cleared),
            Codec.STRING.optionalFieldOf("inside", "").forGetter(DungeonRecord::inside)).apply(i, DungeonRecord::new)), new DungeonRecord(Map.of(), ""));

    public DungeonRecord {
        cleared = Map.copyOf(cleared);
    }

    public int times(String dungeon) {
        return cleared.getOrDefault(dungeon, 0);
    }

    DungeonRecord clearedOnce(String dungeon) {
        Map<String, Integer> now = new HashMap<>(cleared);
        now.merge(dungeon, 1, Integer::sum);
        return new DungeonRecord(now, inside);
    }

    DungeonRecord in(String dungeon) {
        return new DungeonRecord(cleared, dungeon);
    }
}
