package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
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

    private record Black(int from, int until) {
    }

    /** Gone together with the player. */
    private static final Map<ServerPlayer, Black> BLACK = new WeakHashMap<>();

    private Fades() {
    }

    public static void show(ServerPlayer player, int in, int black, int out) {
        int now = player.level().getServer().getTickCount();
        BLACK.put(player, new Black(now + in, now + in + black));
        RpgHuds.show(player, HUD, Optional.of(new Fade(in, black, out)));
    }

    /** Whether the player sees nothing at all at the moment, and something may change before their eyes. */
    public static boolean dark(ServerPlayer player) {
        Black black = BLACK.get(player);
        int now = player.level().getServer().getTickCount();
        return black != null && now >= black.from && now < black.until;
    }
}
