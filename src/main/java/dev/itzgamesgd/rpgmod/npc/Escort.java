package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * A cart that a player sees safely along a road (decision 0071), read from {@code data/rpgmod/escorts/<id>.json}. A stage
 * of a quest says when: it waits for {@code rpgmod:escorted} with this file's name. All spots beside the road are
 * {@code [ahead, side]}: blocks on along it, and to its right or, if negative, its left.
 *
 * <pre>{@code
 * {
 *   "trail": "forest_road", "from": 484, "to": 690,       // where it waits, and where the screen goes dark
 *   "cart": ["cart", "cart_load"], "last": "stone_crate",  // files of props; the last of the load is what a thief takes
 *   "driver": {"name": "npc.rpgmod.merchant", "skin": "merchant", "horse": "chestnut"},   // who says all of what follows
 *   "waits": [{"go": [0, -6]}, {"look": [5, -9]}],        // optional: what they do beside the cart until someone comes, see Act;
 *                                                         // spots are as if the road ran north from the cart
 *   "guards": [{"name": "...", "skin": "...", "hand": "minecraft:iron_spear", "shield": true, "at": [1, 3]}],   // who go along, and where beside it
 *   "holds": 30,                                          // so many blows
 *   "greets": ["..."],                                    // to whoever comes, before it sets off
 *   "calls": "...", "breaks": "...",                      // to whoever stays behind, and once it does not hold
 *   "words": [{"at": 510, "says": "...", "by": "young_man"}],   // on the way; with "by" it is the guard with that skin who says it
 *   "attacks": [{
 *     "at": 545, "begins": "...", "won": "...",           // or {"says": "...", "by": "..."}, or several, one after the other
 *     "blocked": true,                                    // a trunk lies across the road
 *     "parties": [{"from": [16, 9], "mobs": ["rpgmod:bandit"]}],
 *     "thief": {"mob": "rpgmod:bandit", "takes": "minecraft:amethyst_block", "to": [10, 45], "says": "..."}   // takes the last of the load and gets away
 *   }],
 *   "arrives": {"place": "plains_town", "at": [4, 66], "yaw": 180, "cart": [9, 64], "cart_yaw": 90}   // in the structure's own plan
 * }
 * }</pre>
 */
