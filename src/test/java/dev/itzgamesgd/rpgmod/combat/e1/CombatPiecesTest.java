package dev.itzgamesgd.rpgmod.combat.e1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CombatPiecesTest {
    private final E1Config config = E1TestData.load();

    @Test
    void comboChainsThreeHitsThenStartsOver() {
        ComboTracker combo = new ComboTracker(3, 6, 20);
        assertEquals(0, combo.press(0));
        assertEquals(-1, combo.press(3), "too soon");
        assertEquals(1, combo.press(6));
        assertEquals(2, combo.press(12));
        assertEquals(0, combo.press(18), "after the third hit");
        assertEquals(1, combo.press(30));
        assertEquals(0, combo.press(60), "the chain dropped");
    }

    @Test
    void parryStyleParriesInsideTheWindowOnly() {
        E1Config.Style style = config.style("parry_groggy").orElseThrow();
        DefenseState defense = new DefenseState(config.settings().dodge(), style);
        int window = style.parry().windowTicks();
        assertTrue(defense.tryParry(100));
        assertEquals(DefenseState.Outcome.PARRIED, defense.resolve(100 + window - 1, true));
        assertTrue(defense.tryParry(100 + window), "a successful parry has no miss cooldown");
        assertEquals(DefenseState.Outcome.HIT, defense.resolve(100 + 2 * window, true), "window over");
        assertFalse(defense.tryParry(100 + 2 * window), "missed parry cools down");
        assertFalse(defense.counterOpen(200), "no counter in the parry style");
    }

    @Test
    void unparryableAttacksIgnoreParry() {
        DefenseState defense = new DefenseState(config.settings().dodge(), config.style("parry_groggy").orElseThrow());
        defense.tryParry(10);
        assertEquals(DefenseState.Outcome.HIT, defense.resolve(10, false));
    }

    @Test
    void dodgeCounterRewardsOnlyLateDodges() {
        E1Config.Style style = config.style("dodge_counter").orElseThrow();
        E1Config.Dodge dodge = config.settings().dodge();
        DefenseState defense = new DefenseState(dodge, style);
        assertFalse(defense.tryParry(0), "no parry in the dodge style");
        assertTrue(defense.tryDodge(0));
        assertEquals(DefenseState.Outcome.PERFECT_DODGE, defense.resolve(style.perfectDodge().windowTicks() - 1, true));
        assertTrue(defense.consumeCounter(10));
        assertFalse(defense.consumeCounter(11), "one counter per perfect dodge");

        DefenseState late = new DefenseState(dodge, style);
        late.tryDodge(0);
        assertEquals(DefenseState.Outcome.DODGED, late.resolve(dodge.invulnerableTicks() - 1, true));
        assertEquals(DefenseState.Outcome.HIT, late.resolve(dodge.invulnerableTicks(), true));
        assertFalse(late.counterOpen(dodge.invulnerableTicks()));
    }

    @Test
    void bothStylesShareTheSameDodge() {
        for (E1Config.Style style : config.styles().values()) {
            DefenseState defense = new DefenseState(config.settings().dodge(), style);
            assertTrue(defense.tryDodge(0));
            assertFalse(defense.tryDodge(1), "dodge cools down");
            assertTrue(defense.invulnerable(config.settings().dodge().invulnerableTicks() - 1));
        }
    }

    @Test
    void shapesFollowMinecraftYaw() {
        // Yaw 0 faces +z.
        assertTrue(Shapes.inLine(0, 0, 0f, 0, 3, 3.8, 0.9, 0.3));
        assertFalse(Shapes.inLine(0, 0, 0f, 0, -1, 3.8, 0.9, 0.3), "behind");
        assertFalse(Shapes.inLine(0, 0, 0f, 2, 2, 3.8, 0.9, 0.3), "to the side");
        // Yaw 90 faces -x.
        assertTrue(Shapes.inLine(0, 0, 90f, -3, 0, 3.8, 0.9, 0.3));
        assertEquals(90f, Shapes.yawToward(0, 0, -5, 0), 1e-4);
        assertEquals(0f, Shapes.yawToward(0, 0, 0, 5), 1e-4);
        assertTrue(Shapes.inCircleAhead(0, 0, 0f, 0, 2, 2.0, 2.4, 0.3));
        assertFalse(Shapes.inCircleAhead(0, 0, 0f, 0, -2, 2.0, 2.4, 0.3), "slam lands ahead, not behind");
        assertTrue(Shapes.inCone(0, 0, 0f, 1, 2, 3.8, 55, 0.3));
        assertFalse(Shapes.inCone(0, 0, 0f, 3, 0, 3.8, 55, 0.3), "90 degrees off");
    }

    @Test
    void glidesStayOnTheArenaFloor() {
        double[] inside = Shapes.clampToDisc(3, 4, 0, 0, 10);
        assertEquals(3, inside[0], 1e-9);
        assertEquals(4, inside[1], 1e-9);
        double[] pulled = Shapes.clampToDisc(30, 40, 0, 0, 10);
        assertEquals(6, pulled[0], 1e-9);
        assertEquals(8, pulled[1], 1e-9);
    }
}
