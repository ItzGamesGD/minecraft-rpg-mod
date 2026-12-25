package dev.itzgamesgd.rpgmod.core;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * How much stronger than usual the mobs of one place are, so that the same goblin can stand beside the first road and
 * deep in a hunting ground (decision 0056). In a file, and optional: {@code "tougher": {"health": 2, "damage": 1.3}}.
 */
public record Toughness(double health, double damage) {
    public static final Toughness USUAL = new Toughness(1, 1);
    private static final Identifier MODIFIER = RpgIds.id("toughness");

    public static Toughness parse(Fields fields) {
        if (!fields.has("tougher")) return USUAL;
        Fields tougher = Fields.of(fields.get("tougher"), fields.at("tougher"));
        Toughness read = new Toughness(tougher.number("health", 0.1, 100), tougher.number("damage", 0.1, 100));
        tougher.end();
        return read;
    }

    /** Before it joins the world. It starts with all of its health. */
    public void apply(LivingEntity mob) {
        if (equals(USUAL)) return;
        times(mob.getAttribute(Attributes.MAX_HEALTH), health);
        times(mob.getAttribute(Attributes.ATTACK_DAMAGE), damage);
        mob.setHealth(mob.getMaxHealth());
    }

    private static void times(AttributeInstance attribute, double factor) {
        if (attribute != null) attribute.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
