package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.ui.ScreenMessages;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Base of every mod screen: a centered panel with a title, showing values the server sent. It never changes a value
 * itself; it sends presses with {@link #press} and is rebuilt when the server answers with new values.
 *
 * @param <T> the values it shows, as in its {@link ScreenType}
 */
public abstract class RpgScreen<T> extends Screen {
    private static final int MARGIN = 9;
    /** The title plate stands this far above the panel. */
    private static final int PLATE_RISE = 8;
    private static final int PLATE_HEIGHT = 24;
    /** From the top of the panel to its content, below the title plate. */
    protected static final int HEADER = 22;
    /** From the other sides to the content, past the frame. */
    protected static final int PADDING = 19;

    private final ScreenType<T> type;
    private final int maxWidth;
    private final int maxHeight;
    private T values;
    private int visit;
    private boolean closedByServer;
    protected int left;
    protected int top;
    protected int panelWidth;
    protected int panelHeight;

    /** The panel is at most this big and shrinks with the window. The game never goes below 320 x 240. */
    protected RpgScreen(ScreenType<T> type, T values, Component title, int maxWidth, int maxHeight) {
        super(title);
        this.type = type;
        this.values = values;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    /** Adds the widgets for {@link #values()}. Runs again after a resize and whenever the values change. */
    protected abstract void build();

    /** Draws what is not a widget, over the panel and under the widgets. */
    protected abstract void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);

    protected final T values() {
        return values;
    }

    /** Tells the server the player pressed something. The screen changes only when the server answers. */
    protected final void press(String action, String argument) {
        if (ClientPlayNetworking.canSend(ScreenMessages.Press.TYPE)) {
            ClientPlayNetworking.send(new ScreenMessages.Press(type.id(), visit, action, argument));
        }
    }

    final void beginVisit(int number) {
        visit = number;
    }

    final int visit() {
        return visit;
    }

    final void show(T newValues) {
        T previous = values;
        values = newValues;
        onValuesChanged(previous, newValues);
        rebuildWidgets();
    }

    /** Called when the server sends refreshed values while the screen stays open. */
    protected void onValuesChanged(T previous, T current) {
    }

    final void closeFromServer() {
        closedByServer = true;
        minecraft.gui.setScreen(null);
    }

    @Override
    protected final void init() {
        panelWidth = Math.min(neededWidth(), width - 2 * MARGIN);
        panelHeight = Math.min(neededHeight(), height - 2 * MARGIN);
        left = (width - panelWidth) / 2;
        top = panelTop();
        build();
    }

    /** How wide the panel would like to be. As it was made, unless a screen changes layout. */
    protected int neededWidth() {
        return maxWidth;
    }

    /** How high the panel would like to be. As it was made, unless a screen needs more for its values now. */
    protected int neededHeight() {
        return maxHeight;
    }

    /** Where the panel's top edge is. In the middle of the window unless a screen wants it elsewhere. */
    protected int panelTop() {
        return (height - panelHeight) / 2;
    }

    /** Where the title plate starts. In the middle of the panel unless a screen wants it elsewhere. */
    protected int plateLeft(int plateWidth) {
        return left + (panelWidth - plateWidth) / 2;
    }

    /** Whether to draw the shared centered panel frame and title plate. Full-screen scenes override to false. */
    protected boolean drawFrame() {
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        if (!drawFrame()) return;
        RpgStyle.sprite(graphics, "panel", left, top, panelWidth, panelHeight);
        // Between the corner pieces of the frame.
        int most = panelWidth - 70;
        var name = RpgStyle.fit(font, getTitle(), most - 44);
        int plate = Math.min(most, Math.max(100, font.width(name) + 60));
        int plateX = plateLeft(plate);
        RpgStyle.sprite(graphics, "title", plateX, top - PLATE_RISE, plate, PLATE_HEIGHT);
        graphics.text(font, name, plateX + (plate - font.width(name)) / 2,
                top - PLATE_RISE + (PLATE_HEIGHT - font.lineHeight) / 2 + 1, RpgStyle.ACCENT);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // The buttons last, so that nothing drawn here can hide one.
        drawContent(graphics, mouseX, mouseY, delta);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    /** The server keeps running while a mod screen is open. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        if (closedByServer) return;
        ClientScreens.closedByPlayer(visit);
        press(ScreenMessages.CLOSED, "");
    }
}
