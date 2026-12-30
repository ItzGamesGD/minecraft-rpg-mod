package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Violet stone that shoots out of a floor with nobody there to call it (decision 0093). One gets through it like through any blow: by a dodge in time, or by not being there. */
public final class FloorSpikes {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, RpgIds.id("stone_spikes"));
    /** One of them for so many blocks of floor. */
    private static final double THIN = 1.6;

    private FloorSpikes() {
    }

    /** Red on the floor, which fills up along the longer side. */
    public static void warn(ServerLevel level, AABB floor, int ticks) {
        boolean alongX = floor.getXsize() > floor.getZsize();
        Vec3 from = alongX ? new Vec3(floor.minX, floor.minY, floor.getCenter().z) : new Vec3(floor.getCenter().x, floor.minY, floor.minZ);
        new GroundMark(-1, true, from, alongX ? -90 : 0, (float) (alongX ? floor.getXsize() : floor.getZsize()), (float) (alongX ? floor.getZsize() : floor.getXsize()), ticks, 0).show(level);
    }

    public static void shoot(ServerLevel level, List<AABB> floors, double damage, List<ServerPlayer> players) {
        for (AABB floor : floors) {
            int many = (int) Math.ceil(floor.getXsize() * floor.getZsize() / THIN);
            for (int i = 0; i < many; i++) {
                Attacking.stone(level, new Vec3(floor.minX + 0.3 + level.getRandom().nextDouble() * (floor.getXsize() - 0.6), floor.minY, floor.minZ + 0.3 + level.getRandom().nextDouble() * (floor.getZsize() - 0.6)), 0.3);
            }
        }
        DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE));
        for (ServerPlayer player : players) {
            RpgSounds.STONE.play(level, player.position(), SoundSource.HOSTILE, 0.8, 0.95);
            if (player.isAlive() && floors.stream().anyMatch(floor -> floor.setMaxY(floor.minY + 2).contains(player.position()))) player.hurtServer(level, source, (float) damage);
        }
    }
}
