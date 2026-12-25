package dev.itzgamesgd.rpgmod.combat.dummy;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;

/**
 * Where straw men stand, read from {@code data/rpgmod/dummies/<id>.json}: {@code {"place": "plains_town", "at": [[-38, -14]]}},
 * columns of the plan of what stands at that place. Only one that the town really has there can be struck.
 */
record DummyYard(String place, List<Spot> at) {
    record Spot(int x, int z) {
    }

    static DummyYard parse(JsonElement element) {
        Fields fields = Fields.of(element, "dummies");
        List<Spot> spots = new ArrayList<>();
        for (JsonElement one : fields.list("at")) {
            String where = fields.at("at") + "[" + spots.size() + "]";
            if (!one.isJsonArray() || one.getAsJsonArray().size() != 2) throw new IllegalArgumentException(where + " must be [x, z]");
            spots.add(new Spot(Json.integer(one.getAsJsonArray().get(0), where), Json.integer(one.getAsJsonArray().get(1), where)));
        }
        DummyYard yard = new DummyYard(fields.text("place"), List.copyOf(spots));
        fields.end();
        return yard;
    }
}
