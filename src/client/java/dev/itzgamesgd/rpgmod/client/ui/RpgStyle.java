package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.Locale;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * The look every mod screen shares: text colors and the sprites in {@code textures/gui/sprites}, which
 * {@code tools/ui/build.py} draws. A final set replaces the files under the same names.
 */
public final class RpgStyle {
    public static final int ACCENT = 0xFFFFD36B;
    public static final int TEXT = 0xFFF7EFDC;
    public static final int TEXT_QUIET = 0xFFC2B39A;
    public static final int ENOUGH = 0xFF9BE07A;
    public static final int LACKING = 0xFFFF7D6B;

    /** Width and height of {@link #slot}. */
    public static final int SLOT = 24;

    private static final String ELLIPSIS = "…";

    private RpgStyle() {
    }

    /** Draws a sprite at this size. Frames keep their corners; pictures are meant for their own size. */
    public static void sprite(GuiGraphicsExtractor graphics, String name, int x, int y, int width, int height) {
        sprite(graphics, RpgIds.id(name), x, y, width, height);
    }

    public static void sprite(GuiGraphicsExtractor graphics, Identifier name, int x, int y, int width, int height) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, name, x, y, width, height);
    }

    /** 9.5 as it is, 7.0 as 7. */
    public static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }

    /** A sunken field behind text or items. */
    public static void inset(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        sprite(graphics, "inset", x, y, width, height);
    }

    /** A currency's or material's picture, 16 x 16. */
    public static void good(GuiGraphicsExtractor graphics, Good good, int x, int y) {
        good.icon().ifPresentOrElse(icon -> sprite(graphics, icon, x, y, 16, 16), () -> graphics.fakeItem(good.item(), x, y));
    }

    /** 1,350 as it is, 12,340 as 12.3k, so that it stays short. */
    public static String amount(int count) {
        if (count < 10_000) return String.format(Locale.ROOT, "%,d", count);
        // Never more than there is.
        return count < 1_000_000 ? number(count / 100 / 10.0) + "k" : number(count / 100_000 / 10.0) + "m";
    }

    /** A slot with the item in it. It only shows: nothing can be put in or taken out. */
    public static void slot(GuiGraphicsExtractor graphics, int x, int y, ItemStack item) {
        sprite(graphics, "slot", x, y, SLOT, SLOT);
        graphics.fakeItem(item, x + 4, y + 4);
    }

    /** How much of this side of the hotbar the game itself uses: for the off hand, or for the attack indicator on the other side. */
    public static int besideHotbar(HumanoidArm side) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return 0;
        if (minecraft.player.getMainArm() != side) return minecraft.player.getOffhandItem().isEmpty() ? 0 : 29;
        return minecraft.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR ? 22 : 0;
    }

    /** The text, cut with an ellipsis if it is wider than {@code width}, so no language runs over its box. */
    public static FormattedCharSequence fit(Font font, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width(ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of(ELLIPSIS)));
    }
}
