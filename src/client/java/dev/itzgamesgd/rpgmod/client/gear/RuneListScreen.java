package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** What both rune windows have in common: the runes of the player on the left, and the chosen one with its skills on the right. */
abstract class RuneListScreen extends RpgScreen<RunesView> {
    private static final int COLUMNS = 3;
    private static final int CELL = RpgStyle.SLOT + 4;
    protected static final int LIST = COLUMNS * CELL - 4;
    private static final int GAP = 9;
    protected static final int LINE = 11;
    private static final int SKILL_HEIGHT = 34;
    protected static final int BUTTON = 18;

    /** The rune looked at. Kept while the window is open, whatever the server sends. */
    protected String chosen = "";

    protected RuneListScreen(ScreenType<RunesView> type, RunesView view, Component title, int body) {
        super(type, view, title, 360, HEADER + body + PADDING);
    }

    /** Where the runes start. */
    protected int listTop() {
        return top + HEADER;
    }

    /** What is said above the buttons, and in which color. Null for nothing. */
    protected abstract Line line(RunesView.Entry rune);

    protected record Line(Component text, int color) {
    }

    /** The middle of a rune's place in the window. For tests, which click there. */
    public int[] middleOf(String id) {
        for (int i = 0; i < values().runes().size(); i++) {
            if (values().runes().get(i).id().equals(id)) return new int[] {cellX(i) + RpgStyle.SLOT / 2, cellY(i) + RpgStyle.SLOT / 2};
        }
        throw new IllegalArgumentException("no " + id + " in the window");
    }

    /** Another rune was clicked. */
    protected void chose() {
    }

    protected Optional<RunesView.Entry> entry() {
        var runes = values().runes();
        return runes.stream().filter(r -> r.id().equals(chosen)).findFirst()
                .or(() -> runes.stream().filter(RunesView.Entry::worn).findFirst())
                .or(() -> runes.stream().findFirst());
    }

    protected final int detailsX() {
        return left + PADDING + LIST + GAP;
    }

    protected final int detailsWidth() {
        return left + panelWidth - PADDING - detailsX();
    }

    protected final int buttonsY() {
        return top + panelHeight - PADDING - BUTTON;
    }

    private int cellX(int index) {
        return left + PADDING + index % COLUMNS * CELL;
    }

    private int cellY(int index) {
        return listTop() + index / COLUMNS * CELL;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        var runes = values().runes();
        for (int i = 0; i < runes.size(); i++) {
            if (!inside(event.x(), event.y(), cellX(i), cellY(i))) continue;
            chosen = runes.get(i).id();
            chose();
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
            graphics.text(font, Component.translatable("screen.rpgmod.rune.empty"), left + PADDING, listTop() + 2, RpgStyle.TEXT);
            wrapped(graphics, Component.translatable("screen.rpgmod.rune.empty.how"), left + PADDING, listTop() + 2 + LINE + 3, panelWidth - 2 * PADDING, 4);
            return;
        }
        for (int i = 0; i < values().runes().size(); i++) cell(graphics, values().runes().get(i), cellX(i), cellY(i), mouseX, mouseY, shown);
        details(graphics, shown, detailsX(), listTop(), detailsWidth());
    }

    private void cell(GuiGraphicsExtractor graphics, RunesView.Entry rune, int x, int y, int mouseX, int mouseY, RunesView.Entry shown) {
        RpgStyle.slot(graphics, x, y, ItemStack.EMPTY);
        RpgStyle.sprite(graphics, rune.icon(), x + 4, y + 4, 16, 16);
        if (rune == shown || inside(mouseX, mouseY, x, y)) graphics.outline(x, y, RpgStyle.SLOT, RpgStyle.SLOT, rune == shown ? RpgStyle.ACCENT : RpgStyle.TEXT_QUIET);
        if (rune.worn()) graphics.text(font, "✔", x + 3, y + 3, RpgStyle.ENOUGH);
        String count = rune.count() > 1 ? Integer.toString(rune.count()) : "";
        graphics.text(font, count, x + RpgStyle.SLOT - 2 - font.width(count), y + RpgStyle.SLOT - 9, RpgStyle.TEXT);
    }

    private void details(GuiGraphicsExtractor graphics, RunesView.Entry rune, int x, int y, int width) {
        Component has = Component.translatable(rune.worn() ? "screen.rpgmod.rune.worn" : "screen.rpgmod.rune.count", rune.count());
        graphics.text(font, has, x + width - font.width(has), y + 1, rune.worn() ? RpgStyle.ENOUGH : RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.translatable(rune.name()), width - font.width(has) - 6), x, y + 1, RpgStyle.ACCENT);
        y += LINE + 4;
        for (int i = 0; i < rune.skills().size(); i++) skill(graphics, rune.skills().get(i), x, y + i * SKILL_HEIGHT, width);
        Line line = line(rune);
        if (line != null) graphics.text(font, RpgStyle.fit(font, line.text(), width), x, buttonsY() - LINE - 2, line.color());
    }

    /** Its icon, name and values, and below in two lines what it does. Three of them fit (decision 0102). */
    private void skill(GuiGraphicsExtractor graphics, RunesView.SkillNow skill, int x, int y, int width) {
        RpgStyle.sprite(graphics, skill.icon(), x, y + 1, 16, 16);
        Component values = Component.translatable("screen.rpgmod.status.skill_values", skill.mana(), RpgStyle.number(skill.cooldown()), RpgStyle.number(skill.damage()));
        graphics.text(font, values, x + width - font.width(values), y, RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.translatable(skill.name()), width - font.width(values) - 26), x + 20, y, RpgStyle.TEXT);
        wrapped(graphics, Component.translatable(skill.name() + ".about"), x + 20, y + 11, width - 20, 2);
    }

    protected final void wrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int most) {
        int line = 0;
        for (FormattedCharSequence part : font.split(text, width)) {
            if (line == most) return;
            graphics.text(font, part, x, y + line++ * 10, RpgStyle.TEXT_QUIET);
        }
    }
}
