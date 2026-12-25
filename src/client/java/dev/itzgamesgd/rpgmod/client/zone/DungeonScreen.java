package dev.itzgamesgd.rpgmod.client.zone;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonView;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** At a dungeon's gate: what it is, what clearing it gives, who waits inside, and the way in. */
public final class DungeonScreen extends RpgScreen<DungeonView> {
    private static final int BUTTON = 20;

    public DungeonScreen(ScreenType<DungeonView> type, DungeonView view) {
        super(type, view, Component.translatable(view.name()), 330, HEADER + 128 + BUTTON + PADDING);
    }

    @Override
    protected void build() {
        int y = top + panelHeight - PADDING - BUTTON;
        int x = left + PADDING;
        int width = panelWidth - 2 * PADDING;
        boolean may = values().closed().isEmpty();
        if (values().waiting().isEmpty()) {
            addRenderableWidget(RpgButton.primary(x + width / 4, y, width / 2, BUTTON, Component.translatable("screen.rpgmod.dungeon.enter"), () -> press(Dungeons.ENTER, ""))).enabled(may);
            return;
        }
        int half = (width - 6) / 2;
        addRenderableWidget(RpgButton.primary(x, y, half, BUTTON, Component.translatable("screen.rpgmod.dungeon.join"), () -> press(Dungeons.JOIN, ""))).enabled(may);
        addRenderableWidget(RpgButton.plain(x + half + 6, y, half, BUTTON, Component.translatable("screen.rpgmod.dungeon.alone"), () -> press(Dungeons.ENTER, ""))).enabled(may);
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        line(graphics, Component.translatable("screen.rpgmod.dungeon.about", values().level(), values().fights()), x, y, width, RpgStyle.TEXT);
        Component times = Component.translatable("screen.rpgmod.dungeon.cleared", values().cleared());
        graphics.text(font, times, x + width - font.width(times), y, RpgStyle.TEXT_QUIET);
        rewards(graphics, "screen.rpgmod.dungeon.rewards", values().rewards(), x, y + 16, width, RpgStyle.TEXT);
        boolean had = values().cleared() > 0;
        rewards(graphics, had ? "screen.rpgmod.dungeon.first_done" : "screen.rpgmod.dungeon.first", values().first(), x, y + 56, width, had ? RpgStyle.TEXT_QUIET : RpgStyle.TEXT);
        Component last = values().waiting().isEmpty() ? Component.translatable("screen.rpgmod.dungeon.fall")
                : Component.translatable("screen.rpgmod.dungeon.waiting", String.join(", ", values().waiting()));
        line(graphics, last, x, y + 98, width, RpgStyle.TEXT_QUIET);
        values().closed().ifPresent(why -> line(graphics, why, x, y + 111, width, RpgStyle.LACKING));
    }

    private void rewards(GuiGraphicsExtractor graphics, String title, List<Component> rewards, int x, int y, int width, int color) {
        RpgStyle.inset(graphics, x, y, width, 36);
        graphics.text(font, Component.translatable(title), x + 7, y + 6, RpgStyle.ACCENT);
        MutableComponent all = Component.empty();
        for (Component reward : rewards) {
            if (!all.getSiblings().isEmpty()) all.append("   ");
            all.append(reward);
        }
        line(graphics, all, x + 7, y + 20, width - 14, color);
    }

    private void line(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        graphics.text(font, RpgStyle.fit(font, text, width), x, y, color);
    }
}
