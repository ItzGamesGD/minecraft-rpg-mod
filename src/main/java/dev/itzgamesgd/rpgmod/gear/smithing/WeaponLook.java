package dev.itzgamesgd.rpgmod.gear.smithing;

import net.minecraft.resources.Identifier;

/**
 * What a class weapon looks like while something, such as a rune, changes it. It is only a look: name and attack stay.
 *
 * @param model  item model
 * @param shines as an enchanted item does
 */
public record WeaponLook(Identifier model, boolean shines) {
}
