package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeActionButton;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeAnimation;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeDevConfig;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeLayout;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeMode;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgePieceButton;
import dev.itzgamesgd.rpgmod.client.gear.forge.RuneForgeRenderer;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.smithing.Piece;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * The smithing screen: defaults to the full-screen Rune Forge scene ({@link ForgeMode#FORGE}) and can be toggled back
 * to the compact old panel via {@code /rpgmod ui smithing <forge|old>} while sharing the exact same server-driven
 * {@link SmithingView} state and action protocol.
 */
public final class SmithingScreen extends RpgScreen<SmithingView> {
    private static final int OLD_WIDTH = 250;
    private static final int WEAPON_HEIGHT = 68;
    private static final int OPENS_HEIGHT = 12;
    private static final int COST_HEIGHT = 28;
    private static final int BUTTON_HEIGHT = 24;
    private static final int GAP = 6;
    private static final int PIP = 11;

    private int rows = 1;
    private boolean opens;

    private final ForgeAnimation animation = new ForgeAnimation();
    private final long openedMs = Util.getMillis();
    private ForgeLayout layout;
    private ForgeActionButton forgeButton;
    private RpgButton classicButton;
    private final List<ForgePieceButton> pieceButtons = new ArrayList<>();
    private boolean draggingWeapon;
    private double lastDragX;
    private double lastDragY;
    private float userYaw;
    private float userPitch;
    private float frozenTimeSec = -1.0F;
    private boolean forceHoverForCapture;

    public SmithingScreen(ScreenType<SmithingView> type, SmithingView view) {
        super(type, view, Component.translatable("screen.rpgmod.smithing.title"),
                OLD_WIDTH, heightWith(costRows(view), view.opens().isPresent()));
    }

    private boolean isForgeMode() {
        return ForgeDevConfig.current() == ForgeMode.FORGE;
    }

    /** Called by {@link ForgeDevConfig} when {@code /rpgmod ui smithing <forge|old>} changes mode while open. */
    public void refreshMode() {
        animation.finishImmediately();
        animation.finishOpenImmediately();
        draggingWeapon = false;
        rebuildWidgets();
    }

    /** Exposes the animation clock for automated visual capture & skip tests. */
    public ForgeAnimation animation() {
        return animation;
    }

    /** What lies on the anvil, for tests that click. */
    public Piece shownPiece() {
        return values().piece();
    }

    public ItemStack shownItem() {
        return values().weapon();
    }

    /** Fixes clock/hover state deterministically for automated visual capture tests. */
    public void setCaptureOverrides(float fixedTimeSec, boolean forceButtonHover) {
        this.frozenTimeSec = fixedTimeSec;
        this.forceHoverForCapture = forceButtonHover;
    }

    private static int heightWith(int rows, boolean opens) {
        return HEADER + WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0) + rows * COST_HEIGHT + BUTTON_HEIGHT + 2 * GAP + 11 + PADDING;
    }

    private static int costRows(SmithingView view) {
        return Math.max(1, (view.costs().size() + 1) / 2);
    }

    @Override
    protected boolean drawFrame() {
        return !isForgeMode();
    }

    @Override
    protected int neededWidth() {
        return OLD_WIDTH;
    }

    @Override
    protected int neededHeight() {
        rows = Math.max(rows, costRows(values()));
        opens |= values().opens().isPresent();
        return heightWith(rows, opens);
    }

    @Override
    protected void onValuesChanged(SmithingView previous, SmithingView current) {
        if (previous == null || current == null) return;
        if (previous.piece() != current.piece() || !previous.core().equals(current.core())) {
            animation.finishImmediately();
            userYaw = userPitch = 0;
            return;
        }
        WeaponState before = previous.state();
        WeaponState after = current.state();
        if (!isForgeMode()) {
            // The hammer of the forge strikes at its own moment; the old window has none and sounds at once.
            if (after.tier() > before.tier() || after.level() > before.level()) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_USE, 1.2F, 0.6F));
            }
            return;
        }
        if (after.tier() > before.tier()) {
            animation.startBreakthrough(before, after, previous.weapon(), current.weapon());
        } else if (after.tier() == before.tier() && after.level() > before.level()) {
            animation.startEnhance(before, after, previous.weapon(), current.weapon());
        }
    }

    @Override
    protected void build() {
        SmithingView view = values();
        WeaponState state = view.state();
        boolean breaks = view.next().isPresent();
        Component label = view.finished() && view.core().isPresent() ? Component.translatable("screen.rpgmod.core.forged") : view.finished() ? Component.translatable("screen.rpgmod.smithing.maximum", state.level())
                : breaks ? Component.translatable("screen.rpgmod.smithing.break_through")
                : view.core().isPresent() ? Component.translatable("screen.rpgmod.smithing.core.forge")
                : Component.translatable(state.cracked() ? "screen.rpgmod.smithing.mend" : "screen.rpgmod.smithing.smith", state.level() + 1);
        Runnable submit = view.core().isPresent() ? () -> press(SmithingWindow.FORGE, view.core().get()) : () -> press(breaks ? SmithingWindow.BREAK_THROUGH : SmithingWindow.SMITH,
                Integer.toString(breaks ? state.tier() + 1 : state.level() + 1));

        forgeButton = null;
        classicButton = null;
        pieceButtons.clear();
        if (isForgeMode()) {
            layout = ForgeLayout.compute(width, height);
            forgeButton = new ForgeActionButton(layout.buttonX(), layout.buttonY(), layout.buttonW(), layout.buttonH(),
                    label, breaks, submit).enabled(view.ready());
            addRenderableWidget(forgeButton);
        } else {
            layout = null;
            classicButton = RpgButton.primary(left + PADDING, top + panelHeight - PADDING - BUTTON_HEIGHT,
                    panelWidth - 2 * PADDING, BUTTON_HEIGHT, label, submit).enabled(view.ready());
            addRenderableWidget(classicButton);
        }
        // The sword alone needs no choosing.
        int places = view.pieces().size() + (view.cores().isEmpty() ? 0 : 1);
        for (int i = 0; places > 1 && i < view.pieces().size(); i++) {
            SmithingView.Tab tab = view.pieces().get(i);
            piece(i, places, ForgePieceButton.Look.of(tab), view.core().isEmpty() && tab.piece() == view.piece(), () -> press(SmithingWindow.PIECE, tab.piece().getSerializedName()));
        }
        // Below them the boss cores: first the one on the anvil, or else one the smith has not worked yet.
        view.coreShown().or(() -> view.cores().stream().filter(core -> core.known().isPresent()).min(Comparator.comparing(SmithingView.Core::forged)))
                .ifPresent(core -> piece(places - 1, places, ForgePieceButton.Look.of(core), view.core().isPresent(), () -> press(SmithingWindow.CORE, core.id())));
        for (int i = 0; view.core().isPresent() && i < view.cores().size(); i++) {
            SmithingView.Core core = view.cores().get(i);
            int count = view.cores().size();
            ForgePieceButton button = new ForgePieceButton(layout != null ? layout.coreX(i, count) : left + panelWidth + 3,
                    layout != null ? layout.coreY(i, count) : top + HEADER + i * (ForgePieceButton.SIZE + 3),
                    ForgePieceButton.Look.of(core), view.core().get().equals(core.id()), () -> press(SmithingWindow.CORE, core.id()));
            button.active = core.known().isPresent();
            pieceButtons.add(button);
            addRenderableWidget(button);
        }
    }

    private void piece(int index, int count, ForgePieceButton.Look look, boolean chosen, Runnable choose) {
        ForgePieceButton button = new ForgePieceButton(layout != null ? layout.pieceX() : left - ForgePieceButton.SIZE - 3,
                layout != null ? layout.pieceY(index, count) : top + HEADER + index * (ForgePieceButton.SIZE + 3), look, chosen, choose);
        pieceButtons.add(button);
        addRenderableWidget(button);
    }

    /** The middle of a boss core's place in the window, or of the one that leads to them. For tests, which click there. */
    public int[] middleOfCore(Optional<String> id) {
        // Behind the pieces comes the place of the cores, and then each of them.
        int first = values().pieces().size();
        ForgePieceButton button = pieceButtons.get(first + id.map(core -> 1 + values().cores().stream().map(SmithingView.Core::id).toList().indexOf(core)).orElse(0));
        return new int[] {button.getX() + ForgePieceButton.SIZE / 2, button.getY() + ForgePieceButton.SIZE / 2};
    }

    /** The boss core on the anvil. */
    public Optional<SmithingView.Core> shownCore() {
        return values().coreShown();
    }

    @Override
    public void onClose() {
        if (!isForgeMode() || animation.isClosing()) {
            super.onClose();
            return;
        }
        animation.startClose();
    }

    @Override
    public void tick() {
        super.tick();
        if (isForgeMode() && animation.closeFinished()) {
            super.onClose();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (isForgeMode()) {
            if (animation.isClosing()) {
                super.onClose();
                return true;
            }
            boolean onActiveButton = forgeButton != null && forgeButton.active && forgeButton.isMouseOver(event.x(), event.y())
                    || pieceButtons.stream().anyMatch(button -> button.isMouseOver(event.x(), event.y()));
            // Click anywhere during opening skips open transition; clicking the active button still triggers it cleanly.
            if (animation.isOpening()) {
                animation.finishOpenImmediately();
                if (!onActiveButton) return true;
            }
            // Click anywhere during enhance/breakthrough skips animation immediately for snappy consecutive smithing.
            if (animation.isPlaying()) {
                RuneForgeRenderer.soundOfSkipping(animation);
                animation.finishImmediately();
                if (!onActiveButton) return true;
            }
            // Left-click drag inside the center stage rotates the 3D weapon model.
            if (event.button() == 0 && layout != null && layout.insideStage(event.x(), event.y()) && !onActiveButton) {
                draggingWeapon = true;
                lastDragX = event.x();
                lastDragY = event.y();
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (isForgeMode() && draggingWeapon) {
            double dx = event.x() - lastDragX;
            double dy = event.y() - lastDragY;
            lastDragX = event.x();
            lastDragY = event.y();
            userYaw = (userYaw + (float) dx * 0.9F) % 360.0F;
            userPitch = Mth.clamp(userPitch + (float) dy * 0.55F, -35.0F, 35.0F);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingWeapon) {
            draggingWeapon = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private float timeSec() {
        return frozenTimeSec >= 0.0F ? frozenTimeSec : (Util.getMillis() - openedMs) / 1000.0F;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        if (!isForgeMode()) return;
        if (layout == null || layout.screenW() != width || layout.screenH() != height) {
            layout = ForgeLayout.compute(width, height);
        }
        boolean hovered = forceHoverForCapture || (forgeButton != null && forgeButton.isVisuallyHovered());
        RuneForgeRenderer.drawBackdrop(graphics, layout, values(), animation, timeSec(), hovered);
    }

    @Override
    protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (!isForgeMode()) {
            drawClassicContent(graphics, mouseX, mouseY);
            return;
        }
        if (animation.closeFinished()) {
            super.onClose();
            return;
        }
        if (layout == null || layout.screenW() != width || layout.screenH() != height) {
            layout = ForgeLayout.compute(width, height);
        }
        float presence = animation.presence();
        float btnSlide = (1.0F - easeOutCubic(Mth.clamp((presence - 0.14F) / 0.44F, 0.0F, 1.0F))) * (layout.buttonH() + 14);
        if (forgeButton != null) {
            forgeButton.setPresentation(easeOutCubic(Mth.clamp((presence - 0.10F) / 0.36F, 0.0F, 1.0F)), btnSlide, forceHoverForCapture);
        }
        pieceButtons.forEach(button -> button.setPresence(presence));
        boolean hovered = forceHoverForCapture || (forgeButton != null && forgeButton.isVisuallyHovered());
        RuneForgeRenderer.tickSoundCues(animation);
        RuneForgeRenderer.drawScene(graphics, font, layout, values(), animation, timeSec(),
                userYaw, userPitch, mouseX, mouseY, hovered);
    }

    private static float easeOutCubic(float t) {
        t = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - t * t * t;
    }

    private void drawClassicContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        SmithingView view = values();
        int x = left + PADDING;
        int y = top + HEADER;
        int width = panelWidth - 2 * PADDING;
        int weaponHeight = WEAPON_HEIGHT + (opens ? OPENS_HEIGHT : 0);
        RpgStyle.inset(graphics, x, y, width, weaponHeight);
        int middle = x + width / 2;
        SmithingView.Core.Known core = view.coreShown().flatMap(SmithingView.Core::known).orElse(null);
        if (core != null) {
            weapon(graphics, middle - RpgStyle.SLOT / 2, y + 4, core.item(), mouseX, mouseY);
            int line = y + 31;
            for (FormattedCharSequence part : font.split(core.about(), width - 12)) {
                graphics.text(font, part, middle - font.width(part) / 2, line, RpgStyle.TEXT);
                line += 10;
            }
        } else if (view.finished()) {
            weapon(graphics, middle - RpgStyle.SLOT / 2, y + 6, view.weapon(), mouseX, mouseY);
            centered(graphics, Component.translatable("screen.rpgmod.smithing." + view.piece().gives().getSerializedName(), amount(view, view.amount())), middle, y + 36, RpgStyle.ACCENT);
        } else {
            weapon(graphics, middle - 62, y + 6, view.weapon(), mouseX, mouseY);
            RpgStyle.sprite(graphics, "arrow", middle - 11, y + 11, 22, 15);
            weapon(graphics, middle + 38, y + 6, view.next().orElse(view.weapon()), mouseX, mouseY);
            Component now = view.state().cracked() ? Component.translatable("screen.rpgmod.smithing.cracked") : level(view.state().level());
            centered(graphics, now, middle - 84, y + 14, view.state().cracked() ? RpgStyle.LACKING : RpgStyle.TEXT);
            centered(graphics, level(view.next().isPresent() ? 0 : view.state().level() + 1), middle + 80, y + 14, RpgStyle.ACCENT);
            centered(graphics, Component.translatable("screen.rpgmod.smithing." + view.piece().gives().getSerializedName() + "_change",
                            amount(view, view.amount()), amount(view, view.nextAmount())),
                    middle, y + 36, RpgStyle.TEXT);
        }
        if (view.next().isPresent()) centered(graphics, view.next().get().getHoverName(), middle, y + 50, RpgStyle.ACCENT);
        else if (core == null) steps(graphics, view, middle, y + weaponHeight - 18, width - 16);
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

    /** What a piece gives, as it is written: points of attack, or percent with a sign. */
    public static String amount(SmithingView view, double value) {
        String number = RpgStyle.number(value);
        return switch (view.piece().gives()) {
            case ATTACK -> number;
            case HEALTH -> (value > 0 ? "+" : "") + number + "%";
            case PROTECTION -> (value > 0 ? "-" : "") + number + "%";
        };
    }

    private static Component level(int level) {
        return Component.literal("+" + level);
    }
}
