package dev.itzgamesgd.rpgmod.combat.e1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class EliteBrainTest {
    private final E1Config.Elite elite = E1TestData.load().elite();

    /** Ticks until the brain starts a telegraph at this distance. */
    private static EliteBrain.Step untilTelegraph(EliteBrain brain, double distance) {
        for (int i = 0; i < 400; i++) {
            EliteBrain.Step step = brain.tick(distance);
            if (step.phase() == EliteBrain.Phase.TELEGRAPH) {
                return step;
            }
        }
        throw new AssertionError("no telegraph within 400 ticks");
    }

    @Test
    void everyPatternHitsExactlyAfterItsTelegraph() {
        for (long seed = 0; seed < 40; seed++) {
            EliteBrain brain = new EliteBrain(elite, new Random(seed));
            double distance = seed % 2 == 0 ? 2.0 : 8.0;
            EliteBrain.Step first = untilTelegraph(brain, distance);
            assertTrue(first.started());
            E1Config.Pattern pattern = first.pattern();
            int telegraphTicks = 1;
            EliteBrain.Step step;
            while ((step = brain.tick(distance)).phase() == EliteBrain.Phase.TELEGRAPH) {
                telegraphTicks++;
            }
            assertEquals(pattern.telegraphTicks(), telegraphTicks, pattern.id());
            assertEquals(10, telegraphTicks, "agreed telegraph is 0.5 s");
            assertEquals(EliteBrain.Phase.ACTIVE, step.phase());
            assertTrue(step.started(), "the first active tick is the hit frame");
            int active = 1;
            while ((step = brain.tick(distance)).phase() == EliteBrain.Phase.ACTIVE) {
                active++;
            }
            assertEquals(pattern.activeTicks(), active);
            assertEquals(EliteBrain.Phase.RECOVERY, step.phase());
        }
    }

    @Test
    void rangeDecidesThePattern() {
        for (long seed = 0; seed < 20; seed++) {
            EliteBrain near = new EliteBrain(elite, new Random(seed));
            String nearId = untilTelegraph(near, 2.0).pattern().id();
            assertTrue(nearId.equals("thrust") || nearId.equals("slam"), nearId);
            EliteBrain far = new EliteBrain(elite, new Random(seed));
            assertEquals("charge", untilTelegraph(far, 8.0).pattern().id());
        }
    }

    @Test
    void walksInWhenNothingReaches() {
        EliteBrain brain = new EliteBrain(elite, new Random(1));
        EliteBrain.Step step = null;
        for (int i = 0; i < 60; i++) {
            step = brain.tick(4.5); // between slam/thrust reach and charge minimum
        }
        assertEquals(EliteBrain.Phase.APPROACH, step.phase());
        assertEquals(EliteBrain.Phase.TELEGRAPH, brain.tick(2.0).phase());
    }

    @Test
    void facingLocksForTheLastTelegraphTicks() {
        EliteBrain brain = new EliteBrain(elite, new Random(3));
        EliteBrain.Step step = untilTelegraph(brain, 2.0);
        int tracked = 0;
        while (step.phase() == EliteBrain.Phase.TELEGRAPH) {
            if (step.tracking()) {
                tracked++;
            }
            step = brain.tick(2.0);
        }
        assertEquals(10 - EliteBrain.FACING_LOCK_TICKS, tracked);
        assertFalse(step.tracking());
    }

    @Test
    void parryEndsTheAttackAndHoldStopsTheElite() {
        EliteBrain brain = new EliteBrain(elite, new Random(5));
        E1Config.Pattern pattern = untilTelegraph(brain, 2.0).pattern();
        brain.parried();
        EliteBrain.Step step = brain.tick(2.0);
        assertEquals(EliteBrain.Phase.RECOVERY, step.phase());
        assertTrue(step.started());

        brain.hold(EliteBrain.Phase.GROGGY, 80);
        int held = 0;
        while ((step = brain.tick(2.0)).phase() == EliteBrain.Phase.GROGGY) {
            held++;
        }
        assertEquals(80, held);
        assertEquals(EliteBrain.Phase.IDLE, step.phase());
        assertTrue(pattern.recoveryTicks() > 0);
    }

    @Test
    void sameSeedPlaysTheSameFightAndTicksLeftCountsDown() {
        EliteBrain a = new EliteBrain(elite, new Random(7));
        EliteBrain b = new EliteBrain(elite, new Random(7));
        for (int i = 0; i < 600; i++) {
            double distance = (i / 50) % 2 == 0 ? 2.0 : 8.0;
            EliteBrain.Step sa = a.tick(distance);
            EliteBrain.Step sb = b.tick(distance);
            assertEquals(sa.phase(), sb.phase(), "tick " + i);
            assertEquals(sa.pattern(), sb.pattern(), "tick " + i);
            if (sa.phase() == EliteBrain.Phase.TELEGRAPH) {
                assertEquals(sa.pattern().telegraphTicks() - 1 - sa.tick(), a.ticksLeft(), "tick " + i);
                assertEquals(sa.pattern(), a.pattern());
            }
        }
    }
}
