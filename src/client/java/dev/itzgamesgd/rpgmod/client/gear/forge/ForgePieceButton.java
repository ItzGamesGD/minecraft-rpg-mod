package dev.itzgamesgd.rpgmod.client.gear.forge;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** One of the pieces beside the anvil: the weapon, or a piece of armor (decision 0096). Pressing it puts it on the anvil. */
public final class ForgePieceButton extends AbstractButton {
    /** The item with a rim around it. */
    public static final int SIZE = 20;

    private final Look look;
    private final boolean chosen;
    private final Runnable onPress;
    private float presence = 1.0F;

    /**
     * @param item  empty for a boss core nobody has seen yet
     * @param badge in its corner, such as "+3"
     * @param open  whether the smith already works on it
     */
    public record Look(ItemStack item, Component name, String badge, int badgeColor, boolean open) {
        public static Look of(SmithingView.Tab tab) {
            return new Look(tab.item(), tab.item().getHoverName(), tab.state().level() > 0 ? "+" + tab.state().level() : "", RpgStyle.TEXT, tab.open());
        }

        /** Of a boss core: a tick once it is worked. */
        public static Look of(SmithingView.Core core) {
            return new Look(core.known().map(SmithingView.Core.Known::item).orElse(ItemStack.EMPTY), core.known().map(known -> known.item().getHoverName())
                    .orElse(Component.translatable("screen.rpgmod.core.unknown")), core.forged() ? "✔" : "", RpgStyle.ENOUGH, true);
        }
    }

    public ForgePieceButton(int x, int y, Look look, boolean chosen, Runnable onPress) {
        super(x, y, SIZE, SIZE, look.name());
        this.look = look;
        this.chosen = chosen;
        this.onPress = onPress;
    }

    public void setPresence(float presence) {
        this.presence = Mth.clamp(presence, 0.0F, 1.0F);
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        if (!chosen) sounds.play(SimpleSoundInstance.forUI(RpgSounds.CLICK.event(), 1.05F, 0.45F));
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (!chosen) onPress.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Items cannot fade, so it comes at once when the panels are nearly there.
        if (presence < 0.6F) return;
        int x = getX(), y = getY();
        graphics.fill(x, y, x + SIZE, y + SIZE, 0xD0100C1A);
        int rim = chosen ? 0xFFF2D492 : isHoveredOrFocused() ? 0xFFB89452 : 0xFF5A4A38;
        graphics.outline(x, y, SIZE, SIZE, rim);
        if (chosen) graphics.outline(x - 1, y - 1, SIZE + 2, SIZE + 2, 0x70F2D492);
        Font font = Minecraft.getInstance().font;
        if (look.item().isEmpty()) graphics.text(font, "?", x + (SIZE - font.width("?")) / 2 + 1, y + 6, RpgStyle.TEXT_QUIET);
        else graphics.item(look.item(), x + 2, y + 2);
        if (!look.open()) {
            graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0x90100C1A);
            lock(graphics, x + SIZE - 5, y + SIZE - 6);
        } else if (!look.badge().isEmpty()) {
            graphics.text(font, look.badge(), x + SIZE - font.width(look.badge()), y + SIZE - font.lineHeight + 1, look.badgeColor());
        }
        if (isHovered()) graphics.setTooltipForNextFrame(font, look.name(), mouseX, mouseY);
    }

    private static void lock(GuiGraphicsExtractor graphics, int x, int y) {
        int metal = ARGB.color(255, 0xD8, 0xC4, 0x90);
        graphics.outline(x - 2, y - 4, 4, 5, metal);
        graphics.fill(x - 3, y - 1, x + 3, y + 4, metal);
        graphics.fill(x, y + 1, x + 1, y + 2, 0xFF100C1A);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
