package dev.itzgamesgd.rpgmod.combat.boss;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/** Which attack comes next: by weight, among those that reach, and never the same three times running. Plain Java. */
final class AttackPicker {
    private String last = "";
    private int times;

    /**
     * @param random given n, any number from 0 to n - 1
     * @return empty if nobody is close enough for any
     */
    Optional<String> pick(BossPlan plan, int phase, double distance, IntUnaryOperator random) {
        List<Map.Entry<String, BossPlan.Attack>> fit = plan.attacks().entrySet().stream()
                .filter(e -> e.getValue().weight() > 0 && e.getValue().phase() <= phase && distance <= e.getValue().range())
                .sorted(Map.Entry.comparingByKey()).toList();
        if (fit.size() > 1 && times >= 2) fit = fit.stream().filter(e -> !e.getKey().equals(last)).toList();
        if (fit.isEmpty()) return Optional.empty();
        int left = random.applyAsInt(fit.stream().mapToInt(e -> e.getValue().weight()).sum());
        for (Map.Entry<String, BossPlan.Attack> e : fit) {
            left -= e.getValue().weight();
            if (left >= 0) continue;
            times = e.getKey().equals(last) ? times + 1 : 1;
            last = e.getKey();
            return Optional.of(last);
        }
        throw new IllegalStateException("random number out of range");
    }
}
