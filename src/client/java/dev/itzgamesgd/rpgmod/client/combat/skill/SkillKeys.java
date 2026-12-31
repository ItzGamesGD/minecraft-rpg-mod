package dev.itzgamesgd.rpgmod.client.combat.skill;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.combat.skill.SkillPress;
import dev.itzgamesgd.rpgmod.core.interact.Undergrowth;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The keys of the skills (decision 0101): the first on the right mouse button, the second on F, and the third by the first
 * while the second is held. All of them can be set to others, the third to one of its own.
 *
 * <p>The first two are the game's own keys for using something and for changing hands. With the class weapon in the hand they
 * belong to the skills, but whoever can be talked with and whatever can be opened comes before the first. Once they are set
 * to other keys they have nothing to do with the game's any more.
 */
public final class SkillKeys {
    // By new names, or a player's saved settings would still have them on Z, X and C.
    private static final KeyMapping FIRST = new KeyMapping("key.rpgmod.skill.1", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_RIGHT, MoveKeys.CATEGORY);
    private static final KeyMapping SECOND = new KeyMapping("key.rpgmod.skill.2", InputConstants.KEY_F, MoveKeys.CATEGORY);
    private static final KeyMapping THIRD = new KeyMapping("key.rpgmod.skill.3", InputConstants.UNKNOWN.getValue(), MoveKeys.CATEGORY);

    /** The second has been pressed, and will be cast once it is let go, unless the first comes before that. */
    private static boolean second;
    /** Nothing else has wanted the click since the last tick. */
    private static boolean unwanted;

    private SkillKeys() {
    }

    /** Called once when the client starts. */
    public static void install() {
        for (KeyMapping key : List.of(FIRST, SECOND, THIRD)) KeyMappingHelper.registerKeyMapping(key);
        // Before the game looks at its own keys.
        ClientTickEvents.START_CLIENT_TICK.register(minecraft -> {
            if (ours(minecraft) && SECOND.same(minecraft.options.keySwapOffhand)) while (minecraft.options.keySwapOffhand.consumeClick());
        });
        ClientTickEvents.END_CLIENT_TICK.register(SkillKeys::tick);
    }

    private static void tick(Minecraft minecraft) {
        boolean free = unwanted;
        unwanted = false;
        while (FIRST.consumeClick()) {
            if (together(minecraft)) {
                second = false;
                press(minecraft, 2);
            } else if (!shared(minecraft) || free) press(minecraft, 0);
        }
        while (SECOND.consumeClick()) {
            if (SECOND.same(minecraft.options.keySwapOffhand) && !ours(minecraft)) continue;
            if (THIRD.isUnbound()) second = true;
            else press(minecraft, 1);
        }
        while (THIRD.consumeClick()) press(minecraft, 2);
        if (minecraft.gui.screen() != null) second = false;
        // What is held down on its way to the third is not the second.
        if (second && !SECOND.isDown()) {
            second = false;
            press(minecraft, 1);
        }
    }

    private static void press(Minecraft minecraft, int slot) {
        if (minecraft.player != null && ClientPlayNetworking.canSend(SkillPress.TYPE)) ClientPlayNetworking.send(new SkillPress(slot));
    }

    /** With the class weapon of somebody who has skills. */
    private static boolean ours(Minecraft minecraft) {
        return minecraft.player != null && !minecraft.player.isSpectator() && SkillHud.INSTANCE.shown().isPresent() && ItemMarks.classWeapon(minecraft.player.getMainHandItem()).isPresent();
    }

    private static boolean shared(Minecraft minecraft) {
        return FIRST.same(minecraft.options.keyUse);
    }

    private static boolean together(Minecraft minecraft) {
        return THIRD.isUnbound() && SECOND.isDown() && (ours(minecraft) || !shared(minecraft));
    }

    /** Whether the game must not use anything now, because the click is half of the third skill. */
    public static boolean holdsUse(Minecraft minecraft) {
        return ours(minecraft) && shared(minecraft) && together(minecraft);
    }

    /** The game would now use what is in the hand, for nothing before has taken the click. True if it is a skill instead. */
    public static boolean takesUse(Minecraft minecraft) {
        if (!ours(minecraft) || !shared(minecraft) || wanted(minecraft)) return false;
        unwanted = true;
        return true;
    }

    /** Most who can be talked with only the server knows, so whoever is no enemy may be one of them. */
    private static boolean wanted(Minecraft minecraft) {
        return switch (minecraft.hitResult) {
            case EntityHitResult at -> !(at.getEntity() instanceof Enemy);
            case BlockHitResult at when at.getType() == HitResult.Type.BLOCK -> Dungeons.stone(minecraft.level, at.getBlockPos()) || Undergrowth.behind(minecraft.player, at).filter(behind -> !(behind.getEntity() instanceof Enemy)).isPresent();
            case null, default -> false;
        };
    }

    /** What a slot is on, one after the other to be pressed together. */
    public static List<KeyMapping> of(int slot) {
        return switch (slot) {
            case 0 -> List.of(FIRST);
            case 1 -> List.of(SECOND);
            default -> THIRD.isUnbound() ? List.of(SECOND, FIRST) : List.of(THIRD);
        };
    }
}
