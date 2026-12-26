package dev.itzgamesgd.rpgmod.gear.shop;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Supplies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Sells supplies for money, and shows the window for it. */
public final class Shops {
    /** The window's one action. The argument is {@code <supply>:<how many>}. */
    public static final String BUY = "buy";
    /** At most a full stack at once. */
    private static final int MOST = 99;

    private final DataFolder<Shop> shops = DataFolders.register("shops", (id, json) -> Shop.parse(json), (files, problem) -> files.forEach((file, shop) -> {
        if (!Currencies.exists(shop.currency())) problem.accept(file + " takes unknown currency " + shop.currency());
        shop.goods().stream().filter(ware -> !Supplies.exists(ware.supply())).forEach(ware -> problem.accept(file + " sells unknown supply " + ware.supply()));
    }));
    private final ScreenType<ShopView> type = RpgScreens.register(RpgIds.id("shop"), ShopView.CODEC, this::pressed);
    /** Where each player shops, and whether they still stand there. */
    private final Map<UUID, Visit> visits = new HashMap<>();

    private record Visit(String shop, BooleanSupplier stillThere) {
    }

    /** Lets a conversation open this shop. Call it while the mod starts. */
    public void offer(String action, String shop) {
        Interactions.register(RpgIds.id(action), (player, stillThere) -> {
            shops.get(RpgIds.id(shop)).ifPresent(there -> {
                visits.put(player.getUUID(), new Visit(shop, stillThere));
                RpgScreens.open(player, type, view(player, there));
            });
            return Optional.empty();
        });
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<ShopView> type() {
        return type;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    private static ShopView view(ServerPlayer player, Shop shop) {
        int money = profiles(player).get(player.getUUID()).money(shop.currency());
        return new ShopView(Currencies.good(shop.currency(), money), shop.goods().stream().map(ware ->
                new ShopView.Row(ware.supply(), Supplies.good(player, ware.supply()), Component.translatable("item.rpgmod." + ware.supply() + ".about"), ware.price())).toList());
    }

    /** Sells this many. False, and nothing changes, if it is not sold there or the money is short. */
    public boolean buy(ServerPlayer player, String shop, String supply, int count) {
        Shop there = shops.get(RpgIds.id(shop)).orElse(null);
        Shop.Ware ware = there == null ? null : there.ware(supply).orElse(null);
        if (ware == null || count < 1 || count > MOST) return false;
        int cost = ware.price() * count;
        if (profiles(player).get(player.getUUID()).money(there.currency()) < cost) return false;
        profiles(player).update(player.getUUID(), p -> p.addMoney(there.currency(), -cost));
        Supplies.give(player, supply, count);
        return true;
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        String[] asked = argument.split(":");
        if (!action.equals(BUY) || asked.length != 2 || !asked[0].matches("[a-z0-9_]+") || !asked[1].matches("[0-9]{1,2}")) return;
        Visit visit = visits.get(player.getUUID());
        if (visit == null || !visit.stillThere().getAsBoolean()) {
            RpgScreens.close(player, type);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.npc.too_far"));
            return;
        }
        if (buy(player, visit.shop(), asked[0], Integer.parseInt(asked[1]))) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 0.7F);
        }
        shops.get(RpgIds.id(visit.shop())).ifPresent(there -> RpgScreens.open(player, type, view(player, there)));
    }
}
