package dev.itzgamesgd.rpgmod.core.rule;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** What a list of effects works on: for whom, and what they got out of it so far. */
public final class RuleContext {
    private final ServerPlayer player;
    private final List<Component> gains = new ArrayList<>();

    RuleContext(ServerPlayer player) {
        this.player = player;
    }

    public ServerPlayer player() {
        return player;
    }

    /** Called by an effect that gave something. Whoever ran the effects decides where the player reads it. */
    public void gained(Component what) {
        gains.add(what);
    }

    /** Everything that was gained, on one line. */
    Optional<Component> gains() {
        if (gains.isEmpty()) return Optional.empty();
        MutableComponent line = Component.empty();
        for (Component gain : gains) {
            if (!line.getSiblings().isEmpty()) line.append(Component.literal("   "));
            line.append(gain);
        }
        return Optional.of(line);
    }
}
