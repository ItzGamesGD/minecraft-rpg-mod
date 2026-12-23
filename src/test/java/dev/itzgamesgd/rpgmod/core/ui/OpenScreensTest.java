package dev.itzgamesgd.rpgmod.core.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Decision 0021: a press counts only for the screen the server has open right now. */
class OpenScreensTest {
    private static final Identifier SMITH = Identifier.parse("rpgmod:smith");
    private static final Identifier CLASSES = Identifier.parse("rpgmod:class_select");
    private final OpenScreens open = new OpenScreens();
    private final UUID player = UUID.randomUUID();

    @Test
    void nothingIsOpenUntilTheServerOpensIt() {
        assertFalse(open.isOpen(player, SMITH, 0));
        assertEquals(OptionalInt.empty(), open.visit(player, SMITH));
    }

    @Test
    void updatingKeepsTheVisitAndOpeningAgainStartsANewOne() {
        int first = open.show(player, SMITH);
        assertEquals(first, open.show(player, SMITH));
        open.forget(player);
        int second = open.show(player, SMITH);
        assertNotEquals(first, second);
        assertFalse(open.isOpen(player, SMITH, first), "a late press from the first visit must not count");
        assertTrue(open.isOpen(player, SMITH, second));
    }

    @Test
    void anotherScreenReplacesTheOpenOne() {
        int smith = open.show(player, SMITH);
        int classes = open.show(player, CLASSES);
        assertFalse(open.isOpen(player, SMITH, smith));
        assertFalse(open.isOpen(player, SMITH, classes));
        assertTrue(open.isOpen(player, CLASSES, classes));
    }

    @Test
    void playersDoNotShareScreens() {
        int visit = open.show(player, SMITH);
        assertFalse(open.isOpen(UUID.randomUUID(), SMITH, visit));
    }
}
