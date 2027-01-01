package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.combat.skill.SkillMotion;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The cut of the weapon in one's own hand, as one sees it oneself: a little up, then from the right down to the left with the edge
 * ahead, and back. The blade is in the middle of the picture early on, for that is when a blow lands and {@link Impacts} holds the arm.
 */
public final class HeldCut {
    /** How the weapon rests. Must be what {@code GRIP_SEEN} in tools/items/build.py says of the first person. */
    private static final Quaternionf REST = lies(-0.06F, 0.92F, -0.38F, -0.3F, 0, -0.95F);

    /**
     * @param at   how far through the swing, from 0 to 1; of a skill in ticks
     * @param turn from the way it rests
     * @param move of the hand, in blocks
     */
    private record Pose(float at, Quaternionf turn, Vector3f move) {
    }

    /** The hand rests this much higher than it was when the ways below were found, or nothing of it would be seen. */
    private static final float HIGH_ENOUGH = 0.16F;

    private static final Pose STILL = new Pose(0, new Quaternionf(), new Vector3f());
    private static final List<Pose> WAY = List.of(
            pose(0.05F, lies(0.15F, 0.95F, -0.2F, -0.75F, 0, -0.6F), 0, 0.14F, 0),
            pose(0.17F, lies(-0.4F, 0.6F, -0.7F, -0.75F, -0.6F, 0), -0.22F, 0.24F, -0.2F),
            pose(0.42F, lies(-0.93F, 0.05F, -0.35F, -0.1F, -0.95F, 0), -0.62F, 0.12F, -0.2F));

    /** Each at its tick of a skill: {@code from} is as it rests, and so is the end. */
    private static final Quaternionf HIGH = lies(0.05F, 0.75F, 0.66F, -0.1F, 0.66F, -0.75F);
    private static final Quaternionf CHOPPED = lies(-0.12F, -0.42F, -0.9F, 0, -0.9F, 0.42F);
    private static final Quaternionf ASIDE = lies(0.86F, 0.3F, -0.42F, -0.42F, 0, -0.9F);
    private static final Quaternionf ACROSS = lies(-0.9F, 0.1F, -0.42F, -0.42F, 0, 0.9F);
    private static final Quaternionf SKYWARD = lies(-0.05F, 0.99F, -0.12F, -0.3F, -0.1F, -0.95F);

    /** Of the runes' skills (decision 0102). */
    private static final Quaternionf AHEAD = lies(-0.12F, 0.04F, -1, -0.1F, -1, 0);
    private static final Quaternionf LOW = lies(0.55F, -0.75F, 0.1F, 0, 0.2F, -1);
    private static final Quaternionf FLUNG = lies(-0.7F, 0.75F, -0.3F, -0.6F, 0.4F, 0.3F);
    private static final Quaternionf DOWNWARD = lies(0.02F, -1, -0.12F, -1, 0, 0);
    private static final Quaternionf UPRIGHT = lies(-0.03F, 1, -0.06F, -1, 0, 0);
    private static final Quaternionf BACK_ACROSS = lies(-0.8F, -0.1F, -0.55F, 0.42F, 0, -0.9F);
    private static final Quaternionf RAISED = lies(0.75F, 0.6F, -0.3F, 0.4F, 0.2F, -0.9F);

