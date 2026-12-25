package dev.itzgamesgd.rpgmod.client.combat.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

/** A boss as a person, larger than most. Stands in until the model of its own is there (decision 0038). */
public final class BossRenderer extends HumanoidMobRenderer<Boss, BossRenderState, BossModel> {
    private final Identifier texture;
    private final float size;

    /** @param id of its texture */
    public BossRenderer(EntityRendererProvider.Context context, String id, float size) {
        super(context, new BossModel(context.bakeLayer(ModelLayers.PLAYER)), 0.45F * size);
        this.size = size;
        texture = RpgIds.id("textures/entity/" + id + ".png");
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
    protected void scale(BossRenderState state, PoseStack pose) {
        pose.scale(size, size, size);
    }

    @Override
    public void extractRenderState(Boss boss, BossRenderState state, float partialTick) {
        super.extractRenderState(boss, state, partialTick);
        state.action = boss.action();
        state.actionTicks = boss.actionTicks(partialTick);
    }
}
