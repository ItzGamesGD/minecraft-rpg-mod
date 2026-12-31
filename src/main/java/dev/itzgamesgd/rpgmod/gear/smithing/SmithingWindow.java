package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** The server side of the smithing window (decision 0024). The window only asks; {@link Smithing} decides and pays. */
public final class SmithingWindow {
    /** The one button. Its argument is the level the player wants to reach. */
    public static final String SMITH = "smith";
    /** The same button at the highest level of a tier. Its argument is the tier the player wants to reach, counted from 0. */
    public static final String BREAK_THROUGH = "break_through";
    /** Puts another piece on the anvil. Its argument is the {@link Piece}. */
    public static final String PIECE = "piece";
    /** Puts a boss core on the anvil. Its argument is the core. */
    public static final String CORE = "core";
    /** The button while one lies there. Its argument is the core. */
    public static final String FORGE = "forge";

    private final Smithing smithing;
    private final ArmorSmithing armor;
    private final CoreSmith cores;
    private final ScreenType<SmithingView> type;
    private final Map<UUID, BooleanSupplier> places = new HashMap<>();
    private final Map<UUID, Piece> chosen = new HashMap<>();
    /** Whoever has a boss core on the anvil in place of a piece, and which. */
    private final Map<UUID, String> chosenCores = new HashMap<>();

