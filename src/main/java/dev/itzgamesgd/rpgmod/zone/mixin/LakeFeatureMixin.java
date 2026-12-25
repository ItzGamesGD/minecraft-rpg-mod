package dev.itzgamesgd.rpgmod.zone.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.itzgamesgd.rpgmod.zone.structure.PlaceGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Vanilla's lava lakes come with its own biomes. A chunk that is finished after its neighbour may dig one into what
 * stands there already, so there is none where the layout has a place or a road (decision 0071).
 */
@Mixin(LakeFeature.class)
abstract class LakeFeatureMixin {
    @WrapMethod(method = "place")
    private boolean rpgmod$keepOffPlaces(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, Operation<Boolean> place) {
        return !PlaceGuard.lakeOnPlace(generator.getBiomeSource(), origin) && place.call(level, generator, random, origin);
    }
}
