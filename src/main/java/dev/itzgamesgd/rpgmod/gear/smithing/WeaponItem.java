package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Shows a {@link WeaponState} on the class weapon item: its name, its attack, its look, and that it never wears out. The attack
 * is vanilla attack damage until the combat experiment is settled (E1); then combat reads the level itself.
 */
final class WeaponItem {
    private static final Identifier ATTACK = RpgIds.id("smithing");

    private WeaponItem() {
    }

    static void show(ItemStack stack, SmithingTrack track, WeaponState weapon, Optional<WeaponLook> look) {
        // Without one the item looks as it always does.
        look.map(WeaponLook::model).or(() -> Optional.ofNullable(stack.getItem().components().get(DataComponents.ITEM_MODEL)))
                .ifPresent(model -> stack.set(DataComponents.ITEM_MODEL, model));
        if (look.filter(WeaponLook::shines).isPresent()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        else stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        ItemAttributeModifiers now = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        // Replaces the modifier of the same id.
        ItemAttributeModifiers next = now.withModifierAdded(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(ATTACK, track.attack(weapon), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        // The order inside changes with every call, so an unchanged weapon must be left alone.
        if (!java.util.Set.copyOf(next.modifiers()).equals(java.util.Set.copyOf(now.modifiers()))) {
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, next);
        }
        Component plain = stack.getOrDefault(DataComponents.ITEM_NAME, stack.getItem().getName(stack));
        if (weapon.cracked()) {
            stack.set(DataComponents.CUSTOM_NAME, name("item.rpgmod.weapon.cracked", plain));
        } else if (weapon.level() > 0) {
            stack.set(DataComponents.CUSTOM_NAME, name("item.rpgmod.weapon.level", plain, weapon.level()));
        } else {
            stack.remove(DataComponents.CUSTOM_NAME);
        }
    }

    private static Component name(String key, Object... values) {
        return Component.translatable(key, values).withStyle(style -> style.withItalic(false));
    }
}
