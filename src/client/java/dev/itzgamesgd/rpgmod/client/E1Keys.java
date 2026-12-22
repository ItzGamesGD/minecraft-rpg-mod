package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.core.CombatInput;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Experiment E1 keys: dodge (left Alt), parry (R), skills (Z, G, V). Each press sends {@code /rpgmod input ...}
 * to the server; the server ignores it when no E1 run is going. All keys can be changed under Controls.
 */
final class E1Keys {
    // GLFW key codes (the same numbers GLFW.GLFW_KEY_* uses).
    private static final int KEY_LEFT_ALT = 342;
    private static final int KEY_R = 82;
    private static final int KEY_Z = 90;
    private static final int KEY_G = 71;
    private static final int KEY_V = 86;

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(RpgIds.id("e1"));
    private static final Map<CombatInput, KeyMapping> KEYS = new EnumMap<>(CombatInput.class);

    private E1Keys() {
    }

    static void register() {
        add(CombatInput.DODGE, KEY_LEFT_ALT);
        add(CombatInput.PARRY, KEY_R);
        add(CombatInput.SKILL_1, KEY_Z);
        add(CombatInput.SKILL_2, KEY_G);
        add(CombatInput.SKILL_3, KEY_V);
        ClientTickEvents.END_CLIENT_TICK.register(E1Keys::tick);
    }

    private static void add(CombatInput input, int key) {
        KEYS.put(input, KeyMappingHelper.registerKeyMapping(new KeyMapping("key.rpgmod." + input.id(), key, CATEGORY)));
    }

    private static void tick(Minecraft client) {
        for (Map.Entry<CombatInput, KeyMapping> entry : KEYS.entrySet()) {
            while (entry.getValue().consumeClick()) {
                // Key mappings only fire while no screen is open, so a click here is always in game.
                if (client.player == null) {
                    continue;
                }
                int forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
                int strafe = (client.options.keyRight.isDown() ? 1 : 0) - (client.options.keyLeft.isDown() ? 1 : 0);
                client.player.connection.sendCommand(entry.getKey().command(forward, strafe));
            }
        }
    }
}