record Escort(String trail, int from, int to, List<Identifier> cart, Optional<Identifier> last, Driver driver, List<Act> waits, List<Guard> guards, int holds, List<Spoken> greets, String calls, String breaks, List<Word> words,
              List<Attack> attacks, Arrival arrives) {
    record Driver(String name, String skin, String horse) {
    }

    record Guard(Fighter.Looks looks, Beside at) {
    }

    /** @param side to the right of whoever goes along the road, or to the left if negative */
    record Beside(int ahead, int side) {
        private static Beside parse(Fields fields, String field) {
            Line.Spot spot = Line.Spot.parse(fields.get(field), fields.at(field));
            return new Beside(spot.x(), spot.z());
        }
    }

    /** @param by the skin of the guard who says it, or the driver does */
    record Spoken(String text, Optional<String> by) {
        private static List<Spoken> parse(JsonElement json, String where) {
            List<Spoken> all = new ArrayList<>();
            if (!json.isJsonArray()) return List.of(one(json, where));
            for (JsonElement one : json.getAsJsonArray()) all.add(one(one, where + "[" + all.size() + "]"));
            return List.copyOf(all);
        }

        private static Spoken one(JsonElement json, String where) {
            if (json.isJsonPrimitive()) return new Spoken(json.getAsString(), Optional.empty());
            Fields fields = Fields.of(json, where);
            Spoken spoken = new Spoken(fields.text("says"), Optional.of(fields.text("by")));
            fields.end();
            return spoken;
        }
    }

    record Word(int at, Spoken says) {
    }

    record Attack(int at, List<Spoken> begins, List<Spoken> won, boolean blocked, List<Party> parties, Optional<Thief> thief) {
    }

    record Party(Beside from, List<Identifier> mobs) {
    }

    record Thief(Identifier mob, Identifier takes, Beside to, String says) {
    }

    record Arrival(String place, Line.Spot at, int yaw, Line.Spot cart, int cartYaw) {
    }

    static Escort parse(JsonElement element) {
        Fields fields = Fields.of(element, "escort");
        Fields driver = Fields.of(fields.get("driver"), "driver");
        List<Guard> guards = new ArrayList<>();
        for (JsonElement one : fields.has("guards") ? fields.list("guards") : List.<JsonElement>of()) guards.add(guard(Fields.of(one, "guards[" + guards.size() + "]")));
        List<Word> words = new ArrayList<>();
        for (JsonElement one : fields.has("words") ? fields.list("words") : List.<JsonElement>of()) {
            Fields word = Fields.of(one, "words[" + words.size() + "]");
            words.add(new Word(word.whole("at", 0, 100000), new Spoken(word.text("says"), word.optionalText("by"))));
            word.end();
        }
        List<Attack> attacks = new ArrayList<>();
        for (JsonElement one : fields.list("attacks")) attacks.add(attack(Fields.of(one, "attacks[" + attacks.size() + "]")));
        Escort escort = new Escort(fields.text("trail"), fields.whole("from", 0, 100000), fields.whole("to", 1, 100000),
                fields.list("cart").stream().map(prop -> RpgIds.id(prop.getAsString())).toList(), fields.optionalText("last").map(RpgIds::id),
                new Driver(driver.text("name"), driver.text("skin"), driver.text("horse")), fields.has("waits") ? Act.parse(fields.list("waits"), "waits") : List.of(), List.copyOf(guards), fields.whole("holds", 1, 1000), Spoken.parse(fields.get("greets"), "greets"), fields.text("calls"), fields.text("breaks"),
                List.copyOf(words), List.copyOf(attacks), arrival(Fields.of(fields.get("arrives"), "arrives")));
        driver.end();
        fields.end();
        int last = escort.from;
        for (Attack attack : attacks) {
            if (attack.at <= last || attack.at >= escort.to) throw new IllegalArgumentException("the attacks must be on the way, one after the other");
            last = attack.at;
        }
        escort.spoken().flatMap(spoken -> spoken.by().stream()).filter(by -> guards.stream().noneMatch(guard -> guard.looks().skin().equals(by))).findFirst().ifPresent(by -> {
            throw new IllegalArgumentException("no guard is " + by);
        });
        return escort;
    }

    /** All that is said on the way, but for what only the driver says. */
    Stream<Spoken> spoken() {
        return Stream.of(greets.stream(), words.stream().map(Word::says), attacks.stream().flatMap(attack -> Stream.concat(attack.begins().stream(), attack.won().stream()))).flatMap(all -> all);
    }

    private static Guard guard(Fields fields) {
        Guard guard = new Guard(new Fighter.Looks(fields.text("name"), fields.text("skin"), Identifier.parse(fields.text("hand")), yes(fields, "shield")), Beside.parse(fields, "at"));
        fields.end();
        return guard;
    }

    private static boolean yes(Fields fields, String field) {
        return fields.has(field) && fields.get(field).getAsBoolean();
    }

    private static Attack attack(Fields fields) {
        List<Party> parties = new ArrayList<>();
        for (JsonElement one : fields.list("parties")) {
            Fields party = Fields.of(one, fields.at("parties") + "[" + parties.size() + "]");
            List<Identifier> mobs = party.list("mobs").stream().map(mob -> Identifier.parse(mob.getAsString())).toList();
            if (mobs.isEmpty()) throw new IllegalArgumentException(party.at("mobs") + " is empty");
            parties.add(new Party(Beside.parse(party, "from"), mobs));
            party.end();
        }
        if (parties.isEmpty()) throw new IllegalArgumentException(fields.at("parties") + " is empty");
        Attack attack = new Attack(fields.whole("at", 1, 100000), Spoken.parse(fields.get("begins"), fields.at("begins")), Spoken.parse(fields.get("won"), fields.at("won")), yes(fields, "blocked"), List.copyOf(parties),
                fields.has("thief") ? Optional.of(thief(Fields.of(fields.get("thief"), fields.at("thief")))) : Optional.empty());
        fields.end();
        return attack;
    }

    private static Thief thief(Fields fields) {
        Thief thief = new Thief(Identifier.parse(fields.text("mob")), Identifier.parse(fields.text("takes")), Beside.parse(fields, "to"), fields.text("says"));
        fields.end();
        return thief;
    }

    private static Arrival arrival(Fields fields) {
        Arrival arrival = new Arrival(fields.text("place"), Line.Spot.parse(fields.get("at"), fields.at("at")), Json.integer(fields.get("yaw"), fields.at("yaw")),
                Line.Spot.parse(fields.get("cart"), fields.at("cart")), Json.integer(fields.get("cart_yaw"), fields.at("cart_yaw")));
        fields.end();
        return arrival;
    }

    void check(Consumer<String> problem) {
        Stream.concat(cart.stream(), last.stream()).filter(prop -> !DataFolders.has("props", prop)).forEach(prop -> problem.accept("shows unknown prop " + prop));
        if (Shown.color(driver.horse()).isEmpty()) problem.accept("has an unknown kind of horse, " + driver.horse());
        Act.check(waits, problem);
        guards.stream().map(guard -> guard.looks().hand()).filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).distinct().forEach(item -> problem.accept("gives someone unknown item " + item));
        attacks.stream().flatMap(attack -> attack.thief().stream()).map(Thief::takes).filter(item -> !BuiltInRegistries.ITEM.containsKey(item))
                .forEach(item -> problem.accept("has unknown item " + item + " stolen"));
        attacks.stream().flatMap(attack -> Stream.concat(attack.parties().stream().flatMap(party -> party.mobs().stream()), attack.thief().stream().map(Thief::mob)))
                .distinct().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).forEach(mob -> problem.accept("sends unknown mob " + mob));
    }
}
