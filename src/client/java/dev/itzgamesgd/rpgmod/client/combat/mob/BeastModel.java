package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** A beast on four legs (decision 0088). {@code tools/mobs/beasts.py} makes its bones; all of its movements are here. */
public final class BeastModel extends EntityModel<GoblinRenderState> {
    /** The tick at which a bite closes, as the swing's own time has it. */
    private static final float BITE = 7.2F;
    private final ModelPart whole;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart tail;
    /** Left front, right front, left hind, right hind, and the same below the knee. */
    private final ModelPart[] legs = new ModelPart[4];
    private final ModelPart[] shins = new ModelPart[4];

    public BeastModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        whole = bones.apply("root");
        body = bones.apply("body");
        head = bones.apply("head");
        jaw = bones.apply("jaw");
        tail = bones.apply("tail");
        String[] names = {"left_front", "right_front", "left_hind", "right_hind"};
        for (int i = 0; i < 4; i++) {
            legs[i] = bones.apply(names[i]);
            shins[i] = bones.apply(names[i] + "_low");
        }
    }

    @Override
    public void setupAnim(GoblinRenderState state) {
        super.setupAnim(state);
        float age = state.ageInTicks;
        head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.7F;
        head.xRot += state.xRot * Mth.DEG_TO_RAD;
        float breath = Mth.sin(age * 0.1F);
        body.y += 0.12F * breath;
        jaw.xRot += 0.05F + 0.04F * breath;
        tail.zRot += 0.12F * Mth.sin(age * 0.13F);
        walk(state.walkAnimationPos, Math.min(1, state.walkAnimationSpeed * 1.3F));
        if (state.staggered) {
            whole.zRot += 0.1F * Mth.sin(age * 0.35F);
            head.xRot += 0.55F;
            body.xRot += 0.12F;
            jaw.xRot += 0.4F;
            return;
        }
        if (state.action.none()) {
            if (state.swinging.isStarted()) bite(state.swinging.getTimeInMillis(age) / 50.0F * state.swingSpeed, 0);
            return;
        }
        act(state.action, state.actionTicks, age);
    }

    /** Left front and right hind go together. When it is fast its back moves along. */
    private void walk(float at, float speed) {
        for (int i = 0; i < 4; i++) {
            float phase = at * 0.9F + (i == 0 || i == 3 ? 0 : Mth.PI);
            legs[i].xRot += Mth.cos(phase) * 0.85F * speed;
            shins[i].xRot += Math.max(0, Mth.sin(phase)) * (i < 2 ? 0.9F : -0.9F) * speed;
        }
        body.xRot += 0.06F * Mth.sin(at * 1.8F) * speed;
        body.y -= 0.6F * Math.abs(Mth.sin(at * 0.9F)) * speed;
        tail.xRot += 0.7F * speed;
    }

    /** Draws back, snaps forward and shuts its jaws. {@code side} tears its head to one side. */
    private void bite(float t, float side) {
        float back = Math.min(ease(t / 5), 1 - ease((t - BITE + 1.6F) / 1.6F));
        float out = Math.min(ease((t - BITE + 1.6F) / 1.6F), 1 - ease((t - BITE - 1) / 6));
        body.z += 2.2F * back - 5.0F * out;
        body.xRot += -0.10F * back + 0.14F * out;
        head.xRot += -0.35F * back + 0.3F * out;
        head.zRot += side * (0.5F * out - 0.25F * back);
        head.yRot += side * (0.6F * back - 0.7F * out);
        jaw.xRot += 0.8F * back + 0.5F * out * (1 - ease((t - BITE + 0.5F) / 1.5F));
        legs[0].xRot += 0.25F * back - 0.55F * out;
        legs[1].xRot += 0.15F * back - 0.35F * out;
        legs[2].xRot += 0.35F * out;
        legs[3].xRot += 0.35F * out;
    }

    private void act(Action action, float t, float age) {
        float strike = action.strikes().getFirst();
        float length = action.length();
        switch (action.animation()) {
            case "pounce" -> {
                float duck = Math.min(ease(t / 6), 1 - ease((t - strike + 1) / 3));
                float fly = Math.min(ease((t - strike + 1) / 3), 1 - ease((t - action.ends()) / 4));
                float down = Math.min(ease((t - action.ends()) / 3), 1 - ease((t - length + 8) / 8));
                body.y += 3.2F * duck + 1.2F * down;
                head.xRot += 0.15F * duck - 0.2F * fly;
                jaw.xRot += 0.25F * duck + 0.9F * fly;
                tail.xRot += 0.5F * duck + 0.9F * fly;
                whole.xRot -= 0.28F * fly;
                for (int i = 0; i < 4; i++) {
                    boolean front = i < 2;
                    legs[i].xRot = Mth.lerp(Math.max(duck, Math.max(fly, down)), legs[i].xRot,
                            front ? -0.55F * duck - 1.25F * fly - 0.3F * down : 0.55F * duck + 1.1F * fly + 0.2F * down);
                    shins[i].xRot = Mth.lerp(Math.max(duck, fly), shins[i].xRot, front ? 1.0F * duck + 0.2F * fly : -1.0F * duck - 0.2F * fly);
                }
            }
            case "gore" -> {
                float set = Math.min(ease(t / 8), 1 - ease((t - action.ends()) / 5));
                float runs = Math.min(ease((t - strike + 1) / 3), 1 - ease((t - action.ends()) / 4));
                head.xRot += 0.5F * set;
                body.xRot += 0.10F * set;
                tail.xRot += 0.8F * set;
                // Scrapes the ground before it comes.
                float paws = set * (1 - runs);
                legs[1].xRot += paws * (-0.35F + 0.55F * Mth.sin(t * 0.75F));
                shins[1].xRot += paws * 0.5F;
                walk(t * 1.5F, 1.2F * runs);
                float toss = Math.min(ease((t - action.ends() + 2) / 3), 1 - ease((t - action.ends() - 3) / 7));
                head.xRot -= 1.1F * toss;
            }
            case "howl" -> {
                float how = Math.min(ease(t / 10), ease((length - t) / 8));
                head.xRot -= 1.05F * how;
                body.xRot -= 0.16F * how;
                jaw.xRot += (0.5F + 0.06F * Mth.sin(age * 2)) * how;
                tail.xRot -= 0.2F * how;
                legs[2].xRot += 0.2F * how;
                legs[3].xRot += 0.2F * how;
            }
            default -> {
                // One bite for every blow, to one side and then the other.
                float before = 0;
                for (int i = 0; i < action.strikes().size(); i++) {
                    float blow = action.strikes().get(i);
                    boolean last = i == action.strikes().size() - 1;
                    if (t < blow + 3 || last) {
                        bite(t < blow ? BITE * Math.max(0, (t - before) / (blow - before)) : BITE + t - blow, i % 2 == 0 ? 1 : -1);
                        return;
                    }
                    before = blow + 3;
                }
            }
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
