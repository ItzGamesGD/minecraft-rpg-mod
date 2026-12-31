package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.bosscore.BossCores;
import dev.itzgamesgd.rpgmod.gear.bosscore.CoreWindow;
import dev.itzgamesgd.rpgmod.gear.bosscore.CoresView;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The other half of the window behind the rune key: the armor and its boss core above, every core and how the chosen one looks on the player, and one button (decision 0100). */
public final class CoreEquipScreen extends RpgScreen<CoresView> {
    private static final int COLUMNS = 4;
    private static final int CELL = RpgStyle.SLOT + 4;
    private static final int LIST = COLUMNS * CELL - 4;
    private static final int GAP = 9;
    private static final int LINE = 11;
    private static final int BUTTON = 18;
    private static final int BELOW_ARMOR = 6;
    /** As high as the window for the rune, so that nothing jumps between the two. */
    private static final int BODY = GearPlace.HEIGHT + BELOW_ARMOR + 140;

    /** The core looked at. Kept while the window is open, whatever the server sends. */
    private String chosen = "";

    public CoreEquipScreen(ScreenType<CoresView> type, CoresView view) {
        super(type, view, Component.translatable("screen.rpgmod.core.equipping"), 300, HEADER + BODY + PADDING);
    }

    /** Before anything is chosen or set, the first the player has. */
    private Optional<CoresView.Entry> entry() {
        var cores = values().cores();
        return cores.stream().filter(core -> core.id().equals(chosen)).findFirst().or(() -> values().set())
                .or(() -> cores.stream().filter(core -> core.known().isPresent()).findFirst());
    }

    private int listTop() {
        return top + HEADER + GearPlace.HEIGHT + BELOW_ARMOR;
    }

    private int cellX(int index) {
        return left + PADDING + index % COLUMNS * CELL;
    }

    private int cellY(int index) {
        return listTop() + index / COLUMNS * CELL;
    }

    private int detailsX() {
        return left + PADDING + LIST + GAP;
    }

    private int detailsWidth() {
        return left + panelWidth - PADDING - detailsX();
    }

    private int buttonY() {
        return top + panelHeight - PADDING - BUTTON;
    }

    /** The middle of a core's place in the window. For tests, which click there. */
    public int[] middleOf(String id) {
        int index = values().cores().stream().map(CoresView.Entry::id).toList().indexOf(id);
        return new int[] {cellX(index) + RpgStyle.SLOT / 2, cellY(index) + RpgStyle.SLOT / 2};
    }

    @Override
    protected void build() {
        CoresView view = values();
        view.weapon().ifPresent(weapon -> addRenderableWidget(new GearPlace(left + PADDING, top + HEADER, weapon.item(), Component.translatable("screen.rpgmod.rune.equipping"),
                (graphics, at) -> weapon.rune().ifPresent(rune -> RpgStyle.sprite(graphics, rune, at[0], at[1], 16, 16)), () -> press(CoreWindow.RUNES, ""))));
        CoresView.Entry core = entry().orElse(null);
        if (core == null) return;
        boolean ready = core.known().filter(known -> known.why().isEmpty()).isPresent();
        addRenderableWidget(RpgButton.primary(detailsX(), buttonY(), detailsWidth(), BUTTON, Component.translatable(core.set() ? "screen.rpgmod.core.take_out" : "screen.rpgmod.core.set"), () -> {
            chosen = core.id();
            press(CoreWindow.SET, core.set() ? "" : core.id());
        }).enabled(core.set() || ready));
    }

