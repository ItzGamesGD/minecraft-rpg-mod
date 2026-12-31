package dev.itzgamesgd.rpgmod.zone.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A stone of the old elves on its foot: dark, or awake. Their light is that of the sea, not the violet of what has befallen them. */
record RuneStone(BlockPos at) {
    private static final int HIGH = 2;
    /** Notes that go together, whichever of them follows whichever. */
    private static final float[] NOTES = {0.75F, 0.84F, 1.0F, 1.12F, 1.26F, 1.5F, 1.68F, 2.0F};

    /** What one looks like to a client, which does not know where they stand. */
    static boolean looks(BlockState state) {
        return state.is(Blocks.CHISELED_STONE_BRICKS) || state.is(Blocks.SEA_LANTERN) || state.is(Blocks.DARK_PRISMARINE);
    }

    void build(ServerLevel level) {
        level.setBlock(at, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        light(level, false);
    }

    void light(ServerLevel level, boolean lit) {
        for (int y = 1; y <= HIGH; y++) {
            level.setBlock(at.above(y), (lit ? Blocks.SEA_LANTERN : Blocks.DARK_PRISMARINE).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    void sound(ServerLevel level, int note) {
        level.playSound(null, at, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 2.0F, NOTES[Math.min(note, NOTES.length - 1)]);
        level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 10, 0.5, 0.7, 0.5, 0.02);
    }

    boolean holds(BlockPos pos) {
        return pos.getX() == at.getX() && pos.getZ() == at.getZ() && pos.getY() >= at.getY() && pos.getY() <= at.getY() + HIGH;
    }
}
