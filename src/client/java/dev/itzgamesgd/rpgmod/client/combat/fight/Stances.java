package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.skill.SkillMotion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** How a person's body goes through the attacks of decision 0082. Each blow is seen when it falls, whatever ticks the data gives it. */
public final class Stances {
    /**
     * A body at one moment, in the angles of the game's model: below 0 an arm is raised ahead.
     *
     * @param lean   forward from the hips
     * @param chest  turned to its right
     * @param right  how the arm with the weapon is raised, and {@code across} turned to its right
     * @param left   the same of the other arm
     * @param stride how far the left leg is ahead
     * @param sink   how far it goes down on its knees, in pixels
     * @param wrist  how far the weapon is laid back from square to the arm to in line with it
     * @param palm   how far the hand is turned over, and the edge with it
     */
    private record Stance(float lean, float chest, float right, float across, float left, float leftAcross, float stride, float sink, float wrist, float palm) {
        private Stance(float lean, float chest, float right, float across, float left, float leftAcross, float stride, float sink) {
            this(lean, chest, right, across, left, leftAcross, stride, sink, 0, 0);
        }

        private Stance to(Stance other, float how) {
            return new Stance(Mth.lerp(how, lean, other.lean), Mth.lerp(how, chest, other.chest), Mth.lerp(how, right, other.right), Mth.lerp(how, across, other.across),
                    Mth.lerp(how, left, other.left), Mth.lerp(how, leftAcross, other.leftAcross), Mth.lerp(how, stride, other.stride), Mth.lerp(how, sink, other.sink),
                    Mth.lerp(how, wrist, other.wrist), Mth.lerp(how, palm, other.palm));
        }

        private Stance plus(float lean, float chest, float arms) {
            return new Stance(this.lean + lean, this.chest + chest, right + arms, across, left + arms, leftAcross, stride, sink, wrist, palm);
        }
    }

    private static final Stance REST = new Stance(0, 0, -0.3F, 0, -0.15F, 0, 0, 0);
    /** Both hands high over the head, and what is in them deep in the ground. */
    private static final Stance RAISED = new Stance(-0.16F, 0.2F, -3.0F, -0.32F, -3.0F, 0.32F, -0.25F, 0);
    private static final Stance STUCK = new Stance(0.95F, 0, -0.8F, -0.32F, -0.8F, 0.32F, 0.55F, 2);
    private static final Stance LANDS = new Stance(0.2F, 0.4F, -0.6F, 0.4F, -0.5F, 0, 0.3F, 2);
    private static final Stance FAR_BACK = new Stance(-0.2F, 1.0F, -2.5F, 0.8F, -1.35F, 0, -0.4F, 0);
    private static final Stance FLUNG = new Stance(0.4F, -0.7F, -1.1F, -0.6F, 0.4F, 0, 0.55F, 1);
    /** The hand held out for what comes back to it. */
    private static final Stance WAITS = new Stance(0.03F, -0.1F, -1.55F, 0.05F, -0.1F, 0, 0.1F, 0);
    private static final Stance WOUND = new Stance(0.15F, 1.1F, -1.4F, 0.9F, -1.3F, -0.5F, -0.3F, 1.5F);
    private static final Stance SPINS = new Stance(0.12F, 0, -1.55F, -0.25F, -1.55F, 0.25F, 0.35F, 1.5F);
    private static final Stance DIZZY = new Stance(0.4F, 0, -0.1F, 0, 0, 0, 0.1F, 2);
    private static final Stance DRAWN = new Stance(-0.1F, 1.05F, 0.75F, 0.2F, -1.45F, 0.1F, -0.35F, 1);
    private static final Stance THRUST = new Stance(0.42F, -0.55F, -1.62F, 0.25F, 0.55F, 0, 0.75F, 2.5F);
    private static final Stance HIGH = new Stance(-0.08F, 0.55F, -2.75F, 0.5F, -0.7F, -0.2F, -0.2F, 0);
    private static final Stance TWITCH = new Stance(0.08F, 0.15F, -2.0F, 0.2F, -0.5F, 0, 0.1F, 0);
    private static final Stance CUT = new Stance(0.3F, -0.8F, -0.65F, -0.8F, 0.35F, 0, 0.6F, 1.5F);
    private static final Stance HIDES = new Stance(0.35F, 0.9F, -0.7F, 1.0F, -0.9F, -0.6F, 0.35F, 3);
    private static final Stance LIFTS = new Stance(-0.12F, -0.35F, -0.35F, 0.2F, -2.95F, -0.1F, -0.15F, 0);
    private static final Stance PRESSES = new Stance(0.55F, 0.25F, -0.2F, 0.3F, -0.85F, 0.15F, 0.45F, 2.5F);

