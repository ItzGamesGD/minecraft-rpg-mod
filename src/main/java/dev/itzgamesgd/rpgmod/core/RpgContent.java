package dev.itzgamesgd.rpgmod.core;

import java.util.List;

/**
 * Datapack folders that hold the mod's content (decision 0004). Each is read as
 * {@code data/rpgmod/<folder>/**.json}. A folder is reserved here first; the feature that reads it registers it with
 * {@link dev.itzgamesgd.rpgmod.core.data.DataFolders}.
 */
public final class RpgContent {
    public static final List<String> FOLDERS = List.of(
            "zones", "music",
            "region_levels",
            "growth",
            "hunting",
            "waypoints",
            "npcs",
            "townsfolk", "scenes", "companions", "defences", "escorts", "sights", "props",
            "dialogues",
            "quests", "requests", "finds", "dungeons", "training", "dummies",
            "currencies",
            "materials", "supplies", "keepsakes", "checkpoints", "shops",
            "smithing", "armor",
            "classes",
            "skills", "techniques",
            "runes", "enchants", "cores",
            "moves",
            "mobs",
            "packs",
            "bosses", "ambushes",
            "barriers");

    private RpgContent() {
    }
}
