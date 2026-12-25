package dev.itzgamesgd.rpgmod.client.combat.skill;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.skill.SkillBar;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The skills to the left of the hotbar with their keys: dark with the seconds left while cooling down, blue while there
 * is not enough mana, and with the level that opens it while closed.
 */
public final class SkillHud implements HudElement {
    public static final SkillHud INSTANCE = new SkillHud();
    private static final int SIZE = 20;
    private static final int APART = SIZE + 1;
    private static final int HOTBAR_HALF = 91;
    private static final int DARK = 0xB0100C08;
    private static final int NO_MANA = 0x90102860;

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
        int left = graphics.guiWidth() / 2 - HOTBAR_HALF - 4 - RpgStyle.besideHotbar(HumanoidArm.LEFT) - count * APART;
        int mana = StatusHud.INSTANCE.shown().map(line -> line.mana()).orElse(0);
        for (int i = 0; i < count; i++) {
            slot(graphics, minecraft, bar.get().slots().get(i), MoveKeys.skill(i), left + i * APART, graphics.guiHeight() - SIZE - 1, mana, delta);
        }
    }

    private static void slot(GuiGraphicsExtractor graphics, Minecraft minecraft, SkillBar.Slot slot, Component key, int x, int y, int mana, DeltaTracker delta) {
        Font font = minecraft.font;
        RpgStyle.inset(graphics, x, y, SIZE, SIZE);
        RpgStyle.sprite(graphics, slot.icon(), x + 2, y + 2, 16, 16);
        if (slot.level() > 0) {
            graphics.fill(x + 2, y + 2, x + SIZE - 2, y + SIZE - 2, DARK);
            graphics.centeredText(font, Component.translatable("screen.rpgmod.skill.closed", slot.level()), x + SIZE / 2, y + 6, RpgStyle.TEXT_QUIET);
            return;
        }
        float left = slot.readyAt() - minecraft.level.getGameTime() - delta.getGameTimeDeltaPartialTick(false);
        if (left > 0 && slot.cooldown() > 0) {
            int height = Math.clamp(Math.round(16 * left / slot.cooldown()), 1, 16);
            graphics.fill(x + 2, y + SIZE - 2 - height, x + SIZE - 2, y + SIZE - 2, DARK);
            graphics.centeredText(font, Integer.toString((int) Math.ceil(left / 20)), x + SIZE / 2, y + 6, RpgStyle.TEXT);
            return;
        }
        if (mana < slot.mana()) graphics.fill(x + 2, y + 2, x + SIZE - 2, y + SIZE - 2, NO_MANA);
        graphics.text(font, key, x + SIZE - 1 - font.width(key), y + SIZE - 9, RpgStyle.TEXT);
    }
}
