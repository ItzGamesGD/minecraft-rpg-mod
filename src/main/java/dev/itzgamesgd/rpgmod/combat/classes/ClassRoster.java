package dev.itzgamesgd.rpgmod.combat.classes;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Every class the selection screen lists, in screen order. Plain Java: built from parsed JSON by {@link #of}; a broken
 * file is left out and reported in {@link #problems()}, so one bad file does not take the others with it.
 */
public record ClassRoster(List<ClassDefinition> classes, List<String> problems) {
    public static final ClassRoster EMPTY = new ClassRoster(List.of(), List.of());

    public ClassRoster {
        classes = List.copyOf(classes);
        problems = List.copyOf(problems);
    }

    /** Builds the roster from class files by id. Two classes with the same order are a problem; both stay, sorted by id. */
    public static ClassRoster of(Map<String, JsonElement> files) {
        List<ClassDefinition> read = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, JsonElement> file : new TreeMap<>(files).entrySet()) {
            try {
                read.add(ClassDefinition.parse(file.getKey(), file.getValue()));
            } catch (RuntimeException e) {
                problems.add(e.getMessage());
            }
        }
        read.sort(Comparator.comparingInt(ClassDefinition::order).thenComparing(ClassDefinition::id));
        Map<Integer, String> byOrder = new LinkedHashMap<>();
        for (ClassDefinition c : read) {
            String other = byOrder.putIfAbsent(c.order(), c.id());
            if (other != null) problems.add("classes " + other + " and " + c.id() + " have the same order " + c.order());
        }
        return new ClassRoster(read, problems);
    }

    public Optional<ClassDefinition> get(String id) {
        return classes.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public List<String> ids() {
        return classes.stream().map(ClassDefinition::id).toList();
    }
}
