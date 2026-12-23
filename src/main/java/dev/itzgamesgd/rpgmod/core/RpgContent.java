package dev.itzgamesgd.rpgmod.core;

import java.util.List;

/**
 * Datapack folders that hold the mod's content (decision 0004). Each is read as
 * {@code data/rpgmod/<folder>/**.json}. The folders are reserved now; the engines that read them come later.
 */
public final class RpgContent {
    public static final List<String> FOLDERS = List.of(
            "zones",
            "region_levels",
            "waypoints",
            "npcs",
            "quests",
            "smithing",
            "classes",
            "combat");

    private RpgContent() {
    }
}