    /** Of the skills with a sword (decision 0101): both hands on it, and one foot well ahead. */
    private static final Stance OVERHEAD = new Stance(-0.2F, 0.15F, -2.75F, -0.25F, -2.6F, 0.45F, -0.5F, 0);
    private static final Stance CHOPS = new Stance(0.5F, -0.1F, -0.35F, -0.3F, -0.45F, 0.5F, 0.7F, 2.5F, 0.3F, 0);
    /** Level, so that the edge goes ahead, and the blade as far out as the arm can hold it. */
    private static final Stance WINDS = new Stance(0.08F, 1.0F, -1.3F, 0.75F, -1.25F, 0.2F, -0.35F, 1.5F, 0.8F, 1.4F);
    private static final Stance SWEEPS = new Stance(0.22F, -0.85F, -1.4F, -0.75F, -0.5F, 0, 0.65F, 2, 1.25F, 1.4F);
    private static final Stance HOLDS_UP = new Stance(-0.12F, 0.1F, -2.8F, -0.1F, -0.3F, 0.1F, 0.15F, 0, 1.25F, 0);

    /** Of the runes' skills (decision 0102). The hilt back beside the hip, the point level; then the whole arm and the blade in one line. */
    private static final Stance BESIDE = new Stance(0.12F, 0.95F, 0.5F, 0.15F, -1.3F, 0.1F, 0.35F, 2.5F, -0.45F, 0);
    private static final Stance LUNGES = new Stance(0.32F, -0.8F, -1.5F, 0.35F, 0.6F, 0, -0.8F, 3, 1.5F, 0);
    /** The point behind them near the ground, then high up on the other side. The edge looks up all the way. */
    private static final Stance TRAILS = new Stance(0.35F, 0.9F, 0.35F, 0.45F, -0.4F, 0.3F, -0.35F, 3, 1.15F, 2.4F);
    private static final Stance FLINGS_UP = new Stance(-0.05F, -0.75F, -2.35F, -0.45F, 0.35F, 0, 0.55F, 0.5F, 1.3F, 2.4F);
    /** Round and round with the arm out. */
    private static final Stance WINDS_UP = new Stance(0.15F, 0.9F, -1.35F, 0.7F, -1.1F, 0.1F, -0.3F, 2.5F, 1.2F, 1.4F);
    private static final Stance TURNS = new Stance(0.1F, 0.25F, -1.45F, 0.95F, -1.1F, -0.9F, 0.35F, 2, 1.35F, 1.4F);
    /** The blade points down from the moment it is lifted until it stands in the ground. */
    private static final Stance LIFTED = new Stance(-0.18F, 0.1F, -2.4F, -0.3F, -2.4F, 0.3F, -0.25F, 0, 3.9F, 0);
    private static final Stance PLANTS = new Stance(0.55F, 0, -0.95F, -0.35F, -0.95F, 0.35F, 0.45F, 3.5F, 2.1F, 0);
    private static final Stance TEARS = new Stance(-0.2F, 0.15F, -2.5F, -0.2F, -2.35F, 0.3F, 0.3F, 0, 1.1F, 0);
    /** The other hand at the guard, and then at the point. */
    private static final Stance BEFORE = new Stance(0, 0.15F, -1.2F, -0.45F, -1.15F, 0.75F, 0.1F, 0, -0.35F, 1.5F);
    private static final Stance KINDLES = new Stance(-0.06F, 0.1F, -1.35F, -0.45F, -2.15F, 0.7F, 0.1F, 0, -0.2F, 1.5F);
    private static final Stance READY = new Stance(0.12F, 0.45F, -0.85F, 0.35F, -0.5F, 0.2F, 0.35F, 1.5F, 0.4F, 0);
    /** Down from the right shoulder, and back up the same way with the other edge. */
    private static final Stance SHOULDER = new Stance(-0.05F, 0.9F, -2.3F, 0.6F, -0.9F, 0.1F, -0.4F, 0.5F, 0.5F, 0.7F);
    private static final Stance DOWN_LEFT = new Stance(0.32F, -0.75F, -0.95F, -0.75F, 0.2F, 0, 0.65F, 2, 1.1F, 0.7F);
    private static final Stance UP_RIGHT = new Stance(0.05F, 0.75F, -1.95F, 0.95F, 0.3F, 0, 0.8F, 1, 1.25F, 3.6F);

