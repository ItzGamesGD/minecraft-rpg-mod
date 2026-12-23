package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every player's {@link PlayerProfile}, saved with the world as {@code rpgmod:profiles} (decision 0018, core 1). Only
 * the server writes it, so in multiplayer the server's record is what counts, never the client's word. Any feature
 * reads and updates players here. Nothing is sent to clients yet; that comes with the first field a client shows.
 */
public final class PlayerProfiles extends SavedData {
    public static final Codec<PlayerProfiles> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.unboundedMap(UUIDUtil.STRING_CODEC, PlayerProfile.CODEC).optionalFieldOf("players", Map.of())
                            .forGetter(p -> Map.copyOf(p.profiles)))
            .apply(i, PlayerProfiles::new));

    // Same choice as the zone registry: the mod has no data fixer, and this fix type leaves unknown fields alone.
    public static final SavedDataType<PlayerProfiles> TYPE = new SavedDataType<>(RpgIds.id("profiles"),
            PlayerProfiles::new, CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

    private final Map<UUID, PlayerProfile> profiles = new HashMap<>();

    public PlayerProfiles() {
        this(Map.of());
    }

    public PlayerProfiles(Map<UUID, PlayerProfile> profiles) {
        this.profiles.putAll(profiles);
    }

    public static PlayerProfiles of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The player's profile; {@link PlayerProfile#EMPTY} for a player the world has not seen. */
    public PlayerProfile get(UUID player) {
        return profiles.getOrDefault(player, PlayerProfile.EMPTY);
    }

    public void update(UUID player, UnaryOperator<PlayerProfile> change) {
        PlayerProfile before = get(player);
        PlayerProfile after = change.apply(before);
        if (after.equals(before)) return;
        profiles.put(player, after);
        setDirty();
    }

    /** Forgets the player's whole profile, as if they had never joined. For operators and tests. */
    public boolean reset(UUID player) {
        boolean had = profiles.remove(player) != null;
        if (had) setDirty();
        return had;
    }
}
