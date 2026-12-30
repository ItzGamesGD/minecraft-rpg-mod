package dev.itzgamesgd.rpgmod.combat.fight;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a fighter is doing, as its clients need to know it to draw it: which animation, at which ticks its blows fall and
 * how long it takes. A model's own animation is stretched to these, so what is seen is when it hits.
 *
 * @param ends the tick at which its last blow is over; the same at which it falls, but for one that runs into people
 */
public record Action(String animation, List<Integer> strikes, int length, int ends) {
    public static final String GROGGY = "groggy";
    public static final String ROAR = "roar";
    /** On its knees for good, and no enemy any more (decision 0093). */
    public static final String SAVED = "saved";
    /** What an attack may look like. */
    public static final Set<String> ATTACKS = Set.of("sweep", "double", "smash",
            // the goblin leader's run
            "charge",
            // of the axe: into the ground where it stays, thrown, and round and round
            "chop", "throw", "whirl",
            // of the sword: cut after cut and a thrust, one held back, one from behind
            "flurry", "feint", "behind",
            // of the violet stone
            "conjure",
            // of the small ones
            "leap", "thrust", "heavy", "rally",
            // of what goes on four legs
            "pounce", "gore", "howl", "maul",
            // of the orcs: with both hands from above, from behind the shoulder, with the shield, and a banner into the ground
            "hew", "hurl", "bash", "plant",
            // of the old ruin (decision 0093): rolled up into a ball, both fists into the floor,
            "roll", "quake",
            // and magic: one shot after another, called out of the ground, drawn across it, and gone
            "volley", "summon", "lash", "fade");
    public static final Action NONE = new Action("", List.of(), 0);

    public Action(String animation, List<Integer> strikes, int length) {
        this(animation, strikes, length, strikes.isEmpty() ? 0 : strikes.getLast());
    }

    public boolean none() {
        return animation.isEmpty();
    }

    /** As text, for the entity's synced data. */
    public String encode() {
        return none() ? "" : animation + " " + length + " " + ends + strikes.stream().map(t -> " " + t).collect(Collectors.joining());
    }

    public static Action decode(String text) {
        if (text.isEmpty()) return NONE;
        String[] parts = text.split(" ");
        return new Action(parts[0], Arrays.stream(parts).skip(3).map(Integer::valueOf).toList(), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }
}
