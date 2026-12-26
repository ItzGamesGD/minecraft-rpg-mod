package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RuneWindow;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The rune storage behind the status window: every rune the player has, to merge and to throw away. */
public final class RuneScreen extends RuneListScreen {
    /** The name of what was just merged: that is looked at as soon as the server has made it, even if some of the old are left. */
    private String made = "";
    /** What was pressed once and cannot be undone: the second press does it. */
    private String asked = "";

    public RuneScreen(ScreenType<RunesView> type, RunesView view) {
        super(type, view, Component.translatable("screen.rpgmod.rune.title"), 152);
    }

    @Override
    protected Optional<RunesView.Entry> entry() {
        return values().runes().stream().filter(r -> r.name().equals(made)).findFirst().or(super::entry);
    }

    @Override
    protected void chose() {
        made = "";
        asked = "";
    }

    @Override
    protected void build() {
        addRenderableWidget(RpgButton.plain(left + PADDING, buttonsY(), LIST, BUTTON, Component.translatable("screen.rpgmod.status.title"),
                () -> press(RuneWindow.STATUS, "")));
        RunesView.Entry rune = entry().orElse(null);
        if (rune == null) return;
        int width = (detailsWidth() - 4) / 2;
        int x = detailsX();
        addRenderableWidget(forGood(x, width, RuneWindow.MERGE, rune).enabled(rune.merges() && rune.count() >= 2));
        addRenderableWidget(forGood(x + width + 4, width, RuneWindow.DISCARD, rune).enabled(!rune.worn() || rune.count() >= 2));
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

    /** Whichever matters most. */
    @Override
    protected Line line(RunesView.Entry rune) {
        if (!asked.isEmpty()) return new Line(Component.translatable("screen.rpgmod.rune.for_good"), RpgStyle.LACKING);
        if (values().note().isPresent()) return new Line(Component.translatable(values().note().get()), RpgStyle.LACKING);
        return new Line(rune.why().<Component>map(Component::translatable)
                .or(() -> rune.into().map(into -> Component.translatable(rune.merges() ? "screen.rpgmod.rune.into" : "screen.rpgmod.rune.into_later", Component.translatable(into))))
                .orElse(Component.translatable("screen.rpgmod.rune.highest")), RpgStyle.TEXT_QUIET);
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.drawContent(graphics, mouseX, mouseY, delta);
        // Where they are put on, for whoever looks for it here.
        if (!values().runes().isEmpty()) {
            wrapped(graphics, Component.translatable("screen.rpgmod.rune.equip_how", Component.keybind("key.rpgmod.runes")), left + PADDING, buttonsY() - 3 * 10 - 2, LIST, 3);
        }
    }
}
