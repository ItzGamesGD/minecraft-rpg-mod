package dev.itzgamesgd.rpgmod.zone.structure;

import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Keeps structures that are not the mod's own, such as vanilla villages and outposts, off the places of the region layout
 * and the ground levelled for them, reserved places included (decision 0016), and off the trails (decision 0032). Vanilla's lakes keep off them too (decision 0071). Elsewhere on the map they are left alone.
 */
public final class PlaceGuard {
    /** A road is never lower than the sea, so nothing whose top is under this comes near it. */
    private static final int UNDER_ANY_TRAIL = 48;
    /** How far a lake reaches from its middle, its rim included. */
    private static final int LAKE = 9;

    private PlaceGuard() {
    }

    /** The structure about to start, or none if any part of it would come onto a place's ground. */
    public static StructureStart keepOffPlaces(BiomeSource biomes, StructureStart start) {
        if (!(biomes instanceof RegionBiomeSource source) || !start.isValid() || start.getStructure() instanceof SiteStructure) return start;
        BoundingBox box = start.getBoundingBox();
        // The chunk it starts in counts too, even if its pieces lean out of it.
        int minX = Math.min(box.minX(), start.getChunkPos().getMinBlockX());
        int minZ = Math.min(box.minZ(), start.getChunkPos().getMinBlockZ());
        int maxX = Math.max(box.maxX(), start.getChunkPos().getMaxBlockX());
        int maxZ = Math.max(box.maxZ(), start.getChunkPos().getMaxBlockZ());
        return touchesPlace(source.layout(), minX, minZ, maxX, maxZ, box.maxY(), true) ? StructureStart.INVALID_START : start;
    }

    /** Whether one of vanilla's lakes, dug around this spot, would come onto a place's ground or a trail. Those far below do no harm. */
    public static boolean lakeOnPlace(BiomeSource biomes, BlockPos middle) {
        return biomes instanceof RegionBiomeSource source && lakeOnPlace(source.layout(), middle.getX(), middle.getY(), middle.getZ());
    }

    static boolean lakeOnPlace(RegionLayout layout, int x, int y, int z) {
        return y >= UNDER_ANY_TRAIL && touchesPlace(layout, x - LAKE, z - LAKE, x + LAKE, z + LAKE, y, false);
    }

    private static boolean touchesPlace(RegionLayout layout, int minX, int minZ, int maxX, int maxZ, int maxY, boolean structure) {
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point c = layout.centerOf(slot);
            double dx = c.x() - Math.clamp(c.x(), minX, maxX + 1.0);
            double dz = c.z() - Math.clamp(c.z(), minZ, maxZ + 1.0);
            if (Math.hypot(dx, dz) <= slot.range()) return true;
        }
        // Far under the ground a trail is nothing to it.
        if (maxY < UNDER_ANY_TRAIL) return false;
        for (Trail trail : layout.trails()) {
            double wide = Math.max(trail.width() / 2 + Trail.STEP, structure ? layout.quiet(trail) : 0);
            for (RegionLayout.Point p : trail.way()) {
                if (p.x() > minX - wide && p.x() < maxX + wide && p.z() > minZ - wide && p.z() < maxZ + wide) return true;
            }
        }
        return false;
    }
}
