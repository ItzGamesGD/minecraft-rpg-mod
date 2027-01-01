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
    private static final String BOSS_CORE = "boss_core";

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

    /** The boss core whose ornament is seen on whoever wears this chestplate, a file name under {@code data/rpgmod/cores/}. */
    public static Optional<String> bossCore(ItemStack stack) {
        return read(stack, BOSS_CORE);
    }

    /** Beside whatever else the item is. */
    public static void markBossCore(ItemStack stack, Optional<String> id) {
        if (bossCore(stack).equals(id)) return;
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag marks = root.getCompoundOrEmpty(ROOT);
        id.ifPresentOrElse(core -> marks.putString(BOSS_CORE, core), () -> marks.remove(BOSS_CORE));
        root.put(ROOT, marks);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    static void markMaterial(ItemStack stack, String id) {
        mark(stack, MATERIAL, id);
    }

    public static void markKeepsake(ItemStack stack, String id) {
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
