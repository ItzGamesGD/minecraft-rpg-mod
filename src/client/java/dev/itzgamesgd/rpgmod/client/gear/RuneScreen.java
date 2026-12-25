package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RuneWindow;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The rune window: every rune the player has on the left, and the chosen one with its skills and what can be done with it on the right. */
public final class RuneScreen extends RpgScreen<RunesView> {
    private static final int COLUMNS = 3;
    private static final int CELL = RpgStyle.SLOT + 4;
    private static final int LIST = COLUMNS * CELL - 4;
    private static final int GAP = 9;
    private static final int LINE = 11;
    private static final int SKILL_HEIGHT = 42;
    private static final int BUTTON = 18;

    /** The rune looked at. Kept while the window is open, whatever the server sends. */
    private String chosen = "";
    /** The name of what was just merged: that is looked at as soon as the server has made it, even if some of the old are left. */
    private String made = "";
    /** What was pressed once and cannot be undone: the second press does it. */
    private String asked = "";

    public RuneScreen(ScreenType<RunesView> type, RunesView view) {
        super(type, view, Component.translatable("screen.rpgmod.rune.title"), 300, HEADER + 152 + PADDING);
    }

    private Optional<RunesView.Entry> entry() {
        var runes = values().runes();
        return runes.stream().filter(r -> r.name().equals(made)).findFirst()
                .or(() -> runes.stream().filter(r -> r.id().equals(chosen)).findFirst())
                .or(() -> runes.stream().filter(RunesView.Entry::worn).findFirst())
                .or(() -> runes.stream().findFirst());
    }

    private int detailsX() {
        return left + PADDING + LIST + GAP;
    }

    private int detailsWidth() {
        return left + panelWidth - PADDING - detailsX();
    }

    private int buttonsY() {
        return top + panelHeight - PADDING - BUTTON;
    }

    @Override
    protected void build() {
        addRenderableWidget(RpgButton.plain(left + PADDING, buttonsY(), LIST, BUTTON, Component.translatable("screen.rpgmod.status.title"),
                () -> press(RuneWindow.STATUS, "")));
        RunesView.Entry rune = entry().orElse(null);
        if (rune == null) return;
        int width = (detailsWidth() - 2 * 4) / 3;
        int x = detailsX();
        addRenderableWidget(RpgButton.primary(x, buttonsY(), width, BUTTON, Component.translatable(rune.worn() ? "screen.rpgmod.rune.take_off" : "screen.rpgmod.rune.wear"),
                () -> {
                    asked = "";
                    press(RuneWindow.WEAR, rune.id());
                }).enabled(rune.why().isEmpty() || rune.worn()));
        addRenderableWidget(forGood(x + width + 4, width, RuneWindow.MERGE, rune).enabled(rune.merges() && rune.count() >= 2));
        addRenderableWidget(forGood(x + 2 * (width + 4), width, RuneWindow.DISCARD, rune).enabled(!rune.worn() || rune.count() >= 2));
    }

    private RpgButton forGood(int x, int width, String action, RunesView.Entry rune) {
        boolean second = asked.equals(action);
        Component label = Component.translatable(second ? "screen.rpgmod.rune.sure" : "screen.rpgmod.rune." + action);
        Runnable pressed = () -> {
            asked = second ? "" : action;
            // Another rune may be shown once this one is gone.
            chosen = rune.id();
            made = second && action.equals(RuneWindow.MERGE) ? rune.into().orElse("") : "";
            if (second) press(action, rune.id());
            rebuildWidgets();
        };
        return second ? RpgButton.primary(x, buttonsY(), width, BUTTON, label, pressed) : RpgButton.plain(x, buttonsY(), width, BUTTON, label, pressed);
    }

    private int cellX(int index) {
        return left + PADDING + index % COLUMNS * CELL;
    }

