package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * Shows a {@link WeaponState} on the class weapon item: its name, its attack, its look, and that it never wears out. The attack
 * is vanilla attack damage until the combat experiment is settled (E1); then combat reads the level itself.
 */
final class WeaponItem {
    private static final Identifier ATTACK = RpgIds.id("smithing");

    private WeaponItem() {
    }

    static void show(ItemStack stack, SmithingTrack track, WeaponState weapon, Optional<Identifier> look, Optional<String> enchant) {
        // A rune covers the crack.
        stack.set(DataComponents.ITEM_MODEL, look.orElse(weapon.cracked() ? track.cracked() : track.model()));
        // The item's definition picks the better sword from tier D on (tools/items/build.py).
        if (weapon.tier() > 0) stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) weapon.tier()), List.of(), List.of(), List.of()));
        else stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        ItemAttributeModifiers now = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        // Replaces the modifier of the same id.
        ItemAttributeModifiers next = now.withModifierAdded(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(ATTACK, track.amount(weapon), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        // The order inside changes with every call, so an unchanged weapon must be left alone.
        if (!java.util.Set.copyOf(next.modifiers()).equals(java.util.Set.copyOf(now.modifiers()))) {
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, next);
        }
        // What it can do by itself, for whoever looks at it.
        List<Component> lore = new ArrayList<>();
        for (String id : track.opened(weapon)) {
            lore.add(Component.translatable("item.rpgmod.weapon.technique",
                    Component.translatable("technique.rpgmod." + id)).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
        }
        enchant.ifPresent(name -> lore.add(Component.translatable("item.rpgmod.weapon.enchant",
                Component.translatable(name)).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.AQUA))));
        if (lore.isEmpty()) {
            stack.remove(DataComponents.LORE);
        } else {
            ItemLore nextLore = new ItemLore(lore);
            if (!nextLore.equals(stack.get(DataComponents.LORE))) stack.set(DataComponents.LORE, nextLore);
        }
        Component plain = stack.getOrDefault(DataComponents.ITEM_NAME, stack.getItem().getName(stack));
        Component named = Component.translatable(weapon.cracked() ? "item.rpgmod.weapon.cracked" : track.tier(weapon).name(), plain);
        if (weapon.level() > 0) named = Component.translatable("item.rpgmod.weapon.level", named, weapon.level());
        stack.set(DataComponents.CUSTOM_NAME, named.copy().withStyle(style -> style.withItalic(false)));
    }
}
