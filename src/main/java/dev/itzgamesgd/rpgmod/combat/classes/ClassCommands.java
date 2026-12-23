package dev.itzgamesgd.rpgmod.combat.classes;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /rpgmod class} (your class, or the selection screen again if you have none),
 * {@code /rpgmod class choose <id>} (what the screen's buttons run; any player, the server decides) and
 * {@code /rpgmod class reset <player>} (operators: forget a pick and its kit).
 */
final class ClassCommands {
    private ClassCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, ClassSelection selection) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("class")
                .executes(c -> show(c, selection))
                .then(Commands.literal("choose")
                        .then(Commands.argument("class", StringArgumentType.word())
                                .executes(c -> choose(c, selection, StringArgumentType.getString(c, "class")))))
                .then(Commands.literal("reset")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> reset(c, selection, EntityArgument.getPlayer(c, "player")))))));
    }

    private static int show(CommandContext<CommandSourceStack> c, ClassSelection selection) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<String> picked = selection.choice().classOf(c.getSource().getServer(), player.getUUID());
        if (picked.isPresent()) {
            c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.class.current", name(selection, picked.get())), false);
            return 1;
        }
        selection.open(player);
        return 0;
    }

    private static int choose(CommandContext<CommandSourceStack> c, ClassSelection selection, String classId)
            throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        ClassChoice.Result result;
        try {
            result = selection.choice().choose(c.getSource().getServer(), player.getUUID(), classId);
        } catch (IllegalArgumentException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
        switch (result.outcome()) {
            case CHOSEN -> {
                ClassSelection.give(player, result.kit());
                c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.class.chosen", name(selection, classId)), false);
                return 1;
            }
            case ALREADY_CHOSEN -> c.getSource().sendFailure(
                    Component.translatable("message.rpgmod.class.already", name(selection, result.classId())));
            case LOCKED -> {
                c.getSource().sendFailure(Component.translatable("message.rpgmod.class.locked", name(selection, classId)));
                selection.open(player);
            }
            case UNKNOWN -> c.getSource().sendFailure(Component.translatable("message.rpgmod.class.unknown", classId));
        }
        return 0;
    }

    private static int reset(CommandContext<CommandSourceStack> c, ClassSelection selection, ServerPlayer target) {
        boolean had = selection.choice().reset(c.getSource().getServer(), target.getUUID());
        // The weapon cannot be thrown away, so the reset has to take it, or the next pick would give a second one.
        takeClassWeapons(target);
        c.getSource().sendSuccess(() -> Component.translatable(had ? "message.rpgmod.class.reset" : "message.rpgmod.class.reset_none",
                target.getDisplayName()), true);
        return had ? 1 : 0;
    }

    private static void takeClassWeapons(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (ItemMarks.classWeapon(inventory.getItem(slot)).isPresent()) inventory.setItem(slot, ItemStack.EMPTY);
        }
        if (ItemMarks.classWeapon(player.containerMenu.getCarried()).isPresent()) player.containerMenu.setCarried(ItemStack.EMPTY);
    }

    private static Component name(ClassSelection selection, String classId) {
        return selection.choice().roster().get(classId)
                .<Component>map(d -> Component.translatable(d.name()))
                .orElse(Component.literal(classId));
    }
}
