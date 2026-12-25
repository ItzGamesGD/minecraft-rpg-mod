package dev.itzgamesgd.rpgmod.gear.exchange;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Changes currencies, always at the same rate both ways, and shows the window for it. {@code /rpgmod money give} is for operators. */
public final class Exchange {
    /** So many of the higher currency out of the lower one, and back. The argument is {@code <higher>:<how many>}. */
    public static final String UP = "up";
    public static final String DOWN = "down";

    private final ScreenType<ExchangeView> type = RpgScreens.register(RpgIds.id("exchange"), ExchangeView.CODEC, this::pressed);
    private final Map<UUID, BooleanSupplier> places = new HashMap<>();

    public Exchange() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> command(dispatcher));
    }

    private static void command(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("money").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("currency", StringArgumentType.word()).suggests((c, builder) -> SharedSuggestionProvider.suggest(Currencies.ids(), builder))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(c -> {
                                    String currency = StringArgumentType.getString(c, "currency");
                                    if (!Currencies.exists(currency)) {
                                        c.getSource().sendFailure(Component.translatable("message.rpgmod.money.unknown", currency));
                                        return 0;
                                    }
                                    int amount = IntegerArgumentType.getInteger(c, "amount");
                                    var players = EntityArgument.getPlayers(c, "players");
                                    players.forEach(player -> profiles(player).update(player.getUUID(), p -> p.addMoney(currency, amount)));
                                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.money.given", Currencies.name(currency), amount, players.size()), true);
                                    return players.size();
                                })))))));
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<ExchangeView> type() {
        return type;
    }

    /** Asked for in a conversation; every press first asks {@code stillThere}. */
    public Optional<Component> openFromTalk(ServerPlayer player, BooleanSupplier stillThere) {
        places.put(player.getUUID(), stillThere);
        RpgScreens.open(player, type, view(player));
        return Optional.empty();
    }

    private static ExchangeView view(ServerPlayer player) {
        PlayerProfile profile = profiles(player).get(player.getUUID());
        List<ExchangeView.Pair> pairs = new ArrayList<>();
        List<String> ids = Currencies.ids();
        for (int i = 1; i < ids.size(); i++) {
            String lower = ids.get(i - 1);
            String higher = ids.get(i);
            pairs.add(new ExchangeView.Pair(higher, Currencies.good(lower, profile.money(lower)), Currencies.good(higher, profile.money(higher)), rate(higher)));
        }
        return new ExchangeView(pairs);
    }

    private static int rate(String higher) {
        return Currencies.get(higher).flatMap(Currencies.Currency::fromPrevious).orElseThrow();
    }

    /** Makes this many of the higher currency out of the one below it, or that out of them. False, and nothing changes, if there is too little. */
    public boolean change(ServerPlayer player, String higher, int count, boolean up) {
        int at = Currencies.ids().indexOf(higher);
        if (at < 1 || count < 1) return false;
        String lower = Currencies.ids().get(at - 1);
        long worth = (long) count * rate(higher);
        PlayerProfile profile = profiles(player).get(player.getUUID());
        // Neither may there be too little of the one nor more of the other than can be counted.
        if (up ? profile.money(lower) < worth || profile.money(higher) > Integer.MAX_VALUE - count
                : profile.money(higher) < count || profile.money(lower) > Integer.MAX_VALUE - worth) return false;
        int sign = up ? 1 : -1;
        profiles(player).update(player.getUUID(), p -> p.addMoney(lower, (int) (-sign * worth)).addMoney(higher, sign * count));
        return true;
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        String[] asked = argument.split(":");
        if (!action.equals(UP) && !action.equals(DOWN) || asked.length != 2 || !asked[1].matches("[0-9]{1,6}")) return;
        if (!places.getOrDefault(player.getUUID(), () -> false).getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.exchange.too_far"));
            return;
        }
        if (change(player, asked[0], Integer.parseInt(asked[1]), action.equals(UP))) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 0.7F);
        }
        RpgScreens.open(player, type, view(player));
    }
}
