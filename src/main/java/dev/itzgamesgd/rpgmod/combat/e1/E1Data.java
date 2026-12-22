package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Reads E1's datapack JSON from the server's resources each time a run starts, so {@code /reload} picks up edits
 * without a restart. Files: {@code data/rpgmod/combat/e1/settings.json}, {@code styles/*.json},
 * {@code elites/*.json}; a file's name (without {@code .json}) is its id.
 */
public final class E1Data {
    static final String ROOT = "combat/e1";

    private E1Data() {
    }

    public static E1Config load(ResourceManager resources) {
        Identifier settingsId = RpgIds.id(ROOT + "/settings.json");
        Resource settings = resources.getResource(settingsId)
                .orElseThrow(() -> new IllegalArgumentException("E1 data is missing " + settingsId));
        return E1Config.parse(read(settingsId, settings), folder(resources, "styles"), folder(resources, "elites"));
    }

    private static Map<String, JsonElement> folder(ResourceManager resources, String name) {
        String prefix = ROOT + "/" + name + "/";
        Map<String, JsonElement> out = new TreeMap<>();
        Map<Identifier, Resource> found = resources.listResources(ROOT + "/" + name, id -> id.getPath().endsWith(".json"));
        for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
            Identifier id = entry.getKey();
            if (!id.getNamespace().equals(RpgIds.MOD_ID) || !id.getPath().startsWith(prefix)) {
                continue;
            }
            String key = id.getPath().substring(prefix.length(), id.getPath().length() - ".json".length());
            out.put(key, read(id, entry.getValue()));
        }
        return out;
    }

    private static JsonElement read(Identifier id, Resource resource) {
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (Exception e) {
            throw new IllegalArgumentException("E1 data file " + id + " is not valid JSON: " + e.getMessage(), e);
        }
    }

    /** Problems with ids the JSON names (entity, items, particles, sounds) that only the game can check. */
    public static List<String> checkIds(E1Config config) {
        List<String> problems = new ArrayList<>();
        item(config.settings().weaponItem(), "settings.weapon_item", problems);
        for (E1Config.Skill skill : config.settings().skills()) {
            particle(skill.particle(), "skill " + skill.id() + " particle", problems);
            sound(skill.sound(), "skill " + skill.id() + " sound", problems);
        }
        config.elites().forEach((id, elite) -> {
            Identifier entity = Identifier.tryParse(elite.entity());
            if (entity == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(entity)) {
                problems.add("elite " + id + " entity: unknown '" + elite.entity() + "'");
            }
            item(elite.heldItem(), "elite " + id + " held_item", problems);
            for (E1Config.Pattern p : elite.patterns()) {
                particle(p.telegraph().particle(), "elite " + id + " pattern " + p.id() + " particle", problems);
                sound(p.telegraph().sound(), "elite " + id + " pattern " + p.id() + " sound", problems);
            }
        });
        return problems;
    }

    private static void item(String value, String where, List<String> problems) {
        Identifier id = Identifier.tryParse(value);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            problems.add(where + ": unknown item '" + value + "'");
        }
    }

    private static void particle(String value, String where, List<String> problems) {
        if (E1Effects.particle(value) == null) {
            problems.add(where + ": '" + value + "' is not a particle without options");
        }
    }

    private static void sound(String value, String where, List<String> problems) {
        if (E1Effects.sound(value) == null) {
            problems.add(where + ": unknown sound '" + value + "'");
        }
    }
}
