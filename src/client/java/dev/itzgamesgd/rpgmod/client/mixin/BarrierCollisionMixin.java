package dev.itzgamesgd.rpgmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.itzgamesgd.rpgmod.client.zone.BarrierWalls;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Adds the barriers' columns to what the player's own movement runs into (decision 0039). */
@Mixin(Entity.class)
public abstract class BarrierCollisionMixin {
    @ModifyExpressionValue(method = "collide", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> rpgmod$barriers(List<VoxelShape> shapes, @Local(argsOnly = true) Vec3 movement) {
        return BarrierWalls.shapes((Entity) (Object) this, movement, shapes);
    }
}
