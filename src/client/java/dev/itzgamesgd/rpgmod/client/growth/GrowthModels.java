package dev.itzgamesgd.rpgmod.client.growth;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/**
 * Loads the 3D world-space growth effect models ({@code breakthrough_ring} and {@code level_up}) from
 * {@code assets/rpgmod/vfx/*.json} reusing {@link MobModelFile#parse} (decision 0092).
 */
final class GrowthModels {
    private static final int FULL_LIGHT = 0xF000F0;
    private static final Identifier BREAKTHROUGH_TEX = RpgIds.id("textures/vfx/breakthrough_ring.png");
    private static final Identifier LEVEL_UP_TEX = RpgIds.id("textures/vfx/level_up.png");

    record AnimState(float progress) {
    }

    private static final class BreakthroughModel extends Model<AnimState> {
        private final ModelPart outer;
        private final ModelPart inner;
        private final ModelPart shards;

        BreakthroughModel(ModelPart root) {
            super(root, RenderTypes::eyes);
            ModelPart base = root.getChild("root");
            this.outer = base.getChild("outer_ring");
            this.inner = base.getChild("inner_ring");
            this.shards = base.getChild("shards");
        }

        @Override
        public void setupAnim(AnimState state) {
            super.setupAnim(state);
            float t = Mth.clamp(state.progress(), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - t) * (1.0F - t);
            outer.yRot = t * Mth.TWO_PI * 0.85F;
            outer.y = -4.0F - ease * 10.0F;
            inner.yRot = -t * Mth.TWO_PI * 1.4F;
            inner.xRot = 0.22F * Mth.sin(t * Mth.PI);
            inner.y = -8.0F - ease * 14.0F;
            shards.yRot = t * Mth.TWO_PI * 0.6F;
            shards.y = -6.0F - ease * 20.0F;
        }
    }

    private static final class LevelUpModel extends Model<AnimState> {
        private final ModelPart ribbons;
        private final ModelPart halo;

        LevelUpModel(ModelPart root) {
            super(root, RenderTypes::eyes);
            ModelPart base = root.getChild("root");
            this.ribbons = base.getChild("ribbons");
            this.halo = base.getChild("halo");
        }

        @Override
        public void setupAnim(AnimState state) {
            super.setupAnim(state);
            float t = Mth.clamp(state.progress(), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - t) * (1.0F - t);
            ribbons.yRot = t * Mth.TWO_PI * 1.25F;
            ribbons.y = 4.0F - ease * 18.0F;
            halo.yRot = -t * Mth.TWO_PI * 0.9F;
            halo.y = -18.0F - ease * 16.0F;
        }
    }

    private ResourceManager loadedFrom;
    private BreakthroughModel breakthrough;
    private LevelUpModel levelUp;

    private void ensureLoaded() {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        if (manager == loadedFrom && breakthrough != null && levelUp != null) return;
        loadedFrom = manager;
        breakthrough = new BreakthroughModel(load(manager, "breakthrough_ring"));
        levelUp = new LevelUpModel(load(manager, "level_up"));
    }

    private static ModelPart load(ResourceManager manager, String id) {
        try (Reader reader = manager.openAsReader(RpgIds.id("vfx/" + id + ".json"))) {
            return MobModelFile.parse(JsonParser.parseReader(reader).getAsJsonObject()).root();
        } catch (IOException e) {
            throw new UncheckedIOException("growth vfx model " + id, e);
        }
    }

    void renderBreakthrough(PoseStack pose, SubmitNodeCollector collector, float progress) {
        ensureLoaded();
        float ease = 1.0F - (1.0F - progress) * (1.0F - progress);
        float scale = 0.65F + ease * 0.85F;
        float fade = progress > 0.72F ? Math.max(0.05F, 1.0F - (progress - 0.72F) / 0.28F) : 1.0F;
        pose.pushPose();
        // ModelPart Y points downward; flip so rings rise cleanly around the player.
        pose.scale(scale * fade, -scale * fade, scale * fade);
        collector.submitModel(breakthrough, new AnimState(progress), pose, RenderTypes.eyes(BREAKTHROUGH_TEX), FULL_LIGHT, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    void renderLevelUp(PoseStack pose, SubmitNodeCollector collector, float progress) {
        ensureLoaded();
        float swell = Mth.sin(Mth.clamp(progress, 0.0F, 1.0F) * Mth.PI);
        float xz = 0.85F + 0.35F * swell;
        float y = 0.75F + 0.55F * progress;
        float fade = progress > 0.75F ? Math.max(0.05F, 1.0F - (progress - 0.75F) / 0.25F) : 1.0F;
        pose.pushPose();
        pose.scale(xz * fade, -y * fade, xz * fade);
        collector.submitModel(levelUp, new AnimState(progress), pose, RenderTypes.eyes(LEVEL_UP_TEX), FULL_LIGHT, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
