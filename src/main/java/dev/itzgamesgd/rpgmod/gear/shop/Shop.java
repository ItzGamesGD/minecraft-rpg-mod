package dev.itzgamesgd.rpgmod.gear.shop;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What someone sells, read from {@code data/rpgmod/shops/<id>.json}:
 *
 * <pre>{@code
 * {
 *   "currency": "gold",
 *   "goods": [{"supply": "health_potion", "price": 20}]   // files under data/rpgmod/supplies/, and what one costs
 * }
 * }</pre>
 */
public record Shop(String currency, List<Ware> goods) {
    public record Ware(String supply, int price) {
    }

    public Shop {
        goods = List.copyOf(goods);
    }

    static Shop parse(JsonElement json) {
        Fields fields = Fields.of(json, "shop");
        List<Ware> goods = new ArrayList<>();
        for (JsonElement entry : fields.list("goods")) {
            Fields ware = Fields.of(entry, "goods");
            goods.add(new Ware(ware.text("supply"), ware.whole("price", 1, 1_000_000)));
            ware.end();
        }
        if (goods.isEmpty()) throw new IllegalArgumentException("goods must not be empty");
        if (goods.stream().map(Ware::supply).distinct().count() != goods.size()) throw new IllegalArgumentException("goods has something twice");
        Shop shop = new Shop(fields.text("currency"), goods);
        fields.end();
        return shop;
    }

    Optional<Ware> ware(String supply) {
        return goods.stream().filter(ware -> ware.supply().equals(supply)).findFirst();
    }
}
