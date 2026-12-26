package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RuneWindow;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Opened with the weapon in the hand: the weapon and its rune above, what it would look like with the chosen one, and one button (decision 0076). */
public final class RuneEquipScreen extends RuneListScreen {
    private static final int WEAPON = RpgStyle.SLOT + 6;
    private static final int BELOW_WEAPON = 6;

    public RuneEquipScreen(ScreenType<RunesView> type, RunesView view) {
        super(type, view, Component.translatable("screen.rpgmod.rune.equipping"), WEAPON + BELOW_WEAPON + 140);
    }

    @Override
    protected int listTop() {
        return top + HEADER + WEAPON + BELOW_WEAPON;
    }

    /** Before anything is chosen or worn, the best the weapon can carry. */
    @Override
    protected Optional<RunesView.Entry> entry() {
        var runes = values().runes();
        if (runes.stream().anyMatch(rune -> rune.id().equals(chosen) || rune.worn())) return super.entry();
        return runes.stream().filter(rune -> rune.why().isEmpty()).max(Comparator.comparingInt(RunesView.Entry::grade)).or(super::entry);
    }

    @Override
    protected void build() {
        RunesView.Entry rune = entry().orElse(null);
        if (rune == null) return;
        addRenderableWidget(RpgButton.primary(detailsX(), buttonsY(), detailsWidth(), BUTTON, Component.translatable(rune.worn() ? "screen.rpgmod.rune.take_off" : "screen.rpgmod.rune.wear"),
                () -> {
                    chosen = rune.id();
                    press(RuneWindow.WEAR, rune.id());
                }).enabled(rune.worn() || rune.why().isEmpty()));
    }

    /** The key that opened it closes it. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!RuneKey.is(event)) return super.keyPressed(event);
        onClose();
        return true;
    }

    @Override
    protected Line line(RunesView.Entry rune) {
        return values().note().or(rune::why).map(key -> new Line(Component.translatable(key), RpgStyle.LACKING)).orElse(null);
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.drawContent(graphics, mouseX, mouseY, delta);
        ItemStack weapon = values().weapon().orElse(ItemStack.EMPTY);
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        RpgStyle.inset(graphics, x, y, width, WEAPON);
        RpgStyle.slot(graphics, x + 3, y + 3, weapon);
        int room = width - 2 * RpgStyle.SLOT - 50;
        Component worn = values().runes().stream().filter(RunesView.Entry::worn).findFirst().<Component>map(r -> Component.translatable(r.name()))
                .orElse(Component.translatable("screen.rpgmod.rune.none_worn"));
        graphics.text(font, RpgStyle.fit(font, weapon.getHoverName(), room), x + RpgStyle.SLOT + 9, y + 6, RpgStyle.TEXT);
        graphics.text(font, RpgStyle.fit(font, worn, room), x + RpgStyle.SLOT + 9, y + 17, RpgStyle.TEXT_QUIET);
        entry().filter(rune -> !rune.worn() && rune.why().isEmpty()).flatMap(RunesView.Entry::look).ifPresent(look -> {
            ItemStack then = weapon.copy();
            then.set(DataComponents.ITEM_MODEL, look);
            int right = x + width - 3 - RpgStyle.SLOT;
            RpgStyle.sprite(graphics, "arrow", right - 28, y + 8, 22, 15);
            RpgStyle.slot(graphics, right, y + 3, then);
        });
    }
}
