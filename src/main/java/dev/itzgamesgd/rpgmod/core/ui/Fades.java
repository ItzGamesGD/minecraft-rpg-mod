package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** The screen goes black and comes back, for what the player does not see happen (decision 0067). */
public final class Fades {
    /** Ticks: until it is black, how long it stays so, and until all is seen again. */
    public record Fade(int in, int black, int out) {
        private static final Codec<Fade> CODEC = RecordCodecBuilder.create(fade -> fade.group(
                Codec.INT.fieldOf("in").forGetter(Fade::in),
                Codec.INT.fieldOf("black").forGetter(Fade::black),
                Codec.INT.fieldOf("out").forGetter(Fade::out)).apply(fade, Fade::new));
    }

    public static final HudType<Fade> HUD = RpgHuds.register(RpgIds.id("fade"), Fade.CODEC);

    private Fades() {
    }

    public static void show(ServerPlayer player, int in, int black, int out) {
        RpgHuds.show(player, HUD, Optional.of(new Fade(in, black, out)));
    }
}
