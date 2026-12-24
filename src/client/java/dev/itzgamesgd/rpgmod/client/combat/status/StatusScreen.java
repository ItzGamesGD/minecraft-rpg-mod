package dev.itzgamesgd.rpgmod.client.combat.status;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The status window: the player as they stand there, and beside them body, weapon, belongings and moves. It only shows. */
public final class StatusScreen extends RpgScreen<StatusView> {
    private static final int FIGURE = 88;
    private static final int GAP = 7;
    private static final int LINE = 13;

    public StatusScreen(ScreenType<StatusView> type, StatusView view) {
        super(type, view, Component.translatable("screen.rpgmod.status.title"), 300, HEADER + 152 + (goods(view) - 1) * (RpgStyle.SLOT + 3) + PADDING);
    }

    /** Rows of two: money and every material. */
    private static int goods(StatusView view) {
        return (view.materials().size() + 2) / 2;
    }

    @Override
    protected void build() {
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
        StatusView view = values();
        int y = top + HEADER;
        int height = panelHeight - HEADER - PADDING;
        RpgStyle.inset(graphics, left + PADDING, y, FIGURE, height);
        if (minecraft.player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, left + PADDING + 3, y + 3, left + PADDING + FIGURE - 3, y + height - 3,
                    52, 0.0625F, mouseX, mouseY, minecraft.player);
        }

        int x = left + PADDING + FIGURE + GAP;
        int width = left + panelWidth - PADDING - x;
        StatusView.Body body = view.body();
        graphics.text(font, RpgStyle.fit(font, Component.translatable(body.className()), width), x, y + 1, RpgStyle.ACCENT);
        y += LINE + 1;
        gauge(graphics, "health", x, y, width, body.health(), body.maxHealth());
        gauge(graphics, "mana", x, y + LINE, width, body.mana(), body.maxMana());
        y += 2 * LINE;
        half(graphics, Component.translatable("screen.rpgmod.status.attack", view.weapon().map(w -> RpgStyle.number(w.attack())).orElse("-")), x, y + 1, width);
        half(graphics, Component.translatable("screen.rpgmod.status.armor", body.armor()), x + (width + GAP) / 2, y + 1, width);
        y += LINE + 4;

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

    private static Component move(String name, Component key) {
        return Component.translatable("screen.rpgmod.status.move", Component.translatable(name), key);
    }

    private void gauge(GuiGraphicsExtractor graphics, String what, int x, int y, int width, int now, int most) {
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.status." + what), 34), x, y + 1, RpgStyle.TEXT_QUIET);
        StatusHud.bar(graphics, font, "bar_" + what, x + 36, y, width - 36, most > 0 ? (float) now / most : 0, now + " / " + most);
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
