package dev.itzgamesgd.rpgmod.core.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/**
 * Tells a player what has just happened (decision 0065), in the look of the mod's windows and not in the chat, which
 * belongs to people. Large ones are for what one worked for; everything else is a card at the edge.
 */
public final class Notices {
    private static final HudType<Notice> TYPE = RpgHuds.register(RpgIds.id("notice"), Notice.CODEC);

    private Notices() {
    }

    /** For the client, to say how it is drawn. */
    public static HudType<Notice> type() {
        return TYPE;
    }

    /** In the middle of the screen. It stands in front of a fight, so each says how long it needs. */
    public static void large(ServerPlayer player, Notice.Look look, int ticks, Component title, Component... lines) {
        send(player, new Notice(look, true, title, List.of(lines), ticks));
    }

    /** At the right edge, for as long as it takes to read. */
    public static void card(ServerPlayer player, Notice.Look look, Component title, Component... lines) {
        int letters = title.getString().length();
        for (Component line : lines) letters += line.getString().length();
        send(player, new Notice(look, false, title, List.of(lines), Mth.clamp(80 + 3 * letters, 100, 280)));
    }

    private static void send(ServerPlayer player, Notice notice) {
        RpgHuds.show(player, TYPE, Optional.of(notice));
    }
}
