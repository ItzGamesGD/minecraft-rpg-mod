package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Rotation;

/**
 * Where the reserved places of the RPG world stand (decision 0016), for features that put something at one. Published by
 * the zone feature. Empty in a world that is not the 'RPG' world type, and for a place the layout does not have.
 */
public interface PlaceLookup {
    /** The middle column of a place and how many quarter turns clockwise what is built there was turned. */
    record Anchor(int x, int z, int quarterTurns) {
        /**
         * The world column of a point written in the plan's own frame, as the structure was drawn: north at the top,
         * front to the south. The height is the caller's to find.
         */
        public BlockPos column(int dx, int dz) {
            Vec3i turned = new BlockPos(dx, 0, dz).rotate(Rotation.values()[quarterTurns]);
            return new BlockPos(x + turned.getX(), 0, z + turned.getZ());
        }

        /** The facing, as a yaw in degrees, of something that faces {@code yaw} in the plan. */
        public float yaw(float yaw) {
            return yaw + 90.0F * quarterTurns;
        }
    }

    Optional<Anchor> anchor(MinecraftServer server, String placeId);

    /** The column at its front where whoever comes along the road gets there. */
    default Optional<BlockPos> entrance(MinecraftServer server, String placeId) {
        return Optional.empty();
    }
}
