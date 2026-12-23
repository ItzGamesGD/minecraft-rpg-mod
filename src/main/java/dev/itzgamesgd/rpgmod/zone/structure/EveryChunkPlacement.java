package dev.itzgamesgd.rpgmod.zone.structure;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/**
 * Asks the structures of a set in every chunk. For {@link SiteStructure}s with a {@code place}, which know themselves which
 * chunk is theirs. A random spread of spacing 1 would do the same, but then {@code /locate} walks through every chunk.
 */
public record EveryChunkPlacement() implements StructurePlacement {
    public static final MapCodec<EveryChunkPlacement> CODEC = MapCodec.unit(EveryChunkPlacement::new);

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int sourceX, int sourceZ) {
        return true;
    }

    @Override
    public MapCodec<EveryChunkPlacement> codec() {
        return CODEC;
    }
}
