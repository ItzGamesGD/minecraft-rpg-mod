package dev.itzgamesgd.rpgmod.core.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/**
 * Tells a player what has just happened (decision 0065), in the look of the mod's windows and not in the chat, which
 * belongs to people. Large ones are for what one worked for; everything else is a card at the edge.
 */
public final class Notices {
    private static final HudType<Notice> TYPE = RpgHuds.register(RpgIds.id("notice"), Notice.CODEC);

    /** Whom nothing is told now. */
    private static final Set<UUID> QUIET = new HashSet<>();

    private Notices() {
    }

    /** Does this without telling the player of any of it, for what they skip (decision 0080). Server thread only. */
    public static void quietly(ServerPlayer player, Runnable what) {
        boolean outer = QUIET.add(player.getUUID());
        try {
            what.run();
        } finally {
            if (outer) QUIET.remove(player.getUUID());
        }
    }

    /** Whether the player is not to be told of anything now. What sounds with a notice is left out as well. */
    public static boolean quiet(ServerPlayer player) {
        return QUIET.contains(player.getUUID());
    }

    /** For the client, to say how it is drawn. */
    public static HudType<Notice> type() {
        return TYPE;
    }

    /** In the middle of the screen. It stands in front of a fight, so each says how long it needs. */
    public static void large(ServerPlayer player, Notice.Look look, int ticks, Component title, Component... lines) {
        send(player, new Notice(look, true, title, List.of(lines), ticks, Optional.empty()));
    }

    /** The same, and only they hear this as it comes. */
    public static void large(ServerPlayer player, Notice.Look look, int ticks, RpgSounds sound, Component title, Component... lines) {
        send(player, new Notice(look, true, title, List.of(lines), ticks, Optional.of(RpgIds.id(sound.path()))));
    }

    /** At the right edge, for as long as it takes to read. */
    public static void card(ServerPlayer player, Notice.Look look, Component title, Component... lines) {
        int letters = title.getString().length();
        for (Component line : lines) letters += line.getString().length();
        send(player, new Notice(look, false, title, List.of(lines), Mth.clamp(80 + 3 * letters, 100, 280), Optional.empty()));
    }

    /** What this told is no longer so: it goes, and does not come if it still waits for its turn. */
    public static void takeBack(ServerPlayer player, Component title) {
        RpgHuds.show(player, TYPE, Optional.of(new Notice(Notice.Look.LESSON, false, title, List.of(), 0, Optional.empty())));
    }

    private static void send(ServerPlayer player, Notice notice) {
        if (!quiet(player)) RpgHuds.show(player, TYPE, Optional.of(notice));
    }
}
