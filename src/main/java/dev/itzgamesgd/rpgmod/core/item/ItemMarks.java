package dev.itzgamesgd.rpgmod.core.item;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * What an item is to the mod, written on it as {@code minecraft:custom_data} {@code {rpgmod: {<mark>: <id>}}}. Vanilla
 * items stand in until there is final art (decision 0018), so the mark, not the item type, says what it is.
 */
public final class ItemMarks {
    private static final String ROOT = "rpgmod";
    private static final String CLASS_WEAPON = "class_weapon";
    private static final String MATERIAL = "material";

    private ItemMarks() {
    }

    /** The class an item is the class weapon of. */
    public static Optional<String> classWeapon(ItemStack stack) {
        return read(stack, CLASS_WEAPON);
    }

    /** The material an item is, a file name under {@code data/rpgmod/materials/}. */
    public static Optional<String> material(ItemStack stack) {
        return read(stack, MATERIAL);
    }

    static void markMaterial(ItemStack stack, String id) {
        CompoundTag mark = new CompoundTag();
        mark.putString(MATERIAL, id);
        CompoundTag root = new CompoundTag();
        root.put(ROOT, mark);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    private static Optional<String> read(ItemStack stack, String mark) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Optional.empty();
        return data.copyTag().getCompound(ROOT).flatMap(tag -> tag.getString(mark));
    }
}
