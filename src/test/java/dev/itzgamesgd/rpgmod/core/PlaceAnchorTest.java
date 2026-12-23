package dev.itzgamesgd.rpgmod.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** A point written in a structure's plan turns with the structure (decision 0026). */
class PlaceAnchorTest {
    @Test
    void theOffsetAndTheFacingTurnClockwiseWithTheStructure() {
        BlockPos[] wanted = {new BlockPos(50, 0, 194), new BlockPos(106, 0, 150), new BlockPos(150, 0, 206), new BlockPos(94, 0, 250)};
        for (int turns = 0; turns < 4; turns++) {
            PlaceLookup.Anchor anchor = new PlaceLookup.Anchor(100, 200, turns);
            assertEquals(wanted[turns], anchor.column(-50, -6), "turns " + turns);
            assertEquals(-90.0F + 90.0F * turns, anchor.yaw(-90.0F), "turns " + turns);
        }
    }
}
