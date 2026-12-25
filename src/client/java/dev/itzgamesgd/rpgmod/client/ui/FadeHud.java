package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.ui.Fades;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** Goes over everything on the screen but an open window: black for as long as the server says ({@link Fades}). */
public final class FadeHud implements HudElement {
    public static final FadeHud INSTANCE = new FadeHud();

    private Optional<Fades.Fade> fade = Optional.empty();
    private long since;

    private FadeHud() {
    }

    /** What the server says it is now. */
    public void show(Optional<Fades.Fade> now) {
        fade = now;
        if (Minecraft.getInstance().level != null) since = Minecraft.getInstance().level.getGameTime();
    }

    /** How dark it is this many ticks after it began, from 0 to 1. */
    static float darkness(Fades.Fade fade, float ticks) {
        float left = fade.in() + fade.black() + fade.out() - ticks;
        return Mth.clamp(Math.min(ticks / Math.max(1, fade.in()), left / Math.max(1, fade.out())), 0, 1);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (fade.isEmpty() || minecraft.level == null) return;
        float ticks = minecraft.level.getGameTime() - since + delta.getGameTimeDeltaPartialTick(false);
        int alpha = Math.round(255 * darkness(fade.get(), ticks));
        if (alpha > 0) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24);
        else if (ticks > 1) fade = Optional.empty();
    }
}
