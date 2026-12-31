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
    private static final String CLASS_ARMOR = "class_armor";
    private static final String MATERIAL = "material";
    private static final String KEEPSAKE = "keepsake";

    private ItemMarks() {
    }

    /** The class an item is the class weapon of. */
    public static Optional<String> classWeapon(ItemStack stack) {
        return read(stack, CLASS_WEAPON);
    }

    /** The class an item is a piece of the armor of. Where it is worn says which piece. */
    public static Optional<String> classArmor(ItemStack stack) {
        return read(stack, CLASS_ARMOR);
    }

    /** The material an item is, a file name under {@code data/rpgmod/materials/}. */
    public static Optional<String> material(ItemStack stack) {
        return read(stack, MATERIAL);
    }

    /** The thing of the story an item is, a file name under {@code data/rpgmod/keepsakes/}. */
    public static Optional<String> keepsake(ItemStack stack) {
        return read(stack, KEEPSAKE);
    }

    static void markMaterial(ItemStack stack, String id) {
        mark(stack, MATERIAL, id);
    }

    static void markKeepsake(ItemStack stack, String id) {
        mark(stack, KEEPSAKE, id);
    }

    private static void mark(ItemStack stack, String as, String id) {
        CompoundTag mark = new CompoundTag();
        mark.putString(as, id);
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
