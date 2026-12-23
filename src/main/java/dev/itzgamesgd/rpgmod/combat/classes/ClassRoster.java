package dev.itzgamesgd.rpgmod.combat.classes;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

/** Every class the selection screen lists, in screen order. */
public record ClassRoster(List<ClassDefinition> classes) {
    public ClassRoster {
        classes = List.copyOf(classes);
    }

    public static ClassRoster of(Collection<ClassDefinition> classes) {
        return new ClassRoster(classes.stream()
                .sorted(Comparator.comparingInt(ClassDefinition::order).thenComparing(ClassDefinition::id))
                .toList());
    }

    /** Two classes with the same place on the screen, or the same id from two namespaces, are a mistake in the files. */
    static void check(SortedMap<Identifier, ClassDefinition> files, Consumer<String> problem) {
        Map<Integer, Identifier> byOrder = new HashMap<>();
        Map<String, Identifier> byId = new HashMap<>();
        files.forEach((file, c) -> {
            Identifier sameOrder = byOrder.putIfAbsent(c.order(), file);
            if (sameOrder != null) problem.accept(sameOrder + " and " + file + " have the same order " + c.order());
            Identifier sameId = byId.putIfAbsent(c.id(), file);
            if (sameId != null) problem.accept(sameId + " and " + file + " are the same class " + c.id());
        });
    }

    public Optional<ClassDefinition> get(String id) {
        return classes.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public List<String> ids() {
        return classes.stream().map(ClassDefinition::id).toList();
    }
}
