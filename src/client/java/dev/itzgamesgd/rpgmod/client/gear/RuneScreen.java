package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.rune.RuneWindow;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** The rune storage behind the status window: every rune the player has, to merge and to throw away. */
public final class RuneScreen extends RuneListScreen {
    private static final long FLASH_DURATION_MS = 1050L;
    private static final Identifier SLOT_GLOW = RpgIds.id("vfx/ui_slot_glow");
    private static final Identifier COMBINE_FLASH = RpgIds.id("vfx/ui_combine_flash");

    /** The name of what was just merged: that is looked at as soon as the server has made it, even if some of the old are left. */
    private String made = "";
    /** What was pressed once and cannot be undone: the second press does it. */
    private String asked = "";
    private boolean awaitingMerge;
    private String combineResultId = "";
    private long combineStartedMs;
    private int combineColor = 0xFFD36B;

    public RuneScreen(ScreenType<RunesView> type, RunesView view) {
        super(type, view, Component.translatable("screen.rpgmod.rune.title"), 152);
    }

    private static String elementOf(String runeId) {
        int cut = runeId.indexOf('_');
        return cut > 0 ? runeId.substring(0, cut) : runeId;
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
        if (awaitingMerge && !made.isEmpty()) {
            values().runes().stream().filter(r -> r.name().equals(made)).findFirst().ifPresent(result -> {
                awaitingMerge = false;
                combineResultId = result.id();
                combineColor = GrowthParticles.elementColor(elementOf(result.id()));
                combineStartedMs = Util.getMillis();
            });
        }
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
            awaitingMerge = second && action.equals(RuneWindow.MERGE) && !made.isEmpty();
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
        drawCombineFlash(graphics);
        // Where they are put on, for whoever looks for it here.
        if (!values().runes().isEmpty()) {
            wrapped(graphics, Component.translatable("screen.rpgmod.rune.equip_how", Component.keybind("key.rpgmod.runes")), left + PADDING, buttonsY() - 3 * 10 - 2, LIST, 3);
        }
    }

    private void drawCombineFlash(GuiGraphicsExtractor graphics) {
        if (combineStartedMs <= 0 || combineResultId.isEmpty()) return;
        long elapsed = Util.getMillis() - combineStartedMs;
        if (elapsed < 0 || elapsed >= FLASH_DURATION_MS) return;
        if (values().runes().stream().noneMatch(r -> r.id().equals(combineResultId))) return;
        int[] mid = middleOf(combineResultId);
        float t = elapsed / (float) FLASH_DURATION_MS;
        float glowAlpha = (float) Math.sin(Math.min(1.0F, t * 2.4F) * Math.PI * 0.5F) * (1.0F - t * t);
        int glowTint = (Math.clamp(Math.round(glowAlpha * 235.0F), 0, 255) << 24) | (combineColor & 0xFFFFFF);
        int glowSize = RpgStyle.SLOT + 10;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_GLOW, mid[0] - glowSize / 2, mid[1] - glowSize / 2, glowSize, glowSize, glowTint);
        if (t < 0.65F) {
            float ft = t / 0.65F;
            float ease = 1.0F - (1.0F - ft) * (1.0F - ft);
            int flashAlpha = Math.clamp(Math.round((1.0F - ft * ft) * 215.0F), 0, 255);
            int flashTint = (flashAlpha << 24) | (combineColor & 0xFFFFFF);
            int size = Math.round(28 + ease * 24);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, COMBINE_FLASH, mid[0] - size / 2, mid[1] - size / 2, size, size, flashTint);
        }
    }
}
