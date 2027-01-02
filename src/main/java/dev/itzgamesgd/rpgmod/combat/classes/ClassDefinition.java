package dev.itzgamesgd.rpgmod.combat.classes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;

/**
 * One class, read from {@code data/<namespace>/classes/<id>.json} (decision 0017). Plain Java, so the rules can be
 * unit tested without a game; the kit's items stay JSON here and become item stacks on the server
 * ({@link ClassChoice}).
 *
 * <pre>{@code
 * {
 *   "order": 1,                       // place on the selection screen
 *   "name": "class.rpgmod.swordsman", // translation key
 *   "selectable": true,               // false: listed, but not open yet
 *   "health": 20, "mana": 100,        // health is only shown; mana is what there is (decision 0046)
 *   "recovery": { "health": 1, "mana": 4 }, // each second: health out of a fight, mana always
 *   "stats": { "attack": 4, ... },    // 1 to 5 for each of STATS, to compare classes; nothing in combat reads them
 *   "skills": [ { "skill": "rpgmod:leap_smash", "level": 1 }, ... ], // in the order of the keys, open from this level (decision 0049)
 *   "preview": { "weapon": "minecraft:iron_sword", "weapon_model": "rpgmod:swordsman_sword", "outfit": [ "minecraft:iron_boots", { "item": "minecraft:iron_helmet", "worn": "rpgmod:knight" } ] }, // on the screen's figure; "worn" is its look on the body, "model" in the hand
 *   "kit": {                          // given once, when the class is picked
 *     "weapon": { item stack },       // the class weapon, the main gear (DESIGN §1)
 *     "items": [ { item stack }, ... ]
 *   }
 * }
 * }</pre>
 *
 * Item stacks use the game's own item stack format ({@code id}, {@code count}, {@code components}).
 */
