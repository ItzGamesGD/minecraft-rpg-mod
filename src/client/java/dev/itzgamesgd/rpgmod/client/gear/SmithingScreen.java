package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The smithing window: the weapon now and after, the ten steps, what the next one costs, and one button. */
public final class SmithingScreen extends RpgScreen<SmithingView> {
    private static final int WIDTH = 250;
    private static final int WEAPON_HEIGHT = 68;
    private static final int COST_HEIGHT = 28;
    private static final int BUTTON_HEIGHT = 24;
    private static final int GAP = 6;
    private static final int PIP = 11;

    public SmithingScreen(ScreenType<SmithingView> type, SmithingView view) {
        super(type, view, Component.translatable("screen.rpgmod.smithing.title"), WIDTH,
                HEADER + WEAPON_HEIGHT + costRows(view) * COST_HEIGHT + BUTTON_HEIGHT + 2 * GAP + 11 + PADDING);
    }

    /** Money and the materials, two in a row. At the highest level the row stays, so the window keeps its size. */
    private static int costRows(SmithingView view) {
        return (view.costs().size() + 2) / 2;
    }

    @Override
    protected void build() {
        SmithingView view = values();
        Component label = view.atMaximum() ? Component.translatable("screen.rpgmod.smithing.maximum", view.state().level())
                : Component.translatable(view.state().cracked() ? "screen.rpgmod.smithing.mend" : "screen.rpgmod.smithing.smith",
                        view.state().level() + 1);
        addRenderableWidget(RpgButton.primary(left + PADDING, top + panelHeight - PADDING - BUTTON_HEIGHT,
                panelWidth - 2 * PADDING, BUTTON_HEIGHT, label,
                () -> press(SmithingWindow.SMITH, Integer.toString(view.state().level() + 1))).enabled(view.ready()));
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        SmithingView view = values();
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        RpgStyle.inset(graphics, x, y, width, WEAPON_HEIGHT);
        int middle = x + width / 2;
        if (view.atMaximum()) {
            weapon(graphics, middle - RpgStyle.SLOT / 2, y + 6, view.weapon(), mouseX, mouseY);
            centered(graphics, attack(view.attack()), middle, y + 36, RpgStyle.ACCENT);
        } else {
            weapon(graphics, middle - 62, y + 6, view.weapon(), mouseX, mouseY);
            RpgStyle.sprite(graphics, "arrow", middle - 11, y + 11, 22, 15);
            RpgStyle.slot(graphics, middle + 38, y + 6, view.weapon());
            Component now = view.state().cracked() ? Component.translatable("screen.rpgmod.smithing.cracked") : level(view.state().level());
            centered(graphics, now, middle - 84, y + 14, view.state().cracked() ? RpgStyle.LACKING : RpgStyle.TEXT);
            centered(graphics, level(view.state().level() + 1), middle + 80, y + 14, RpgStyle.ACCENT);
            centered(graphics, Component.translatable("screen.rpgmod.smithing.attack_change", number(view.attack()), number(view.nextAttack())),
                    middle, y + 36, RpgStyle.TEXT);
        }
        steps(graphics, view, middle, y + 50, width - 16);
        int row = y + WEAPON_HEIGHT + GAP;
        if (!view.atMaximum()) {
            int cell = (width - GAP) / 2;
            for (int i = 0; i < view.costs().size(); i++) {
                SmithingView.Cost cost = view.costs().get(i);
                int cx = x + i % 2 * (cell + GAP);
                int cy = row + i / 2 * COST_HEIGHT;
                RpgStyle.slot(graphics, cx, cy, cost.icon());
                amount(graphics, cx, cy, cell, cost.icon().getHoverName(), cost.have(), cost.need());
            }
            int last = view.costs().size();
            int cx = x + last % 2 * (cell + GAP);
            int cy = row + last / 2 * COST_HEIGHT;
            RpgStyle.slot(graphics, cx, cy, ItemStack.EMPTY);
            RpgStyle.sprite(graphics, "coin", cx + 4, cy + 4, 16, 16);
            amount(graphics, cx, cy, cell, Component.translatable("screen.rpgmod.smithing.money"), view.money(), view.price());
        }
        Component note = note(view);
        centered(graphics, note, middle, row + costRows(view) * COST_HEIGHT + 1, view.ready() || view.atMaximum() ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
    }

    private static Component note(SmithingView view) {
        if (view.ready()) {
            return Component.translatable(view.state().cracked() ? "screen.rpgmod.smithing.mends" : "screen.rpgmod.smithing.never_fails");
        }
        return Component.translatable("message.rpgmod.smith." + view.outcome());
    }

    private void weapon(GuiGraphicsExtractor graphics, int x, int y, ItemStack weapon, int mouseX, int mouseY) {
        RpgStyle.slot(graphics, x, y, weapon);
        if (mouseX >= x && mouseX < x + RpgStyle.SLOT && mouseY >= y && mouseY < y + RpgStyle.SLOT) {
            graphics.setTooltipForNextFrame(font, weapon, mouseX, mouseY);
        }
    }

    /** One stone for each step of the track; closer together if a class has many. */
    private static void steps(GuiGraphicsExtractor graphics, SmithingView view, int middle, int y, int width) {
        int apart = Math.min(PIP + 3, (width - PIP) / Math.max(1, view.maxLevel() - 1));
        int x = middle - (apart * (view.maxLevel() - 1) + PIP) / 2;
        for (int i = 0; i < view.maxLevel(); i++) {
            RpgStyle.sprite(graphics, i < view.state().level() ? "pip_full" : "pip", x + i * apart, y, PIP, PIP);
        }
    }

    private void amount(GuiGraphicsExtractor graphics, int x, int y, int width, Component name, int have, int need) {
        int room = width - RpgStyle.SLOT - 4;
        graphics.text(font, RpgStyle.fit(font, name, room), x + RpgStyle.SLOT + 4, y + 3, RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.literal(have + " / " + need), room), x + RpgStyle.SLOT + 4, y + 13,
                have >= need ? RpgStyle.ENOUGH : RpgStyle.LACKING);
    }

    private void centered(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        var fitted = RpgStyle.fit(font, text, panelWidth - 2 * PADDING);
        graphics.text(font, fitted, x - font.width(fitted) / 2, y, color);
    }

    private static Component level(int level) {
        return Component.literal("+" + level);
    }

    private static Component attack(double value) {
        return Component.translatable("screen.rpgmod.smithing.attack", number(value));
    }

    /** 9.5 as it is, 7.0 as 7. */
    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }
}
