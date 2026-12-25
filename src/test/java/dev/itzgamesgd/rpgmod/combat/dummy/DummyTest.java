package dev.itzgamesgd.rpgmod.combat.dummy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Decision 0063: how blows are added up, and that the straw men are where the file says. */
class DummyTest {
    @Test
    void aPauseBeginsANewBout() {
        Bout bout = new Bout();
        bout.add(10, 100);
        assertEquals(10, bout.perSecond(), 1e-6, "one blow is not worth more a second than itself");
        bout.add(10, 120);
        bout.add(10, 140);
        assertEquals(30, bout.total(), 1e-6);
        assertEquals(3, bout.blows());
        assertEquals(15, bout.perSecond(), 1e-6);
        bout.add(4, 140 + Bout.PAUSE);
        assertEquals(34, bout.total(), 1e-6);
        bout.add(4, 141 + 2 * Bout.PAUSE);
        assertEquals(4, bout.total(), 1e-6);
        assertEquals(1, bout.blows());
    }

    @Test
    void everyStrawManOfTheFileStandsInTheTown() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/rpgmod/dummies"))) {
            for (Path file : files.toList()) {
                DummyYard yard = DummyYard.parse(JsonParser.parseString(Files.readString(file)));
                Map<Vec3, String> blocks = PlaceBlocks.of(yard.place());
                assertFalse(yard.at().isEmpty());
                for (DummyYard.Spot spot : yard.at()) {
                    // The game looks for the ground from the top, so his head has to be the highest thing there.
                    double top = blocks.entrySet().stream().filter(b -> b.getKey().x == spot.x() && b.getKey().z == spot.z() && !b.getValue().equals("minecraft:air"))
                            .mapToDouble(b -> b.getKey().y).max().orElseThrow();
                    assertEquals("minecraft:carved_pumpkin", blocks.get(new Vec3(spot.x(), top, spot.z())), "at " + spot);
                    assertEquals("minecraft:hay_block", blocks.get(new Vec3(spot.x(), top - 1, spot.z())), "at " + spot);
                }
            }
        }
    }
}
