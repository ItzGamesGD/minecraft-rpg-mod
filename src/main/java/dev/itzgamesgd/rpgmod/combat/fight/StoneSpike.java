package dev.itzgamesgd.rpgmod.combat.fight;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

/** Violet stone that shoots up out of the ground and sinks back into it (decision 0072). Only to be seen: the blow itself is the boss's. */
final class StoneSpike extends Display.BlockDisplay {
    private static final int RISES = 2;
    private static final int STANDS = 14;
    private static final int SINKS = 6;
    /** By night too, the color of it is what warns of the next one. */
    private static final Brightness GLOWS = new Brightness(12, 12);

    private final float turn;
    private final float wide;
    private final float high;

    private StoneSpike(ServerLevel level) {
        super(EntityTypes.BLOCK_DISPLAY, level);
        RandomSource random = getRandom();
        turn = random.nextFloat() * (float) Math.PI;
        wide = 1.1F + random.nextFloat() * 0.6F;
        high = 1.3F + random.nextFloat() * 0.9F;
        setBlockState(Blocks.AMETHYST_CLUSTER.defaultBlockState());
        setBrightnessOverride(GLOWS);
        reach(0.02F, 0);
    }

    /** On the ground next to there, unless it is too far above or below. */
    static void grow(ServerLevel level, Vec3 at) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).above().mutable();
        for (int i = 0; i < 4; i++, pos.move(0, -1, 0)) {
            VoxelShape ground = level.getBlockState(pos).getCollisionShape(level, pos);
            if (ground.isEmpty()) continue;
            if (i == 0) return; // inside of something
            StoneSpike spike = new StoneSpike(level);
            spike.setPos(at.x, pos.getY() + ground.max(Direction.Axis.Y), at.z);
            level.addFreshEntity(spike);
            return;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (tickCount == 1) reach(high, RISES);
        else if (tickCount == RISES + STANDS) reach(0.02F, SINKS);
        else if (tickCount >= RISES + STANDS + SINKS) discard();
    }

    private void reach(float now, int ticks) {
        setTransformationInterpolationDelay(0);
        setTransformationInterpolationDuration(ticks);
        setTransformation(new Transformation(new Matrix4f().rotateY(turn).scale(wide, now, wide).translate(-0.5F, 0, -0.5F)));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
