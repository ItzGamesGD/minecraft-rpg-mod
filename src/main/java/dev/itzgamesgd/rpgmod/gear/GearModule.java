package dev.itzgamesgd.rpgmod.gear;

import dev.itzgamesgd.rpgmod.core.BossCoreLookup;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.RuneLookup;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.gear.bosscore.BossCores;
import dev.itzgamesgd.rpgmod.gear.bosscore.CoreWindow;
import dev.itzgamesgd.rpgmod.gear.bosscore.CoresView;
import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import dev.itzgamesgd.rpgmod.gear.enchant.Enchant;
import dev.itzgamesgd.rpgmod.gear.enchant.Enchants;
import dev.itzgamesgd.rpgmod.gear.exchange.Exchange;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import dev.itzgamesgd.rpgmod.gear.shop.Shops;
import dev.itzgamesgd.rpgmod.gear.smithing.ArmorSmithing;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingCommands;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import dev.itzgamesgd.rpgmod.gear.rune.Rune;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import dev.itzgamesgd.rpgmod.gear.smithing.Piece;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Gear: the class weapon, how it grows and stays with its owner, the runes and enchants on it, the class armor and the boss cores in it, changing the currencies that pay for it (decisions 0045, 0089), and buying supplies. */
public final class GearModule implements RpgModule {
    private static final int SHOW_EVERY_TICKS = 20;
    private static volatile Smithing smithing;
    private static volatile ArmorSmithing armor;
    private static volatile SmithingWindow window;
    private static volatile Runes runes;
    private static volatile Enchants enchants;
    private static volatile BossCores cores;
    private static volatile CoreWindow coreWindow;
    private static volatile Exchange exchange;
    private static volatile Shops shops;

    @Override
    public String id() {
        return "gear";
    }

    @Override
    public void initialize(RpgServices services) {
        CombatLookup combat = services.require(CombatLookup.class);
        // Each asks the other, and only once a player is there.
        Runes owned = new Runes(combat, player -> smithing.runeGrade(player), player -> smithing.held(player));
        services.register(RuneLookup.class, owned);
        Enchants enchanted = new Enchants(combat, player -> smithing.held(player));
        Smithing rules = new Smithing(player -> owned.worn(player).map(Rune.ForClass::weapon),
                player -> enchanted.current(player).map(Enchant::name));
        owned.whenChanged(rules::showOnItems);
        enchanted.whenChanged(rules::showOnItems);
        runes = owned;
        enchants = enchanted;
        ArmorSmithing pieces = new ArmorSmithing();
        BossCores hearts = new BossCores(combat, pieces);
        cores = hearts;
        coreWindow = new CoreWindow(hearts, player -> rules.held(player).map(held -> new CoresView.Weapon(held.copy(), owned.wornIcon(player))), owned.window()::openEquipping);
        owned.window().beside(player -> hearts.owned(player).isEmpty() ? Optional.empty()
                : pieces.piece(Piece.CHEST).item(player).map(chest -> new RunesView.Armor(chest.copy(), hearts.of(player).map(BossCoreLookup.InArmor::item))), coreWindow::open);
        SmithingWindow opened = new SmithingWindow(rules, pieces, hearts);
        smithing = rules;
        armor = pieces;
        services.register(BossCoreLookup.class, hearts);
        services.register(WeaponLookup.class, rules);
        BoundItems.install();
        Interactions.register(RpgIds.id("smithing"), opened::openFromTalk);
        Exchange changer = new Exchange();
        Interactions.register(RpgIds.id("exchange"), changer::openFromTalk);
        exchange = changer;
        Shops sellers = new Shops();
        sellers.offer("potions", "potion_seller");
        shops = sellers;
        window = opened;
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> SmithingCommands.register(dispatcher, rules, pieces, opened));
        // A weapon taken from a chest, handed over or copied shows its holder's level within a second, and armor put on or off counts or no longer does.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SHOW_EVERY_TICKS != 0) return;
            server.getPlayerList().getPlayers().forEach(rules::showOnItems);
            server.getPlayerList().getPlayers().forEach(pieces::showOnItems);
            server.getPlayerList().getPlayers().forEach(hearts::showOnArmor);
        });
    }

    /** The installed rules, for tests. */
    public static Smithing smithing() {
        return smithing;
    }

    /** The installed rules of the armor, for tests and for what lessens a blow. */
    public static ArmorSmithing armor() {
        return armor;
    }

    /** The installed runes, for tests and for the client that draws their window. */
    public static Runes runes() {
        return runes;
    }

    /** The installed weapon enchants, for tests and for the client that draws their window. */
    public static Enchants enchants() {
        return enchants;
    }

    /** The installed boss cores, for tests and for what pushes or strikes a player. */
    public static BossCores cores() {
        return cores;
    }

    /** The window that puts a core into the armor, for tests and for the client that draws it. */
    public static CoreWindow coreWindow() {
        return coreWindow;
    }

    /** Changing currencies, for tests and for the client that draws its window. */
    public static Exchange exchange() {
        return exchange;
    }

    /** Buying supplies, for tests and for the client that draws its window. */
    public static Shops shops() {
        return shops;
    }

    /** The smithing window, for whoever opens it and for the client that draws it. */
    public static SmithingWindow smithingWindow() {
        return window;
    }
}
