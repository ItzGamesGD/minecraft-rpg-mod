package dev.itzgamesgd.rpgmod.client.npc;

import dev.itzgamesgd.rpgmod.client.ui.Portrait;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.npc.DialogueView;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;

/**
 * A conversation: a window along the bottom with whoever talks and what they say, and the answers above its right end.
 * The world stays in sight, and so does whoever talks. The words appear one after another; a click shows the rest at once.
 */
public final class DialogueScreen extends RpgScreen<DialogueView> {
    private static final int HEIGHT = 92;
    private static final int PORTRAIT = 52;
    private static final int ANSWER_WIDTH = 168;
    private static final int ANSWER_HEIGHT = 20;
    private static final int LINE = 12;
    private static final int MILLIS_PER_LETTER = 28;
    /** So long a click still belongs to the page before, and is no answer to a question that has just come up below the cursor. */
    private static final int MILLIS_TO_SEE = 500;

    private List<String> lines = List.of();
    private final Gaze gaze = new Gaze();
    private int looksAt = DialogueView.UNSEEN;
    private Component shown;
    private long since;
    private long turned;

    public DialogueScreen(ScreenType<DialogueView> type, DialogueView view) {
        super(type, view, view.name(), 380, HEIGHT);
    }

    /** Whoever talks now: several people may take turns in one conversation. */
    @Override
    public Component getTitle() {
        return values().name();
    }

    /** What is said now, for tests. */
    public Component words() {
        return values().text();
    }

    @Override
    protected int panelTop() {
        return height - panelHeight - 10;
    }

    @Override
    protected int plateLeft(int plateWidth) {
        return left + 34;
    }

    /** Talking does not blur the world away. */
    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor graphics) {
    }

    @Override
    protected void extractMenuBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, height / 2, width, height, 0x00000000, 0xA0000000);
    }

    private int textLeft() {
        return left + PADDING + PORTRAIT + 10;
    }

    @Override
    protected void build() {
        lines = font.getSplitter().splitLines(values().text(), left + panelWidth - PADDING - textLeft(), Style.EMPTY).stream()
                .map(FormattedText::getString).toList();
        // Not again after a resize.
        if (!values().text().equals(shown)) {
            since = Util.getMillis();
            if (shown != null) turned = since;
            shown = values().text();
        }
        if (values().speaker() != looksAt) {
            looksAt = values().speaker();
            if (minecraft.level.getEntity(looksAt) instanceof LivingEntity speaker) gaze.toward(minecraft.player, speaker);
        }
        List<Component> answers = values().answers();
        int x = left + panelWidth - ANSWER_WIDTH - 6;
        // Closer together when there are more than fit above the window.
        int row = Math.min(ANSWER_HEIGHT + 3, (top - 10) / (answers.size() + 1));
        int high = Math.min(ANSWER_HEIGHT, row - 2);
        int y = top - 6 - (answers.size() + 1) * row;
        for (int i = 0; i < answers.size(); i++) {
            String number = Integer.toString(i);
            addRenderableWidget(RpgButton.card(x, y + i * row, ANSWER_WIDTH, high, answers.get(i), Component.empty(), true, () -> answer(number)));
        }
        addRenderableWidget(RpgButton.card(x, y + answers.size() * row, ANSWER_WIDTH, high, Component.translatable("screen.rpgmod.dialogue.leave"), Component.empty(), false,
                this::onClose));
    }

    private void answer(String number) {
        if (values().answers().size() < 2 || Util.getMillis() - turned >= MILLIS_TO_SEE) press(Npcs.ASK, number);
    }

    private int letters() {
        return (int) ((Util.getMillis() - since) / MILLIS_PER_LETTER);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        boolean read = letters() >= values().text().getString().length();
        since = 0;
        // Someone with nothing to ask has said their one line.
        if (read && values().answers().isEmpty()) onClose();
        return true;
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        gaze.draw(minecraft.player);
        int x = left + PADDING - 2;
        int y = top + HEADER - 3;
        RpgStyle.inset(graphics, x, y, PORTRAIT, PORTRAIT);
        if (minecraft.level != null && minecraft.level.getEntity(values().speaker()) instanceof LivingEntity speaker) {
            Portrait.draw(graphics, x + 3, y + 3, PORTRAIT - 6, PORTRAIT - 6, 46, speaker);
        }
        int left = letters();
        for (int i = 0; i < lines.size() && left > 0; i++) {
            String line = lines.get(i);
            graphics.text(font, line.substring(0, Math.min(left, line.length())), textLeft(), y + 3 + i * LINE, RpgStyle.TEXT);
            left -= line.length();
        }
    }
}
