package dev.itzgamesgd.rpgmod.zone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.itzgamesgd.rpgmod.zone.structure.PlaceGuard;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game has no hook for refusing one structure at one spot, and the RPG world uses vanilla's own generator class. A
 * refused structure is treated like one that found no fitting ground.
 */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    @Shadow
    @Final
    protected BiomeSource biomeSource;

    @ModifyExpressionValue(method = "tryGenerateStructure",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/Structure;generate"))
    private StructureStart rpgmod$keepOffPlaces(StructureStart start) {
        return PlaceGuard.keepOffPlaces(biomeSource, start);
    }
}
