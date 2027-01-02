package dev.itzgamesgd.rpgmod.client.combat.skill;

import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.ui.Rings;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.skill.SkillBar;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The skills as rings in the bottom right corner with their keys. While one cools down its ring fills again clockwise
 * (decision 0065); it is blue while there is not enough mana, and shows the level that opens it while closed. While a second
 * press would do more it beats (decision 0103).
 */
public final class SkillHud implements HudElement {
    public static final SkillHud INSTANCE = new SkillHud();
    private static final int APART = Rings.SIZE + 4;
    private static final int EDGE = 6;
    private static final int HOTBAR_HALF = 91;
    /** Above the two bars, where the screen is too narrow for the corner. */
    private static final int RAISED = 42;
    private static final int DARK = 0xB8100C08;
    private static final int HALF_DARK = 0x70100C08;
    private static final int NO_MANA = 0x90102860;
    /** How long it shines once it is ready, in ticks. */
    private static final int READY = 8;

    private Optional<SkillBar> bar = Optional.empty();

    private SkillHud() {
    }

    /** What the server says they are now. */
    public void show(Optional<SkillBar> now) {
        bar = now;
    }

    /** What is on the screen, for tests. */
    public Optional<SkillBar> shown() {
        return bar;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (bar.isEmpty() || minecraft.player == null || minecraft.player.isSpectator()) return;
        int count = bar.get().slots().size();
        int left = graphics.guiWidth() - EDGE - count * APART + APART - Rings.SIZE;
        boolean narrow = left < graphics.guiWidth() / 2 + HOTBAR_HALF + 3 + RpgStyle.besideHotbar(HumanoidArm.RIGHT);
        int top = graphics.guiHeight() - Rings.HEIGHT - 2 - (narrow ? RAISED : 0);
        int mana = StatusHud.INSTANCE.shown().map(line -> line.mana()).orElse(0);
        for (int i = 0; i < count; i++) slot(graphics, minecraft, bar.get().slots().get(i), SkillKeys.of(i), left + i * APART, top, mana, delta);
    }

    private static void slot(GuiGraphicsExtractor graphics, Minecraft minecraft, SkillBar.Slot slot, List<KeyMapping> keys, int x, int y, int mana, DeltaTracker delta) {
        Font font = minecraft.font;
        float left = slot.readyAt() - minecraft.level.getGameTime() - delta.getGameTimeDeltaPartialTick(false);
        boolean cooling = left > 0 && slot.cooldown() > 0;
        boolean usable = slot.again() || slot.level() == 0 && !cooling && mana >= slot.mana();
        RpgStyle.sprite(graphics, usable ? "ring_ready" : "ring", x, y, Rings.SIZE, Rings.SIZE);
        RpgStyle.sprite(graphics, slot.icon(), x + 7, y + 7, 16, 16);
        if (slot.level() != 0) {
            Rings.band(graphics, x, y, 0, Rings.FIELD, 0, 1, DARK);
            // Below zero: the level is there, but nobody has taught it yet (decision 0111).
            Component closed = slot.level() > 0 ? Component.translatable("screen.rpgmod.skill.closed", slot.level()) : Component.translatable("screen.rpgmod.skill.unlearned");
            graphics.centeredText(font, closed, x + Rings.SIZE / 2, y + 11, RpgStyle.TEXT_QUIET);
            return;
        }
        if (slot.again()) {
            // Now is the time to press it a second time.
            double beat = 0.5 + 0.5 * Math.sin((minecraft.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false)) * 0.9);
            Rings.band(graphics, x, y, Rings.FIELD - 1, Rings.RIM + 1, 0, 1, (int) (110 + 145 * beat) << 24 | 0xFFF3C8);
        } else if (cooling) {
            double done = Math.clamp(1 - left / slot.cooldown(), 0, 1);
            // The seconds have to be readable on the part that is back, too.
            Rings.band(graphics, x, y, 0, Rings.FIELD, 0, done, HALF_DARK);
            Rings.band(graphics, x, y, 0, Rings.FIELD, done, 1, DARK);
            Rings.band(graphics, x, y, Rings.FIELD + 0.6, Rings.RIM, 0, done, RpgStyle.ACCENT);
            graphics.centeredText(font, Integer.toString((int) Math.ceil(left / 20)), x + Rings.SIZE / 2, y + 11, RpgStyle.TEXT);
        } else if (mana < slot.mana()) {
            Rings.band(graphics, x, y, 0, Rings.FIELD, 0, 1, NO_MANA);
        } else if (slot.readyAt() > 0 && left > -READY) {
            Rings.band(graphics, x, y, 0, Rings.RIM, 0, 1, Math.round(170 * (1 + left / READY)) << 24 | 0xFFF3C8);
        }
        Rings.keys(graphics, font, keys, x, y);
    }
}
