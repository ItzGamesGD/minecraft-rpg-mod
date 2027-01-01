package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.combat.skill.SkillMotion;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/** Who is in the middle of a skill, and how far: their body, and the weapon in one's own hand, go through it (decision 0101). */
public final class SkillPoses {
    private record Going(SkillMotion motion, float since) {
        float t() {
            return FightEffects.now() - since;
        }
    }

    private static final Map<Integer, Going> GOING = new HashMap<>();

    private SkillPoses() {
    }

    /** Called once when the client starts. */
    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(SkillMotion.TYPE, (motion, context) -> {
            GOING.values().removeIf(old -> old.t() < 0 || old.t() > old.motion.ticks());
            GOING.put(motion.entity(), new Going(motion, FightEffects.now()));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> GOING.clear());
    }

    /** The blade upright before the face, while a rune goes into it (decision 0104). It flashes at the strike. */
    public static void kindle(int entity, int strike, int ticks) {
        GOING.put(entity, new Going(new SkillMotion(entity, SkillMotion.Kind.KINDLE, List.of(strike), ticks), FightEffects.now()));
    }

    private static Optional<Going> of(int entity) {
        return Optional.ofNullable(GOING.get(entity)).filter(going -> going.t() >= 0 && going.t() < going.motion.ticks() && !landed(entity, going));
    }

    /** Whoever has jumped is done with it once they stand again, however long it could have been. */
    private static boolean landed(int entity, Going going) {
        if (going.motion.kind() != SkillMotion.Kind.RISE || going.t() < going.motion.strike() + 6) return false;
        ClientLevel level = Minecraft.getInstance().level;
        Entity who = level == null ? null : level.getEntity(entity);
        return who == null || who.onGround();
    }

    /** After the game has posed them. */
    public static void pose(HumanoidModel<?> model, int entity) {
        of(entity).ifPresent(going -> Stances.skill(model, going.motion, going.t()));
    }

    /** The same for the weapon in their hand. */
    public static void hand(PoseStack pose, int entity) {
        of(entity).ifPresent(going -> Stances.hand(pose, going.motion, going.t()));
    }

    private static Optional<Going> own() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? Optional.empty() : of(minecraft.player.getId());
    }

    /** Whether the player themselves is in a skill. */
    public static boolean busy() {
        return own().isPresent();
    }

    /** Moves the weapon in the player's own hand as their skill does. */
    public static void held(PoseStack pose, int side) {
        own().ifPresent(one -> HeldCut.apply(pose, one.motion, one.t(), side));
    }
}
