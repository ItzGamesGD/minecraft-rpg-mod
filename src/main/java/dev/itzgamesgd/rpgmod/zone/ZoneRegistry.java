package dev.itzgamesgd.rpgmod.zone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The world's zone registry (decision 0012 step 3, decision 0013): every reserved place of the RPG world with its
 * fixed block position, saved with the world. It is filled from the layout when the server starts. A place that is
 * already recorded never moves; places the layout adds later are added, and none is removed.
 */
public final class ZoneRegistry extends SavedData {
    /** One reserved place: where a town, resonance tower, boss arena or open slot will go. */
    public record Place(String id, String region, String kind, int x, int z, int radius) {
        public static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("id").forGetter(Place::id),
                        Codec.STRING.fieldOf("region").forGetter(Place::region),
                        Codec.STRING.fieldOf("kind").forGetter(Place::kind),
                        Codec.INT.fieldOf("x").forGetter(Place::x),
                        Codec.INT.fieldOf("z").forGetter(Place::z),
                        Codec.INT.fieldOf("radius").forGetter(Place::radius))
                .apply(i, Place::new));
    }

    public static final Codec<ZoneRegistry> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.INT.optionalFieldOf("map_radius", 0).forGetter(r -> r.mapRadius),
                    Place.CODEC.listOf().optionalFieldOf("places", List.of()).forGetter(r -> List.copyOf(r.places.values())))
            .apply(i, ZoneRegistry::new));

    // The mod has no data fixer of its own; the map index fix type leaves unknown fields untouched.
    public static final SavedDataType<ZoneRegistry> TYPE = new SavedDataType<>(RpgIds.id("zones"), ZoneRegistry::new,
            CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

    private int mapRadius;
    private final Map<String, Place> places = new LinkedHashMap<>();

    public ZoneRegistry() {
        this(0, List.of());
    }

    public ZoneRegistry(int mapRadius, List<Place> places) {
        this.mapRadius = mapRadius;
        for (Place place : places) this.places.put(place.id(), place);
    }

    public static ZoneRegistry of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Records the layout's places that are not recorded yet. Returns how many were added. */
    public int seed(RegionLayout layout) {
        int added = 0;
        if (mapRadius == 0) {
            mapRadius = layout.radius();
            setDirty();
        }
        for (PlaceSlot slot : layout.places()) {
            if (places.containsKey(slot.id())) continue;
            RegionLayout.Point center = layout.centerOf(slot);
            places.put(slot.id(), new Place(slot.id(), slot.region(), slot.kind(), center.blockX(), center.blockZ(), slot.radius()));
            added++;
        }
        if (added > 0) setDirty();
        return added;
    }

    public int mapRadius() {
        return mapRadius;
    }

    public Collection<Place> places() {
        return Collections.unmodifiableCollection(places.values());
    }

    public Optional<Place> place(String id) {
        return Optional.ofNullable(places.get(id));
    }

    /** The recorded place nearest to a column, if any are recorded. */
    public Optional<Place> nearest(int x, int z) {
        return places.values().stream().min((a, b) -> Long.compare(dist2(a, x, z), dist2(b, x, z)));
    }

    public static long dist2(Place p, int x, int z) {
        long dx = p.x() - x;
        long dz = p.z() - z;
        return dx * dx + dz * dz;
    }
}
