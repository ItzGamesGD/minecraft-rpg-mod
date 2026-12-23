package dev.itzgamesgd.rpgmod.client.combat;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.ClassView;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Class selection: the classes on the left, the chosen one as a figure in the middle, its weapon and stats on the right.
 * Looking around happens here; only the confirmed pick goes to the server. The figure is the player's own skin in the
 * class's gear until there are class models.
 */
public final class ClassScreen extends RpgScreen<ClassView> {
    private static final int GAP = 6;
    private static final int CARD_HEIGHT = 22;
    private static final int BUTTON_HEIGHT = 24;
    private static final int LINE = 10;

    private int selected;
    private boolean confirming;
    private RemotePlayer figure;

    public ClassScreen(ScreenType<ClassView> type, ClassView view) {
        super(type, view, Component.translatable("screen.rpgmod.class.title"), 372, 212);
    }

    /** There is no playing without a class. */
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private ClassView.Entry entry() {
        return values().classes().get(selected);
    }

    private int cardsWidth() {
        return (panelWidth - 2 * PADDING) * 30 / 100;
    }

    private int figureWidth() {
        return (panelWidth - 2 * PADDING) * 28 / 100;
    }

    private int infoLeft() {
        return left + PADDING + cardsWidth() + figureWidth() + 2 * GAP;
    }

    private int infoWidth() {
        return left + panelWidth - PADDING - infoLeft();
    }

    private int bottom() {
        return top + panelHeight - PADDING;
    }

    @Override
    protected void build() {
        int y = top + HEADER;
        for (int i = 0; i < values().classes().size(); i++) {
            ClassView.Entry entry = values().classes().get(i);
            int index = i;
            Component note = entry.open() ? CommonComponents.EMPTY : Component.translatable("screen.rpgmod.class.soon");
            addRenderableWidget(RpgButton.card(left + PADDING, y + i * (CARD_HEIGHT + 3), cardsWidth(), CARD_HEIGHT, entry.title(), note,
                    i == selected, () -> look(index)));
        }
        int buttonY = bottom() - BUTTON_HEIGHT;
        if (confirming) {
            int half = (infoWidth() - GAP) / 2;
            addRenderableWidget(RpgButton.primary(infoLeft(), buttonY, half, BUTTON_HEIGHT, Component.translatable("screen.rpgmod.class.yes"),
                    () -> press(ClassSelection.CHOOSE, entry().id())));
            addRenderableWidget(RpgButton.plain(infoLeft() + half + GAP, buttonY, half, BUTTON_HEIGHT,
                    Component.translatable("screen.rpgmod.class.no"), () -> confirm(false)));
        } else {
            Component label = entry().open() ? Component.translatable("screen.rpgmod.class.start", entry().title())
                    : Component.translatable("screen.rpgmod.class.closed");
            addRenderableWidget(RpgButton.primary(infoLeft(), buttonY, infoWidth(), BUTTON_HEIGHT, label, () -> confirm(true))
                    .enabled(entry().open()));
        }
        dress();
    }

    private void look(int index) {
        selected = index;
        confirm(false);
    }

    private void confirm(boolean now) {
        confirming = now;
        rebuildWidgets();
    }

    /** Puts the class's gear on the figure. */
    private void dress() {
        if (minecraft.level == null || minecraft.player == null) return;
        figure = new RemotePlayer(minecraft.level, minecraft.player.getGameProfile());
        // Never in the world, so the server gives it no id; drawing asks for one.
        figure.setId(-1);
        figure.setItemSlot(EquipmentSlot.MAINHAND, entry().weapon().copy());
        for (ItemStack piece : entry().outfit()) figure.setItemSlot(figure.getEquipmentSlotForItem(piece), piece.copy());
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        ClassView.Entry entry = entry();
        int y = top + HEADER;
        int figureLeft = left + PADDING + cardsWidth() + GAP;
        int height = bottom() - y;
        RpgStyle.inset(graphics, figureLeft, y, figureWidth(), height);
        if (figure != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, figureLeft + 3, y + 3, figureLeft + figureWidth() - 3, y + height - 3,
                    Math.min(figureWidth() * 5 / 8, height * 2 / 5), 0.0625F, mouseX, mouseY, figure);
        }

        int x = infoLeft();
        int width = infoWidth();
        graphics.text(font, RpgStyle.fit(font, entry.title(), width), x, y + 1, RpgStyle.ACCENT);
        int line = y + 14;
        for (FormattedCharSequence part : font.split(entry.about(), width)) {
            graphics.text(font, part, x, line, RpgStyle.TEXT);
            line += LINE;
        }
        // From the bottom up, so that a long description never pushes the stats out of the window.
        int stats = bottom() - BUTTON_HEIGHT - GAP - ClassDefinition.STATS.size() * 12 - (confirming ? 12 : 0);
        RpgStyle.slot(graphics, x, stats - 30, entry.weapon());
        graphics.text(font, RpgStyle.fit(font, entry.weaponName(), width - RpgStyle.SLOT - 5), x + RpgStyle.SLOT + 5, stats - 28, RpgStyle.TEXT);
        Component body = Component.translatable("screen.rpgmod.class.health", entry.health()).append("  ")
                .append(Component.translatable("screen.rpgmod.class.mana", entry.mana()));
        graphics.text(font, RpgStyle.fit(font, body, width - RpgStyle.SLOT - 5), x + RpgStyle.SLOT + 5, stats - 17, RpgStyle.TEXT_QUIET);
        for (int i = 0; i < entry.stats().size(); i++) {
            int row = stats + i * 12;
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.class.stat." + ClassDefinition.STATS.get(i)), width - 62),
                    x, row + 2, RpgStyle.TEXT_QUIET);
            for (int pip = 0; pip < 5; pip++) {
                RpgStyle.sprite(graphics, pip < entry.stats().get(i) ? "pip_full" : "pip", x + width - 60 + pip * 12, row, 11, 11);
            }
        }
        if (confirming) {
            var sure = RpgStyle.fit(font, Component.translatable("screen.rpgmod.class.sure"), width);
            graphics.text(font, sure, x + (width - font.width(sure)) / 2, bottom() - BUTTON_HEIGHT - 12, RpgStyle.LACKING);
        }
    }
}
