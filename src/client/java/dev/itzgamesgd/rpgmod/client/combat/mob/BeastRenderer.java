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

/** Draws one kind of beast. Its eyes, and the stone on it, are seen in the dark before the rest of it is. */
public final class BeastRenderer extends MobRenderer<Goblin, GoblinRenderState, BeastModel> {
    private final Identifier texture;

    public BeastRenderer(EntityRendererProvider.Context context, Goblin.Kind kind) {
        super(context, new BeastModel(MobModelFile.read(context.getResourceManager(), kind.look())), kind == Goblin.Kind.STONEBACK_BOAR ? 0.65F : 0.45F);
        texture = RpgIds.id("textures/entity/" + kind.look() + ".png");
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

    @Override
    protected boolean shouldShowName(Goblin beast, double distance) {
        return distance < GoblinRenderer.NAME && beast.isAlive() && !beast.isInvisible() && !Minecraft.getInstance().gui.hud.isHidden();
    }

    @Override
    public GoblinRenderState createRenderState() {
        return new GoblinRenderState();
    }

    @Override
    public void extractRenderState(Goblin beast, GoblinRenderState state, float partialTick) {
        super.extractRenderState(beast, state, partialTick);
        state.read(beast, partialTick);
    }
}
