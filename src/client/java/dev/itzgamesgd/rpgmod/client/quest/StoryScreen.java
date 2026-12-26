package dev.itzgamesgd.rpgmod.client.quest;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.quest.StoryMenu;
import dev.itzgamesgd.rpgmod.quest.StoryView;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** For whoever tests the story: its quests on the left, the stages of one on the right to go to, and below what is saved. */
public final class StoryScreen extends RpgScreen<StoryView> {
    /** A row and the gap below it. Less in a small window: every quest is to be seen at once. */
    private static final int ROW = 18;
    private static final int QUESTS = 128;
    private static final int SAVE = 32;
    private static final int BELOW = 6;

    private String chosen;

    public StoryScreen(ScreenType<StoryView> type, StoryView view) {
        super(type, view, Component.translatable("screen.rpgmod.story.title"), 440, HEADER + rows(view) * ROW + BELOW + SAVE + PADDING);
        chosen = view.quest().isEmpty() ? view.quests().getFirst().id() : view.quest();
    }

    private static int rows(StoryView view) {
        return Math.max(view.quests().size(), view.quests().stream().mapToInt(quest -> quest.stages().size()).max().orElse(0));
    }

    private StoryView.Entry quest() {
        return values().quests().stream().filter(quest -> quest.id().equals(chosen)).findFirst().orElse(values().quests().getFirst());
    }

    private int rowHeight() {
        return Math.min(ROW, (saveY() - BELOW - top - HEADER) / rows(values()));
    }

    private int rowY(int row) {
        return top + HEADER + row * rowHeight();
    }

    private int saveWidth() {
        return (panelWidth - 2 * PADDING - 2 * (values().saves().size() - 1)) / values().saves().size();
    }

    private int saveX(int place) {
        return left + PADDING + place * (saveWidth() + 2);
    }

    private int saveY() {
        return top + panelHeight - PADDING - SAVE;
    }

    @Override
    protected void build() {
        List<StoryView.Entry> quests = values().quests();
        for (int i = 0; i < quests.size(); i++) {
            StoryView.Entry quest = quests.get(i);
            row(left + PADDING, rowY(i), QUESTS, quest.id().equals(chosen), Component.translatable(quest.name()), () -> {
                chosen = quest.id();
                rebuildWidgets();
            });
        }
        int x = left + PADDING + QUESTS + 8;
        int width = left + panelWidth - PADDING - x;
        for (int i = 0; i < quest().stages().size(); i++) {
            int stage = i;
            row(x, rowY(i), width, quest().id().equals(values().quest()) && i == values().stage(),
                    Component.translatable("screen.rpgmod.story.stage", i + 1, Component.translatable(quest().stages().get(i))), () -> press(StoryMenu.GO, quest().id() + "/" + stage));
        }
        int half = (saveWidth() - 10) / 2;
        for (int i = 0; i < values().saves().size(); i++) {
            String place = String.valueOf(i + 1);
            addRenderableWidget(RpgButton.plain(saveX(i) + 4, saveY() + SAVE - 17, half, 14, Component.translatable("screen.rpgmod.story.save"), () -> press(StoryMenu.SAVE, place)));
            addRenderableWidget(RpgButton.plain(saveX(i) + 6 + half, saveY() + SAVE - 17, half, 14, Component.translatable("screen.rpgmod.story.load"), () -> press(StoryMenu.LOAD, place)))
                    .enabled(!values().saves().get(i).getString().isEmpty());
        }
    }

    private void row(int x, int y, int width, boolean marked, Component text, Runnable onPress) {
        int height = rowHeight() - (rowHeight() < ROW ? 1 : 2);
        addRenderableWidget(marked ? RpgButton.primary(x, y, width, height, text, onPress) : RpgButton.plain(x, y, width, height, text, onPress));
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        for (int i = 0; i < values().saves().size(); i++) {
            RpgStyle.inset(graphics, saveX(i), saveY(), saveWidth(), SAVE);
            Component saved = values().saves().get(i);
            boolean free = saved.getString().isEmpty();
            Component line = Component.translatable("screen.rpgmod.story.stage", i + 1, free ? Component.translatable("screen.rpgmod.story.free") : saved);
            graphics.text(font, RpgStyle.fit(font, line, saveWidth() - 10), saveX(i) + 5, saveY() + 4, free ? RpgStyle.TEXT_QUIET : RpgStyle.ACCENT);
        }
    }
}
