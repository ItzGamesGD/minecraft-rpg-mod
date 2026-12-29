package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.enchant.EnchantView;
import dev.itzgamesgd.rpgmod.gear.enchant.EnchantWindow;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The weapon enchanting window (decision 0089): player gold on top and one card per enchant below. */
public final class EnchantScreen extends RpgScreen<EnchantView> {
    private static final int WIDTH = 300;
    private static final int MONEY = 24;
    private static final int CARD_HEIGHT = 42;
    private static final int CARD_GAP = 6;
    private static final int NOTE_HEIGHT = 14;
    private static final int BUTTON_WIDTH = 108;
    private static final int BUTTON_HEIGHT = 18;
    /** Sky-blue clear mana accent for the active enchant. */
    private static final int CLEAR_MANA = 0xFF7CD6FF;

    public EnchantScreen(ScreenType<EnchantView> type, EnchantView view) {
        super(type, view, Component.translatable("screen.rpgmod.enchant.title"), WIDTH, heightFor(view));
    }

    private static int heightFor(EnchantView view) {
        int count = view.cards().size();
        int cards = count * CARD_HEIGHT + Math.max(0, count - 1) * CARD_GAP;
        int note = view.note().isPresent() ? NOTE_HEIGHT : 0;
        return HEADER + MONEY + cards + note + PADDING;
    }

    @Override
    protected int neededHeight() {
        return heightFor(values());
    }

    private int cardY(int index) {
        return top + HEADER + MONEY + index * (CARD_HEIGHT + CARD_GAP);
    }

    @Override
    protected void build() {
        int buttonX = left + panelWidth - PADDING - 6 - BUTTON_WIDTH;
        for (int i = 0; i < values().cards().size(); i++) {
            EnchantView.Card card = values().cards().get(i);
            int buttonY = cardY(i) + 5;
            if (card.active()) {
                addRenderableWidget(RpgButton.plain(buttonX, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT,
                        Component.translatable("screen.rpgmod.enchant.active"), () -> { }).enabled(false));
            } else {
                Component label = card.cost() == 0
                        ? Component.translatable("screen.rpgmod.enchant.apply_free")
                        : Component.translatable("screen.rpgmod.enchant.change_cost", "%,d".formatted(card.cost()));
                addRenderableWidget(RpgButton.primary(buttonX, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT, label,
                        () -> press(EnchantWindow.APPLY, card.id())).enabled(card.canApply()));
            }
        }
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Good money = values().money();
        int x = left + PADDING;
        int inner = panelWidth - 2 * PADDING;
        RpgStyle.good(graphics, money, x, top + HEADER + 1);
        graphics.text(font, money.name(), x + 20, top + HEADER + 6, RpgStyle.TEXT);
        Component have = Component.literal("%,d".formatted(money.count()));
        graphics.text(font, have, left + panelWidth - PADDING - font.width(have), top + HEADER + 6, RpgStyle.ACCENT);

        int nameRoom = inner - BUTTON_WIDTH - 20;
        for (int i = 0; i < values().cards().size(); i++) {
            EnchantView.Card card = values().cards().get(i);
            int y = cardY(i);
            RpgStyle.inset(graphics, x, y, inner, CARD_HEIGHT);
            graphics.text(font, RpgStyle.fit(font, Component.translatable(card.name()), nameRoom),
                    x + 7, y + 9, card.active() ? CLEAR_MANA : RpgStyle.TEXT);
            graphics.text(font, RpgStyle.fit(font, Component.translatable(card.about()), inner - 14),
                    x + 7, y + 27, card.active() ? RpgStyle.TEXT : RpgStyle.TEXT_QUIET);
        }

        values().note().ifPresent(note -> {
            int y = cardY(values().cards().size()) + 1;
            graphics.text(font, RpgStyle.fit(font, Component.translatable(note), inner), x, y, RpgStyle.LACKING);
        });
    }
}
