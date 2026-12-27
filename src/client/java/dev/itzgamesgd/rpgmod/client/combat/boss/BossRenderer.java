package dev.itzgamesgd.rpgmod.client.combat.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A boss as a person, larger than most. Stands in until the model of its own is there (decision 0038). */
public final class BossRenderer extends HumanoidMobRenderer<Boss, BossRenderState, BossModel> {
    private static final BlockDisplayContext GROWN = BlockDisplayContext.create();
    private static final BlockState STONE = Blocks.AMETHYST_CLUSTER.defaultBlockState();

    private final Identifier texture;
    private final float size;
    /** Finds the model of the stone, for one it grows out of in the second phase (decision 0072). */
    private Optional<BlockModelResolver> stones = Optional.empty();

    /** @param id of its texture */
    public BossRenderer(EntityRendererProvider.Context context, String id, float size) {
        super(context, new BossModel(context.bakeLayer(ModelLayers.PLAYER)), 0.45F * size);
        this.size = size;
        texture = RpgIds.id("textures/entity/" + id + ".png");
    }

    /** The same, but in the second phase violet stone grows out of it. */
    public static BossRenderer stony(EntityRendererProvider.Context context, String id, float size) {
        BossRenderer renderer = new BossRenderer(context, id, size);
        renderer.stones = Optional.of(context.getBlockModelResolver());
        renderer.addLayer(new StoneLayer(renderer));
        return renderer;
    }

    @Override
    public Identifier getTextureLocation(BossRenderState state) {
        return texture;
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
        pose.scale(size, size, size);
    }

    @Override
    public void extractRenderState(Boss boss, BossRenderState state, float partialTick) {
        super.extractRenderState(boss, state, partialTick);
        state.action = boss.action();
        state.actionTicks = boss.actionTicks(partialTick);
        state.actionTicks -= Impacts.extract(boss, state);
        state.changed = boss.changed();
        state.grown.clear();
        if (state.changed) stones.ifPresent(all -> all.update(state.grown, STONE, GROWN));
    }
}
