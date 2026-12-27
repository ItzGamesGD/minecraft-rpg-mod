package dev.itzgamesgd.rpgmod.combat.boss;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/** Which attack comes next: by weight, among those that fit, and never the same three times running. Plain Java. */
final class AttackPicker {
    private String last = "";
    private int times;
    private final Map<String, Integer> readyAt = new HashMap<>();

    /**
     * @param now    in ticks
     * @param random given n, any number from 0 to n - 1
     * @return empty if nobody is where any of them reaches
     */
    Optional<String> pick(BossPlan plan, int phase, double distance, int now, IntUnaryOperator random) {
        List<Map.Entry<String, BossPlan.Option>> fit = plan.attacks().entrySet().stream()
                .filter(e -> e.getValue().weight() > 0 && e.getValue().phase() <= phase && distance >= e.getValue().from() && distance <= e.getValue().range())
                .filter(e -> now >= readyAt.getOrDefault(e.getKey(), now))
                .sorted(Map.Entry.comparingByKey()).toList();
        if (fit.size() > 1 && times >= 2) fit = fit.stream().filter(e -> !e.getKey().equals(last)).toList();
        if (fit.isEmpty()) return Optional.empty();
        int left = random.applyAsInt(fit.stream().mapToInt(e -> e.getValue().weight()).sum());
        for (Map.Entry<String, BossPlan.Option> e : fit) {
            left -= e.getValue().weight();
            if (left >= 0) continue;
            times = e.getKey().equals(last) ? times + 1 : 1;
            last = e.getKey();
            used(last, e.getValue(), now);
            return Optional.of(last);
        }
        throw new IllegalStateException("random number out of range");
    }

    /** One that followed another by itself has to wait like any other. */
    void used(String name, BossPlan.Option option, int now) {
        if (option.again() > 0) readyAt.put(name, now + option.again());
    }
}
