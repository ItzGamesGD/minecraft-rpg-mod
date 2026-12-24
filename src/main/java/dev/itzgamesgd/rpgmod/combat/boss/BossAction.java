package dev.itzgamesgd.rpgmod.combat.boss;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a boss is doing, as its clients need to know it to draw it: which animation, at which ticks its blows fall and
 * how long it takes. A model's own animation is stretched to these, so what is seen is when it hits.
 */
public record BossAction(String animation, List<Integer> strikes, int length) {
    public static final String GROGGY = "groggy";
    public static final String ROAR = "roar";
    /** What an attack may look like. */
    public static final Set<String> ATTACKS = Set.of("sweep", "double", "smash");
    public static final BossAction NONE = new BossAction("", List.of(), 0);

    public boolean none() {
        return animation.isEmpty();
    }

    /** As text, for the entity's synced data. */
    String encode() {
        return none() ? "" : animation + " " + length + strikes.stream().map(t -> " " + t).collect(Collectors.joining());
    }

    static BossAction decode(String text) {
        if (text.isEmpty()) return NONE;
        String[] parts = text.split(" ");
        return new BossAction(parts[0], Arrays.stream(parts).skip(2).map(Integer::valueOf).toList(), Integer.parseInt(parts[1]));
    }
}