    /** The key that opened it closes it. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!RuneKey.is(event)) return super.keyPressed(event);
        onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (int i = 0; i < values().cores().size(); i++) {
            if (!inside(event.x(), event.y(), cellX(i), cellY(i))) continue;
            chosen = values().cores().get(i).id();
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
        CoresView view = values();
        int aside = view.weapon().isPresent() ? GearPlace.WIDTH + 4 : 0;
        armor(graphics, left + PADDING + aside, top + HEADER, panelWidth - 2 * PADDING - aside);
        CoresView.Entry shown = entry().orElse(null);
        for (int i = 0; i < view.cores().size(); i++) cell(graphics, view.cores().get(i), cellX(i), cellY(i), mouseX, mouseY, shown);
        int figure = cellY(view.cores().size() - 1) + CELL;
        figure(graphics, left + PADDING, figure, LIST, top + panelHeight - PADDING - figure, mouseX, mouseY, shown);
        if (shown != null) details(graphics, shown, detailsX(), listTop(), detailsWidth());
    }

    private void armor(GuiGraphicsExtractor graphics, int x, int y, int width) {
        CoresView view = values();
        RpgStyle.inset(graphics, x, y, width, GearPlace.HEIGHT);
        RpgStyle.slot(graphics, x + 3, y + 3, view.armor().orElse(ItemStack.EMPTY));
        ItemStack core = view.set().flatMap(CoresView.Entry::known).map(CoresView.Known::item).orElse(ItemStack.EMPTY);
        RpgStyle.slot(graphics, x + 5 + RpgStyle.SLOT, y + 3, core);
        int text = x + 2 * RpgStyle.SLOT + 11;
        int room = x + width - 4 - text;
        graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.core.armor", Component.translatable("grade.rpgmod." + Math.max(1, view.grade()))), room), text, y + 6, RpgStyle.TEXT);
        graphics.text(font, RpgStyle.fit(font, core.isEmpty() ? Component.translatable("screen.rpgmod.core.none_set") : core.getHoverName(), room), text, y + 17, RpgStyle.TEXT_QUIET);
    }

    private void cell(GuiGraphicsExtractor graphics, CoresView.Entry core, int x, int y, int mouseX, int mouseY, CoresView.Entry shown) {
        RpgStyle.slot(graphics, x, y, core.known().map(CoresView.Known::item).orElse(ItemStack.EMPTY));
        if (core.known().isEmpty()) graphics.text(font, "?", x + (RpgStyle.SLOT - font.width("?")) / 2 + 1, y + 8, RpgStyle.TEXT_QUIET);
        else if (!core.forged()) graphics.fill(x + 3, y + 3, x + RpgStyle.SLOT - 3, y + RpgStyle.SLOT - 3, 0x90100C08);
        if (core == shown || inside(mouseX, mouseY, x, y)) graphics.outline(x, y, RpgStyle.SLOT, RpgStyle.SLOT, core == shown ? RpgStyle.ACCENT : RpgStyle.TEXT_QUIET);
        if (core.set()) graphics.text(font, "✔", x + 3, y + 3, RpgStyle.ENOUGH);
    }

    /** The player with the ornament of the chosen core, if the smith has made it one, or else of the one in the armor. */
    private void figure(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int mouseX, int mouseY, CoresView.Entry shown) {
        RpgStyle.inset(graphics, x, y, width, height);
        LocalPlayer player = minecraft.player;
        if (player == null) return;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        CustomData own = chest.get(DataComponents.CUSTOM_DATA);
        // What is drawn takes a copy of the armor at once, so that the mark is there for this picture alone.
        boolean other = values().whole() && own != null && shown != null && shown.forged();
        if (other) ItemMarks.markBossCore(chest, Optional.of(shown.id()));
        try {
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x + 3, y + 3, x + width - 3, y + height - 3, 38, 0.0625F, mouseX, mouseY, player);
        } finally {
            if (other) chest.set(DataComponents.CUSTOM_DATA, own);
        }
    }

    private void details(GuiGraphicsExtractor graphics, CoresView.Entry core, int x, int y, int width) {
        CoresView.Known known = core.known().orElse(null);
        Component state = known == null ? Component.empty() : Component.translatable(core.set() ? "screen.rpgmod.rune.worn" : core.forged() ? "screen.rpgmod.core.forged" : "screen.rpgmod.core.raw");
        graphics.text(font, state, x + width - font.width(state), y + 1, core.set() ? RpgStyle.ENOUGH : RpgStyle.TEXT_QUIET);
        Component name = known == null ? Component.translatable("screen.rpgmod.core.unknown") : known.item().getHoverName();
        graphics.text(font, RpgStyle.fit(font, name, width - font.width(state) - 6), x, y + 1, RpgStyle.ACCENT);
        graphics.text(font, Component.translatable("screen.rpgmod.core.grade", Component.translatable("grade.rpgmod." + core.grade())), x, y + LINE + 3, RpgStyle.TEXT_QUIET);
        int line = lines(graphics, known == null ? Component.translatable("screen.rpgmod.core.unknown.how") : known.about(), x, y + 2 * LINE + 8, width, RpgStyle.TEXT);
        String why = values().note().or(() -> Optional.ofNullable(known).filter(k -> !core.set()).flatMap(CoresView.Known::why)).orElse(null);
        // The one in the armor may have become too high for it: that is not why it cannot be taken out.
        if (why != null) lines(graphics, why.equals(BossCores.Outcome.NOT_FORGED.key()) ? Component.translatable("screen.rpgmod.core.raw.how") : Component.translatable(why), x, line + 5, width, RpgStyle.LACKING);
        if (known == null || !core.forged()) return;
        Component worn = Component.translatable("screen.rpgmod.core.rests");
        int tall = font.split(worn, width).size() * LINE;
        lines(graphics, worn, x, buttonY() - tall - 2, width, values().whole() ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
    }

    /** Returns where the next line would be. */
    private int lines(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        for (FormattedCharSequence part : font.split(text, width)) {
            graphics.text(font, part, x, y, color);
            y += LINE;
        }
        return y;
    }
}
