package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.zone.world.LandmarkLakeFeature;
import dev.itzgamesgd.rpgmod.zone.world.LayoutFunction;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import dev.itzgamesgd.rpgmod.zone.world.RegionBorderFeature;
import dev.itzgamesgd.rpgmod.zone.world.RegionTerrain;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Zones (decisions 0012 to 0014): the 'RPG' world type with its region layout and terrain, visible region borders, the zone registry
 * of reserved places, and {@link RegionLookup} for other features.
 */
public final class ZoneModule implements RpgModule {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/zone");
    public static final ResourceKey<PlacedFeature> BORDER_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("region_border"));
    public static final ResourceKey<PlacedFeature> LAKE_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("landmark_lake"));

    @Override
    public String id() {
        return "zone";
    }

    @Override
    public void initialize(RpgServices services) {
        Registry.register(BuiltInRegistries.BIOME_SOURCE, RpgIds.id("region_layout"), RegionBiomeSource.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, RpgIds.id("region_border"), RegionBorderFeature.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, RpgIds.id("landmark_lake"), LandmarkLakeFeature.CODEC);
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, RpgIds.id("regions"), RegionTerrain.CODEC);
        LayoutFunction.register();
        // By tag, not foundInOverworld(): that one only sees the minecraft:overworld dimension. Both features do nothing
        // in a world without a region layout.
        Predicate<BiomeSelectionContext> overworld = BiomeSelectors.tag(BiomeTags.IS_OVERWORLD);
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.RAW_GENERATION, BORDER_FEATURE);
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.RAW_GENERATION, LAKE_FEATURE);
        services.register(RegionLookup.class, new RpgWorld());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> RpgWorld.layout(server).ifPresent(layout -> {
            int added = ZoneRegistry.of(server).seed(layout);
            LOGGER.info("RPG world: map radius {}, {} regions, {} places recorded ({} new)", layout.radius(),
                    layout.regionIds().size(), ZoneRegistry.of(server).places().size(), added);
        }));
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                ZoneCommands.register(dispatcher, services));
    }
}
