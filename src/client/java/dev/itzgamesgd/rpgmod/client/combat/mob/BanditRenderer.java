package dev.itzgamesgd.rpgmod.client.combat.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** A bandit as a person. He winds up and strikes like a goblin (decision 0040). */
public final class BanditRenderer extends HumanoidMobRenderer<Goblin, BanditRenderState, BanditModel> {
    private final Identifier texture;

    public BanditRenderer(EntityRendererProvider.Context context, Goblin.Kind kind) {
        super(context, new BanditModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        texture = RpgIds.id("textures/entity/" + kind.id() + ".png");
    }

    @Override
    public Identifier getTextureLocation(BanditRenderState state) {
        return texture;
    }

    @Override
    public void submit(BanditRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        Impacts.apply(state, pose);
        super.submit(state, pose, collector, camera);
        pose.popPose();
    }

    @Override
    protected float getWhiteOverlayProgress(BanditRenderState state) {
        return Impacts.flash(state);
    }

    @Override
    protected boolean shouldShowName(Goblin bandit, double distance) {
        return distance < GoblinRenderer.NAME && bandit.isAlive() && !bandit.isInvisible() && !Minecraft.getInstance().gui.hud.isHidden();
    }

    @Override
    public BanditRenderState createRenderState() {
        return new BanditRenderState();
    }

    @Override
    public void extractRenderState(Goblin bandit, BanditRenderState state, float partialTick) {
        super.extractRenderState(bandit, state, partialTick);
        state.swinging.copyFrom(bandit.swinging);
        state.strikeTicks = bandit.strikeTicks();
        state.staggered = bandit.staggered();
        state.action = bandit.action();
        state.actionTicks = bandit.actionTicks(partialTick) - Impacts.extract(bandit, state);
    }
}
