package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.exchange.Exchange;
import dev.itzgamesgd.rpgmod.gear.exchange.ExchangeView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The exchange window: for each two neighbouring currencies what the player has, and below each what it can be changed into. */
public final class ExchangeScreen extends RpgScreen<ExchangeView> {
    private static final int[] COUNTS = {1, 10};
    private static final int GAP = 10;
    private static final int BUTTON = 18;
    private static final int PAIR = 24 + COUNTS.length * (BUTTON + 3) + 6;

    public ExchangeScreen(ScreenType<ExchangeView> type, ExchangeView view) {
        super(type, view, Component.translatable("screen.rpgmod.exchange.title"), 270, HEADER + view.pairs().size() * PAIR - 6 + PADDING);
    }

    private int half() {
        return (panelWidth - 2 * PADDING - GAP) / 2;
    }

    @Override
    protected void build() {
        int right = left + PADDING + half() + GAP;
        for (int i = 0; i < values().pairs().size(); i++) {
            ExchangeView.Pair pair = values().pairs().get(i);
            int y = top + HEADER + i * PAIR + 24;
            for (int count : COUNTS) {
                int worth = count * pair.rate();
                button(left + PADDING, y, worth, count, Exchange.UP, pair.id() + ":" + count, pair.lower().count() >= worth);
                button(right, y, count, worth, Exchange.DOWN, pair.id() + ":" + count, pair.higher().count() >= count);
                y += BUTTON + 3;
            }
        }
    }

    private void button(int x, int y, int from, int to, String action, String argument, boolean enough) {
        addRenderableWidget(RpgButton.primary(x, y, half(), BUTTON, Component.literal("%,d → %,d".formatted(from, to)), () -> press(action, argument)).enabled(enough));
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        for (int i = 0; i < values().pairs().size(); i++) {
            ExchangeView.Pair pair = values().pairs().get(i);
            int y = top + HEADER + i * PAIR;
            good(graphics, pair.lower(), left + PADDING, y);
            good(graphics, pair.higher(), left + PADDING + half() + GAP, y);
        }
    }

    private void good(GuiGraphicsExtractor graphics, Good good, int x, int y) {
        RpgStyle.good(graphics, good, x, y + 2);
        Component count = Component.literal("%,d".formatted(good.count()));
        graphics.text(font, count, x + half() - font.width(count), y + 7, RpgStyle.ACCENT);
        graphics.text(font, RpgStyle.fit(font, good.name(), half() - font.width(count) - 24), x + 20, y + 7, RpgStyle.TEXT);
    }
}
