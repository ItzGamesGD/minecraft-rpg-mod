package dev.itzgamesgd.rpgmod.client.sound;

import dev.itzgamesgd.rpgmod.core.sound.Music;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * The music the server asks for (decision 0083). Pieces fade into each other, and one that is played through comes again
 * only after its pause, also for someone who walks out of a place and back in. For as long as the server asks for
 * anything the game's own music makes room, see {@link dev.itzgamesgd.rpgmod.client.mixin.MusicManagerMixin}.
 */
public final class MusicPlayer {
    /** Ticks until somebody who has come into a place hears its music. */
    private static final int ARRIVES = 40;
    private static final int COMES = 40;
    /** The same for a fight, which does not wait. */
    private static final int COMES_AT_ONCE = 6;
    private static final int GOES = 60;
    /** Until the next try, if the game cannot play anything now. */
    private static final int LATER = 100;

    private static Optional<Music> asked = Optional.empty();
    private static Piece playing;
    private static final List<Piece> leaving = new ArrayList<>();
    private static long now;
    private static long next;
    /** When each piece was last heard. */
    private static final Map<Identifier, Long> heard = new HashMap<>();

    private MusicPlayer() {
    }

    /** One time through a piece, or round and round. */
    private static final class Piece extends AbstractTickableSoundInstance {
        private final Identifier sound;
        private final int comes;
        private boolean goes;
        private float there;

        private Piece(Identifier sound, boolean round) {
            super(SoundEvent.createVariableRangeEvent(sound), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.sound = sound;
            comes = round ? COMES_AT_ONCE : COMES;
            looping = round;
            delay = 0;
            volume = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            there = Math.clamp(there + (goes ? -1F / GOES : 1F / comes), 0, 1);
            // An ear hears half of it as much more than half.
            volume = there * there;
            if (goes && there == 0) stop();
        }
    }

    /** Called once when the client starts. */
    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(Music.Asked.TYPE, (message, context) -> ask(message.music()));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> minecraft.execute(() -> {
            ask(Optional.empty());
            heard.clear();
        }));
    }

    private static void ask(Optional<Music> music) {
        if (asked.equals(music)) return;
        asked = music;
        Identifier sound = music.flatMap(Music::sound).orElse(null);
        if (playing != null && !playing.sound.equals(sound)) {
            playing.goes = true;
            leaving.add(playing);
            heard.put(playing.sound, now);
            playing = null;
        }
        if (sound == null || playing != null) return;
        // It has not quite gone yet.
        playing = leaving.stream().filter(piece -> piece.sound.equals(sound)).findFirst().orElse(null);
        if (playing != null) {
            leaving.remove(playing);
            playing.goes = false;
            return;
        }
        int pause = 20 * music.get().pause();
        next = pause == 0 ? now : Math.max(now + ARRIVES, heard.containsKey(sound) ? heard.get(sound) + pause : 0);
    }

    /**
     * Once a tick, also while the game is paused.
     *
     * @param room whether nothing of the game's own music is heard any more
     * @return whether the game's own music has to be silent
     */
    public static boolean tick(SoundManager sounds, boolean room) {
        now++;
        leaving.removeIf(piece -> piece.isStopped() || !sounds.isActive(piece));
        Music music = asked.orElse(null);
        if (music == null) return !leaving.isEmpty();
        if (music.sound().isEmpty()) return true;
        if (playing != null && !sounds.isActive(playing)) {
            // To its end; or the game has dropped all sounds, as when it loads them anew.
            heard.put(playing.sound, now);
            next = now + 20L * music.pause();
            playing = null;
        }
        // While the game is paused nothing gets louder, so nothing begins either.
        if (playing != null || !room || now < next || Minecraft.getInstance().isPaused()) return true;
        Piece piece = new Piece(music.sound().get(), music.pause() == 0);
        sounds.play(piece);
        if (sounds.isActive(piece)) playing = piece;
        else next = now + LATER;
        return true;
    }

    /** What is heard of it now, for tests. */
    public static Optional<Identifier> heard() {
        return Optional.ofNullable(playing).filter(piece -> Minecraft.getInstance().getSoundManager().isActive(piece)).map(piece -> piece.sound);
    }
}
