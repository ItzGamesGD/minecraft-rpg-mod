package dev.itzgamesgd.rpgmod.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where someone of the story can stand and walk (decision 0057). */
final class Ground {
    /** How much higher or lower than that a spot may be. */
    private static final int SLOPE = 14;
    private static final double LONGEST = 128;
    /** As tall as a person, and there in a peaceful world too. */
    static final EntityType<?> PERSON = EntityTypes.WANDERING_TRADER;

    private Ground() {
    }

    /** The ground of a column if one can stand there: loaded, dry, and no tree or roof. */
    static Optional<Vec3> at(ServerLevel level, BlockPos column, double near) {
        if (!level.isPositionEntityTicking(column)) return Optional.empty();
        BlockPos feet = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        var below = level.getBlockState(feet.below());
        if (Math.abs(feet.getY() - near) > SLOPE || !below.getFluidState().isEmpty() || below.is(BlockTags.LOGS)) return Optional.empty();
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return Optional.empty();
        return Optional.of(on(level, feet));
    }

    private static Vec3 on(ServerLevel level, BlockPos feet) {
        return new Vec3(feet.getX() + 0.5, WalkNodeEvaluator.getFloorLevel(level, feet), feet.getZ() + 0.5);
    }

    /** Whether the player could see someone standing there if they looked that way. */
    static boolean sees(ServerPlayer player, Vec3 spot) {
        for (double height : new double[] {0.9, 1.7}) {
            HitResult hit = player.level().clip(new ClipContext(player.getEyePosition(), spot.add(0, height, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** Whether something is in the way of these eyes, and be it only flowers as high as a person. */
    static boolean hides(ServerLevel level, Vec3 eyes, Vec3 spot) {
        return BlockGetter.traverseBlocks(eyes, spot, level, (blocks, at) -> {
            BlockState state = blocks.getBlockState(at);
            VoxelShape shape = state.getBlock() instanceof DoublePlantBlock ? Shapes.block() : state.getCollisionShape(blocks, at);
            return shape.clip(eyes, spot, at) == null ? null : true;
        }, blocks -> false);
    }

    /** @param whole whether it leads all the way */
    record Way(List<Vec3> steps, boolean whole) {
    }

    /** The way on foot for a person. */
    static Way way(ServerLevel level, Vec3 from, Vec3 to) {
        return way(level, from, to, PERSON);
    }

    /** The way for one of these, who may need more room. The game only finds ways for mobs, so one that never joins the world looks for it. */
    static Way way(ServerLevel level, Vec3 from, Vec3 to, EntityType<?> walker) {
        if (!(walker.create(level, EntitySpawnReason.EVENT) instanceof Mob scout)) return new Way(List.of(), false);
        scout.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(LONGEST);
        scout.snapTo(from.x, from.y, from.z, 0, 0);
        scout.setOnGround(true);
        scout.getNavigation().updatePathfinderMaxVisitedNodes();
        Path path = scout.getNavigation().createPath(BlockPos.containing(to.x, to.y + 0.1, to.z), 1);
        if (path == null) return new Way(List.of(), false);
        List<Vec3> steps = new ArrayList<>();
        // The first is where they stand already.
        for (int i = 1; i < path.getNodeCount(); i++) steps.add(on(level, path.getNodePos(i)));
        return new Way(steps, path.canReach());
    }
}
