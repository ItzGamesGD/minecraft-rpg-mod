package dev.itzgamesgd.rpgmod.client.gear;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.gear.rune.RuneRequest;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

/** The key that opens the window to put a rune on the weapon in the hand. The game's own quick actions are on G too, but open nothing unless a server has some. */
public final class RuneKey {
    private static KeyMapping key;

    private RuneKey() {
    }

    /** Called once when the client starts. */
    public static void install(KeyMapping.Category category) {
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.rpgmod.runes", InputConstants.KEY_G, category));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (key.consumeClick()) {
                if (minecraft.player != null && ClientPlayNetworking.canSend(RuneRequest.TYPE)) ClientPlayNetworking.send(new RuneRequest());
            }
        });
    }

    static boolean is(KeyEvent event) {
        return key.matches(event);
    }
}
