package dev.itzgamesgd.rpgmod.core.interact;

import java.util.Optional;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Whoever stands in the grass or behind flowers can be talked with all the same, and what lies there be looked into
 * (decision 0085). In vanilla a right click ends at the plant, which has no use for it, and grass grows where it likes.
 */
public final class Undergrowth {
    private Undergrowth() {
    }

    /** Hooks the Fabric events. Called once while the mod starts. */
    public static void install() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            // Some are there for one player only, and only the server can tell.
            if (!(player instanceof ServerPlayer)) return InteractionResult.PASS;
            return behind(player, hit).map(behind -> UseEntityCallback.EVENT.invoker().interact(player, level, hand, behind.getEntity(), behind)).orElse(InteractionResult.PASS);
        });
    }

    /** Who is clicked through a plant, if that is what was clicked. */
    public static Optional<EntityHitResult> behind(Player player, BlockHitResult hit) {
        return player.isSpectator() || !grows(player.level(), hit.getBlockPos()) ? Optional.empty() : Optional.ofNullable(behind(player, hit.getLocation()));
    }

    /** A plant one walks through. */
    private static boolean grows(Level level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return (state.getBlock() instanceof VegetationBlock || state.canBeReplaced()) && state.getCollisionShape(level, at).isEmpty();
    }

    /** What the player would have clicked without the plants. */
    private static EntityHitResult behind(Player player, Vec3 clicked) {
        Vec3 eyes = player.getEyePosition(), way = clicked.subtract(eyes);
        // Somebody who stands in the plant themselves clicks it right before their eyes.
        if (way.length() < 0.1) way = player.getLookAngle();
        Vec3 end = eyes.add(way.normalize().scale(player.entityInteractionRange()));
        end = player.level().clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        return ProjectileUtil.getEntityHitResult(player, eyes, end, new AABB(eyes, end).inflate(1), entity -> entity.isPickable() && (!(player instanceof ServerPlayer server) || entity.broadcastToPlayer(server)), eyes.distanceToSqr(end));
    }
}
