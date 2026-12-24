package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/** Draws one kind of goblin. */
public final class GoblinRenderer extends MobRenderer<Goblin, GoblinRenderState, GoblinModel> {
    /** How long the hop animation is, in ticks. */
    private static final float HOP_TICKS = 24;

    private final Identifier texture;

    public GoblinRenderer(EntityRendererProvider.Context context, Goblin.Kind kind) {
        super(context, new GoblinModel(MobModelFile.read(context.getResourceManager(), kind.id())), 0.4F);
        texture = RpgIds.id("textures/entity/" + kind.id() + ".png");
    }

    @Override
    public Identifier getTextureLocation(GoblinRenderState state) {
        return texture;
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
        // Once the hop is over it must not hold back the run.
        if (goblin.hopping.isStarted() && goblin.hopping.getTimeInMillis(state.ageInTicks) > HOP_TICKS * 50) goblin.hopping.stop();
        state.hopping.copyFrom(goblin.hopping);
    }
}
