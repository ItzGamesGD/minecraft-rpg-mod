package dev.itzgamesgd.rpgmod.client.combat.status;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.combat.skill.SkillKeys;
import dev.itzgamesgd.rpgmod.client.ui.Rings;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.skill.SkillsView;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * The status window: the player as they stand there with the pages below, and beside them the chosen page: body,
 * weapon, belongings and moves; the stats; or the skills. Points are spent on the last two.
 */
public final class StatusScreen extends RpgScreen<StatusView> {
    private enum Page {
        STATUS, STATS, SKILLS;

        Component title() {
            return Component.translatable("screen.rpgmod.status.page." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int FIGURE = 88;
    private static final int GAP = 7;
    private static final int LINE = 13;
    private static final int TAB_HEIGHT = 18;
    private static final int TAB_GAP = 4;
    private static final int SKILL_HEIGHT = 44;
    private static final int STAT_HEIGHT = 18;
    private static final int GOOD_HEIGHT = 18;
    private static final int PLUS = 14;

    /** Kept while the window is open, whatever the server sends. */
    private Page page = Page.STATUS;

    public StatusScreen(ScreenType<StatusView> type, StatusView view) {
        super(type, view, Component.translatable("screen.rpgmod.status.title"), 300, HEADER + 139 + goods(view) * GOOD_HEIGHT + PADDING);
    }

    /** Rows of three. Never less than two rows, so that the other pages have their room. */
    private static int goods(StatusView view) {
        return Math.max(2, (view.goods().size() + 2) / 3);
    }

    private int bodyHeight() {
        return panelHeight - HEADER - PADDING;
    }

    private int contentX() {
        return left + PADDING + FIGURE + GAP;
    }

    private int contentWidth() {
        return left + panelWidth - PADDING - contentX();
    }

    /** One for each page, and one that leads to the runes. */
    private static int tabsHeight() {
        int rows = (Page.values().length + 2) / 2;
        return rows * TAB_HEIGHT + (rows - 1) * TAB_GAP;
    }

    private static int skillTop(int row) {
        return LINE + 5 + row * SKILL_HEIGHT;
    }

    private static int statTop(int row) {
        return LINE + 5 + row * STAT_HEIGHT;
    }

    @Override
    protected void build() {
        int tab = (FIGURE - TAB_GAP) / 2;
        for (Page each : Page.values()) {
            int x = tabX(each.ordinal(), tab);
            int y = tabY(each.ordinal());
            Runnable open = () -> {
                page = each;
                rebuildWidgets();
            };
            Component title = points(each) > 0 ? each.title().copy().withColor(RpgStyle.ENOUGH) : each.title();
            addRenderableWidget(each == page ? RpgButton.primary(x, y, tab, TAB_HEIGHT, title, open)
                    : RpgButton.plain(x, y, tab, TAB_HEIGHT, title, open));
        }
        int last = Page.values().length;
        addRenderableWidget(RpgButton.plain(tabX(last, tab), tabY(last), tab, TAB_HEIGHT, Component.translatable("screen.rpgmod.status.runes"),
                () -> press(Status.RUNES, "")));
        if (page == Page.STATS) {
            StatusView.Growth growth = values().growth();
            for (int i = 0; i < growth.stats().size(); i++) plus(statTop(i), Status.SPEND, growth.stats().get(i).stat().id(), growth.points() > 0);
        } else if (page == Page.SKILLS) {
            SkillsView skills = values().skills();
            for (int i = 0; i < skills.slots().size(); i++) {
                SkillsView.Slot slot = skills.slots().get(i);
                if (slot.level() == 0) plus(skillTop(i), Status.SPEND_SKILL, Integer.toString(i), skills.points() > 0 && slot.points() < slot.maxPoints());
            }
        }
    }

    /** What can be spent on that page. */
    private int points(Page page) {
        return switch (page) {
            case STATUS -> 0;
            case STATS -> values().growth().points();
            case SKILLS -> values().skills().points();
        };
    }

    private int tabX(int index, int width) {
        return left + PADDING + index % 2 * (width + TAB_GAP);
    }

    private int tabY(int index) {
        return top + HEADER + bodyHeight() - tabsHeight() + index / 2 * (TAB_HEIGHT + TAB_GAP);
    }

    /** A button at the right edge that puts one point there. */
    private void plus(int y, String action, String argument, boolean enabled) {
        addRenderableWidget(RpgButton.primary(contentX() + contentWidth() - PLUS, top + HEADER + y, PLUS, PLUS, Component.literal("+"),
                () -> press(action, argument)).enabled(enabled));
    }

    /** The key that opened it closes it. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!MoveKeys.isStatus(event)) return super.keyPressed(event);
        onClose();
        return true;
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int y = top + HEADER;
        int height = bodyHeight() - tabsHeight() - TAB_GAP;
        RpgStyle.inset(graphics, left + PADDING, y, FIGURE, height);
        if (minecraft.player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, left + PADDING + 3, y + 3, left + PADDING + FIGURE - 3, y + height - 3,
                    42, 0.0625F, mouseX, mouseY, minecraft.player);
        }
        switch (page) {
            case STATUS -> status(graphics, contentX(), y, contentWidth(), mouseX, mouseY);
            case STATS -> stats(graphics, contentX(), y, contentWidth());
            case SKILLS -> skills(graphics, contentX(), y, contentWidth());
        }
    }

    private void status(GuiGraphicsExtractor graphics, int x, int y, int width, int mouseX, int mouseY) {
        StatusView view = values();
        StatusView.Body body = view.body();
        StatusView.Growth growth = view.growth();
        Component level = Component.translatable("screen.rpgmod.status.at_level", growth.level());
        int points = points(Page.STATS) + points(Page.SKILLS);
        String more = points > 0 ? " +" + points : "";
        int levelX = x + width - font.width(level) - font.width(more);
        graphics.text(font, level, levelX, y + 1, RpgStyle.TEXT);
        graphics.text(font, more, levelX + font.width(level), y + 1, RpgStyle.ENOUGH);
        graphics.text(font, RpgStyle.fit(font, Component.translatable(body.className()), levelX - x - GAP), x, y + 1, RpgStyle.ACCENT);
        y += LINE + 1;
        gauge(graphics, "health", x, y, width, body.health(), body.maxHealth());
        gauge(graphics, "mana", x, y + LINE, width, body.mana(), body.maxMana());
        if (growth.needed() > 0) gauge(graphics, "experience", x, y + 2 * LINE, width, growth.experience(), growth.needed());
        else gauge(graphics, "experience", x, y + 2 * LINE, width, 1, Component.translatable("screen.rpgmod.status.highest").getString());
        y += 3 * LINE + 4;

        ItemStack weapon = view.weapon().map(StatusView.Weapon::item).orElse(ItemStack.EMPTY);
        RpgStyle.slot(graphics, x, y, weapon);
        if (view.weapon().isPresent()) {
            StatusView.Weapon held = view.weapon().get();
            beside(graphics, x, y, view.core().isPresent() ? width - RpgStyle.SLOT - 4 : width, weapon.getHoverName(), Component.translatable("screen.rpgmod.status.level", held.level(), held.maxLevel()));
            tooltip(graphics, x, y, weapon, mouseX, mouseY);
        } else {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.no_weapon"), width - (view.core().isPresent() ? 2 : 1) * (RpgStyle.SLOT + 4)),
                    x + RpgStyle.SLOT + 4, y + 8, RpgStyle.LACKING);
        }
        if (view.core().isPresent()) core(graphics, view.core().get(), x + width - RpgStyle.SLOT, y, mouseX, mouseY);
        y += RpgStyle.SLOT + 5;

        int cell = width / 3;
        for (int i = 0; i < view.goods().size(); i++) {
            Good good = view.goods().get(i);
            int cx = x + i % 3 * cell;
            int cy = y + i / 3 * GOOD_HEIGHT;
            RpgStyle.good(graphics, good, cx, cy);
            graphics.text(font, RpgStyle.fit(font, Component.literal(RpgStyle.amount(good.count())), cell - 19), cx + 18, cy + 5, RpgStyle.TEXT);
            if (mouseX >= cx && mouseX < cx + cell && mouseY >= cy && mouseY < cy + GOOD_HEIGHT) graphics.setTooltipForNextFrame(font, good.name(), mouseX, mouseY);
        }
        y += goods(view) * GOOD_HEIGHT + 3;

        graphics.text(font, Component.translatable("screen.rpgmod.status.moves"), x, y, RpgStyle.TEXT_QUIET);
        if (view.moves()) {
            half(graphics, move("key.rpgmod.dodge", MoveKeys.dodge()), x, y + LINE - 1, width);
            half(graphics, move("key.rpgmod.parry", MoveKeys.parry()), x + (width + GAP) / 2, y + LINE - 1, width);
        } else {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.no_moves"), width), x, y + LINE - 1, RpgStyle.TEXT);
        }
        y += 2 * LINE + 2;
        if (points > 0) {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.to_spend", points(Page.STATS), points(Page.SKILLS)), width), x, y, RpgStyle.ENOUGH);
        }
    }

    /** The boss core in the armor, dark while it rests. */
    private void core(GuiGraphicsExtractor graphics, StatusView.Core core, int x, int y, int mouseX, int mouseY) {
        RpgStyle.slot(graphics, x, y, core.item());
        if (!core.works()) graphics.fill(x + 3, y + 3, x + RpgStyle.SLOT - 3, y + RpgStyle.SLOT - 3, 0xA0100C08);
        if (mouseX < x || mouseX >= x + RpgStyle.SLOT || mouseY < y || mouseY >= y + RpgStyle.SLOT) return;
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(core.item().getHoverName().copy().withColor(RpgStyle.ACCENT), 170));
        lines.addAll(font.split(core.about(), 170));
        if (!core.works()) lines.addAll(font.split(Component.translatable("screen.rpgmod.core.rests").withColor(RpgStyle.LACKING), 170));
        graphics.setTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    /** One line each: its picture, the name and the points in it, what it comes to now, and what the next point adds. */
    private void stats(GuiGraphicsExtractor graphics, int x, int y, int width) {
        StatusView.Growth growth = values().growth();
        points(graphics, "points", growth.points(), x, y, width);
        int adds = x + width - PLUS - 5;
        for (int i = 0; i < growth.stats().size(); i++) {
            StatusView.StatNow stat = growth.stats().get(i);
            int line = y + statTop(i) + 3;
            RpgStyle.sprite(graphics, "icon/stat_" + stat.stat().id(), x, line - 4, 16, 16);
            Component name = Component.translatable("stat.rpgmod." + stat.stat().id());
            if (stat.spent() > 0) name = Component.translatable("screen.rpgmod.status.spent", name, stat.spent());
            right(graphics, "+" + RpgStyle.number(stat.perPoint()), adds, line, RpgStyle.TEXT_QUIET);
            right(graphics, RpgStyle.number(stat.value()), adds - 32, line, RpgStyle.ACCENT);
            graphics.text(font, RpgStyle.fit(font, name, width - PLUS - 5 - 32 - 30 - 19), x + 19, line, RpgStyle.TEXT);
        }
    }

    /** For each slot its icon, name with key and points, what it costs and does, and what it is. */
    private void skills(GuiGraphicsExtractor graphics, int x, int y, int width) {
        SkillsView skills = values().skills();
        if (skills.slots().isEmpty()) {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.no_skills"), width), x, y + 1, RpgStyle.TEXT);
            return;
        }
        points(graphics, "skill_points", skills.points(), x, y, width);
        for (int i = 0; i < skills.slots().size(); i++) {
            SkillsView.Slot slot = skills.slots().get(i);
            boolean open = slot.level() == 0;
            int line = y + skillTop(i);
            RpgStyle.slot(graphics, x, line, ItemStack.EMPTY);
            RpgStyle.sprite(graphics, slot.icon(), x + 4, line + 4, 16, 16);
            if (!open) graphics.fill(x + 3, line + 3, x + RpgStyle.SLOT - 3, line + RpgStyle.SLOT - 3, 0xA0100C08);
            Component name = Component.translatable(slot.name());
            int keys = Rings.width(font, SkillKeys.of(i));
            Component below = open ? Component.translatable("screen.rpgmod.status.skill_values", slot.mana(), RpgStyle.number(slot.cooldown()), RpgStyle.number(slot.damage()))
                    : slot.level() > 0 ? Component.translatable("screen.rpgmod.status.skill_level", slot.level()) : Component.translatable("screen.rpgmod.status.skill_unlearned");
            int at = x + RpgStyle.SLOT + 4;
            int room = width - RpgStyle.SLOT - 4;
            String points = open ? slot.points() + "/" + slot.maxPoints() : "";
            right(graphics, points, x + width - PLUS - 5, line + 3, RpgStyle.ACCENT);
            var shown = RpgStyle.fit(font, name, room - PLUS - 15 - keys - font.width(points));
            graphics.text(font, shown, at, line + 3, open ? RpgStyle.TEXT : RpgStyle.TEXT_QUIET);
            Rings.plate(graphics, font, SkillKeys.of(i), at + font.width(shown) + 4, line + 1);
            graphics.text(font, RpgStyle.fit(font, below, room), at, line + 15, open ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
            graphics.text(font, RpgStyle.fit(font, Component.translatable(slot.name() + ".about"), width), x, line + 27, RpgStyle.TEXT_QUIET);
        }
    }

    private void points(GuiGraphicsExtractor graphics, String what, int points, int x, int y, int width) {
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status." + what, points), width), x, y + 1,
                points > 0 ? RpgStyle.ENOUGH : RpgStyle.TEXT_QUIET);
    }

    private void right(GuiGraphicsExtractor graphics, String text, int end, int y, int color) {
        graphics.text(font, text, end - font.width(text), y, color);
    }

    private static Component move(String name, Component key) {
        return Component.translatable("screen.rpgmod.status.move", Component.translatable(name), key);
    }

    private void gauge(GuiGraphicsExtractor graphics, String what, int x, int y, int width, int now, int most) {
        gauge(graphics, what, x, y, width, most > 0 ? (float) now / most : 0, now + " / " + most);
    }

    private void gauge(GuiGraphicsExtractor graphics, String what, int x, int y, int width, float part, String text) {
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status." + what), 34), x, y + 1, RpgStyle.TEXT_QUIET);
        StatusHud.bar(graphics, font, "bar_" + what, x + 36, y, width - 36, part, text);
    }

    private void half(GuiGraphicsExtractor graphics, Component text, int x, int y, int width) {
        graphics.text(font, RpgStyle.fit(font, text, (width - GAP) / 2), x, y, RpgStyle.TEXT);
    }

    /** Two lines beside a slot. */
    private void beside(GuiGraphicsExtractor graphics, int x, int y, int width, Component name, Component below) {
        int room = width - RpgStyle.SLOT - 4;
        graphics.text(font, RpgStyle.fit(font, name, room), x + RpgStyle.SLOT + 4, y + 3, RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, below, room), x + RpgStyle.SLOT + 4, y + 13, RpgStyle.TEXT);
    }

    private void tooltip(GuiGraphicsExtractor graphics, int x, int y, ItemStack item, int mouseX, int mouseY) {
        if (mouseX < x || mouseX >= x + RpgStyle.SLOT || mouseY < y || mouseY >= y + RpgStyle.SLOT) return;
        graphics.setTooltipForNextFrame(font, item, mouseX, mouseY);
    }
}
