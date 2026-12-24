package dev.itzgamesgd.rpgmod.client.quest;

import dev.itzgamesgd.rpgmod.client.mixin.BossHealthOverlayAccessor;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.quest.ObjectiveView;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * An arrow in three dimensions a little below the boss bar that turns towards the objective (decision 0037). Only in
 * first person, and only while the objective is to get somewhere.
 */
public final class QuestTracker implements HudElement {
    public static final QuestTracker INSTANCE = new QuestTracker();
    public static final Identifier ID = RpgIds.id("quest_tracker");

    private static final int WIDTH = 48;
    private static final int HEIGHT = 44;
    /** The game's own boss bars: where the first one is, how far apart they are, and that they stop at a third of the screen. */
    private static final int BAR_TOP = 12;
    private static final int BAR_STEP = 19;

    private QuestTracker() {
    }

    /** How far to the right of straight ahead it points, in degrees; empty while it is not on the screen. */
    public Optional<Float> angle(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ObjectiveView view = ObjectiveHud.INSTANCE.shown().filter(ObjectiveView::travel).orElse(null);
        if (view == null || player == null || !player.isAlive() || minecraft.getCameraEntity() != player
                || !minecraft.options.getCameraType().isFirstPerson()) return Optional.empty();
        Vec3 eye = player.getEyePosition(partialTick);
        return Optional.of(bearing(view.x() + 0.5 - eye.x, view.z() + 0.5 - eye.z, player.getViewYRot(partialTick)));
    }

    /** From straight ahead of someone who looks this way to something this far off, clockwise in degrees, in [-180, 180). */
    public static float bearing(double dx, double dz, float yaw) {
        return (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
    }

    /** Below the last boss bar; without one, where the first would leave it, so that it does not jump when a fight begins. */
    static int top(int bars, int screenHeight) {
        int shown = Math.clamp(Math.ceilDiv(screenHeight / 3 - BAR_TOP, BAR_STEP), 1, Math.max(1, bars));
        return BAR_TOP + shown * BAR_STEP - 8;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        Float angle = angle(partialTick).orElse(null);
        if (angle == null) return;
        int left = (graphics.guiWidth() - WIDTH) / 2;
        int top = top(((BossHealthOverlayAccessor) minecraft.gui.hud.getBossOverlay()).rpgmod$events().size(), graphics.guiHeight());
        // Whoever looks down sees it more from above.
        float tilt = Mth.clamp(35 + minecraft.player.getViewXRot(partialTick) * 0.5F, 20, 70);
        graphics.guiRenderState.addPicturesInPictureState(new TrackerArrow.State(angle, tilt, left, top, left + WIDTH, top + HEIGHT));
    }
}
