package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingAnimation;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingContext;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingDevConfig;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingDraw;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingGrade;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingLook;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingProposal;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * The smithing window: by default draws the classic screen unchanged; when a dev proposal (A–E) is selected via
 * {@code /rpgmod ui smithing <a|b|c|d|e>}, delegates drawing to {@link SmithingLook} while sharing the exact same
 * server-driven {@link SmithingView} state and button logic.
 */
public final class SmithingScreen extends RpgScreen<SmithingView> {
    private static final int WIDTH = 250;
    private static final int WEAPON_HEIGHT = 68;
    /** What a new technique adds to that. */
    private static final int OPENS_HEIGHT = 12;
    private static final int COST_HEIGHT = 28;
    private static final int BUTTON_HEIGHT = 24;
    private static final int GAP = 6;
    private static final int PIP = 11;

    /** The most it has had to show since it was opened. */
    private int rows = 1;
    private boolean opens;

    private final SmithingAnimation animation = new SmithingAnimation();
    private final long openedMs = Util.getMillis();
    private RpgButton actionButton;
    private float frozenTimeSec = -1.0F;
    private boolean forceHoverForCapture;

    public SmithingScreen(ScreenType<SmithingView> type, SmithingView view) {
        super(type, view, Component.translatable("screen.rpgmod.smithing.title"), WIDTH, heightWith(costRows(view), view.opens().isPresent()));
    }

    private SmithingProposal proposal() {
        return SmithingDevConfig.current();
    }

    private boolean isProposalActive() {
        return proposal() != SmithingProposal.DEFAULT;
    }

    /** Called by {@link SmithingDevConfig} when the proposal changes while this screen is open. */
    public void refreshProposal() {
        animation.finishImmediately();
        rebuildWidgets();
    }

    /** Exposes the shared animation controller for automated capture tests. */
    public SmithingAnimation animation() {
        return animation;
    }

    /** Fixes clock/hover state deterministically for automated visual capture tests. */
    public void setCaptureOverrides(float fixedTimeSec, boolean forceButtonHover) {
        this.frozenTimeSec = fixedTimeSec;
        this.forceHoverForCapture = forceButtonHover;
    }

