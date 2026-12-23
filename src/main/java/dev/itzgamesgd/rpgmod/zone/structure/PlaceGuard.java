package dev.itzgamesgd.rpgmod.zone.structure;

import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Keeps structures that are not the mod's own, such as vanilla villages and outposts, off the places of the region layout
 * and the ground levelled for them, reserved places included (decision 0016), and off the trails (decision 0032). Elsewhere on the map they are left alone.
 */
public final class PlaceGuard {
    /** A road is never lower than the sea, so nothing whose top is under this comes near it. */
    private static final int UNDER_ANY_TRAIL = 48;

    private PlaceGuard() {
    }

    /** The structure about to start, or none if any part of it would come onto a place's ground. */
    public static StructureStart keepOffPlaces(BiomeSource biomes, StructureStart start) {
        if (!(biomes instanceof RegionBiomeSource source) || !start.isValid() || start.getStructure() instanceof SiteStructure) return start;
        return touchesPlace(source.layout(), start) ? StructureStart.INVALID_START : start;
    }

    private static boolean touchesPlace(RegionLayout layout, StructureStart start) {
        BoundingBox box = start.getBoundingBox();
        // The chunk it starts in counts too, even if its pieces lean out of it.
        int minX = Math.min(box.minX(), start.getChunkPos().getMinBlockX());
        int minZ = Math.min(box.minZ(), start.getChunkPos().getMinBlockZ());
        int maxX = Math.max(box.maxX(), start.getChunkPos().getMaxBlockX());
        int maxZ = Math.max(box.maxZ(), start.getChunkPos().getMaxBlockZ());
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point c = layout.centerOf(slot);
            double dx = c.x() - Math.clamp(c.x(), minX, maxX + 1.0);
            double dz = c.z() - Math.clamp(c.z(), minZ, maxZ + 1.0);
            if (Math.hypot(dx, dz) <= slot.range()) return true;
        }
        // Far under the ground a trail is nothing to it.
        if (box.maxY() < UNDER_ANY_TRAIL) return false;
        for (Trail trail : layout.trails()) {
            double wide = trail.width() / 2 + Trail.STEP;
            for (RegionLayout.Point p : trail.way()) {
                if (p.x() > minX - wide && p.x() < maxX + wide && p.z() > minZ - wide && p.z() < maxZ + wide) return true;
            }
        }
        return false;
    }
}