    /** A crouch before the jump, aloft with the blade drawn back over the shoulder, headlong after its point, and down on it (decision 0103). */
    private static final Stance CROUCHES = new Stance(0.4F, 0.35F, 0.3F, 0.3F, 0.2F, -0.2F, 0.5F, 4.5F, 0.6F, 0);
    private static final Stance ALOFT = new Stance(0.12F, 0.7F, -2.55F, 0.75F, -1.5F, -0.35F, 0.45F, -0.5F, 0.35F, 0.3F);
    private static final Stance DIVES = new Stance(1.05F, -0.35F, -1.25F, -0.1F, 0.95F, 0, -0.3F, 0, 1.5F, 0);
    private static final Stance STRUCK = new Stance(0.75F, -0.15F, -0.5F, -0.3F, 0.7F, 0, 0.85F, 5, 1.1F, 0);

    private record Key(float at, Stance stance) {
    }

    private Stances() {
    }

    /** Puts the body where it is after so many ticks. False if this is not one of them. */
    public static boolean pose(HumanoidModel<?> model, Action action, float t, float age) {
        List<Integer> strikes = action.strikes();
        if (strikes.isEmpty()) return false;
        float first = strikes.getFirst();
        float last = strikes.getLast();
        float length = action.length();
        List<Key> keys = new ArrayList<>();
        keys.add(new Key(0, REST));
        float spin = 0;
        float reels = 0;
        switch (action.animation()) {
            case "chop", "heavy" -> {
                keys.add(new Key(first * 0.55F, RAISED));
                keys.add(new Key(first - 2, RAISED));
                keys.add(new Key(first + 1, STUCK));
                // Then it pulls at it.
                float pulls = t > first + 14 && t < length - 10 ? 0.07F * Mth.sin(t * 1.5F) : 0;
                keys.add(new Key(length - 10, STUCK));
                set(model, at(keys, t, length).plus(-Math.abs(pulls), 0, pulls));
                return true;
            }
            case "throw" -> {
                if (first > 24) keys.add(new Key(11, LANDS));
                keys.add(new Key(Math.max(first * 0.4F, first - 9), FAR_BACK));
                keys.add(new Key(first - 2, FAR_BACK));
                keys.add(new Key(first + 2, FLUNG));
                keys.add(new Key(Math.min(first + 10, length - 6), WAITS));
                keys.add(new Key(length - 5, WAITS));
            }
            case "whirl" -> {
                float begins = first - 12;
                keys.add(new Key(begins - 2, WOUND));
                keys.add(new Key(begins + 3, SPINS));
                keys.add(new Key(last + 2, SPINS));
                keys.add(new Key(last + 9, DIZZY));
                keys.add(new Key(length - 9, DIZZY));
                // Once around for every blow, and a little more before it stands.
                spin = -Mth.TWO_PI * Mth.clamp((t - begins) / 12, 0, (last - begins) / 12 + 1);
                reels = Mth.clamp((t - last - 6) / 6, 0, 1) * Mth.clamp((length - t) / 9, 0, 1);
            }
            case "flurry" -> {
                int cuts = strikes.size() - 1;
                for (int i = 0; i < cuts; i++) {
                    float cut = strikes.get(i);
                    keys.add(new Key(cut - 3.5F, i % 2 == 0 ? new Stance(0, 0.6F, -2.0F, 0.85F, -0.5F, 0, -0.2F, 0) : new Stance(0.1F, -0.75F, -1.35F, -1.0F, -0.4F, 0, 0.2F, 0)));
                    keys.add(new Key(cut + 1.5F, i % 2 == 0 ? new Stance(0.2F, -0.75F, -1.2F, -1.0F, -0.3F, 0, 0.5F, 1) : new Stance(0.2F, 0.6F, -1.5F, 0.85F, -0.3F, 0, 0.5F, 1)));
                }
                keys.add(new Key(last - 10, DRAWN));
                keys.add(new Key(last - 2, DRAWN));
                keys.add(new Key(last + 1, THRUST));
                keys.add(new Key(Math.min(last + 16, length - 6), THRUST));
            }
            case "feint" -> {
                keys.add(new Key(10, HIGH));
                keys.add(new Key(13, TWITCH));
                keys.add(new Key(18, HIGH));
                keys.add(new Key(first - 2, HIGH));
                keys.add(new Key(first + 2, CUT));
                keys.add(new Key(first + 12, CUT));
            }
            case "behind" -> {
                keys.add(new Key(9, HIDES));
                keys.add(new Key(first - 2, HIDES));
                keys.add(new Key(first + 2, CUT));
                keys.add(new Key(first + 10, CUT));
            }
            case "conjure" -> {
                for (int i = 0; i < strikes.size(); i++) {
                    float strike = strikes.get(i);
                    keys.add(new Key(i == 0 ? strike * 0.5F : strike - 6, LIFTS));
                    keys.add(new Key(strike - 2, LIFTS));
                    keys.add(new Key(strike + 1, PRESSES));
                    keys.add(new Key(i + 1 < strikes.size() ? strike + 5 : length - 10, PRESSES));
                }
            }
            default -> {
                return false;
            }
        }
        set(model, at(keys, t, length));
        model.root().yRot += spin;
        if (reels > 0) {
            model.root().zRot += 0.09F * reels * Mth.sin(age * 0.3F);
            model.head.zRot += 0.35F * reels * Mth.sin(age * 0.3F + 1);
            model.head.xRot += 0.35F * reels;
        }
        return true;
    }

