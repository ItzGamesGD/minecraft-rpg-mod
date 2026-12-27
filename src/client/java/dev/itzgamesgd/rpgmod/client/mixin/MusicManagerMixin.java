package dev.itzgamesgd.rpgmod.client.mixin;

import dev.itzgamesgd.rpgmod.client.sound.MusicPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's own music makes room for that of the mod (decision 0083): it fades away, and nothing new begins until there is none of the mod's. */
@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
    private static final float FADES = 1 / 30F;
    /** Ticks of quiet between the mod's music and the next of the game's. */
    private static final int RESTS = 1200;

    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    private SoundInstance currentMusic;
    @Shadow
    private float currentGain;
    @Shadow
    private int nextSongDelay;

    @Shadow
    public abstract void stopPlaying();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rpgmod$makesRoom(CallbackInfo ci) {
        if (!MusicPlayer.tick(minecraft.getSoundManager(), currentMusic == null)) return;
        ci.cancel();
        float before = currentGain;
        if (currentMusic != null) {
            currentGain -= FADES;
            if (currentGain <= 0 || !minecraft.getSoundManager().isActive(currentMusic)) stopPlaying();
        }
        nextSongDelay = Math.max(nextSongDelay, RESTS);
        // It goes for all music, also for what comes now.
        if (currentMusic == null) currentGain = 1;
        if (currentGain != before) minecraft.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, currentGain);
    }
}
