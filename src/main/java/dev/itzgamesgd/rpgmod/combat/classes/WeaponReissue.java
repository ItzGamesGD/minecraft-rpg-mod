package dev.itzgamesgd.rpgmod.combat.classes;

import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Gives the class weapon again to someone who no longer has it (decision 0026). It cannot be thrown away (0025), so this
 * only happens through commands, creative mode or a world from before that rule. The level is in the profile, so
 * nothing is lost but the item.
 */
public final class WeaponReissue {
    private WeaponReissue() {
    }

    /** Gives it if it is really gone, and returns what the giver says. Armor that is gone comes with it. */
    public static Component reissue(ServerPlayer player, ClassChoice choice) {
        String classId = choice.classOf(player.level().getServer(), player.getUUID()).orElse(null);
        ClassDefinition definition = classId == null ? null : choice.roster().get(classId).orElse(null);
        ClassArmor.restore(player, choice);
        String answer;
        if (definition == null || definition.weapon().isEmpty()) {
            answer = "no_class";
        } else if (holds(player.getInventory()) || isWeapon(player.containerMenu.getCarried())) {
            answer = "have";
        } else if (holds(player.getEnderChestInventory())) {
            answer = "ender_chest";
        } else {
            ClassSelection.give(player, List.of(ClassChoice.kit(definition, player.registryAccess()).getFirst()));
            answer = "given";
        }
        return Component.translatable("dialogue.rpgmod.reissue." + answer);
    }

    private static boolean holds(Container container) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (isWeapon(container.getItem(slot))) return true;
        }
        return false;
    }

    private static boolean isWeapon(ItemStack stack) {
        return !stack.isEmpty() && ItemMarks.classWeapon(stack).isPresent();
    }
}