    private int cellY(int index) {
        return top + HEADER + index / COLUMNS * CELL;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        var runes = values().runes();
        for (int i = 0; i < runes.size(); i++) {
            if (!inside(event.x(), event.y(), cellX(i), cellY(i))) continue;
            chosen = runes.get(i).id();
            made = "";
            asked = "";
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + RpgStyle.SLOT && mouseY >= y && mouseY < y + RpgStyle.SLOT;
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        RunesView.Entry shown = entry().orElse(null);
        if (shown == null) {
            graphics.text(font, Component.translatable("screen.rpgmod.rune.empty"), left + PADDING, top + HEADER + 2, RpgStyle.TEXT);
            wrapped(graphics, Component.translatable("screen.rpgmod.rune.empty.how"), left + PADDING, top + HEADER + 2 + LINE + 3, panelWidth - 2 * PADDING, 4);
            return;
        }
        for (int i = 0; i < values().runes().size(); i++) cell(graphics, values().runes().get(i), cellX(i), cellY(i), mouseX, mouseY, shown);
        details(graphics, shown, detailsX(), top + HEADER, detailsWidth());
    }

    private void cell(GuiGraphicsExtractor graphics, RunesView.Entry rune, int x, int y, int mouseX, int mouseY, RunesView.Entry shown) {
        RpgStyle.slot(graphics, x, y, ItemStack.EMPTY);
        RpgStyle.sprite(graphics, rune.icon(), x + 4, y + 4, 16, 16);
        if (rune == shown || inside(mouseX, mouseY, x, y)) graphics.outline(x, y, RpgStyle.SLOT, RpgStyle.SLOT, rune == shown ? RpgStyle.ACCENT : RpgStyle.TEXT_QUIET);
        if (rune.worn()) graphics.text(font, "E", x + 3, y + 3, RpgStyle.ENOUGH);
        String count = rune.count() > 1 ? Integer.toString(rune.count()) : "";
        graphics.text(font, count, x + RpgStyle.SLOT - 2 - font.width(count), y + RpgStyle.SLOT - 9, RpgStyle.TEXT);
    }

    private void details(GuiGraphicsExtractor graphics, RunesView.Entry rune, int x, int y, int width) {
        Component has = Component.translatable(rune.worn() ? "screen.rpgmod.rune.worn" : "screen.rpgmod.rune.count", rune.count());
        graphics.text(font, has, x + width - font.width(has), y + 1, rune.worn() ? RpgStyle.ENOUGH : RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.translatable(rune.name()), width - font.width(has) - 6), x, y + 1, RpgStyle.ACCENT);
        y += LINE + 4;
        for (int i = 0; i < rune.skills().size(); i++) skill(graphics, rune.skills().get(i), x, y + i * SKILL_HEIGHT, width);
        // Above the buttons, whichever matters most.
        Component line = !asked.isEmpty() ? Component.translatable("screen.rpgmod.rune.for_good")
                : values().note().map(Component::translatable).orElse(null);
        int color = RpgStyle.LACKING;
        if (line == null) {
            color = RpgStyle.TEXT_QUIET;
            line = rune.why().<Component>map(Component::translatable)
                    .or(() -> rune.into().map(into -> Component.translatable(rune.merges() ? "screen.rpgmod.rune.into" : "screen.rpgmod.rune.into_later", Component.translatable(into))))
                    .orElse(Component.translatable("screen.rpgmod.rune.highest"));
        }
        graphics.text(font, RpgStyle.fit(font, line, width), x, buttonsY() - LINE - 2, color);
    }

    /** Its icon, name and values, and below in two lines what it does. */
    private void skill(GuiGraphicsExtractor graphics, RunesView.SkillNow skill, int x, int y, int width) {
        RpgStyle.sprite(graphics, skill.icon(), x, y + 1, 16, 16);
        int room = width - 20;
        graphics.text(font, RpgStyle.fit(font, Component.translatable(skill.name()), room), x + 20, y, RpgStyle.TEXT);
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.skill_values", skill.mana(), RpgStyle.number(skill.cooldown()),
                RpgStyle.number(skill.damage())), room), x + 20, y + 10, RpgStyle.TEXT_QUIET);
        wrapped(graphics, Component.translatable(skill.name() + ".about"), x, y + 20, width, 2);
    }

    private void wrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int most) {
        int line = 0;
        for (FormattedCharSequence part : font.split(text, width)) {
            if (line == most) return;
            graphics.text(font, part, x, y + line++ * 10, RpgStyle.TEXT_QUIET);
        }
    }
}
