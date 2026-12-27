package dev.itzgamesgd.rpgmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The picture shakes where the game itself tilts it for whoever is hurt (decision 0082). */
@Mixin(GameRenderer.class)
public abstract class CameraShakeMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"))
    private void rpgmod$shake(CameraRenderState camera, PoseStack pose, CallbackInfo info) {
        Impacts.shake(pose);
    }
}
