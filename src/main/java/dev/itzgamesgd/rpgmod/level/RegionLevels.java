package dev.itzgamesgd.rpgmod.level;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/**
 * Region levels read from {@code data/<namespace>/region_levels/*.json}, each {@code {"region": "forest", "level": 1}}.
 * Reloaded with datapacks. A broken file is logged and skipped. Only the forest, the start region, has a level for
 * now: the order of the other regions is still open (DESIGN §8).
 */
final class RegionLevels implements RegionLevelLookup {
    static final String FOLDER = "region_levels";

    private final RpgServices services;
    private final Logger logger;
    private volatile Map<String, Integer> levels = Map.of();

    RegionLevels(RpgServices services, Logger logger) {
        this.services = services;
        this.logger = logger;
    }

    void reload(ResourceManager resources) {
        Map<String, Integer> read = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> entry : resources.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (!parsed.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
                JsonObject json = parsed.getAsJsonObject();
                String region = json.get("region").getAsString();
                int level = json.get("level").getAsInt();
                if (level < 1) throw new IllegalArgumentException("level must be at least 1");
                if (read.containsKey(region)) throw new IllegalArgumentException("region " + region + " has two level files");
                read.put(region, level);
            } catch (Exception e) {
                logger.error("region level file {} skipped: {}", entry.getKey(), e.getMessage());
            }
        }
        levels = Map.copyOf(read);
        logger.info("region levels loaded: {}", levels);
    }

    @Override
    public OptionalInt levelOf(String region) {
        Integer level = levels.get(region);
        return level == null ? OptionalInt.empty() : OptionalInt.of(level);
    }

    @Override
    public OptionalInt levelAt(MinecraftServer server, int blockX, int blockZ) {
        return services.find(RegionLookup.class)
                .flatMap(r -> r.regionAt(server, blockX, blockZ))
                .map(this::levelOf)
                .orElse(OptionalInt.empty());
    }
}
