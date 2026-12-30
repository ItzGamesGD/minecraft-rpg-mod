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

    private final Smithing smithing;
    private final ScreenType<SmithingView> type;
    private final Map<UUID, BooleanSupplier> places = new HashMap<>();

    public SmithingWindow(Smithing smithing) {
        this.smithing = smithing;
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
        return show(player);
    }

    /** The same, asked for in a conversation: what is in the way is the smith's answer. */
    public Optional<Component> openFromTalk(ServerPlayer player, BooleanSupplier stillThere) {
        if (smithing.trackOf(player).isEmpty()) return Optional.of(Component.translatable("dialogue.rpgmod.smithing.no_class"));
        if (smithing.weapon(player).isEmpty()) return Optional.of(Component.translatable("dialogue.rpgmod.smithing.no_weapon"));
        open(player, stillThere);
        return Optional.empty();
    }

    /** Shows the window, or refreshes it. Without a class weapon there is nothing to show: it says so and closes. */
    private boolean show(ServerPlayer player) {
        SmithingTrack track = smithing.trackOf(player).orElse(null);
        if (track == null) return refuse(player, Smithing.Outcome.NO_CLASS);
        smithing.showOnItems(player);
        ItemStack weapon = smithing.weapon(player).orElse(null);
        if (weapon == null) return refuse(player, Smithing.Outcome.NO_WEAPON);
        return RpgScreens.open(player, type, view(player, track, weapon));
    }

    private boolean refuse(ServerPlayer player, Smithing.Outcome why) {
        RpgScreens.close(player, type);
        player.sendOverlayMessage(why.message());
        return false;
    }

    private SmithingView view(ServerPlayer player, SmithingTrack track, ItemStack weapon) {
        WeaponState state = smithing.state(player);
        SmithingTrack.Tier tier = track.tier(state);
        double attack = Smithing.attack(weapon);
        double without = attack - track.attack(state);
        if (state.level() < tier.maxLevel()) {
            SmithingTrack.Step step = tier.next(state.level());
            Smithing.Outcome outcome = smithing.check(player, state.level() + 1);
            return new SmithingView(weapon.copy(), Optional.empty(), state, tier.maxLevel(), attack, without + step.attack(),
                    step.opens().map(id -> Component.translatable("technique.rpgmod." + id)), costs(player, step.cost()),
                    outcome == Smithing.Outcome.DONE, outcome != Smithing.Outcome.DONE ? outcome.message()
                            : Component.translatable(state.cracked() ? "screen.rpgmod.smithing.mends" : "screen.rpgmod.smithing.never_fails"));
        }
        if (tier.breakthrough().isEmpty()) {
            return new SmithingView(weapon.copy(), Optional.empty(), state, tier.maxLevel(), attack, attack, Optional.empty(), List.of(), false, Smithing.Outcome.MAX_LEVEL.message());
        }
        SmithingTrack.Breakthrough way = tier.breakthrough().get();
        WeaponState reached = new WeaponState(state.tier() + 1, 0, false);
        ItemStack next = weapon.copy();
        smithing.show(player, next, track, reached);
        Smithing.Outcome outcome = smithing.checkBreakthrough(player, reached.tier());
        Component note = switch (outcome) {
            case DONE -> Component.translatable("screen.rpgmod.smithing.runes", Component.translatable("grade.rpgmod." + track.tier(reached).runeGrade()));
            case LOCKED -> Component.translatable(way.message().orElseThrow());
            default -> outcome.message();
        };
        return new SmithingView(weapon.copy(), Optional.of(next), state, tier.maxLevel(), attack, without + track.attack(reached), Optional.empty(), costs(player, way.cost()),
                outcome == Smithing.Outcome.DONE, note);
    }

    private static List<SmithingView.Cost> costs(ServerPlayer player, SmithingTrack.Cost cost) {
        PlayerProfile profile = PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
        List<SmithingView.Cost> costs = new ArrayList<>();
        cost.materials().forEach((id, count) -> costs.add(new SmithingView.Cost(Materials.good(player, id), count)));
        cost.money().forEach((id, count) -> costs.add(new SmithingView.Cost(Currencies.good(id, profile.money(id)), count)));
        return costs;
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!action.equals(SMITH) && !action.equals(BREAK_THROUGH)) return;
        if (!places.getOrDefault(player.getUUID(), () -> false).getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.smith.too_far"));
            return;
        }
        int asked;
        try {
            asked = Integer.parseInt(argument);
        } catch (NumberFormatException e) {
            return;
        }
        if (action.equals(SMITH)) {
            if (smithing.smith(player, asked) == Smithing.Outcome.DONE) sound(player, SoundEvents.ANVIL_USE, 1.2F);
        } else if (smithing.breakThrough(player, asked) == Smithing.Outcome.DONE) {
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
