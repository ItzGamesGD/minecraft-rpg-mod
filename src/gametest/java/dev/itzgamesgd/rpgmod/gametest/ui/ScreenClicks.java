package dev.itzgamesgd.rpgmod.gametest.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Presses buttons of mod screens the way a player does. */
public final class ScreenClicks {
    private ScreenClicks() {
    }

    /**
     * Clicks a button of a vanilla dialog by its translation key. Dialog buttons sit inside a scrolling list, which the
     * test API's button click does not look into.
     */
    public static void clickDialog(ClientGameTestContext context, String key) {
        double[] at = context.computeOnClient(c -> {
            AbstractWidget found = find(c.gui.screen(), key);
            if (found == null) throw new AssertionError("no dialog button " + key);
            double scale = c.getWindow().getGuiScale();
            return new double[] {(found.getX() + found.getWidth() / 2.0) * scale, (found.getY() + found.getHeight() / 2.0) * scale};
        });
        press(context, at);
    }

    /** Picks an answer in an NPC's dialogue by its text. */
    public static void talk(ClientGameTestContext context, String answer) {
        double[] at = context.computeOnClient(c -> {
            AbstractWidget found = findText(c.gui.screen(), answer);
            if (found == null) throw new AssertionError("no answer " + answer);
            double scale = c.getWindow().getGuiScale();
            return new double[] {(found.getX() + found.getWidth() / 2.0) * scale, (found.getY() + found.getHeight() / 2.0) * scale};
        });
        press(context, at);
    }

    private static AbstractWidget findText(ContainerEventHandler parent, String text) {
        for (var child : parent.children()) {
            if (child instanceof AbstractWidget w && w.getMessage().getString().equals(text)) return w;
            if (child instanceof ContainerEventHandler inner) {
                AbstractWidget found = findText(inner, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static AbstractWidget find(ContainerEventHandler parent, String key) {
        for (var child : parent.children()) {
            if (child instanceof AbstractWidget w && w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) return w;
            if (child instanceof ContainerEventHandler inner) {
                AbstractWidget found = find(inner, key);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void press(ClientGameTestContext context, double[] at) {
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    /** Moves the real cursor onto the button and clicks; the test API's own button click knows only vanilla buttons. */
    public static void click(ClientGameTestContext context, String label) {
        double[] at = context.computeOnClient(c -> {
            for (var child : c.gui.screen().children()) {
                if (child instanceof RpgButton b && b.getMessage().getString().equals(label)) {
                    double scale = c.getWindow().getGuiScale();
                    return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
                }
            }
            throw new AssertionError("no button " + label);
        });
        press(context, at);
    }
}
