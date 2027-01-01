package dev.itzgamesgd.rpgmod.client.quest;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.quest.ObjectiveView;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The current objective in the top left corner: one line, an arrow and how far it is, and the quest that waits while a
 * request is done. New ones are gold for a moment.
 */
public final class ObjectiveHud implements HudElement {
    public static final ObjectiveHud INSTANCE = new ObjectiveHud();
    private static final String ARROWS = "↑↗→↘↓↙←↖";
    private static final int LEFT = 6;
    private static final int TOP = 6;
    private static final int PADDING = 8;
    private static final int MARK = 10;
    private static final int NEW_TICKS = 100;

    private Optional<ObjectiveView> objective = Optional.empty();
    private long since;

    private ObjectiveHud() {
    }

    /** What the server says it is now. */
    public void show(Optional<ObjectiveView> now) {
        // Only new words are news: what is hunted moves all the time.
        boolean said = now.map(ObjectiveView::text).equals(objective.map(ObjectiveView::text));
        if (now.isPresent() && !said && Minecraft.getInstance().level != null) since = Minecraft.getInstance().level.getGameTime();
        objective = now;
    }

    /** What is on the screen, for tests. */
    public Optional<ObjectiveView> shown() {
        return objective;
    }

    /** The arrow to something from someone who looks this way: up is straight ahead. */
    public static char arrow(double dx, double dz, float yaw) {
        double toward = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
        return ARROWS.charAt(Math.floorMod(Math.round((float) toward / 45), 8));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (objective.isEmpty() || player == null || minecraft.level == null) return;
        ObjectiveView view = objective.get();
        double dx = view.x() + 0.5 - player.getX();
        double dz = view.z() + 0.5 - player.getZ();
        Font font = minecraft.font;
        Component label = Component.translatable(view.request() ? "hud.rpgmod.objective.request" : "hud.rpgmod.objective");
        Component way = Component.translatable("hud.rpgmod.objective.way", String.valueOf(arrow(dx, dz, player.getYRot())), Math.round(Math.hypot(dx, dz)) + view.rest());
        Component waiting = view.waiting().map(text -> Component.translatable("hud.rpgmod.objective.waiting", text)).orElse(null);
        int width = Math.max(Math.max(MARK + font.width(label) + 14 + font.width(way), font.width(view.text())), waiting == null ? 0 : font.width(waiting)) + 2 * PADDING;
        int line = TOP + PADDING - 1;
        int text = line + font.lineHeight + 7;
        int height = PADDING + 2 * font.lineHeight + 12 + (waiting == null ? 0 : font.lineHeight + 3);
        boolean fresh = minecraft.level.getGameTime() - since < NEW_TICKS;
        int right = LEFT + width - PADDING;
        RpgStyle.sprite(graphics, "hud_plate", LEFT, TOP, width, height);
        // A small mark, a request's in another color.
        int color = view.request() ? RpgStyle.ENOUGH : RpgStyle.ACCENT;
        for (int row = 0; row < 7; row++) {
            int half = 3 - Math.abs(row - 3);
            graphics.fill(LEFT + PADDING + 3 - half, line + row, LEFT + PADDING + 4 + half, line + row + 1, color);
        }
        graphics.text(font, label, LEFT + PADDING + MARK, line, RpgStyle.TEXT_QUIET);
        graphics.text(font, way, right - font.width(way), line, RpgStyle.ACCENT);
        graphics.fill(LEFT + PADDING, text - 5, right, text - 4, 0x60FFD36B);
        graphics.text(font, view.text(), LEFT + PADDING, text, fresh ? RpgStyle.ACCENT : RpgStyle.TEXT);
        if (waiting != null) graphics.text(font, waiting, LEFT + PADDING, text + font.lineHeight + 3, RpgStyle.TEXT_QUIET);
    }
}