    public SmithingWindow(Smithing smithing, ArmorSmithing armor, CoreSmith cores) {
        this.smithing = smithing;
        this.armor = armor;
        this.cores = cores;
        this.type = RpgScreens.register(RpgIds.id("smithing"), SmithingView.CODEC, this::pressed);
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<SmithingView> type() {
        return type;
    }

    /** Opens the window for someone who may use it from anywhere, such as an operator. */
    public boolean open(ServerPlayer player) {
        return open(player, () -> true);
    }

    /** Opens the window; every press first asks {@code stillThere}, so walking away from the smith closes it. */
    public boolean open(ServerPlayer player, BooleanSupplier stillThere) {
        places.put(player.getUUID(), stillThere);
        chosen.put(player.getUUID(), Piece.WEAPON);
        chosenCores.remove(player.getUUID());
        return show(player);
    }

    /** The same, asked for in a conversation: what is in the way is the smith's answer. */
    public Optional<Component> openFromTalk(ServerPlayer player, BooleanSupplier stillThere) {
        if (smithing.trackOf(player).isEmpty()) return Optional.of(Component.translatable("dialogue.rpgmod.smithing.no_class"));
        if (smithing.weapon(player).isEmpty()) return Optional.of(Component.translatable("dialogue.rpgmod.smithing.no_weapon"));
        open(player, stillThere);
        return Optional.empty();
    }

    private Smithable smithable(Piece piece) {
        return piece.armor() ? armor.piece(piece) : smithing;
    }

    /** Shows the window, or refreshes it. Without a class weapon there is nothing to show: it says so and closes. */
    private boolean show(ServerPlayer player) {
        if (smithing.trackOf(player).isEmpty()) return refuse(player, Smithing.Outcome.NO_CLASS);
        smithing.showOnItems(player);
        armor.showOnItems(player);
        if (smithing.weapon(player).isEmpty()) return refuse(player, Smithing.Outcome.NO_WEAPON);
        List<SmithingView.Tab> pieces = new ArrayList<>();
        for (Piece piece : Piece.values()) {
            Smithable each = smithable(piece);
            if (each.ladder(player).isEmpty()) continue;
            each.item(player).ifPresent(item -> pieces.add(new SmithingView.Tab(piece, item.copy(), each.state(player), each.closed(player).isEmpty())));
        }
        List<SmithingView.Core> known = cores.cores(player);
        SmithingView.Core core = known.stream().filter(each -> each.id().equals(chosenCores.get(player.getUUID())) && each.known().isPresent()).findFirst().orElse(null);
        if (core != null) return RpgScreens.open(player, type, view(player, core, pieces, known));
        Piece asked = chosen.getOrDefault(player.getUUID(), Piece.WEAPON);
        Piece piece = pieces.stream().anyMatch(tab -> tab.piece() == asked) ? asked : Piece.WEAPON;
        return RpgScreens.open(player, type, view(player, piece, pieces, known));
    }

    private boolean refuse(ServerPlayer player, Smithing.Outcome why) {
        RpgScreens.close(player, type);
        player.sendOverlayMessage(why.message());
        return false;
    }

    private SmithingView view(ServerPlayer player, Piece piece, List<SmithingView.Tab> pieces, List<SmithingView.Core> known) {
        Smithable work = smithable(piece);
        Ladder ladder = work.ladder(player).orElseThrow();
        ItemStack item = work.item(player).orElseThrow();
        WeaponState state = work.state(player);
        SmithingTrack.Tier tier = ladder.tier(state);
        // A weapon's attack is counted with what the item and the player have by themselves.
        double without = piece.armor() ? 0 : Smithing.attack(item) - ladder.amount(state);
        double now = without + ladder.amount(state);
        if (state.level() < tier.maxLevel()) {
            SmithingTrack.Step step = tier.next(state.level());
            Smithing.Outcome outcome = work.check(player, state.level() + 1);
            Component note = switch (outcome) {
                case DONE -> Component.translatable(state.cracked() ? "screen.rpgmod.smithing.mends" : "screen.rpgmod.smithing.never_fails");
                case LOCKED -> Component.translatable(work.closed(player).orElseThrow());
                default -> outcome.message();
            };
            return new SmithingView(piece, pieces, item.copy(), Optional.empty(), state, tier.maxLevel(), now, without + step.amount(),
                    step.opens().map(id -> Component.translatable("technique.rpgmod." + id)), costs(player, step.cost()), outcome == Smithing.Outcome.DONE, note, known, Optional.empty());
        }
        if (tier.breakthrough().isEmpty()) {
            return new SmithingView(piece, pieces, item.copy(), Optional.empty(), state, tier.maxLevel(), now, now, Optional.empty(), List.of(), false, Smithing.Outcome.MAX_LEVEL.message(), known, Optional.empty());
        }
        SmithingTrack.Breakthrough way = tier.breakthrough().get();
        WeaponState reached = new WeaponState(state.tier() + 1, 0, false);
        ItemStack next = item.copy();
        work.show(player, next, reached);
        Smithing.Outcome outcome = work.checkBreakthrough(player, reached.tier());
        Component note = switch (outcome) {
            case DONE -> piece.armor() ? Component.translatable("screen.rpgmod.smithing.never_fails")
                    : Component.translatable("screen.rpgmod.smithing.runes", Component.translatable("grade.rpgmod." + ladder.tier(reached).runeGrade()));
            case LOCKED -> Component.translatable(work.closed(player).or(way::message).orElseThrow());
            default -> outcome.message();
        };
        return new SmithingView(piece, pieces, item.copy(), Optional.of(next), state, tier.maxLevel(), now, without + ladder.amount(reached), Optional.empty(), costs(player, way.cost()),
                outcome == Smithing.Outcome.DONE, note, known, Optional.empty());
    }

    private SmithingView view(ServerPlayer player, SmithingView.Core core, List<SmithingView.Tab> pieces, List<SmithingView.Core> known) {
        Smithing.Outcome outcome = cores.checkForging(player, core.id());
        Component note = switch (outcome) {
            case DONE -> Component.translatable(cores.cost(core.id()).equals(SmithingTrack.Cost.NONE) ? "screen.rpgmod.smithing.core.free" : "screen.rpgmod.smithing.core.once", Component.keybind("key.rpgmod.runes"));
            case MAX_LEVEL -> Component.translatable("screen.rpgmod.smithing.core.forged.how", Component.keybind("key.rpgmod.runes"));
            default -> outcome.message();
        };
        return new SmithingView(Piece.CHEST, pieces, core.known().orElseThrow().item(), Optional.empty(), new WeaponState(core.grade() - 1, core.forged() ? 1 : 0, false), 1, 0, 0, Optional.empty(),
                core.forged() ? List.of() : costs(player, cores.cost(core.id())), outcome == Smithing.Outcome.DONE, note, known, Optional.of(core.id()));
    }

    private static List<SmithingView.Cost> costs(ServerPlayer player, SmithingTrack.Cost cost) {
        PlayerProfile profile = PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
        List<SmithingView.Cost> costs = new ArrayList<>();
        cost.materials().forEach((id, count) -> costs.add(new SmithingView.Cost(Materials.good(player, id), count)));
        cost.money().forEach((id, count) -> costs.add(new SmithingView.Cost(Currencies.good(id, profile.money(id)), count)));
        return costs;
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!List.of(SMITH, BREAK_THROUGH, PIECE, CORE, FORGE).contains(action)) return;
        if (!places.getOrDefault(player.getUUID(), () -> false).getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.smith.too_far"));
            return;
        }
        if (action.equals(PIECE)) {
            Arrays.stream(Piece.values()).filter(piece -> piece.getSerializedName().equals(argument)).findFirst().ifPresent(piece -> chosen.put(player.getUUID(), piece));
            chosenCores.remove(player.getUUID());
            show(player);
            return;
        }
        if (action.equals(CORE)) {
            chosenCores.put(player.getUUID(), argument);
            show(player);
            return;
        }
        if (action.equals(FORGE)) {
            if (cores.forge(player, argument) == Smithing.Outcome.DONE) sound(player, SoundEvents.ANVIL_USE, 1.2F);
            show(player);
            return;
        }
        // An old press about a piece must not fall on one that no longer lies there.
        if (chosenCores.containsKey(player.getUUID())) return;
        Smithable work = smithable(chosen.getOrDefault(player.getUUID(), Piece.WEAPON));
        int asked;
        try {
            asked = Integer.parseInt(argument);
        } catch (NumberFormatException e) {
            return;
        }
        if (action.equals(SMITH)) {
            if (work.smith(player, asked) == Smithing.Outcome.DONE) sound(player, SoundEvents.ANVIL_USE, 1.2F);
        } else if (work.breakThrough(player, asked) == Smithing.Outcome.DONE) {
            GrowthVfx.playBreakthroughSound(player, false);
        }
        // Refused or not, show how things stand now.
        show(player);
    }

    /** For the others around: whoever smiths hears it from their own window, when the hammer strikes. */
    private static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(player, player.blockPosition(), sound, SoundSource.PLAYERS, 0.6F, pitch);
    }
}
