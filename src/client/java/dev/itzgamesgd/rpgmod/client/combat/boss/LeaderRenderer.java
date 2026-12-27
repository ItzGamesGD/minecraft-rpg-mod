package dev.itzgamesgd.rpgmod.client.combat.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** The goblin leader, larger than any other goblin. The stone that grows out of it glows. */
public final class LeaderRenderer extends MobRenderer<Boss, BossRenderState, LeaderModel> {
    private static final float SIZE = 1.45F;
    private static final Identifier TEXTURE = RpgIds.id("textures/entity/goblin_leader.png");
    private static final RenderType GLOW = RenderTypes.eyes(RpgIds.id("textures/entity/goblin_leader_glow.png"));

    public LeaderRenderer(EntityRendererProvider.Context context) {
        super(context, new LeaderModel(MobModelFile.read(context.getResourceManager(), "goblin_leader")), 0.6F);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public Identifier getTextureLocation(BossRenderState state) {
        return TEXTURE;
    }

    @Override
    public BossRenderState createRenderState() {
        return new BossRenderState();
    }

    @Override
    public void submit(BossRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        Impacts.apply(state, pose);
        super.submit(state, pose, collector, camera);
        pose.popPose();
    }

    @Override
    protected float getWhiteOverlayProgress(BossRenderState state) {
        return Impacts.flash(state);
    }

    @Override
    protected void scale(BossRenderState state, PoseStack pose) {
        pose.scale(SIZE, SIZE, SIZE);
    }

    @Override
    public void extractRenderState(Boss boss, BossRenderState state, float partialTick) {
        super.extractRenderState(boss, state, partialTick);
        state.action = boss.action();
        state.actionTicks = boss.actionTicks(partialTick) - Impacts.extract(boss, state);
    }
}
