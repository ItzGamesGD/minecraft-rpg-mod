package dev.itzgamesgd.rpgmod.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Typed lookup of the core interfaces that features publish for each other.
 *
 * <p>The service types themselves live in {@code dev.itzgamesgd.rpgmod.core} (for example a future
 * {@code ZoneLookup}); the implementations stay inside their feature package.
 */
public final class RpgServices {
    private final Map<Class<?>, Object> services = new LinkedHashMap<>();

    public <T> void register(Class<T> type, T implementation) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(type.getName() + " is not an interface");
        }
        if (!type.getPackageName().equals(RpgServices.class.getPackageName())) {
            throw new IllegalArgumentException(type.getName() + " must be declared in the core package");
        }
        if (services.putIfAbsent(type, type.cast(implementation)) != null) {
            throw new IllegalStateException(type.getName() + " is already registered");
        }
    }

    public <T> Optional<T> find(Class<T> type) {
        return Optional.ofNullable(type.cast(services.get(type)));
    }

    public <T> T require(Class<T> type) {
        return find(type).orElseThrow(() -> new IllegalStateException(type.getName() + " is not registered"));
    }
}
