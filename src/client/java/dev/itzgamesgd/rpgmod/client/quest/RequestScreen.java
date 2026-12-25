package dev.itzgamesgd.rpgmod.client.quest;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The guild's board: each request with what to do and what it pays, and a button to take it, give it up or report it. */
public final class RequestScreen extends RpgScreen<RequestsView> {
    private static final int ROW = 48;
    private static final int GAP = 4;
    private static final int BUTTON = 62;

    public RequestScreen(ScreenType<RequestsView> type, RequestsView view) {
        super(type, view, Component.translatable("screen.rpgmod.requests.title"), 400, HEADER + Requests.OFFERS * (ROW + GAP) + 12 + PADDING);
    }

    private int rowY(int row) {
        return top + HEADER + row * (ROW + GAP);
    }

    @Override
    protected void build() {
        for (int i = 0; i < values().offers().size(); i++) {
            RequestsView.Entry entry = values().offers().get(i);
            int x = left + panelWidth - PADDING - BUTTON;
            int y = rowY(i) + (ROW - 20) / 2;
            if (entry.ready()) addRenderableWidget(RpgButton.primary(x, y, BUTTON, 20, Component.translatable("screen.rpgmod.requests.report"), () -> press(Requests.REPORT, "")));
            else if (entry.taken()) addRenderableWidget(RpgButton.plain(x, y, BUTTON, 20, Component.translatable("screen.rpgmod.requests.give_up"), () -> press(Requests.GIVE_UP, "")));
            else addRenderableWidget(RpgButton.primary(x, y, BUTTON, 20, Component.translatable("screen.rpgmod.requests.take"), () -> press(Requests.TAKE, entry.id()))).enabled(!values().busy());
        }
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int width = panelWidth - 2 * PADDING;
        // The buttons stand beside the rows: what is drawn here lies over them.
        int row = width - BUTTON - 6;
        int room = row - 14;
        for (int i = 0; i < values().offers().size(); i++) {
            RequestsView.Entry entry = values().offers().get(i);
            int x = left + PADDING;
            int y = rowY(i);
            RpgStyle.inset(graphics, x, y, row, ROW);
            if (entry.taken()) graphics.outline(x, y, row, ROW, RpgStyle.ACCENT);
            graphics.text(font, RpgStyle.fit(font, Component.translatable(entry.name()), room), x + 7, y + 6, RpgStyle.ACCENT);
            graphics.text(font, RpgStyle.fit(font, entry.goal(), room), x + 7, y + 19, entry.ready() ? RpgStyle.ENOUGH : RpgStyle.TEXT);
            MutableComponent pays = Component.empty();
            for (Component reward : entry.rewards()) {
                if (!pays.getSiblings().isEmpty()) pays.append("   ");
                pays.append(reward);
            }
            graphics.text(font, RpgStyle.fit(font, pays, room), x + 7, y + 32, RpgStyle.TEXT_QUIET);
        }
        Component line = Component.translatable("screen.rpgmod.requests.one", values().done());
        graphics.text(font, RpgStyle.fit(font, line, width), left + PADDING, top + panelHeight - PADDING - 9, RpgStyle.TEXT_QUIET);
    }
}
