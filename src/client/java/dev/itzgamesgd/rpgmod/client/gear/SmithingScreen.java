package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The smithing window: the weapon now and after, the ten steps, what the next one costs, and one button. */
public final class SmithingScreen extends RpgScreen<SmithingView> {
    private static final int WIDTH = 250;
    private static final int WEAPON_HEIGHT = 68;
    /** What a new technique adds to that. */
    private static final int OPENS_HEIGHT = 12;
    private static final int COST_HEIGHT = 28;
    private static final int BUTTON_HEIGHT = 24;
    private static final int GAP = 6;
    private static final int PIP = 11;

    /** The most it has had to show since it was opened. */
    private int rows = 1;
    private boolean opens;

    public SmithingScreen(ScreenType<SmithingView> type, SmithingView view) {
        super(type, view, Component.translatable("screen.rpgmod.smithing.title"), WIDTH, heightWith(costRows(view), view.opens().isPresent()));
    }

    private static int heightWith(int rows, boolean opens) {
        return HEADER + WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0) + rows * COST_HEIGHT + BUTTON_HEIGHT + 2 * GAP + 11 + PADDING;
    }

    /** A later step may cost more kinds of things or open a technique. It grows for that but does not shrink again under the mouse. */
    @Override
    protected int neededHeight() {
        rows = Math.max(rows, costRows(values()));
        opens |= values().opens().isPresent();
        return heightWith(rows, opens);
    }

    /** Two in a row. When nothing comes next the row stays, so the window keeps its size. */
    private static int costRows(SmithingView view) {
        return Math.max(1, (view.costs().size() + 1) / 2);
    }

    @Override
    protected void build() {
        SmithingView view = values();
        WeaponState state = view.state();
        boolean breaks = view.next().isPresent();
        Component label = view.finished() ? Component.translatable("screen.rpgmod.smithing.maximum", state.level())
                : breaks ? Component.translatable("screen.rpgmod.smithing.break_through")
                : Component.translatable(state.cracked() ? "screen.rpgmod.smithing.mend" : "screen.rpgmod.smithing.smith", state.level() + 1);
        addRenderableWidget(RpgButton.primary(left + PADDING, top + panelHeight - PADDING - BUTTON_HEIGHT,
                panelWidth - 2 * PADDING, BUTTON_HEIGHT, label,
                () -> press(breaks ? SmithingWindow.BREAK_THROUGH : SmithingWindow.SMITH, Integer.toString(breaks ? state.tier() + 1 : state.level() + 1)))
                .enabled(view.ready()));
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        SmithingView view = values();
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        int weaponHeight = WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0);
        RpgStyle.inset(graphics, x, y, width, weaponHeight);
        int middle = x + width / 2;
        if (view.finished()) {
            weapon(graphics, middle - RpgStyle.SLOT / 2, y + 6, view.weapon(), mouseX, mouseY);
            centered(graphics, attack(view.attack()), middle, y + 36, RpgStyle.ACCENT);
        } else {
            weapon(graphics, middle - 62, y + 6, view.weapon(), mouseX, mouseY);
            RpgStyle.sprite(graphics, "arrow", middle - 11, y + 11, 22, 15);
            weapon(graphics, middle + 38, y + 6, view.next().orElse(view.weapon()), mouseX, mouseY);
            Component now = view.state().cracked() ? Component.translatable("screen.rpgmod.smithing.cracked") : level(view.state().level());
            centered(graphics, now, middle - 84, y + 14, view.state().cracked() ? RpgStyle.LACKING : RpgStyle.TEXT);
            centered(graphics, level(view.next().isPresent() ? 0 : view.state().level() + 1), middle + 80, y + 14, RpgStyle.ACCENT);
            centered(graphics, Component.translatable("screen.rpgmod.smithing.attack_change", RpgStyle.number(view.attack()), RpgStyle.number(view.nextAttack())),
                    middle, y + 36, RpgStyle.TEXT);
        }
        if (view.next().isPresent()) centered(graphics, view.next().get().getHoverName(), middle, y + 50, RpgStyle.ACCENT);
        else steps(graphics, view, middle, y + weaponHeight - 18, width - 16);
        view.opens().ifPresent(name -> centered(graphics, Component.translatable("screen.rpgmod.smithing.opens", name), middle, y + 48, RpgStyle.ENOUGH));
        int row = y + weaponHeight + GAP;
        int cell = (width - GAP) / 2;
        for (int i = 0; i < view.costs().size(); i++) {
            SmithingView.Cost cost = view.costs().get(i);
            int cx = x + i % 2 * (cell + GAP);
            int cy = row + i / 2 * COST_HEIGHT;
            RpgStyle.slot(graphics, cx, cy, ItemStack.EMPTY);
            RpgStyle.good(graphics, cost.good(), cx + 4, cy + 4);
            amount(graphics, cx, cy, cell, cost);
        }
        centered(graphics, view.note(), middle, row + costRows(view) * COST_HEIGHT + 1, view.ready() || view.finished() ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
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

    private void amount(GuiGraphicsExtractor graphics, int x, int y, int width, SmithingView.Cost cost) {
        int room = width - RpgStyle.SLOT - 4;
        graphics.text(font, RpgStyle.fit(font, cost.good().name(), room), x + RpgStyle.SLOT + 4, y + 3, RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.literal("%,d / %,d".formatted(cost.good().count(), cost.need())), room), x + RpgStyle.SLOT + 4, y + 13,
                cost.paid() ? RpgStyle.ENOUGH : RpgStyle.LACKING);
    }

    private void centered(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        var fitted = RpgStyle.fit(font, text, panelWidth - 2 * PADDING);
        graphics.text(font, fitted, x - font.width(fitted) / 2, y, color);
    }

    private static Component level(int level) {
        return Component.literal("+" + level);
    }

    private static Component attack(double value) {
        return Component.translatable("screen.rpgmod.smithing.attack", RpgStyle.number(value));
    }
}
