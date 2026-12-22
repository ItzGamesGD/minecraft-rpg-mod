package dev.itzgamesgd.rpgmod.combat.e1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class E1ConfigTest {
    @Test
    void realDataMatchesTheAgreedScope() {
        E1Config config = E1TestData.load();
        // Two styles that differ only in the defense reward.
        assertEquals(2, config.styles().size());
        E1Config.Style parry = config.style("parry_groggy").orElseThrow();
        E1Config.Style dodge = config.style("dodge_counter").orElseThrow();
        assertEquals(E1Config.Defense.PARRY, parry.defense());
        assertNotNull(parry.parry());
        assertNotNull(parry.groggy());
        assertNull(parry.counter());
        assertEquals(E1Config.Defense.DODGE_COUNTER, dodge.defense());
        assertNotNull(dodge.perfectDodge());
        assertNotNull(dodge.counter());
        assertNull(dodge.parry());

        // One sword, a 3-hit chain, 3 shared skills.
        assertEquals(3, config.settings().combo().hits().size());
        assertEquals(List.of("dash_slash", "area_slash", "heavy_strike"),
                config.settings().skills().stream().map(E1Config.Skill::id).toList());
        assertTrue(config.settings().dodge().invulnerableTicks() > 0);

        // One elite with thrust, slam and charge, each telegraphed for 0.5 s.
        E1Config.Elite elite = config.elite();
        assertEquals(List.of("thrust", "slam", "charge"), elite.patterns().stream().map(E1Config.Pattern::id).toList());
        for (E1Config.Pattern p : elite.patterns()) {
            assertEquals(10, p.telegraphTicks(), p.id() + " telegraph should be 0.5 s");
        }
    }

    @Test
    void everyProblemIsListed() {
        JsonObject settings = JsonParser.parseString("""
                {"default_style": "missing", "elite": "nobody", "weapon_item": "minecraft:iron_sword",
                 "arena_radius": 12, "countdown_ticks": 60,
                 "combo": {"hits": [], "min_interval_ticks": 6, "reset_after_ticks": 3},
                 "dodge": {"distance": 3, "travel_ticks": 4, "invulnerable_ticks": 8, "cooldown_ticks": 10},
                 "skills": []}
                """).getAsJsonObject();
        JsonObject style = JsonParser.parseString("{\"name\": \"x\", \"defense\": \"block\"}").getAsJsonObject();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> E1Config.parse(settings, Map.of("s", style), Map.of()));
        String message = e.getMessage();
        for (String expected : List.of("hits: at least one hit", "reset_after_ticks must be longer", "exactly 3 skills",
                "defense must be parry or dodge_counter", "no style named 'missing'", "no elite named 'nobody'")) {
            assertTrue(message.contains(expected), "missing '" + expected + "' in:\n" + message);
        }
    }

    @Test
    void everyPatternCanHitAtItsLongestRange() {
        E1Config config = E1TestData.load();
        double start = config.settings().startDistance();
        boolean openerFits = false;
        for (E1Config.Pattern p : config.elite().patterns()) {
            assertTrue(p.reach() + E1Config.PLAYER_RADIUS >= p.maxRange(), p.id() + " cannot hit at its max_range");
            if (p.minRange() <= start && start <= p.maxRange()) {
                openerFits = true;
            }
        }
        assertTrue(openerFits, "some pattern must hit a player standing at the start distance " + start);
    }

    @Test
    void aPatternThatCannotReachItsRangeIsRejected() {
        Map<String, JsonElement> elites = E1TestData.folder("elites");
        JsonObject duelist = elites.get("duelist").getAsJsonObject().deepCopy();
        for (JsonElement p : duelist.getAsJsonArray("patterns")) {
            if (p.getAsJsonObject().get("id").getAsString().equals("charge")) {
                p.getAsJsonObject().addProperty("active_ticks", 12);
            }
        }
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> E1Config.parse(E1TestData.read(E1TestData.ROOT.resolve("settings.json")).getAsJsonObject(),
                        E1TestData.folder("styles"), Map.of("duelist", duelist)));
        assertTrue(e.getMessage().contains("beyond what the pattern can hit"), e.getMessage());
    }

    @Test
    void anEliteAboveTheMobHealthCapTakesScaledHits() {
        E1Config.Elite elite = E1TestData.load().elite();
        assertEquals(3000.0, elite.maxHealth());
        assertEquals(E1Config.Elite.MOB_HEALTH_CAP, elite.mobHealth());
        // Hits are scaled so the mob's 1024 health lasts exactly 3000 worth of player damage.
        assertEquals(1024.0, 3000.0 * elite.damageScale(), 1e-9);
        E1Config.Elite small = new E1Config.Elite("x", "minecraft:zombie", "minecraft:air", 650.0, 0.1, 0, 0, List.of());
        assertEquals(650.0, small.mobHealth());
        assertEquals(1.0, small.damageScale());
    }
}
