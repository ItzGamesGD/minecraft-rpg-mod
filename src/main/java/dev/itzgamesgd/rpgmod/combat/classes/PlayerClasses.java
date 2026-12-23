package dev.itzgamesgd.rpgmod.combat.classes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Which class each player picked, and whether they got its kit, saved with the world (decision 0016). Only the
 * server writes it, so in multiplayer every player's pick is the server's record, not the client's word.
 */
public final class PlayerClasses extends SavedData {
    /** One player's record. {@code kitGiven} keeps the kit from being handed out twice. */
    public record Entry(String classId, boolean kitGiven) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("class").forGetter(Entry::classId),
                        Codec.BOOL.optionalFieldOf("kit_given", false).forGetter(Entry::kitGiven))
                .apply(i, Entry::new));
    }

    public static final Codec<PlayerClasses> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.unboundedMap(UUIDUtil.STRING_CODEC, Entry.CODEC).optionalFieldOf("players", Map.of())
                            .forGetter(p -> Map.copyOf(p.players)))
            .apply(i, PlayerClasses::new));

    // Same choice as the zone registry: the mod has no data fixer, and this fix type leaves unknown fields alone.
    public static final SavedDataType<PlayerClasses> TYPE = new SavedDataType<>(RpgIds.id("player_classes"), PlayerClasses::new,
            CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

    private final Map<UUID, Entry> players = new HashMap<>();

    public PlayerClasses() {
        this(Map.of());
    }

    public PlayerClasses(Map<UUID, Entry> players) {
        this.players.putAll(players);
    }

    public static PlayerClasses of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public Optional<Entry> entry(UUID player) {
        return Optional.ofNullable(players.get(player));
    }

    public Optional<String> classOf(UUID player) {
        return entry(player).map(Entry::classId);
    }

    void set(UUID player, Entry entry) {
        players.put(player, entry);
        setDirty();
    }

    /** Forgets the player's pick and kit, as if they had never chosen. For operators and tests. */
    boolean reset(UUID player) {
        boolean had = players.remove(player) != null;
        if (had) setDirty();
        return had;
    }

    int size() {
        return players.size();
    }
}
