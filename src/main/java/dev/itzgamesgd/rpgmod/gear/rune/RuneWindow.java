package dev.itzgamesgd.rpgmod.gear.rune;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** The server side of the rune window: it shows what there is and passes on what is asked. {@link Runes} decides. */
public final class RuneWindow {
    /** The argument of each is a rune. */
    public static final String WEAR = "wear";
    public static final String MERGE = "merge";
    public static final String DISCARD = "discard";
    /** Back to the status window. */
    public static final String STATUS = "status";

    private final Runes runes;
    private final CombatLookup combat;
    private final ScreenType<RunesView> type;

    RuneWindow(Runes runes, CombatLookup combat) {
        this.runes = runes;
        this.combat = combat;
        this.type = RpgScreens.register(RpgIds.id("runes"), RunesView.CODEC, this::pressed);
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<RunesView> type() {
        return type;
    }

    void open(ServerPlayer player) {
        RpgScreens.open(player, type, view(player, Optional.empty()));
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        Runes.Outcome outcome = switch (action) {
            case WEAR -> runes.wear(player, argument);
            case MERGE -> runes.merge(player, argument);
            case DISCARD -> runes.discard(player, argument);
            default -> null;
        };
        if (action.equals(STATUS)) combat.openStatus(player);
        if (outcome == null) return;
        if (outcome == Runes.Outcome.DONE) {
            SoundEvent sound = switch (action) {
                case WEAR -> SoundEvents.ENCHANTMENT_TABLE_USE;
                case MERGE -> SoundEvents.AMETHYST_BLOCK_CHIME;
                default -> SoundEvents.AMETHYST_BLOCK_BREAK;
            };
            player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.8F, 1.1F);
        }
        RpgScreens.open(player, type, view(player, outcome == Runes.Outcome.DONE ? Optional.empty() : Optional.of(outcome.key())));
    }

    /** What the window would show now. */
    public RunesView view(ServerPlayer player, Optional<String> note) {
        RuneState state = runes.state(player);
        List<RunesView.Entry> entries = new ArrayList<>();
        for (Map.Entry<String, Rune> owned : runes.owned(player)) {
            String id = owned.getKey();
            Rune rune = owned.getValue();
            List<RunesView.SkillNow> skills = new ArrayList<>();
            List<Identifier> given = runes.forClass(player, rune).map(Rune.ForClass::skills).orElse(List.of());
            for (int slot = 0; slot < given.size(); slot++) {
                combat.skill(player, given.get(slot), slot).ifPresent(s -> skills.add(new RunesView.SkillNow(s.name(), s.icon(), s.mana(), s.cooldown(), s.damage())));
            }
            entries.add(new RunesView.Entry(id, rune.name(), rune.icon(), rune.grade(), state.count(id), state.worn().filter(id::equals).isPresent(),
                    Optional.of(runes.wearable(player, id)).filter(why -> why != Runes.Outcome.DONE).map(Runes.Outcome::key), rune.mergesInto().flatMap(runes::rune).map(Rune::name),
                    rune.mergesInto().filter(into -> runes.wearable(player, into) != Runes.Outcome.TOO_HIGH).isPresent(), skills));
        }
        return new RunesView(entries, note);
    }
}
