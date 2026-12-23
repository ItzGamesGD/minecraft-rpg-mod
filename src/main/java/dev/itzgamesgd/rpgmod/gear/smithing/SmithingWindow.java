package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** The server side of the smithing window (decision 0024). The window only asks; {@link Smithing} decides and pays. */
public final class SmithingWindow {
    /** The one button. Its argument is the level the player wants to reach. */
    public static final String SMITH = "smith";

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
        // With the player's own 1, as the item's tooltip counts it.
        double attack = weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
        int money = smithing.money(player);
        Smithing.Outcome outcome = smithing.check(player, state.level() + 1);
        if (state.level() >= track.maxLevel()) {
            return new SmithingView(weapon.copy(), state, track.maxLevel(), attack, attack, money, 0, List.of(), outcome.key());
        }
        SmithingTrack.Step step = track.next(state.level());
        List<SmithingView.Cost> costs = step.materials().entrySet().stream().map(m -> new SmithingView.Cost(
                Materials.stack(m.getKey(), 1), Materials.count(player.getInventory(), m.getKey()), m.getValue())).toList();
        return new SmithingView(weapon.copy(), state, track.maxLevel(), attack, attack - track.attack(state) + step.attack(),
                money, step.money(), costs, outcome.key());
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!action.equals(SMITH)) return;
        if (!places.getOrDefault(player.getUUID(), () -> false).getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.smith.too_far"));
            return;
        }
        int level;
        try {
            level = Integer.parseInt(argument);
        } catch (NumberFormatException e) {
            return;
        }
        if (smithing.smith(player, level) == Smithing.Outcome.DONE) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.2f);
        }
        // Refused or not, show how things stand now.
        show(player);
    }
}
