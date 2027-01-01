package dev.itzgamesgd.rpgmod.zone.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Decision 0104: nobody is sent straight through the woods where a road leads. */
class RoadsTest {
    private static RegionLayout.Point at(double x, double z) {
        return new RegionLayout.Point(x, z);
    }

    private static final Roads CROSS = new Roads(List.of(
            Trail.through("north", 4, List.of(at(0, 0), at(0, -400)), List.of()), Trail.through("west", 4, List.of(at(0, -300), at(-300, -300)), List.of())));

    @Test
    void oneRoadLeadsIntoTheNext() {
        RegionLayout.Point here = at(3, -20);
        for (int i = 0; i < 40; i++) {
            Roads.Next next = CROSS.next(here, at(-300, -300)).orElse(null);
            if (next == null) break;
            assertTrue(Math.abs(next.at().x()) < 12 || Math.abs(next.at().z() + 300) < 12, "off the road at " + next.at());
            here = next.at();
        }
        assertTrue(Math.hypot(here.x() + 300, here.z() + 300) < 60, "it ends at " + here);
    }

    @Test
    void aShortWayIsStraight() {
        assertTrue(CROSS.next(at(0, -20), at(30, -40)).isEmpty());
        assertTrue(CROSS.next(at(500, 0), at(600, 0)).isEmpty(), "no road is there");
    }

    @Test
    void whatIsLeftGetsLess() {
        double before = 1e9;
        for (int z = -10; z > -280; z -= 10) {
            Roads.Next next = CROSS.next(at(0, z), at(-300, -300)).orElseThrow();
            double left = Math.hypot(next.at().x(), next.at().z() - z) + next.rest();
            assertTrue(left < before, "at " + z + " it is " + left + " after " + before);
            before = left;
        }
    }

    @Test
    void theHuntingGroundIsReachedByItsPath() throws Exception {
        RegionLayout layout = RegionLayout.parse(RegionLayoutTest.shipped());
        RegionLayout.Point village = layout.centerOf(place(layout, "forest_village"));
        RegionLayout.Point ground = layout.centerOf(place(layout, "forest_hunting"));
        RegionLayout.Point here = at(village.x(), village.z() - 70);
        int steps = 0;
        for (; steps < 60; steps++) {
            Roads.Next next = layout.roads().next(here, ground).orElse(null);
            if (next == null) break;
            here = next.at();
            RegionLayout.Point on = here;
            assertTrue(layout.trails().stream().anyMatch(trail -> trail.nearest(on.x(), on.z(), 2) != null), "off the road at " + here);
        }
        assertTrue(steps > 3 && Math.hypot(here.x() - ground.x(), here.z() - ground.z()) < 90, steps + " steps, then " + here + ", and the ground is at " + ground);
        assertEquals(layout.roads(), layout.roads());
    }

    @Test
    void whereSomebodyWaitsTheLandIsLevel() throws Exception {
        Trail trail = RegionLayout.parse(RegionLayoutTest.shipped()).trails().stream().filter(one -> one.id().equals("tower_road")).findFirst().orElseThrow();
        assertEquals(8, trail.fights().size());
        for (int fight : trail.fights()) assertTrue(trail.room(fight / Trail.STEP) > 8.9, "at " + fight);
        assertEquals(0, trail.room(600 / Trail.STEP));
    }

    private static PlaceSlot place(RegionLayout layout, String id) {
        return layout.places().stream().filter(one -> one.id().equals(id)).findFirst().orElseThrow();
    }
}
