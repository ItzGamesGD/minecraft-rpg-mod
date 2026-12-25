package dev.itzgamesgd.rpgmod.combat.mixin;

import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells of every swing, also of one that meets nobody (decision 0073). The game itself has no event for that. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    /** On the server's thread, and before the swing uses up the charge. */
    @Inject(method = "handlePunch", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
    private void rpgmod$struck(ServerboundPunchPacket packet, CallbackInfo ci) {
        Techniques.current().struck(player);
    }
}
