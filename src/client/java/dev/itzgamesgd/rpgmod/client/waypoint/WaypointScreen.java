package dev.itzgamesgd.rpgmod.client.waypoint;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.waypoint.Waypoints;
import dev.itzgamesgd.rpgmod.waypoint.WaypointsView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Every waypoint the player has found, two in a row. Pressing one goes there, and a line below says so. */
public final class WaypointScreen extends RpgScreen<WaypointsView> {
    private static final int GAP = 5;
    private static final int ROW = 24;

    public WaypointScreen(ScreenType<WaypointsView> type, WaypointsView view) {
        super(type, view, Component.translatable("screen.rpgmod.waypoint.title"), 330,
                HEADER + Math.max(2, (view.found().size() + 1) / 2) * (ROW + GAP) + 24 + PADDING);
    }

    @Override
    protected void build() {
        int width = (panelWidth - 2 * PADDING - GAP) / 2;
        for (int i = 0; i < values().found().size(); i++) {
            WaypointsView.Entry entry = values().found().get(i);
            Component note = entry.here() ? Component.translatable("screen.rpgmod.waypoint.here") : Component.translatable("screen.rpgmod.waypoint.distance", entry.distance());
            addRenderableWidget(RpgButton.card(left + PADDING + i % 2 * (width + GAP), top + HEADER + i / 2 * (ROW + GAP), width, ROW,
                    Component.translatable(entry.name()), note, false, () -> press(Waypoints.TRAVEL, entry.id())).enabled(!entry.here()));
        }
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Component line = values().missing() == 0 ? Component.translatable("screen.rpgmod.waypoint.all_found")
                : Component.translatable("screen.rpgmod.waypoint.missing", values().missing());
        Component help = Component.translatable(values().found().size() < 2 ? "screen.rpgmod.waypoint.help.first" : "screen.rpgmod.waypoint.help");
        graphics.text(font, RpgStyle.fit(font, help, panelWidth - 2 * PADDING), left + PADDING, top + panelHeight - PADDING - 21, RpgStyle.TEXT);
        graphics.text(font, RpgStyle.fit(font, line, panelWidth - 2 * PADDING), left + PADDING, top + panelHeight - PADDING - 9, RpgStyle.TEXT_QUIET);
    }
}
