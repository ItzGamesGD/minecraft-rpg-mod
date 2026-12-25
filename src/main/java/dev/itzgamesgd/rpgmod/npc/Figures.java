package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;

/** What the still figures of the world have in common, with a name or without. */
final class Figures {
    private static final double CHILD = 0.65;

    private Figures() {
    }

    /** Makes it unhurtable and gives it its looks. */
    static void dress(Mannequin figure, Optional<String> skin, Optional<Identifier> hand, boolean child) {
        CompoundTag data = new CompoundTag();
        data.putBoolean("immovable", true);
        data.putBoolean("hide_description", true);
        data.putBoolean("Invulnerable", true);
        skin.ifPresent(name -> {
            CompoundTag profile = new CompoundTag();
            profile.putString("texture", RpgIds.id("entity/npc/" + name).toString());
            profile.putString("model", "wide");
            data.put("profile", profile);
        });
        figure.load(TagValueInput.create(ProblemReporter.DISCARDING, figure.level().registryAccess(), data));
        hand.flatMap(BuiltInRegistries.ITEM::getOptional).ifPresent(item -> figure.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item)));
        if (child) figure.getAttribute(Attributes.SCALE).setBaseValue(CHILD);
    }

    /** The yaw from one to the other. */
    static float toward(Entity from, double x, double z) {
        return (float) (Mth.atan2(z - from.getZ(), x - from.getX()) * Mth.RAD_TO_DEG) - 90;
    }

    /** Turns the head a little further toward someone in front of a body that faces that way, or back again. */
    static void look(Mannequin figure, float body, Player at) {
        float wanted = body;
        if (at != null) {
            float turn = Mth.wrapDegrees(toward(figure, at.getX(), at.getZ()) - body);
            // Behind its back it does not notice.
            if (Math.abs(turn) < 100) wanted = body + Mth.clamp(turn, -70, 70);
        }
        figure.setYHeadRot(Mth.approachDegrees(figure.getYHeadRot(), wanted, 25));
    }
}