    /** The same for a skill of a player. */
    static void skill(HumanoidModel<?> model, SkillMotion motion, float t) {
        float legs = model.leftLeg.xRot;
        set(model, during(motion, t));
        if (motion.kind() == SkillMotion.Kind.WHIRL) model.root().yRot -= Mth.TWO_PI * turned(motion, t);
        // The game has already let it walk.
        model.leftLeg.xRot -= 0.6F * legs;
        model.rightLeg.xRot += 0.6F * legs;
    }

    /** And its hand, for what is in it. */
    static void hand(PoseStack pose, SkillMotion motion, float t) {
        Stance stance = during(motion, t);
        pose.rotate(Axis.XP.rotation(-stance.wrist));
        pose.rotate(Axis.YP.rotation(stance.palm));
    }

    /** How often somebody has gone around: every blow is seen as the arm comes ahead. */
    private static float turned(SkillMotion motion, float t) {
        List<Integer> strikes = motion.strikes();
        float apart = strikes.size() == 1 ? 6 : (float) (strikes.getLast() - strikes.getFirst()) / (strikes.size() - 1);
        float begins = strikes.getFirst() - 0.25F * apart;
        return Mth.clamp((t - begins) / apart, 0, strikes.size());
    }

    private static Stance during(SkillMotion motion, float t) {
        float strike = motion.strike();
        float last = motion.strikes().getLast();
        float length = motion.ticks();
        List<Key> own = new ArrayList<>(List.of(new Key(0, REST)));
        switch (motion.kind()) {
            case WHIRL -> own.addAll(List.of(new Key(strike - 3, WINDS_UP), new Key(strike - 1, TURNS), new Key(last + 4, TURNS)));
            case PLANT -> {
                own.addAll(List.of(new Key(strike * 0.55F, LIFTED), new Key(strike - 1.5F, LIFTED), new Key(strike + 0.5F, PLANTS)));
                if (last > strike) own.addAll(List.of(new Key(last - 2, PLANTS), new Key(last + 1.5F, TEARS), new Key(length - 7, TEARS)));
                else own.add(new Key(length - 6, PLANTS));
            }
            case KINDLE -> own.addAll(List.of(new Key(strike * 0.45F, BEFORE), new Key(strike, KINDLES), new Key(strike + 2, KINDLES), new Key(strike + 4.5F, READY)));
            case DOUBLE -> {
                Stance lies = SHOULDER;
                for (int i = 0; i < motion.strikes().size(); i++) {
                    float cut = motion.strikes().get(i);
                    own.add(new Key(cut - (i == 0 ? 2 : 1.3F), lies));
                    lies = i % 2 == 0 ? DOWN_LEFT : UP_RIGHT;
                    own.add(new Key(cut + 0.8F, lies));
                }
                own.add(new Key(length - 4, lies));
            }
            case RISE -> own.addAll(List.of(new Key(strike, CROUCHES), new Key(strike + 4, ALOFT), new Key(length - 1, ALOFT)));
            case DIVE -> own.addAll(List.of(new Key(2, DIVES), new Key(length - 1, DIVES)));
            case LAND -> own.addAll(List.of(new Key(strike, STRUCK), new Key(Math.max(strike + 1, length - 8), STRUCK)));
            default -> own.clear();
        }
        if (!own.isEmpty()) return at(own, t, length);
        Stance high = switch (motion.kind()) {
            case SMASH -> OVERHEAD;
            case SWEEP -> WINDS;
            case THRUST -> BESIDE;
            case SCOOP -> TRAILS;
            default -> HOLDS_UP;
        };
        Stance low = switch (motion.kind()) {
            case SWEEP -> SWEEPS;
            case THRUST -> LUNGES;
            case SCOOP -> FLINGS_UP;
            default -> CHOPS;
        };
        List<Key> keys = new ArrayList<>(List.of(new Key(0, REST), new Key(strike * 0.45F, high), new Key(strike - 2, high), new Key(strike + 0.5F, low), new Key(Math.max(strike + 1, length - 5), low)));
        return at(keys, t, length);
    }

