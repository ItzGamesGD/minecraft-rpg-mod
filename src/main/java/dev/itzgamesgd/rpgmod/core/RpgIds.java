package dev.itzgamesgd.rpgmod.core;

import net.minecraft.resources.Identifier;

/** The mod id and identifier helper shared by every feature package. */
public final class RpgIds {
    public static final String MOD_ID = "rpgmod";

    private RpgIds() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
