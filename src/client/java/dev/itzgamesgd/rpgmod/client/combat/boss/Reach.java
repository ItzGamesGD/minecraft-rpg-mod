package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.combat.boss.BossAction;
import java.util.List;
import net.minecraft.util.Mth;

/** An arm that swings a weapon, and the turn of the chest that goes with it. */
record Reach(float pitch, float yaw, float chest) {
    /** Ticks from the blow until the arm is all the way through. */
    private static final float FOLLOW = 4;
    private static final Reach REST = new Reach(-0.3F, 0, 0);
    private static final Reach RIGHT = new Reach(-2.0F, 0.85F, 0.6F);
    private static final Reach LEFT = new Reach(-1.35F, -1.0F, -0.75F);

    private Reach to(Reach other, float how) {
        return new Reach(Mth.lerp(how, pitch, other.pitch), Mth.lerp(how, yaw, other.yaw), Mth.lerp(how, chest, other.chest));
    }

    /** From the right to the left, then back again for every further blow. */
    static Reach slashing(BossAction action, float t) {
        List<Integer> strikes = action.strikes();
        Reach from = REST;
        float before = 0;
        for (int i = 0; i < strikes.size(); i++) {
            Reach drawn = i % 2 == 0 ? RIGHT : LEFT;
            Reach through = i % 2 == 0 ? LEFT : RIGHT;
            float blow = strikes.get(i) - 1.5F;
            if (t < blow) return from.to(drawn, ease((t - before) / (blow - before) * 1.6F));
            if (t < blow + FOLLOW) return drawn.to(through, (t - blow) / FOLLOW);
            from = through;
            before = blow + FOLLOW;
        }
        return from.to(REST, ease((t - before) / (action.length() - before)));
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