    private static Stance at(List<Key> keys, float t, float length) {
        keys.add(new Key(length, REST));
        for (int i = 1; i < keys.size(); i++) {
            Key next = keys.get(i);
            if (t >= next.at) continue;
            Key before = keys.get(i - 1);
            float how = next.at <= before.at ? 1 : Mth.clamp((t - before.at) / (next.at - before.at), 0, 1);
            // A blow is as fast as it can be from its first moment on.
            return before.stance.to(next.stance, next.at - before.at <= 5 ? how : how * how * (3 - 2 * how));
        }
        return REST;
    }

    private static void set(HumanoidModel<?> model, Stance stance) {
        float turn = stance.chest;
        model.body.yRot = turn;
        // The arms hang on the chest, but the game's model does not know it.
        model.rightArm.x = -Mth.cos(turn) * 5;
        model.rightArm.z = Mth.sin(turn) * 5;
        model.leftArm.x = Mth.cos(turn) * 5;
        model.leftArm.z = -Mth.sin(turn) * 5;
        model.rightArm.xRot = stance.right;
        model.rightArm.yRot = stance.across + turn * 0.5F;
        model.rightArm.zRot = 0;
        model.leftArm.xRot = stance.left;
        model.leftArm.yRot = stance.leftAcross + turn * 0.5F;
        model.leftArm.zRot = 0;
        // From the hips.
        float height = 12;
        model.body.xRot = stance.lean;
        for (ModelPart part : List.of(model.body, model.head, model.rightArm, model.leftArm)) {
            part.z -= Mth.sin(stance.lean) * height;
            part.y += (1 - Mth.cos(stance.lean)) * height + stance.sink;
        }
        model.leftLeg.xRot -= stance.stride * 0.9F;
        model.rightLeg.xRot += stance.stride * 0.8F;
        model.leftLeg.y += stance.sink * 0.8F;
        model.rightLeg.y += stance.sink * 0.8F;
        model.leftLeg.z -= stance.sink * 0.3F;
    }
}
