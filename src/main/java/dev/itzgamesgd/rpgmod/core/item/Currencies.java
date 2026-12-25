package dev.itzgamesgd.rpgmod.core.item;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What players pay with, read from {@code data/rpgmod/currencies/<id>.json}. Each region brings one, and a number of
 * them is worth one of the next (decision 0045):
 *
 * <pre>{@code
 * {
 *   "order": 2,
 *   "name": "currency.rpgmod.sapphire",
 *   "icon": "rpgmod:currency_sapphire",   // a sprite of 16 x 16
 *   "from_previous": 100                  // so many of the one before are one of it; none for the first
 * }
 * }</pre>
 *
 * How much of each a player has is in their profile.
 */
public final class Currencies {
    /** The first one, for whoever has to name one in code. */
    public static final String GOLD = "gold";

    public record Currency(int order, String name, Identifier icon, Optional<Integer> fromPrevious) {
        static Currency parse(JsonElement json) {
            Fields fields = Fields.of(json, "currency");
            Currency currency = new Currency(fields.whole("order", 1, 100), fields.text("name"), Identifier.parse(fields.text("icon")),
                    fields.has("from_previous") ? Optional.of(fields.whole("from_previous", 2, 1_000_000)) : Optional.empty());
            fields.end();
            return currency;
        }
    }

    private static DataFolder<Currency> folder;

    private Currencies() {
    }

    /** Registers the folder. Called once, before the features start. */
    public static void install() {
        folder = DataFolders.register("currencies", (id, json) -> Currency.parse(json), Currencies::check);
    }

    static void check(SortedMap<Identifier, Currency> files, Consumer<String> problem) {
        List<Currency> all = files.values().stream().sorted(Comparator.comparingInt(Currency::order)).toList();
        for (int i = 0; i < all.size(); i++) {
            if (i > 0 && all.get(i).order() == all.get(i - 1).order()) problem.accept(all.get(i).name() + " has the order of another one");
            if (all.get(i).fromPrevious().isPresent() != i > 0) problem.accept(all.get(i).name() + (i > 0 ? " needs" : " cannot have") + " from_previous");
        }
        if (!files.containsKey(RpgIds.id(GOLD))) problem.accept("there is no " + GOLD);
    }

    /** Every currency, the first region's first. */
    public static List<String> ids() {
        return folder.all().entrySet().stream().sorted(Comparator.comparingInt(e -> e.getValue().order())).map(Map.Entry::getKey).map(Identifier::getPath).toList();
    }

    public static Optional<Currency> get(String id) {
        return folder.get(RpgIds.id(id));
    }

    public static boolean exists(String id) {
        return get(id).isPresent();
    }

    public static Component name(String id) {
        return get(id).<Component>map(c -> Component.translatable(c.name())).orElse(Component.literal(id));
    }

    /** So much of it, to be shown. */
    public static Good good(String id, int count) {
        return new Good(name(id), ItemStack.EMPTY, get(id).map(Currency::icon), count);
    }
}
