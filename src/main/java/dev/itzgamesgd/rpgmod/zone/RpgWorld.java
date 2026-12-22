package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/** The region layout of the running world, read from the overworld's own biome source. */
public final class RpgWorld implements RegionLookup {
    public static Optional<RegionLayout> layout(MinecraftServer server) {
        if (server.overworld().getChunkSource().getGenerator().getBiomeSource() instanceof RegionBiomeSource source) {
            return Optional.of(source.layout());
        }
        return Optional.empty();
    }

    public static Optional<RegionHit> hit(MinecraftServer server, double x, double z) {
        return layout(server).map(l -> l.at(x, z));
    }

    @Override
    public Optional<String> regionAt(MinecraftServer server, int blockX, int blockZ) {
        return hit(server, blockX + 0.5, blockZ + 0.5).filter(RegionHit::inside).map(RegionHit::region);
    }

    @Override
    public List<String> regionIds(MinecraftServer server) {
        return layout(server).map(RegionLayout::regionIds).orElse(List.of());
    }
}
