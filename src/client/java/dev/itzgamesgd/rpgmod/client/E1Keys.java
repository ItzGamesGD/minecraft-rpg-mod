package dev.itzgamesgd.rpgmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.core.CombatInput;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Experiment E1 keys: dodge (left Alt), parry (R), skills (Z, G, V). Each press sends {@code /rpgmod input ...}
 * to the server; the server ignores it when no E1 run is going. All keys can be changed under Controls.
 */
final class E1Keys {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(RpgIds.id("e1"));
    private static final Map<CombatInput, KeyMapping> KEYS = new EnumMap<>(CombatInput.class);

    private E1Keys() {
    }

    static void register() {
        add(CombatInput.DODGE, GLFW.GLFW_KEY_LEFT_ALT);
        add(CombatInput.PARRY, GLFW.GLFW_KEY_R);
        add(CombatInput.SKILL_1, GLFW.GLFW_KEY_Z);
        add(CombatInput.SKILL_2, GLFW.GLFW_KEY_G);
        add(CombatInput.SKILL_3, GLFW.GLFW_KEY_V);
        ClientTickEvents.END_CLIENT_TICK.register(E1Keys::tick);
    }

    private static void add(CombatInput input, int key) {
        KEYS.put(input, KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rpgmod." + input.id(), InputConstants.Type.KEYSYM, key, CATEGORY)));
    }

    private static void tick(Minecraft client) {
        for (Map.Entry<CombatInput, KeyMapping> entry : KEYS.entrySet()) {
            while (entry.getValue().consumeClick()) {
                if (client.player == null || client.screen != null) {
                    continue;
                }
                int forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
                int strafe = (client.options.keyRight.isDown() ? 1 : 0) - (client.options.keyLeft.isDown() ? 1 : 0);
                client.player.connection.sendCommand(entry.getKey().command(forward, strafe));
            }
        }
    }
}
