package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;

/**
 * Something that stays on the screen while the player plays, such as the current objective. Made with
 * {@link RpgHuds#register}.
 *
 * @param codec how the values it shows travel to the client
 */
public record HudType<T>(Identifier id, Codec<T> codec) {
}
