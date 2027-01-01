package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** The region layout of the running world, read from the overworld's own biome source. */
public final class RpgWorld implements RegionLookup, PlaceLookup, TrailLookup {
    public static Optional<RegionLayout> layout(MinecraftServer server) {
        if (server.overworld().getChunkSource().getGenerator().getBiomeSource() instanceof RegionBiomeSource source) {
            return Optional.of(source.layout());
        }
        return Optional.empty();
    }

    public static Optional<RegionHit> hit(MinecraftServer server, double x, double z) {
        return layout(server).map(l -> l.at(x, z));
    }

    /** The places something is built on. The others are reserved. */
    static Set<String> builtPlaces(MinecraftServer server) {
        return SiteStructure.placesBuiltBy(server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).listElements());
    }

    /** The top block of a column's ground as the generator makes it, without what is built or grows on it. */
    static int ground(ServerLevel level, int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level,
                level.getChunkSource().randomState()) - 1;
    }

    /**
     * Room for a player on the ground of a place, as near to its middle as there is: solid below and two free blocks. The
     * middle itself may be the trunk of a tree or a wall. Falls back to the top of whatever stands there.
     */
    public static BlockPos standingSpot(ServerLevel level, int x, int z, int radius) {
        int ground = ground(level, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int r = 0; r <= radius; r++) {
            for (int a = 0; a < Math.max(1, r * 8); a++) {
                RegionLayout.Point p = RegionLayout.polar(180.0 + a * 45.0 / Math.max(1, r), r);
                for (int y = ground + 1; y <= ground + 3; y++) {
                    pos.set(x + (int) Math.round(p.x()), y, z + (int) Math.round(p.z()));
                    if (isFree(level, pos) && isFree(level, pos.above()) && level.getBlockState(pos.below()).isSolidRender()) return pos.immutable();
                }
            }
        }
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE);
    }

    @Override
    public Optional<String> regionAt(MinecraftServer server, int blockX, int blockZ) {
        return hit(server, blockX + 0.5, blockZ + 0.5).filter(RegionHit::inside).map(RegionHit::region);
    }

    @Override
    public Optional<Anchor> anchor(MinecraftServer server, String placeId) {
        return layout(server).flatMap(layout -> layout.places().stream().filter(p -> p.id().equals(placeId)).findFirst()
                .map(slot -> new Anchor(layout.centerOf(slot).blockX(), layout.centerOf(slot).blockZ(), layout.quarterTurns(slot))));
    }

    @Override
    public Optional<BlockPos> entrance(MinecraftServer server, String placeId) {
        return layout(server).flatMap(layout -> layout.places().stream().filter(p -> p.id().equals(placeId)).findFirst())
                .flatMap(slot -> anchor(server, placeId).map(at -> at.column(0, (int) (0.9 * slot.radius()))));
    }

    @Override
    public Optional<BlockPos> column(MinecraftServer server, String trailId, int at, int side) {
        return layout(server).flatMap(layout -> column(layout, trailId, at, side));
    }

    /** The same for a layout that no world has been made with. */
    public static Optional<BlockPos> column(RegionLayout layout, String trailId, int at, int side) {
        int point = (int) Math.round(at / Trail.STEP);
        return layout.trails().stream().filter(t -> t.id().equals(trailId) && point < t.way().size()).findFirst()
                .map(trail -> trail.beside(point, side)).map(p -> new BlockPos(p.blockX(), 0, p.blockZ()));
    }

    @Override
    public Optional<Next> toward(MinecraftServer server, BlockPos from, BlockPos to) {
        RegionLayout layout = layout(server).orElse(null);
        if (layout == null) return Optional.empty();
        // Within a town one sees where to go.
        Optional<String> place = layout.placeAt(from.getX(), from.getZ()).map(PlaceSlot::id);
        if (place.isPresent() && place.equals(layout.placeAt(to.getX(), to.getZ()).map(PlaceSlot::id))) return Optional.empty();
        return layout.roads().next(new RegionLayout.Point(from.getX(), from.getZ()), new RegionLayout.Point(to.getX(), to.getZ()))
                .map(next -> new Next(new BlockPos(next.at().blockX(), 0, next.at().blockZ()), next.rest()));
    }

    @Override
    public OptionalInt along(MinecraftServer server, String trailId, double x, double z, double within) {
        return layout(server).stream().flatMap(layout -> layout.trails().stream()).filter(t -> t.id().equals(trailId))
                .map(trail -> trail.nearest(x, z, within)).filter(Objects::nonNull).mapToInt(spot -> (int) Math.round(spot.along() * Trail.STEP)).findFirst();
    }

    @Override
    public List<String> regionIds(MinecraftServer server) {
        return layout(server).map(RegionLayout::regionIds).orElse(List.of());
    }
}
