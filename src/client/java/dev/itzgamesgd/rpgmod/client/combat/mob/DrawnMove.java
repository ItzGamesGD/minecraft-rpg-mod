package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.geom.ModelPart;

/**
 * An attack that a model's file brings along, under the name the attack has in the game (decision 0113).
 *
 * @param blow   when it falls in the file, in ticks; the file is played so that this meets the tick at which it hurts
 * @param length of the animation in the file, in ticks
 */
public record DrawnMove(KeyframeAnimation animation, float blow, float length) {
    /** Those of a file, by name; the others are drawn by code. */
    public static Map<String, DrawnMove> of(MobModelFile file, ModelPart root) {
        Map<String, DrawnMove> moves = new HashMap<>();
        file.blows().forEach((name, blow) -> moves.put(name,
                new DrawnMove(file.animations().get(name).bake(root), blow * 20, file.animations().get(name).lengthInSeconds() * 20)));
        return moves;
    }

    /** @param t ticks into the attack */
    public void apply(Action action, float t) {
        float strike = action.strikes().getFirst();
        float drawn = t < strike ? blow * t / strike : blow + (length - blow) * Math.min(1, (t - strike) / (action.length() - strike));
        animation.apply((long) (drawn * 50), 1);
    }
}
