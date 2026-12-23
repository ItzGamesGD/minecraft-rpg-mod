package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Refuses clicks that would take a bound item away. Runs on the client too, so both agree on what happened. */
@Mixin(AbstractContainerMenu.class)
abstract class ContainerMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void rpgmod$keepBoundItems(int slotId, int button, ContainerInput input, Player player, CallbackInfo info) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (!BoundItems.blocksClick(menu, slotId, button, input, player)) return;
        info.cancel();
        BoundItems.tell(player);
        if (player instanceof ServerPlayer) menu.sendAllDataToRemote();
    }
}
