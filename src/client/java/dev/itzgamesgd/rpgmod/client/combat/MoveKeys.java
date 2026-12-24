package dev.itzgamesgd.rpgmod.client.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/** The keys of dodge and parry. They only tell the server that they were pressed, and which way the player walks. */
public final class MoveKeys {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(RpgIds.id("moves"));
    private static final KeyMapping DODGE = new KeyMapping("key.rpgmod.dodge", InputConstants.KEY_LALT, CATEGORY);
    private static final KeyMapping PARRY = new KeyMapping("key.rpgmod.parry", InputConstants.KEY_R, CATEGORY);

    private MoveKeys() {
    }

    /** Called once when the client starts. */
    public static void install() {
        KeyMappingHelper.registerKeyMapping(DODGE);
        KeyMappingHelper.registerKeyMapping(PARRY);
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (DODGE.consumeClick()) press(minecraft, false);
            while (PARRY.consumeClick()) press(minecraft, true);
        });
    }

    private static void press(Minecraft minecraft, boolean parry) {
        if (minecraft.player == null || !ClientPlayNetworking.canSend(MovePress.TYPE)) return;
        Options keys = minecraft.options;
        ClientPlayNetworking.send(new MovePress(parry, way(keys.keyUp, keys.keyDown), way(keys.keyRight, keys.keyLeft)));
    }

    private static int way(KeyMapping one, KeyMapping other) {
        return (one.isDown() ? 1 : 0) - (other.isDown() ? 1 : 0);
    }
}
