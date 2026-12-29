package dev.itzgamesgd.rpgmod.gear.enchant;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Server side of the weapon enchanting window (decision 0089). Re-validates every button press on the server and closes
 * if the player walks away from whoever offered it.
 */
public final class EnchantWindow {
    /** The window's one action; its argument is the enchant id. */
    public static final String APPLY = "apply";

    private record Visit(BooleanSupplier stillThere, boolean operator) {
    }

    private final Enchants enchants;
    private final Function<ServerPlayer, Optional<ItemStack>> held;
    private final ScreenType<EnchantView> type;
    private final Map<UUID, Visit> visits = new HashMap<>();

    EnchantWindow(Enchants enchants, Function<ServerPlayer, Optional<ItemStack>> held) {
        this.enchants = enchants;
        this.held = held;
        this.type = RpgScreens.register(RpgIds.id("enchant"), EnchantView.CODEC, this::pressed);
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<EnchantView> type() {
        return type;
    }

    /** Called by dialogues through {@code rpgmod:enchanting}. Returns a spoken reason if it cannot open. */
    public Optional<Component> openFromTalk(ServerPlayer player, BooleanSupplier stillThere) {
        if (!enchants.unlocked(player)) return Optional.of(Component.translatable("dialogue.rpgmod.enchant.locked"));
        if (held.apply(player).isEmpty()) return Optional.of(Component.translatable("dialogue.rpgmod.enchant.not_held"));
        visits.put(player.getUUID(), new Visit(stillThere, false));
        RpgScreens.open(player, type, view(player, Optional.empty()));
        return Optional.empty();
    }

    /** Opens for an operator via {@code /rpgmod enchant open}, even without the {@code enchanting} unlock. */
    public boolean openForOperator(ServerPlayer player) {
        if (held.apply(player).isEmpty()) {
            player.sendOverlayMessage(Component.translatable(Enchants.Outcome.NOT_HELD.key()));
            return false;
        }
        visits.put(player.getUUID(), new Visit(() -> true, true));
        return RpgScreens.open(player, type, view(player, Optional.empty()));
    }

    /** What the window would show right now. */
    public EnchantView view(ServerPlayer player, Optional<String> note) {
        int money = enchants.money(player);
        int cost = enchants.cost(player);
        Optional<String> active = enchants.currentId(player);
        boolean canPay = money >= cost;
        List<EnchantView.Card> cards = enchants.ordered().stream().map(entry -> {
            String id = entry.getKey();
            Enchant enchant = entry.getValue();
            boolean isCurrent = active.filter(id::equals).isPresent();
            return new EnchantView.Card(id, enchant.name(), enchant.about(), isCurrent, isCurrent ? 0 : cost, !isCurrent && canPay);
        }).toList();
        return new EnchantView(Currencies.good(Enchants.CURRENCY, money), cards, note);
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!action.equals(APPLY)) return;
        Visit visit = visits.get(player.getUUID());
        if (visit == null || !visit.stillThere().getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.npc.too_far"));
            return;
        }
        Enchants.Outcome outcome = enchants.apply(player, argument, !visit.operator());
        if (outcome == Enchants.Outcome.DONE) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7F, 1.15F);
        }
        RpgScreens.open(player, type, view(player, outcome == Enchants.Outcome.DONE ? Optional.empty() : Optional.of(outcome.key())));
    }

    void forget(UUID player) {
        visits.remove(player);
    }

    void clearVisits() {
        visits.clear();
    }
}
