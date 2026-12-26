package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.shop.ShopView;
import dev.itzgamesgd.rpgmod.gear.shop.Shops;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** The shop window: the player's money on top, and below it each thing that is sold with what one, five and ten of it cost. */
public final class ShopScreen extends RpgScreen<ShopView> {
    private static final int[] COUNTS = {1, 5, 10};
    private static final int GAP = 10;
    private static final int BUTTON = 18;
    private static final int MONEY = 24;
    private static final int ROW = COUNTS.length * (BUTTON + 3) + 6;

    public ShopScreen(ScreenType<ShopView> type, ShopView view) {
        super(type, view, Component.translatable("screen.rpgmod.shop.title"), 290, HEADER + MONEY + view.rows().size() * ROW - 6 + PADDING);
    }

    private int half() {
        return (panelWidth - 2 * PADDING - GAP) / 2;
    }

    @Override
    protected void build() {
        Good money = values().money();
        for (int i = 0; i < values().rows().size(); i++) {
            ShopView.Row row = values().rows().get(i);
            int y = top + HEADER + MONEY + i * ROW;
            for (int count : COUNTS) {
                int cost = count * row.price();
                addRenderableWidget(RpgButton.card(left + PADDING + half() + GAP, y, half(), BUTTON, Component.translatable("screen.rpgmod.shop.buy", count),
                        Component.translatable("screen.rpgmod.shop.cost", "%,d".formatted(cost), money.name()), true, () -> press(Shops.BUY, row.id() + ":" + count)).enabled(money.count() >= cost));
                y += BUTTON + 3;
            }
        }
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Good money = values().money();
        int x = left + PADDING;
        RpgStyle.good(graphics, money, x, top + HEADER + 1);
        graphics.text(font, money.name(), x + 20, top + HEADER + 6, RpgStyle.TEXT);
        Component have = Component.literal("%,d".formatted(money.count()));
        graphics.text(font, have, left + panelWidth - PADDING - font.width(have), top + HEADER + 6, RpgStyle.ACCENT);
        for (int i = 0; i < values().rows().size(); i++) {
            ShopView.Row row = values().rows().get(i);
            int y = top + HEADER + MONEY + i * ROW;
            int beside = x + RpgStyle.SLOT + 6;
            int room = half() - RpgStyle.SLOT - 6;
            RpgStyle.slot(graphics, x, y, row.good().item());
            graphics.text(font, RpgStyle.fit(font, row.good().name(), room), beside, y + 3, RpgStyle.TEXT);
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.shop.have", row.good().count()), room), beside, y + 14, RpgStyle.TEXT_QUIET);
            int line = y + RpgStyle.SLOT + 8;
            for (FormattedCharSequence text : font.split(row.about(), half())) {
                graphics.text(font, text, x, line, RpgStyle.TEXT);
                line += font.lineHeight + 2;
            }
        }
    }
}
