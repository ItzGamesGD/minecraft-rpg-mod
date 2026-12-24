package dev.itzgamesgd.rpgmod.combat.pack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who of each pack has fallen and when they come back. Saved with the world, so that leaving it does not refill a pack. */
public final class PackMemory extends SavedData {
    /**
     * @param members which of the pack's members, by their place in its list
     * @param back    the game time at which they come back
     */
    private record Fallen(List<Integer> members, long back) {
        static final Codec<Fallen> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.listOf().fieldOf("members").forGetter(Fallen::members),
                        Codec.LONG.fieldOf("back").forGetter(Fallen::back))
                .apply(i, Fallen::new));
    }

    private static final Codec<PackMemory> CODEC = Codec.unboundedMap(Codec.STRING, Fallen.CODEC)
            .xmap(PackMemory::new, memory -> Map.copyOf(memory.fallen));
    // The mod has no data fixer of its own; the map index fix type leaves unknown fields untouched.
    public static final SavedDataType<PackMemory> TYPE = new SavedDataType<>(RpgIds.id("packs"), () -> new PackMemory(Map.of()),
            CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

    private final Map<String, Fallen> fallen;

    private PackMemory(Map<String, Fallen> fallen) {
        this.fallen = new HashMap<>(fallen);
    }

    public static PackMemory of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean hasFallen(String pack, int member) {
        Fallen of = fallen.get(pack);
        return of != null && of.members.contains(member);
    }

    /** One more has fallen. All who have come back together, this long after the last. */
    void fell(String pack, int member, long back) {
        Fallen before = fallen.get(pack);
        Stream<Integer> members = before == null ? Stream.of(member) : Stream.concat(before.members.stream(), Stream.of(member)).distinct();
        fallen.put(pack, new Fallen(members.toList(), back));
        setDirty();
    }

    /** Whether some have fallen whose time to come back has come. */
    boolean due(String pack, long now) {
        Fallen of = fallen.get(pack);
        return of != null && now >= of.back;
    }

    void forget(String pack) {
        if (fallen.remove(pack) != null) setDirty();
    }
}
