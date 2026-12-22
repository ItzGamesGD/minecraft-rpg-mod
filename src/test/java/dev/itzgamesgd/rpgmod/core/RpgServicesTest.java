package dev.itzgamesgd.rpgmod.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RpgServicesTest {
    interface Greeter {
        String greet();
    }

    @Test
    void registeredServiceCanBeRequired() {
        RpgServices services = new RpgServices();
        services.register(Greeter.class, () -> "hi");
        assertEquals("hi", services.require(Greeter.class).greet());
    }

    @Test
    void missingServiceIsEmptyAndRequireFails() {
        RpgServices services = new RpgServices();
        assertTrue(services.find(Greeter.class).isEmpty());
        assertThrows(IllegalStateException.class, () -> services.require(Greeter.class));
    }

    @Test
    void registeringTwiceFails() {
        RpgServices services = new RpgServices();
        services.register(Greeter.class, () -> "a");
        assertThrows(IllegalStateException.class, () -> services.register(Greeter.class, () -> "b"));
    }

    @Test
    void serviceTypesOutsideCoreAreRejected() {
        RpgServices services = new RpgServices();
        assertThrows(IllegalArgumentException.class, () -> services.register(Runnable.class, () -> { }));
    }
}
