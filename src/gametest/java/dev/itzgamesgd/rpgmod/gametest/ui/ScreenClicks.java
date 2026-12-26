package dev.itzgamesgd.rpgmod.gametest.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.gear.RuneEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Presses buttons of mod screens the way a player does. */
public final class ScreenClicks {
    private ScreenClicks() {
    }

    private static void press(ClientGameTestContext context, double[] at) {
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    /** A place in a rune window. */
    public static void rune(ClientGameTestContext context, String id) {
        press(context, context.computeOnClient(c -> {
            int[] at = c.gui.screen() instanceof RuneEquipScreen equip ? equip.middleOf(id) : ((RuneScreen) c.gui.screen()).middleOf(id);
            double scale = c.getWindow().getGuiScale();
            return new double[] {at[0] * scale, at[1] * scale};
        }));
    }

    /** Moves the real cursor onto the button and clicks; the test API's own button click knows only vanilla buttons. */
    public static void click(ClientGameTestContext context, String label) {
        click(context, label, 0);
    }

    /** With several of that name, the so manieth from the top. */
    public static void click(ClientGameTestContext context, String label, int which) {
        double[] at = context.computeOnClient(c -> {
            int before = 0;
            for (var child : c.gui.screen().children()) {
                if (child instanceof RpgButton b && b.getMessage().getString().equals(label) && before++ == which) {
                    double scale = c.getWindow().getGuiScale();
                    return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
                }
            }
            throw new AssertionError("no button " + label);
        });
        press(context, at);
    }
}
