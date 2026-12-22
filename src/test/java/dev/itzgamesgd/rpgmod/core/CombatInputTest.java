package dev.itzgamesgd.rpgmod.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class CombatInputTest {
    @Test
    void commandRoundTrips() {
        assertEquals("rpgmod input dodge -1 1", CombatInput.DODGE.command(-5, 1));
        assertEquals("rpgmod input skill_3 0 0", CombatInput.SKILL_3.command(0, 0));
        for (CombatInput input : CombatInput.values()) {
            assertEquals(Optional.of(input), CombatInput.parse(input.id()));
        }
        assertEquals(Optional.empty(), CombatInput.parse("jump"));
    }
}
