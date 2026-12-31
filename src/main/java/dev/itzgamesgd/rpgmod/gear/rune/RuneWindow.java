package dev.itzgamesgd.rpgmod.gear.rune;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * The server side of the two rune windows: they show what there is and pass on what is asked. {@link Runes} decides. The
 * storage, behind the status window, merges and throws away; a rune goes on the weapon only in the other one, which
 * opens with a key while the weapon is in the hand (decision 0076).
 */
public final class RuneWindow {
    /** The argument of each is a rune. */
    public static final String WEAR = "wear";
    public static final String MERGE = "merge";
    public static final String DISCARD = "discard";
    /** From the weapon to the armor and its boss core. */
    public static final String CORES = "cores";
    /** Back to the status window. */
    public static final String STATUS = "status";

    private final Runes runes;
    private final CombatLookup combat;
    private final Function<ServerPlayer, Optional<ItemStack>> held;
    private final ScreenType<RunesView> type;
    private final ScreenType<RunesView> equipping;
    private Function<ServerPlayer, Optional<RunesView.Armor>> armor = player -> Optional.empty();
    private Consumer<ServerPlayer> cores = player -> { };

    /** @param held the class weapon in a player's hand */
    RuneWindow(Runes runes, CombatLookup combat, Function<ServerPlayer, Optional<ItemStack>> held) {
        this.held = held;
        this.runes = runes;
        this.combat = combat;
        this.type = RpgScreens.register(RpgIds.id("runes"), RunesView.CODEC, this::pressed);
        this.equipping = RpgScreens.register(RpgIds.id("rune_equipping"), RunesView.CODEC, this::pressedEquipping);
        PayloadTypeRegistry.serverboundPlay().register(RuneRequest.TYPE, RuneRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RuneRequest.TYPE, (request, context) -> openEquipping(context.player()));
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<RunesView> type() {
        return type;
    }

    /** The one in which a rune is put on the weapon, for the client as well. */
    public ScreenType<RunesView> equipping() {
        return equipping;
    }

    /** The armor beside the weapon, and what opens its own window. */
    public void beside(Function<ServerPlayer, Optional<RunesView.Armor>> armor, Consumer<ServerPlayer> cores) {
        this.armor = armor;
        this.cores = cores;
    }

    void open(ServerPlayer player) {
        RpgScreens.open(player, type, view(player, Optional.empty()));
    }

    /** Without the weapon in the hand it only says what is missing. */
    public void openEquipping(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (held.apply(player).isPresent()) RpgScreens.open(player, equipping, equippingView(player, Optional.empty()));
        else player.sendOverlayMessage(Component.translatable(Runes.Outcome.NOT_HELD.key()));
    }

    private void pressedEquipping(ServerPlayer player, String action, String argument) {
        if (action.equals(CORES)) cores.accept(player);
        if (!action.equals(WEAR)) return;
        Runes.Outcome outcome = held.apply(player).isEmpty() ? Runes.Outcome.NOT_HELD : runes.wear(player, argument);
        if (outcome == Runes.Outcome.DONE) sound(player, SoundEvents.ENCHANTMENT_TABLE_USE);
        RpgScreens.open(player, equipping, equippingView(player, note(outcome)));
    }

    private static Optional<String> note(Runes.Outcome outcome) {
        return outcome == Runes.Outcome.DONE ? Optional.empty() : Optional.of(outcome.key());
    }

    private static void sound(ServerPlayer player, SoundEvent sound) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        Runes.Outcome outcome = switch (action) {
            case MERGE -> runes.merge(player, argument);
            case DISCARD -> runes.discard(player, argument);
            default -> null;
        };
        if (action.equals(STATUS)) combat.openStatus(player);
        if (outcome == null) return;
        if (outcome == Runes.Outcome.DONE) sound(player, action.equals(MERGE) ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_BLOCK_BREAK);
        RpgScreens.open(player, type, view(player, note(outcome)));
    }

    /** What the window that puts them on would show now: only what is for the player's class. */
    public RunesView equippingView(ServerPlayer player, Optional<String> note) {
        List<RunesView.Entry> fitting = view(player, note).runes().stream().filter(entry -> entry.look().isPresent()).toList();
        return new RunesView(fitting, note, held.apply(player).map(ItemStack::copy), armor.apply(player));
    }

    /** What the storage would show now. */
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
            entries.add(new RunesView.Entry(id, rune.name(), rune.icon(), runes.forClass(player, rune).map(Rune.ForClass::weapon), rune.grade(), state.count(id), state.worn().filter(id::equals).isPresent(),
                    Optional.of(runes.wearable(player, id)).filter(why -> why != Runes.Outcome.DONE).map(Runes.Outcome::key), rune.mergesInto().flatMap(runes::rune).map(Rune::name),
                    rune.mergesInto().filter(into -> runes.wearable(player, into) != Runes.Outcome.TOO_HIGH).isPresent(), skills));
        }
        return new RunesView(entries, note, Optional.empty(), Optional.empty());
    }
}
