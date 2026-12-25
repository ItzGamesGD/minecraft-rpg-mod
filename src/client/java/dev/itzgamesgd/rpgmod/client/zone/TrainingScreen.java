package dev.itzgamesgd.rpgmod.client.zone;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.zone.training.TrainingView;
import dev.itzgamesgd.rpgmod.zone.training.Trainings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What the knight has one practise: for each exercise what to do, the record, the next reward, and a way to begin. */
public final class TrainingScreen extends RpgScreen<TrainingView> {
    private static final int CARD = 72;
    private static final int GAP = 6;
    private static final int BUTTON = 64;

    public TrainingScreen(ScreenType<TrainingView> type, TrainingView view) {
        super(type, view, Component.translatable("screen.rpgmod.training"), 340, HEADER + view.entries().size() * (CARD + GAP) - GAP + PADDING);
    }

    private int card(int number) {
        return top + HEADER + number * (CARD + GAP);
    }

    @Override
    protected void build() {
        for (int i = 0; i < values().entries().size(); i++) {
            TrainingView.Entry entry = values().entries().get(i);
            addRenderableWidget(RpgButton.primary(left + panelWidth - PADDING - 7 - BUTTON, card(i) + CARD - 27, BUTTON, 20, Component.translatable("screen.rpgmod.training.start"),
                    () -> press(Trainings.START, entry.id()))).enabled(entry.closed().isEmpty());
        }
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int width = panelWidth - 2 * PADDING;
        for (int i = 0; i < values().entries().size(); i++) {
            TrainingView.Entry entry = values().entries().get(i);
            int y = card(i);
            RpgStyle.inset(graphics, left + PADDING, y, width, CARD);
            int x = left + PADDING + 7;
            graphics.text(font, entry.name(), x, y + 7, RpgStyle.ACCENT);
            graphics.text(font, entry.best(), x + width - 14 - font.width(entry.best()), y + 7, RpgStyle.TEXT_QUIET);
            line(graphics, entry.about(), x, y + 22, width - 14, RpgStyle.TEXT);
            int beside = width - 14 - BUTTON - 6;
            if (entry.closed().isPresent()) {
                line(graphics, entry.closed().get(), x, y + 49, beside, RpgStyle.LACKING);
                continue;
            }
            line(graphics, entry.mark().orElse(Component.translatable("screen.rpgmod.training.all_paid")), x, y + 42, beside, RpgStyle.TEXT_QUIET);
            MutableComponent rewards = Component.empty();
            for (Component reward : entry.rewards()) {
                if (!rewards.getSiblings().isEmpty()) rewards.append("   ");
                rewards.append(reward);
            }
            line(graphics, rewards, x, y + 55, beside, RpgStyle.TEXT);
        }
    }

    private void line(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        graphics.text(font, RpgStyle.fit(font, text, width), x, y, color);
    }
}
