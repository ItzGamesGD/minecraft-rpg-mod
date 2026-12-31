package dev.itzgamesgd.rpgmod.gear.bosscore;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** The server side of the window that puts a core into the armor (decision 0100): the other half of the one for the weapon's rune. {@link BossCores} decides. */
public final class CoreWindow {
    /** The argument is a core, or nothing to take the one in there out. */
    public static final String SET = "set";
    /** To the weapon and its rune. */
    public static final String RUNES = "runes";

    private final BossCores cores;
    private final Function<ServerPlayer, Optional<CoresView.Weapon>> weapon;
    private final Consumer<ServerPlayer> runes;
    private final ScreenType<CoresView> type;

    /**
     * @param weapon the class weapon in a player's hand
     * @param runes  opens the window for its rune
     */
    public CoreWindow(BossCores cores, Function<ServerPlayer, Optional<CoresView.Weapon>> weapon, Consumer<ServerPlayer> runes) {
        this.cores = cores;
        this.weapon = weapon;
        this.runes = runes;
        this.type = RpgScreens.register(RpgIds.id("core_equipping"), CoresView.CODEC, this::pressed);
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<CoresView> type() {
        return type;
    }

    /** Before the first core there is nothing to see here. */
    public void open(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || cores.owned(player).isEmpty()) return;
        RpgScreens.open(player, type, view(player, Optional.empty()));
    }

    /** What the window would show now. */
    public CoresView view(ServerPlayer player, Optional<String> note) {
        return cores.view(player, note, weapon.apply(player));
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (action.equals(RUNES)) runes.accept(player);
        if (!action.equals(SET)) return;
        BossCores.Outcome outcome = cores.set(player, Optional.of(argument).filter(core -> !core.isEmpty()));
        if (outcome == BossCores.Outcome.DONE) {
            player.level().playSound(null, player.blockPosition(), argument.isEmpty() ? SoundEvents.ARMOR_EQUIP_LEATHER.value() : SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
        }
        RpgScreens.open(player, type, view(player, outcome == BossCores.Outcome.DONE ? Optional.empty() : Optional.of(outcome.key())));
    }
}
