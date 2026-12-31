package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The other of the two things something is put into, weapon and armor, small beside the one looked at: itself and what is in it (decision 0100). */
final class GearPlace extends AbstractButton {
    static final int HEIGHT = RpgStyle.SLOT + 6;
    static final int WIDTH = 2 * RpgStyle.SLOT + 8;

    private final ItemStack item;
    /** Draws what is in it, 16 x 16, if anything is. */
    private final BiConsumer<GuiGraphicsExtractor, int[]> inside;
    private final Runnable open;

    GearPlace(int x, int y, ItemStack item, Component name, BiConsumer<GuiGraphicsExtractor, int[]> inside, Runnable open) {
        super(x, y, WIDTH, HEIGHT, name);
        this.item = item;
        this.inside = inside;
        this.open = open;
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        sounds.play(SimpleSoundInstance.forUI(RpgSounds.CLICK.event(), 1.0F, 0.45F));
    }

    @Override
    public void onPress(InputWithModifiers input) {
        open.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY();
        RpgStyle.inset(graphics, x, y, WIDTH, HEIGHT);
        RpgStyle.slot(graphics, x + 3, y + 3, item);
        RpgStyle.slot(graphics, x + 5 + RpgStyle.SLOT, y + 3, ItemStack.EMPTY);
        inside.accept(graphics, new int[] {x + 9 + RpgStyle.SLOT, y + 7});
        if (isHoveredOrFocused()) graphics.outline(x, y, WIDTH, HEIGHT, RpgStyle.ACCENT);
        else graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + HEIGHT - 1, 0x50100C08);
        if (isHovered()) graphics.setTooltipForNextFrame(Minecraft.getInstance().font, getMessage(), mouseX, mouseY);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
