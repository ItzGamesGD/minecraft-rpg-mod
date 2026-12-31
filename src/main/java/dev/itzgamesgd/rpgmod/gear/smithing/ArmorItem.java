package dev.itzgamesgd.rpgmod.gear.smithing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Shows how far a piece of the class armor has come on its item: its name and what it gives. {@link ArmorSmithing} does what it says. */
final class ArmorItem {
    private ArmorItem() {
    }

    static void show(ItemStack stack, Piece piece, ArmorTrack.Part part, WeaponState state) {
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        double amount = part.amount(state);
        if (amount == 0) {
            stack.remove(DataComponents.LORE);
        } else {
            stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.rpgmod.armor." + piece.gives().getSerializedName(), number(amount))
                    .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.BLUE)))));
        }
        Component plain = stack.getOrDefault(DataComponents.ITEM_NAME, stack.getItem().getName(stack));
        Component named = Component.translatable(part.tier(state).name(), plain);
        if (state.level() > 0) named = Component.translatable("item.rpgmod.weapon.level", named, state.level());
        stack.set(DataComponents.CUSTOM_NAME, named.copy().withStyle(style -> style.withItalic(false)));
    }

    /** 5 as "5", 5.5 as "5.5". */
    private static String number(double amount) {
        return amount == Math.rint(amount) ? Integer.toString((int) amount) : Double.toString(amount);
    }
}