public record ClassDefinition(String id, int order, String name, boolean selectable, Optional<JsonObject> weapon,
                              List<JsonObject> items, Show show, Recovery recovery, List<SkillAt> skills) {
    /** The relative stats, in the order the screen lists them. */
    public static final List<String> STATS = List.of("attack", "sustain", "defense", "mobility", "range");

    /** There are never more keys for them than this (decision 0045). */
    public static final int MOST_SKILLS = 3;

    /** What the selection screen shows besides the name. {@code stats} follows {@link #STATS}; the weapon may look like another model. */
    public record Show(int health, int mana, List<Integer> stats, Optional<Identifier> weapon, Optional<Identifier> weaponModel, List<Piece> outfit) {
        public Show {
            stats = List.copyOf(stats);
            outfit = List.copyOf(outfit);
        }
    }

    /** Something the figure wears or holds. {@code worn} is a look for the body (assets/.../worn), {@code model} one for the hand. */
    public record Piece(Identifier item, Optional<Identifier> worn, Optional<Identifier> model) {
        static Piece parse(JsonElement json, String where) {
            if (json.isJsonPrimitive()) return new Piece(Identifier.parse(json.getAsString()), Optional.empty(), Optional.empty());
            Fields fields = Fields.of(json, where);
            Piece piece = new Piece(Identifier.parse(fields.text("item")), fields.optionalText("worn").map(Identifier::parse), fields.optionalText("model").map(Identifier::parse));
            fields.end();
            return piece;
        }
    }

    /** How much comes back each second: health once a fight is over, mana all the time (decision 0046). */
    public record Recovery(double health, double mana) {
        public static final Recovery USUAL = new Recovery(1, 4);
    }

    /**
     * A skill of the class and the level that opens it. With {@code unlock} it also waits until somebody teaches it
     * (decision 0111): {@code {"skill": "rpgmod:leap_smash", "level": 1, "unlock": "first_skill"}}.
     */
    public record SkillAt(Identifier skill, int level, Optional<String> unlock) {
    }

    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");

    public ClassDefinition {
        items = List.copyOf(items);
        skills = List.copyOf(skills);
    }

    /** Reads one class file. Throws {@link IllegalArgumentException} with a readable reason. */
    public static ClassDefinition parse(String id, JsonElement element) {
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("class id '" + id + "' must be lower case letters, digits or _");
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("class " + id + ": not a JSON object");
        JsonObject json = element.getAsJsonObject();
        int order = integer(json, id, "order");
        String name = json.has("name") ? json.get("name").getAsString() : "class.rpgmod." + id;
        boolean selectable = json.has("selectable") && json.get("selectable").getAsBoolean();
        Optional<JsonObject> weapon = Optional.empty();
        List<JsonObject> items = new ArrayList<>();
        if (json.has("kit")) {
            JsonObject kit = object(json.get("kit"), id, "kit");
            if (kit.has("weapon")) weapon = Optional.of(object(kit.get("weapon"), id, "kit.weapon"));
            if (kit.has("items")) {
                if (!kit.get("items").isJsonArray()) throw new IllegalArgumentException("class " + id + ": kit.items must be a list");
                JsonArray array = kit.getAsJsonArray("items");
                for (JsonElement item : array) items.add(object(item, id, "kit.items[]"));
            }
        }
        if (selectable && weapon.isEmpty()) {
            throw new IllegalArgumentException("class " + id + " is selectable but its kit has no weapon");
        }
        return new ClassDefinition(id, order, name, selectable, weapon, items, show(json, id), recovery(json, id), skills(json, id));
    }

    private static Show show(JsonObject json, String id) {
        List<Integer> stats = new ArrayList<>();
        if (json.has("stats")) {
            JsonObject given = object(json.get("stats"), id, "stats");
            for (String stat : STATS) {
                int value = integer(given, id, stat);
                if (value < 1 || value > 5) throw new IllegalArgumentException("class " + id + ": " + stat + " must be from 1 to 5");
                stats.add(value);
            }
        }
        Optional<Identifier> weapon = Optional.empty();
        Optional<Identifier> model = Optional.empty();
        List<Piece> outfit = new ArrayList<>();
        if (json.has("preview")) {
            JsonObject preview = object(json.get("preview"), id, "preview");
            if (preview.has("weapon")) weapon = Optional.of(Identifier.parse(preview.get("weapon").getAsString()));
            if (preview.has("weapon_model")) model = Optional.of(Identifier.parse(preview.get("weapon_model").getAsString()));
            if (preview.has("outfit")) {
                for (JsonElement item : preview.getAsJsonArray("outfit")) outfit.add(Piece.parse(item, "class " + id + ": preview.outfit[" + outfit.size() + "]"));
            }
        }
        return new Show(json.has("health") ? integer(json, id, "health") : 20, json.has("mana") ? integer(json, id, "mana") : 100,
                stats, weapon, model, outfit);
    }

    private static Recovery recovery(JsonObject json, String id) {
        if (!json.has("recovery")) return Recovery.USUAL;
        JsonObject given = object(json.get("recovery"), id, "recovery");
        return new Recovery(perSecond(given, id, "health"), perSecond(given, id, "mana"));
    }

    private static List<SkillAt> skills(JsonObject json, String id) {
        List<SkillAt> skills = new ArrayList<>();
        if (json.has("skills")) {
            for (JsonElement element : json.getAsJsonArray("skills")) {
                Fields skill = Fields.of(element, "class " + id + ": skills[" + skills.size() + "]");
                skills.add(new SkillAt(Identifier.parse(skill.text("skill")), skill.whole("level", 1, 1000), skill.optionalText("unlock")));
                skill.end();
            }
        }
        if (skills.size() > MOST_SKILLS) throw new IllegalArgumentException("class " + id + " has more than " + MOST_SKILLS + " skills");
        return skills;
    }

    private static double perSecond(JsonObject given, String id, String field) {
        if (!given.has(field)) throw new IllegalArgumentException("class " + id + ": recovery." + field + " is missing");
        double value = given.get(field).getAsDouble();
        if (!(value >= 0) || Double.isInfinite(value)) throw new IllegalArgumentException("class " + id + ": recovery." + field + " cannot be " + value);
        return value;
    }

    private static int integer(JsonObject json, String id, String field) {
        if (!json.has(field) || !json.get(field).isJsonPrimitive()) {
            throw new IllegalArgumentException("class " + id + ": " + field + " is missing");
        }
        return Json.integer(json.get(field), "class " + id + ": " + field);
    }

    private static JsonObject object(JsonElement element, String id, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("class " + id + ": " + field + " must be an object");
        return element.getAsJsonObject();
    }
}
