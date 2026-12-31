package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RuneWindow;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Opened with the weapon in the hand: the weapon and its rune above, what it would look like with the chosen one, and one button (decision 0076). */
public final class RuneEquipScreen extends RuneListScreen {
    private static final int WEAPON = RpgStyle.SLOT + 6;
    private static final int BELOW_WEAPON = 6;
    private static final long GLOW_DURATION_MS = 950L;
    private static final Identifier SLOT_GLOW = RpgIds.id("vfx/ui_slot_glow");
    private static final Identifier COMBINE_FLASH = RpgIds.id("vfx/ui_combine_flash");

    private String lastWorn;
    private long glowStartedMs;
    private int glowColor = 0xCFE8FF;

    public RuneEquipScreen(ScreenType<RunesView> type, RunesView view) {
        super(type, view, Component.translatable("screen.rpgmod.rune.equipping"), WEAPON + BELOW_WEAPON + 140);
        this.lastWorn = wornId(view);
    }

    private static String wornId(RunesView view) {
        return view.runes().stream().filter(RunesView.Entry::worn).map(RunesView.Entry::id).findFirst().orElse("");
    }

    private static String elementOf(String runeId) {
        int cut = runeId.indexOf('_');
        return cut > 0 ? runeId.substring(0, cut) : runeId;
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
        String nowWorn = wornId(values());
        if (lastWorn != null && !nowWorn.equals(lastWorn)) {
            String active = nowWorn.isEmpty() ? lastWorn : nowWorn;
            glowColor = GrowthParticles.elementColor(elementOf(active));
            glowStartedMs = Util.getMillis();
        }
        lastWorn = nowWorn;
        values().armor().ifPresent(armor -> addRenderableWidget(new GearPlace(left + panelWidth - PADDING - GearPlace.WIDTH, top + HEADER, armor.item(),
                Component.translatable("screen.rpgmod.core.equipping"), (graphics, at) -> armor.core().ifPresent(core -> graphics.fakeItem(core, at[0], at[1])),
                () -> press(RuneWindow.CORES, ""))));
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
        int width = panelWidth - 2 * PADDING - (values().armor().isPresent() ? GearPlace.WIDTH + 4 : 0);
        RpgStyle.inset(graphics, x, y, width, WEAPON);
        RpgStyle.slot(graphics, x + 3, y + 3, weapon);
        drawEquipGlow(graphics, x + 3, y + 3);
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

    private void drawEquipGlow(GuiGraphicsExtractor graphics, int slotX, int slotY) {
        if (glowStartedMs <= 0) return;
        long elapsed = Util.getMillis() - glowStartedMs;
        if (elapsed < 0 || elapsed >= GLOW_DURATION_MS) return;
        float t = elapsed / (float) GLOW_DURATION_MS;
        float alpha = (float) Math.sin(Math.min(1.0F, t * 2.5F) * Math.PI * 0.5F) * (1.0F - t * t);
        int tint = (Math.clamp(Math.round(alpha * 230.0F), 0, 255) << 24) | (glowColor & 0xFFFFFF);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_GLOW, slotX - 4, slotY - 4, RpgStyle.SLOT + 8, RpgStyle.SLOT + 8, tint);
        if (t < 0.55F) {
            float ft = t / 0.55F;
            int flashAlpha = Math.clamp(Math.round((1.0F - ft) * (1.0F - ft) * 195.0F), 0, 255);
            int flashTint = (flashAlpha << 24) | (glowColor & 0xFFFFFF);
            int size = Math.round(32 + ft * 14);
            int cx = slotX + RpgStyle.SLOT / 2;
            int cy = slotY + RpgStyle.SLOT / 2;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, COMBINE_FLASH, cx - size / 2, cy - size / 2, size, size, flashTint);
        }
    }
}
