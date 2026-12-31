package dev.itzgamesgd.rpgmod.gametest.ui;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** The skills by their real keys (decision 0101): the right button, F, and the right button while F is held. */
public final class SkillInputs {
    private SkillInputs() {
    }

    /** @param slot counted from 0 */
    public static void press(ClientGameTestContext context, int slot) {
        switch (slot) {
            case 0 -> context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            case 1 -> {
                context.getInput().pressKey(InputConstants.KEY_F);
                // It is cast once the key is let go.
                context.waitTick();
            }
            default -> {
                context.getInput().holdKey(InputConstants.KEY_F);
                context.waitTick();
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                context.getInput().releaseKey(InputConstants.KEY_F);
            }
        }
    }
}