    private static List<Pose> way(SkillMotion motion) {
        float strike = motion.strike();
        float end = motion.ticks();
        return switch (motion.kind()) {
            case SMASH -> List.of(pose(strike * 0.45F, HIGH, -0.3F, 0.56F, -0.2F), pose(strike - 2, HIGH, -0.32F, 0.6F, -0.18F), pose(strike + 0.5F, CHOPPED, -0.42F, -0.02F, -0.35F),
                    pose(Math.min(strike + 4, end - 3), CHOPPED, -0.42F, -0.08F, -0.35F));
            case SWEEP -> List.of(pose(strike * 0.6F, ASIDE, 0.12F, 0.16F, 0.05F), pose(strike - 1, ASIDE, 0.14F, 0.16F, 0.05F), pose(strike + 2.5F, ACROSS, -0.75F, 0.16F, -0.2F),
                    pose(Math.min(strike + 4, end - 3), ACROSS, -0.8F, 0.14F, -0.15F));
            case CALL -> List.of(pose(strike * 0.35F, SKYWARD, -0.36F, 0.42F, -0.15F), pose(strike - 2, SKYWARD, -0.36F, 0.5F, -0.15F), pose(strike + 0.5F, CHOPPED, -0.4F, 0.02F, -0.3F),
                    pose(Math.min(strike + 5, end - 4), CHOPPED, -0.4F, -0.04F, -0.3F));
            case THRUST -> List.of(pose(strike * 0.6F, AHEAD, 0.08F, 0.02F, 0.3F), pose(strike - 1, AHEAD, 0.08F, 0.02F, 0.35F), pose(strike + 0.7F, AHEAD, -0.38F, 0.2F, -0.75F),
                    pose(Math.min(strike + 4, end - 3), AHEAD, -0.38F, 0.18F, -0.7F));
            case SCOOP -> List.of(pose(strike * 0.55F, LOW, 0.15F, -0.02F, 0.05F), pose(strike - 1, LOW, 0.18F, -0.02F, 0.05F), pose(strike + 2, FLUNG, -0.7F, 0.5F, -0.25F),
                    pose(Math.min(strike + 5, end - 3), FLUNG, -0.72F, 0.5F, -0.2F));
            case WHIRL -> {
                List<Pose> way = new ArrayList<>();
                for (int one : motion.strikes()) {
                    // In between it is behind them.
                    way.add(pose(one - 2, ASIDE, 0.3F, way.isEmpty() ? 0.16F : -0.25F, 0.05F));
                    way.add(pose(one - 1, ASIDE, 0.14F, 0.16F, 0.05F));
                    way.add(pose(one + 1.5F, ACROSS, -0.8F, 0.16F, -0.2F));
                }
                yield way;
            }
            case PLANT -> {
                List<Pose> way = new ArrayList<>(List.of(pose(strike * 0.55F, DOWNWARD, -0.4F, 0.75F, -0.3F), pose(strike - 1.5F, DOWNWARD, -0.4F, 0.8F, -0.3F), pose(strike + 0.5F, DOWNWARD, -0.42F, 0.2F, -0.45F)));
                float last = motion.strikes().getLast();
                if (last > strike) way.addAll(List.of(pose(last - 2, DOWNWARD, -0.42F, 0.16F, -0.45F), pose(last + 1.5F, SKYWARD, -0.36F, 0.5F, -0.2F), pose(end - 8, SKYWARD, -0.36F, 0.5F, -0.2F)));
                else way.add(pose(end - 6, DOWNWARD, -0.42F, 0.18F, -0.45F));
                yield way;
            }
            case KINDLE -> List.of(pose(strike * 0.5F, UPRIGHT, -0.42F, 0.12F, -0.15F), pose(strike + 2.5F, UPRIGHT, -0.42F, 0.16F, -0.15F));
            case DOUBLE -> {
                List<Pose> way = new ArrayList<>();
                for (int i = 0; i < motion.strikes().size(); i++) {
                    float cut = motion.strikes().get(i);
                    way.add(i % 2 == 0 ? pose(cut - 1.5F, RAISED, 0.12F, 0.3F, 0.05F) : pose(cut - 1, BACK_ACROSS, -0.75F, 0.02F, -0.15F));
                    way.add(i % 2 == 0 ? pose(cut + 1.5F, ACROSS, -0.75F, 0.02F, -0.2F) : pose(cut + 1.5F, RAISED, 0.12F, 0.32F, -0.15F));
                }
                Pose last = way.getLast();
                way.add(new Pose(end - 4, last.turn, last.move));
                yield way;
            }
            case RISE -> List.of(pose(strike, LOW, 0.1F, -0.1F, 0.05F), pose(strike + 4, RAISED, 0.1F, 0.3F, 0), pose(end - 1, RAISED, 0.1F, 0.32F, 0));
            case DIVE -> List.of(pose(2, AHEAD, -0.36F, 0.16F, -0.55F), pose(end - 1, AHEAD, -0.36F, 0.18F, -0.6F));
            case LAND -> List.of(pose(strike, CHOPPED, -0.42F, -0.08F, -0.35F), pose(end - 6, CHOPPED, -0.42F, -0.12F, -0.35F));
        };
    }

    private HeldCut() {
    }

    /** Which way the tip points while it rests. */
    static Vector3f restingTip(int side) {
        Vector3f tip = REST.transform(new Vector3f(0, 1, 0));
        tip.x *= side;
        return tip;
    }

    /** From which way the tip points and which way the edge goes: x is right, y up, z back. */
    private static Quaternionf lies(float tipX, float tipY, float tipZ, float edgeX, float edgeY, float edgeZ) {
        Vector3f tip = new Vector3f(tipX, tipY, tipZ).normalize();
        Vector3f edge = new Vector3f(edgeX, edgeY, edgeZ);
        edge.sub(new Vector3f(tip).mul(tip.dot(edge))).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(edge, tip, new Vector3f(edge).cross(tip)));
    }

    private static Pose pose(float at, Quaternionf lies, float x, float y, float z) {
        return new Pose(at, lies.mul(new Quaternionf(REST).conjugate()), new Vector3f(x, y - HIGH_ENOUGH, z));
    }

    /** @param side 1 for the right hand, -1 for the left, which does the same mirrored */
    public static void apply(PoseStack pose, float swing, int side) {
        if (swing <= 0 || swing >= 1) return;
        apply(pose, WAY, swing, 1, side);
    }

    /** The same for a skill, so many ticks after its beginning. */
    static void apply(PoseStack pose, SkillMotion motion, float t, int side) {
        apply(pose, way(motion), t, motion.ticks(), side);
    }

    private static void apply(PoseStack pose, List<Pose> way, float at, float end, int side) {
        Pose from = STILL;
        Pose to = STILL;
        float until = end;
        for (Pose next : way) {
            if (at <= next.at) {
                to = next;
                until = next.at;
                break;
            }
            from = next;
        }
        float t = (at - from.at) / Math.max(0.01F, until - from.at);
        // It comes back without a jerk.
        if (to == STILL) t = t * t * (3 - 2 * t);
        Vector3f move = new Vector3f(from.move).lerp(to.move, t);
        Quaternionf turn = new Quaternionf(from.turn).slerp(to.turn, t);
        pose.translate(side * move.x, move.y, move.z);
        pose.rotate(new Quaternionf(turn.x, side * turn.y, side * turn.z, turn.w));
    }
}