    private static int heightWith(int rows, boolean opens) {
        return HEADER + WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0) + rows * COST_HEIGHT + BUTTON_HEIGHT + 2 * GAP + 11 + PADDING;
    }

    @Override
    protected int neededWidth() {
        if (!isProposalActive()) return WIDTH;
        return SmithingLook.of(proposal()).panelWidth();
    }

    /** A later step may cost more kinds of things or open a technique. It grows for that but does not shrink again under the mouse. */
    @Override
    protected int neededHeight() {
        rows = Math.max(rows, costRows(values()));
        opens |= values().opens().isPresent();
        if (!isProposalActive()) return heightWith(rows, opens);
        SmithingLook look = SmithingLook.of(proposal());
        return HEADER + look.stageHeight() + GAP + look.progressHeight() + GAP + rows * COST_HEIGHT + 12 + BUTTON_HEIGHT + PADDING;
    }

    /** Two in a row. When nothing comes next the row stays, so the window keeps its size. */
    private static int costRows(SmithingView view) {
        return Math.max(1, (view.costs().size() + 1) / 2);
    }

    @Override
    protected void onValuesChanged(SmithingView previous, SmithingView current) {
        if (!isProposalActive() || previous == null || current == null) return;
        WeaponState before = previous.state();
        WeaponState after = current.state();
        if (after.tier() > before.tier()) {
            animation.startBreakthrough(before, after, previous.weapon(), current.weapon());
        } else if (after.tier() == before.tier() && after.level() > before.level()) {
            animation.startEnhance(before, after, previous.weapon(), current.weapon());
        }
    }

    @Override
    public Component getTitle() {
        return isProposalActive() ? Component.translatable(proposal().labelKey()) : super.getTitle();
    }

    @Override
    protected void build() {
        SmithingView view = values();
        WeaponState state = view.state();
        boolean breaks = view.next().isPresent();
        Component label = view.finished() ? Component.translatable("screen.rpgmod.smithing.maximum", state.level())
                : breaks ? Component.translatable("screen.rpgmod.smithing.break_through")
                : Component.translatable(state.cracked() ? "screen.rpgmod.smithing.mend" : "screen.rpgmod.smithing.smith", state.level() + 1);
        actionButton = RpgButton.primary(left + PADDING, top + panelHeight - PADDING - BUTTON_HEIGHT,
                panelWidth - 2 * PADDING, BUTTON_HEIGHT, label,
                () -> press(breaks ? SmithingWindow.BREAK_THROUGH : SmithingWindow.SMITH, Integer.toString(breaks ? state.tier() + 1 : state.level() + 1)))
                .enabled(view.ready());
        addRenderableWidget(actionButton);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        // Click anywhere while an enhancement/breakthrough animation plays to finish immediately for fast consecutive smithing.
        if (isProposalActive() && animation.isPlaying()) {
            animation.finishImmediately();
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (isProposalActive()) {
            SmithingLook look = SmithingLook.of(proposal());
            look.drawBackdrop(graphics, context(look, mouseX, mouseY));
        }
        super.extractBackground(graphics, mouseX, mouseY, delta);
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (!isProposalActive()) {
            drawClassicContent(graphics, mouseX, mouseY);
            return;
        }
        SmithingLook look = SmithingLook.of(proposal());
        SmithingContext ctx = context(look, mouseX, mouseY);
        look.tickSoundCues(ctx);
        look.drawStage(graphics, ctx);

        // Weapon tooltip when hovering the center of the hero stage.
        int wCenterX = ctx.stageX() + ctx.stageW() / 2;
        int wCenterY = ctx.stageY() + ctx.stageH() / 2 - 8;
        if (!animation.isPlaying() && Math.abs(mouseX - wCenterX) <= 34 && Math.abs(mouseY - wCenterY) <= 34) {
            graphics.setTooltipForNextFrame(font, values().weapon(), mouseX, mouseY);
        }

        int x = left + PADDING;
        int width = panelWidth - 2 * PADDING;
        int progressY = ctx.stageY() + ctx.stageH() + GAP;
        look.drawProgress(graphics, ctx, x, progressY, width);

        int rowY = progressY + look.progressHeight() + GAP;
        int cell = (width - GAP) / 2;
        SmithingView view = values();
        for (int i = 0; i < view.costs().size(); i++) {
            SmithingView.Cost cost = view.costs().get(i);
            int cx = x + (i % 2) * (cell + GAP);
            int cy = rowY + (i / 2) * COST_HEIGHT;
            look.drawCostCard(graphics, ctx, cx, cy, cell, COST_HEIGHT - 2, cost);
        }
        int noteY = rowY + costRows(view) * COST_HEIGHT;
        SmithingDraw.centered(graphics, font, view.note(), x + width / 2, noteY, width,
                view.ready() || view.finished() ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
    }

    private SmithingContext context(SmithingLook look, int mouseX, int mouseY) {
        SmithingView view = values();
        SmithingGrade current = SmithingGrade.ofTier(view.state().tier());
        SmithingGrade next = view.next().isPresent() ? SmithingGrade.ofTier(view.state().tier() + 1) : current;
        boolean hovered = forceHoverForCapture || (actionButton != null && actionButton.isHoveredOrFocused());
        float timeSec = frozenTimeSec >= 0.0F ? frozenTimeSec : (Util.getMillis() - openedMs) / 1000.0F;
        return new SmithingContext(
                view, current, next, animation,
                left, top, panelWidth, panelHeight,
                left + PADDING, top + HEADER, panelWidth - 2 * PADDING, look.stageHeight(),
                mouseX, mouseY, hovered, timeSec, font);
    }

    private void drawClassicContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        SmithingView view = values();
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        int weaponHeight = WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0);
        RpgStyle.inset(graphics, x, y, width, weaponHeight);
        int middle = x + width / 2;
        if (view.finished()) {
            weapon(graphics, middle - RpgStyle.SLOT / 2, y + 6, view.weapon(), mouseX, mouseY);
            centered(graphics, attack(view.attack()), middle, y + 36, RpgStyle.ACCENT);
        } else {
            weapon(graphics, middle - 62, y + 6, view.weapon(), mouseX, mouseY);
            RpgStyle.sprite(graphics, "arrow", middle - 11, y + 11, 22, 15);
            weapon(graphics, middle + 38, y + 6, view.next().orElse(view.weapon()), mouseX, mouseY);
            Component now = view.state().cracked() ? Component.translatable("screen.rpgmod.smithing.cracked") : level(view.state().level());
            centered(graphics, now, middle - 84, y + 14, view.state().cracked() ? RpgStyle.LACKING : RpgStyle.TEXT);
            centered(graphics, level(view.next().isPresent() ? 0 : view.state().level() + 1), middle + 80, y + 14, RpgStyle.ACCENT);
            centered(graphics, Component.translatable("screen.rpgmod.smithing.attack_change", RpgStyle.number(view.attack()), RpgStyle.number(view.nextAttack())),
                    middle, y + 36, RpgStyle.TEXT);
        }
        if (view.next().isPresent()) centered(graphics, view.next().get().getHoverName(), middle, y + 50, RpgStyle.ACCENT);
        else steps(graphics, view, middle, y + weaponHeight - 18, width - 16);
        view.opens().ifPresent(name -> centered(graphics, Component.translatable("screen.rpgmod.smithing.opens", name), middle, y + 48, RpgStyle.ENOUGH));
        int row = y + weaponHeight + GAP;
        int cell = (width - GAP) / 2;
        for (int i = 0; i < view.costs().size(); i++) {
            SmithingView.Cost cost = view.costs().get(i);
            int cx = x + i % 2 * (cell + GAP);
            int cy = row + i / 2 * COST_HEIGHT;
            RpgStyle.slot(graphics, cx, cy, ItemStack.EMPTY);
            RpgStyle.good(graphics, cost.good(), cx + 4, cy + 4);
            amount(graphics, cx, cy, cell, cost);
        }
        centered(graphics, view.note(), middle, row + costRows(view) * COST_HEIGHT + 1, view.ready() || view.finished() ? RpgStyle.TEXT_QUIET : RpgStyle.LACKING);
    }

    private void weapon(GuiGraphicsExtractor graphics, int x, int y, ItemStack weapon, int mouseX, int mouseY) {
        RpgStyle.slot(graphics, x, y, weapon);
        if (mouseX >= x && mouseX < x + RpgStyle.SLOT && mouseY >= y && mouseY < y + RpgStyle.SLOT) {
            graphics.setTooltipForNextFrame(font, weapon, mouseX, mouseY);
        }
    }

    /** One stone for each step of the track; closer together if a class has many. */
    private static void steps(GuiGraphicsExtractor graphics, SmithingView view, int middle, int y, int width) {
        int apart = Math.min(PIP + 3, (width - PIP) / Math.max(1, view.maxLevel() - 1));
        int x = middle - (apart * (view.maxLevel() - 1) + PIP) / 2;
        for (int i = 0; i < view.maxLevel(); i++) {
            RpgStyle.sprite(graphics, i < view.state().level() ? "pip_full" : "pip", x + i * apart, y, PIP, PIP);
        }
    }

    private void amount(GuiGraphicsExtractor graphics, int x, int y, int width, SmithingView.Cost cost) {
        int room = width - RpgStyle.SLOT - 4;
        graphics.text(font, RpgStyle.fit(font, cost.good().name(), room), x + RpgStyle.SLOT + 4, y + 3, RpgStyle.TEXT_QUIET);
        graphics.text(font, RpgStyle.fit(font, Component.literal("%,d / %,d".formatted(cost.good().count(), cost.need())), room), x + RpgStyle.SLOT + 4, y + 13,
                cost.paid() ? RpgStyle.ENOUGH : RpgStyle.LACKING);
    }

    private void centered(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        var fitted = RpgStyle.fit(font, text, panelWidth - 2 * PADDING);
        graphics.text(font, fitted, x - font.width(fitted) / 2, y, color);
    }

    private static Component level(int level) {
        return Component.literal("+" + level);
    }

    private static Component attack(double value) {
        return Component.translatable("screen.rpgmod.smithing.attack", RpgStyle.number(value));
    }
}
