package dev.itzgamesgd.rpgmod.client.combat.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** The fallen elf (decision 0093). The stones in its body and its eyes glow, until it has been freed of them. */
public final class ElfRenderer extends MobRenderer<Boss, BossRenderState, ElfModel> {
    private static final Identifier TEXTURE = RpgIds.id("textures/entity/fallen_elf.png");
    private static final RenderType GLOW = RenderTypes.eyes(RpgIds.id("textures/entity/fallen_elf_glow.png"));

    public ElfRenderer(EntityRendererProvider.Context context) {
        super(context, new ElfModel(MobModelFile.read(context.getResourceManager(), "fallen_elf")), 0.45F);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }

            @Override
            public void submit(PoseStack pose, SubmitNodeCollector collector, int light, BossRenderState state, float yRot, float xRot) {
                if (!saved(state)) super.submit(pose, collector, light, state, yRot, xRot);
            }
        });
    }

    static boolean saved(BossRenderState state) {
        return state.action.animation().equals(Action.SAVED);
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

    /** It never falls over: with the last stone gone it is still alive. */
    @Override
    protected float getFlipDegrees() {
        return 0;
    }

    @Override
    public void extractRenderState(Boss boss, BossRenderState state, float partialTick) {
        super.extractRenderState(boss, state, partialTick);
        state.action = boss.action();
        state.actionTicks = boss.actionTicks(partialTick) - Impacts.extract(boss, state);
        state.stones = boss.stones();
        state.deathTime = 0;
        if (!boss.isAlive()) state.hasRedOverlay = false;
    }
}
