package dev.itzgamesgd.rpgmod.client.combat.status;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The status window: the player as they stand there with the pages below, and beside them the chosen page. One has
 * body, weapon, belongings and moves; the other the stats, where points are spent.
 */
public final class StatusScreen extends RpgScreen<StatusView> {
    private enum Page {
        STATUS, STATS;

        Component title() {
            return Component.translatable("screen.rpgmod.status.page." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int FIGURE = 88;
    private static final int GAP = 7;
    private static final int LINE = 13;
    private static final int TAB_HEIGHT = 18;
    private static final int STAT_HEIGHT = 18;
    private static final int PLUS = 14;

    /** Kept while the window is open, whatever the server sends. */
    private Page page = Page.STATUS;

    public StatusScreen(ScreenType<StatusView> type, StatusView view) {
        super(type, view, Component.translatable("screen.rpgmod.status.title"), 300, HEADER + 152 + (goods(view) - 1) * (RpgStyle.SLOT + 3) + PADDING);
    }

    /** Rows of two: money and every material. */
    private static int goods(StatusView view) {
        return (view.materials().size() + 2) / 2;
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

    private static int statTop(int row) {
        return LINE + 5 + row * STAT_HEIGHT;
    }

    @Override
    protected void build() {
        int tab = (FIGURE - 4) / 2;
        for (Page each : Page.values()) {
            int x = left + PADDING + each.ordinal() * (tab + 4);
            int y = top + HEADER + bodyHeight() - TAB_HEIGHT;
            Runnable open = () -> {
                page = each;
                rebuildWidgets();
            };
            addRenderableWidget(each == page ? RpgButton.primary(x, y, tab, TAB_HEIGHT, each.title(), open)
                    : RpgButton.plain(x, y, tab, TAB_HEIGHT, each.title(), open));
        }
        if (page != Page.STATS) return;
        StatusView.Growth growth = values().growth();
        for (int i = 0; i < growth.stats().size(); i++) {
            String stat = growth.stats().get(i).stat().id();
            addRenderableWidget(RpgButton.primary(contentX() + contentWidth() - PLUS, top + HEADER + statTop(i), PLUS, PLUS, Component.literal("+"),
                    () -> press(Status.SPEND, stat)).enabled(growth.points() > 0));
        }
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
        int height = bodyHeight() - TAB_HEIGHT - 4;
        RpgStyle.inset(graphics, left + PADDING, y, FIGURE, height);
        if (minecraft.player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, left + PADDING + 3, y + 3, left + PADDING + FIGURE - 3, y + height - 3,
                    48, 0.0625F, mouseX, mouseY, minecraft.player);
        }
        if (page == Page.STATUS) status(graphics, contentX(), y, contentWidth(), mouseX, mouseY);
        else stats(graphics, contentX(), y, contentWidth());
    }

    private void status(GuiGraphicsExtractor graphics, int x, int y, int width, int mouseX, int mouseY) {
        StatusView view = values();
        StatusView.Body body = view.body();
        StatusView.Growth growth = view.growth();
        Component level = Component.translatable("screen.rpgmod.status.at_level", growth.level());
        graphics.text(font, level, x + width - font.width(level), y + 1, RpgStyle.TEXT);
        graphics.text(font, RpgStyle.fit(font, Component.translatable(body.className()), width - font.width(level) - GAP), x, y + 1, RpgStyle.ACCENT);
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
            beside(graphics, x, y, width, weapon.getHoverName(), Component.translatable("screen.rpgmod.status.level", held.level(), held.maxLevel()));
            tooltip(graphics, x, y, weapon, mouseX, mouseY);
        } else {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.no_weapon"), width - RpgStyle.SLOT - 4),
                    x + RpgStyle.SLOT + 4, y + 8, RpgStyle.LACKING);
        }
        y += RpgStyle.SLOT + 5;

        int cell = (width - GAP) / 2;
        RpgStyle.slot(graphics, x, y, ItemStack.EMPTY);
        RpgStyle.sprite(graphics, "coin", x + 4, y + 4, 16, 16);
        beside(graphics, x, y, cell, Component.translatable("screen.rpgmod.smithing.money"), Component.literal("%,d".formatted(view.money())));
        for (int i = 0; i < view.materials().size(); i++) {
            StatusView.Material material = view.materials().get(i);
            int cx = x + (i + 1) % 2 * (cell + GAP);
            int cy = y + (i + 1) / 2 * (RpgStyle.SLOT + 3);
            RpgStyle.slot(graphics, cx, cy, material.icon());
            beside(graphics, cx, cy, cell, material.icon().getHoverName(), Component.literal("%,d".formatted(material.count())));
        }
        y += goods(view) * (RpgStyle.SLOT + 3) + 3;

        graphics.text(font, Component.translatable("screen.rpgmod.status.moves"), x, y, RpgStyle.TEXT_QUIET);
        if (view.moves()) {
            half(graphics, move("key.rpgmod.dodge", MoveKeys.dodge()), x, y + LINE - 1, width);
            half(graphics, move("key.rpgmod.parry", MoveKeys.parry()), x + (width + GAP) / 2, y + LINE - 1, width);
        } else {
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.no_moves"), width), x, y + LINE - 1, RpgStyle.TEXT);
        }
    }

    /** One line each: the name and the points in it, what it comes to now, and what the next point adds. */
    private void stats(GuiGraphicsExtractor graphics, int x, int y, int width) {
        StatusView.Growth growth = values().growth();
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status.points", growth.points()), width), x, y + 1,
                growth.points() > 0 ? RpgStyle.ENOUGH : RpgStyle.TEXT_QUIET);
        int adds = x + width - PLUS - 5;
        for (int i = 0; i < growth.stats().size(); i++) {
            StatusView.StatNow stat = growth.stats().get(i);
            int line = y + statTop(i) + 3;
            Component name = Component.translatable("stat.rpgmod." + stat.stat().id());
            if (stat.spent() > 0) name = Component.translatable("screen.rpgmod.status.spent", name, stat.spent());
            right(graphics, "+" + RpgStyle.number(stat.perPoint()), adds, line, RpgStyle.TEXT_QUIET);
            right(graphics, RpgStyle.number(stat.value()), adds - 32, line, RpgStyle.ACCENT);
            graphics.text(font, RpgStyle.fit(font, name, width - PLUS - 5 - 32 - 30), x, line, RpgStyle.TEXT);
        }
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
