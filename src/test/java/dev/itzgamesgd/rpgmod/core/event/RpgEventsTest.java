package dev.itzgamesgd.rpgmod.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Decision 0018, core 4. */
class RpgEventsTest {
    private record Rang(int times) {
    }

    private record Unheard() {
    }

    @Test
    void everyListenerHearsItInOrderEvenIfOneFails() {
        List<String> heard = new ArrayList<>();
        RpgEvents.listen(Rang.class, e -> heard.add("first " + e.times()));
        RpgEvents.listen(Rang.class, e -> {
            throw new IllegalStateException("on purpose");
        });
        RpgEvents.listen(Rang.class, e -> heard.add("last " + e.times()));
        RpgEvents.post(new Rang(3));
        RpgEvents.post(new Unheard());
        assertEquals(List.of("first 3", "last 3"), heard);
    }
}
