package dev.itzgamesgd.rpgmod.combat.boss;

import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** When each boss last fell, in game time. Saved with the world, so that leaving it does not bring a boss back early. */
final class BossSiteMemory extends SavedData {
    private static final Codec<BossSiteMemory> CODEC = Codec.unboundedMap(Codec.STRING, Codec.LONG)
            .xmap(BossSiteMemory::new, memory -> Map.copyOf(memory.fell));
    // The mod has no data fixer of its own; the map index fix type leaves unknown fields untouched.
    private static final SavedDataType<BossSiteMemory> TYPE = new SavedDataType<>(RpgIds.id("boss_sites"), () -> new BossSiteMemory(Map.of()),
            CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

    private final Map<String, Long> fell;

    private BossSiteMemory(Map<String, Long> fell) {
        this.fell = new HashMap<>(fell);
    }

    static BossSiteMemory of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Long ago if it never did. */
    long fellAt(String boss) {
        return fell.getOrDefault(boss, Long.MIN_VALUE / 2);
    }

    void fell(String boss, long at) {
        fell.put(boss, at);
        setDirty();
    }
}
