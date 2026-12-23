package dev.itzgamesgd.rpgmod.core.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every {@link DataFolder} of the mod. They are read together when a server starts and after {@code /reload}. A GameTest
 * requires all of them to load without problems, so a new kind of content is checked as soon as it is registered.
 */
public final class DataFolders {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/data");
    private static final String JSON = ".json";
    private static final List<DataFolder<?>> ALL = new CopyOnWriteArrayList<>();

    private DataFolders() {
    }

    /** Hooks the folders to the server's data. Called once, before the features start, so features see fresh entries. */
    public static void install() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> reload(server.getResourceManager()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) reload(server.getResourceManager());
        });
    }

    /** Adds a kind of content. Call it while the mod starts; each folder name can be registered once. */
    public static <T> DataFolder<T> register(String name, DataFolder.Parser<T> parser, DataFolder.Check<T> check) {
        if (ALL.stream().anyMatch(f -> f.name().equals(name))) {
            throw new IllegalStateException("data folder " + name + " is already registered");
        }
        DataFolder<T> folder = new DataFolder<>(name, parser, check);
        ALL.add(folder);
        return folder;
    }

    public static List<DataFolder<?>> all() {
        return List.copyOf(ALL);
    }

    /** Whether a folder has this entry, for checking an id that points into another feature's folder. */
    public static boolean has(String folder, Identifier id) {
        return ALL.stream().anyMatch(f -> f.name().equals(folder) && f.get(id).isPresent());
    }

    private static void reload(ResourceManager resources) {
        for (DataFolder<?> folder : ALL) read(folder, resources);
        for (DataFolder<?> folder : ALL) {
            folder.runCheck();
            folder.problems().forEach(p -> LOGGER.error("content problem: {}", p));
            LOGGER.info("content folder {}: {} entries, {} problems", folder.name(), folder.all().size(), folder.problems().size());
        }
    }

    private static void read(DataFolder<?> folder, ResourceManager resources) {
        Map<Identifier, JsonElement> files = new LinkedHashMap<>();
        List<String> unreadable = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> entry : resources.listResources(folder.name(), id -> id.getPath().endsWith(JSON)).entrySet()) {
            Identifier file = entry.getKey();
            String path = file.getPath();
            Identifier id = file.withPath(path.substring(folder.name().length() + 1, path.length() - JSON.length()));
            try (Reader reader = entry.getValue().openAsReader()) {
                files.put(id, JsonParser.parseReader(reader));
            } catch (Exception e) {
                unreadable.add(folder.name() + "/" + id + ": " + e.getMessage());
            }
        }
        folder.load(files, unreadable);
    }
}
