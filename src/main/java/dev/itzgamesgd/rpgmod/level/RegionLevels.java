package dev.itzgamesgd.rpgmod.level;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.SortedMap;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

/**
 * Region levels read from {@code data/<namespace>/region_levels/*.json}, each {@code {"region": "forest", "level": 1}}.
 * Only the forest, the start region, has a level for now: the numbers of the other regions are still open (DESIGN §8).
 */
final class RegionLevels implements RegionLevelLookup {
    record RegionLevel(String region, int level) {
        static RegionLevel parse(JsonElement element) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
            JsonObject json = element.getAsJsonObject();
            if (!json.has("region") || !json.has("level")) throw new IllegalArgumentException("region and level are both needed");
            int level = Json.integer(json.get("level"), "level");
            if (level < 1) throw new IllegalArgumentException("level must be at least 1");
            return new RegionLevel(json.get("region").getAsString(), level);
        }
    }

    private final RpgServices services;
    private final DataFolder<RegionLevel> levels = DataFolders.register("region_levels",
            (id, json) -> RegionLevel.parse(json), RegionLevels::check);

    RegionLevels(RpgServices services) {
        this.services = services;
    }

    static void check(SortedMap<Identifier, RegionLevel> files, Consumer<String> problem) {
        Map<String, Identifier> byRegion = new HashMap<>();
        files.forEach((file, level) -> {
            Identifier other = byRegion.putIfAbsent(level.region(), file);
            if (other != null) problem.accept(other + " and " + file + " both set the level of " + level.region());
        });
    }

    @Override
    public OptionalInt levelOf(String region) {
        return levels.all().values().stream().filter(l -> l.region().equals(region)).mapToInt(RegionLevel::level).findFirst();
    }

    @Override
    public OptionalInt levelAt(MinecraftServer server, int blockX, int blockZ) {
        return services.find(RegionLookup.class)
                .flatMap(r -> r.regionAt(server, blockX, blockZ))
                .map(this::levelOf)
                .orElse(OptionalInt.empty());
    }
}
