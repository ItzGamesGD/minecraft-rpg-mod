package dev.itzgamesgd.rpgmod.client.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.combat.skill.SkillPress;
import dev.itzgamesgd.rpgmod.combat.status.StatusRequest;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** The keys of dodge, parry, the skills and the status window. They only tell the server that they were pressed, and which way the player walks. */
public final class MoveKeys {
    /** All keys of the mod stand together in the options. */
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(RpgIds.id("moves"));
    private static final KeyMapping DODGE = new KeyMapping("key.rpgmod.dodge", InputConstants.KEY_LALT, CATEGORY);
    private static final KeyMapping PARRY = new KeyMapping("key.rpgmod.parry", InputConstants.KEY_R, CATEGORY);
    private static final KeyMapping STATUS = new KeyMapping("key.rpgmod.status", InputConstants.KEY_K, CATEGORY);

    /** One for each slot. */
    private static final List<KeyMapping> SKILLS = List.of(skill(1, InputConstants.KEY_Z), skill(2, InputConstants.KEY_X), skill(3, InputConstants.KEY_C));

    private MoveKeys() {
    }

    private static KeyMapping skill(int number, int key) {
        return new KeyMapping("key.rpgmod.skill_" + number, key, CATEGORY);
    }

    /** Called once when the client starts. */
    public static void install() {
        KeyMappingHelper.registerKeyMapping(DODGE);
        KeyMappingHelper.registerKeyMapping(PARRY);
        KeyMappingHelper.registerKeyMapping(STATUS);
        SKILLS.forEach(KeyMappingHelper::registerKeyMapping);
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (DODGE.consumeClick()) press(minecraft, false);
            while (PARRY.consumeClick()) press(minecraft, true);
            for (int slot = 0; slot < SKILLS.size(); slot++) {
                while (SKILLS.get(slot).consumeClick()) {
                    if (minecraft.player != null && ClientPlayNetworking.canSend(SkillPress.TYPE)) ClientPlayNetworking.send(new SkillPress(slot));
                }
            }
            while (STATUS.consumeClick()) {
                if (minecraft.player != null && ClientPlayNetworking.canSend(StatusRequest.TYPE)) ClientPlayNetworking.send(new StatusRequest());
            }
        });
    }

    /** What the key is called, as the player has set it. */
    public static Component dodge() {
        return DODGE.getTranslatedKeyMessage();
    }

    public static Component parry() {
        return PARRY.getTranslatedKeyMessage();
    }

    public static Component skill(int slot) {
        return SKILLS.get(slot).getTranslatedKeyMessage();
    }

    public static Component status() {
        return STATUS.getTranslatedKeyMessage();
    }

    public static boolean isStatus(KeyEvent event) {
        return STATUS.matches(event);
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
