package dev.itzgamesgd.rpgmod.client.combat.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** Draws one kind of goblin. */
public final class GoblinRenderer extends MobRenderer<Goblin, GoblinRenderState, GoblinModel> {
    /** From how far its name can be read, squared. */
    static final double NAME = 24 * 24;
    /** How long the hop is seen, in ticks. */
    private static final float HOP_TICKS = Goblin.HOP_TICKS;

    private final Identifier texture;
    private final GoblinModel whole;
    /** What is left of one whose armor broke. */
    private final GoblinModel bare;

    public GoblinRenderer(EntityRendererProvider.Context context, Goblin.Kind kind) {
        super(context, new GoblinModel(MobModelFile.read(context.getResourceManager(), kind.look())), 0.4F);
        texture = RpgIds.id("textures/entity/" + kind.look() + ".png");
        whole = model;
        bare = kind == Goblin.Kind.STONECLAD ? new GoblinModel(MobModelFile.read(context.getResourceManager(), Goblin.Kind.OLIVEEAR.look())) : model;
        if (kind != Goblin.Kind.STONECLAD && kind != Goblin.Kind.STONETOUCHED) return;
        RenderType glow = RenderTypes.eyes(RpgIds.id("textures/entity/" + kind.look() + "_glow.png"));
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return glow;
            }
        });
    }

    @Override
    public void submit(GoblinRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        // The picture is the same one: the armor only takes corners of it that the goblin itself leaves empty.
        model = state.broken ? bare : whole;
        pose.pushPose();
        Impacts.apply(state, pose);
        super.submit(state, pose, collector, camera);
        pose.popPose();
    }

    @Override
    protected float getWhiteOverlayProgress(GoblinRenderState state) {
        return Impacts.flash(state);
    }

    @Override
    public Identifier getTextureLocation(GoblinRenderState state) {
        return texture;
    }

    /** Always, not only for one with a name tag: they are what the player looks for (decision 0042). */
    @Override
    protected boolean shouldShowName(Goblin goblin, double distance) {
        return distance < NAME && goblin.isAlive() && !goblin.isInvisible() && !Minecraft.getInstance().gui.hud.isHidden();
    }

    @Override
    public GoblinRenderState createRenderState() {
        return new GoblinRenderState();
    }

    @Override
    public void extractRenderState(Goblin goblin, GoblinRenderState state, float partialTick) {
        super.extractRenderState(goblin, state, partialTick);
        state.swinging.copyFrom(goblin.swinging);
        state.swingSpeed = goblin.swingSpeed();
        state.staggered = goblin.staggered();
        state.broken = goblin.broken();
        // Once the hop is over it must not hold back the run.
        if (goblin.hopping.isStarted() && goblin.hopping.getTimeInMillis(state.ageInTicks) > HOP_TICKS * 50) goblin.hopping.stop();
        state.hopping.copyFrom(goblin.hopping);
        state.action = goblin.action();
        state.actionTicks = goblin.actionTicks(partialTick) - Impacts.extract(goblin, state);
    }
}
