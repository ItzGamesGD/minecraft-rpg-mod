package dev.itzgamesgd.rpgmod.client.gear.forge;

import java.util.Locale;

/**
 * Active smithing screen mode controlled only by local dev config ({@code /rpgmod ui smithing <forge|old>}).
 * The full-screen Rune Forge is the default; {@link #OLD} keeps the previous compact panel available for comparison.
 */
public enum ForgeMode {
    FORGE("forge"),
    OLD("old");

    private final String id;

    ForgeMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ForgeMode parse(String raw) {
        if (raw == null) return FORGE;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "old", "classic", "default" -> OLD;
            default -> FORGE;
        };
    }
}
