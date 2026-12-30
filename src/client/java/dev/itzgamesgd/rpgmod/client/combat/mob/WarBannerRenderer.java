package dev.itzgamesgd.rpgmod.client.combat.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.combat.mob.WarBanner;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Draws the banner of the orcs, its cloth in the wind. */
public final class WarBannerRenderer extends MobRenderer<WarBanner, LivingEntityRenderState, WarBannerRenderer.Model> {
    private static final Identifier TEXTURE = RpgIds.id("textures/entity/orc_banner.png");

    static final class Model extends EntityModel<LivingEntityRenderState> {
        private final ModelPart pole;
        private final ModelPart cloth;

        Model(MobModelFile file) {
            super(file.root());
            pole = file.root().createPartLookup().apply("pole");
            cloth = file.root().createPartLookup().apply("cloth");
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            // Out of the ground as it is set up, and still trembling.
            float since = state.ageInTicks;
            pole.zRot = since < 14 ? 0.12F * Mth.sin(since * 1.4F) * (1 - since / 14) : 0;
            cloth.xRot = -0.1F + 0.09F * Mth.sin(since * 0.13F) + 0.03F * Mth.sin(since * 0.31F);
        }
    }

    public WarBannerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(MobModelFile.read(context.getResourceManager(), "orc_banner")), 0.4F);
    }

    @Override
    public void submit(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        Impacts.apply(state, pose);
        super.submit(state, pose, collector, camera);
        pose.popPose();
    }

    @Override
    protected float getWhiteOverlayProgress(LivingEntityRenderState state) {
        return Impacts.flash(state);
    }

    /** So that it is seen that it can be struck. */
    @Override
    protected boolean shouldShowName(WarBanner banner, double distance) {
        return distance < GoblinRenderer.NAME && banner.isAlive() && !Minecraft.getInstance().gui.hud.isHidden();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return TEXTURE;
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public void extractRenderState(WarBanner banner, LivingEntityRenderState state, float partialTick) {
        super.extractRenderState(banner, state, partialTick);
        Impacts.extract(banner, state);
    }
}
