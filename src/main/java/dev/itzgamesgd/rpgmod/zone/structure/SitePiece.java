package dev.itzgamesgd.rpgmod.zone.structure;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** A whole {@link SiteStructure} as one piece. Each chunk places its share of the templates and the foundation under them. */
public final class SitePiece extends StructurePiece {
    /** How far down the foundation follows a slope or a cave before it gives up. */
    private static final int FOUNDATION_DEPTH = 24;

    private static StructurePieceType type;

    private final Identifier site;
    private final BlockPos middle;
    private final Rotation rotation;

    SitePiece(Identifier site, SiteStructure structure, BlockPos middle, Rotation rotation) {
        super(type, 0, box(structure, middle, rotation));
        this.site = site;
        this.middle = middle;
        this.rotation = rotation;
    }

    private SitePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(type, tag);
        this.site = Identifier.parse(tag.getStringOr("Site", ""));
        this.middle = tag.read("Middle", BlockPos.CODEC).orElseThrow();
        this.rotation = tag.read("Rotation", Rotation.CODEC).orElse(Rotation.NONE);
    }

    static void register() {
        type = Registry.register(BuiltInRegistries.STRUCTURE_PIECE, RpgIds.id("site"), SitePiece::new);
    }

    /** Starts above the ground layer: the game shapes the terrain around a piece to meet the bottom of its box. */
    private static BoundingBox box(SiteStructure structure, BlockPos middle, Rotation rotation) {
        Vec3i min = structure.min();
        Vec3i size = structure.size();
        BlockPos a = turn(new Vec3i(min.getX(), 1, min.getZ()), rotation).offset(middle);
        BlockPos b = turn(new Vec3i(min.getX() + size.getX() - 1, Math.max(1, min.getY() + size.getY() - 1),
                min.getZ() + size.getZ() - 1), rotation).offset(middle);
        return BoundingBox.fromCorners(a, b);
    }

    private static BlockPos turn(Vec3i offset, Rotation rotation) {
        return StructureTemplate.transform(new BlockPos(offset.getX(), offset.getY(), offset.getZ()), Mirror.NONE, rotation, BlockPos.ZERO);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Site", site.toString());
        tag.store("Middle", BlockPos.CODEC, middle);
        tag.store("Rotation", Rotation.CODEC, rotation);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBB, ChunkPos chunkPos, BlockPos referencePos) {
        Structure found = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(site);
        MinecraftServer server = level.getServer();
        // A half-built structure whose files have been taken out of the mod since is left as it is.
        if (!(found instanceof SiteStructure structure) || server == null) return;
        StructureTemplateManager templates = server.getStructureTemplateManager();
        // Neighbouring chunks may not be there yet, so fences and stairs are joined up afterwards, not while placing.
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setBoundingBox(chunkBB)
                .setIgnoreEntities(true).setKnownShape(true);
        for (SiteStructure.Part part : structure.parts()) {
            BlockPos at = middle.offset(turn(part.offset(), rotation));
            StructureTemplate template = templates.getOrCreate(part.template());
            if (template.getBoundingBox(settings, at).intersects(chunkBB)) template.placeInWorld(level, at, at, settings, random, 2);
        }
        layFoundation(level, templates, structure.foundation(), settings);
        joinUpLater(level, structure, chunkBB);
    }

    private void layFoundation(WorldGenLevel level, StructureTemplateManager templates, SiteStructure.Foundation foundation,
                               StructurePlaceSettings settings) {
        BlockPos at = middle.offset(turn(foundation.part().offset(), rotation));
        BlockState state = foundation.block().defaultBlockState();
        for (StructureTemplate.StructureBlockInfo top : templates.getOrCreate(foundation.part().template())
                .filterBlocks(at, settings, foundation.block())) {
            BlockPos.MutableBlockPos pos = top.pos().mutable();
            for (int i = 0; i < FOUNDATION_DEPTH && pos.getY() > level.getMinY(); i++) {
                BlockState there = level.getBlockState(pos);
                if (!there.canBeReplaced() && there.getFluidState().isEmpty()) break;
                level.setBlock(pos, state, 2);
                pos.move(0, -1, 0);
            }
        }
    }

    /** Marks what depends on its neighbours; the game settles those once all chunks around them exist. */
    private void joinUpLater(WorldGenLevel level, SiteStructure structure, BoundingBox chunkBB) {
        int bottom = middle.getY() + structure.min().getY();
        int top = boundingBox.maxY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Math.max(chunkBB.minX(), boundingBox.minX()); x <= Math.min(chunkBB.maxX(), boundingBox.maxX()); x++) {
            for (int z = Math.max(chunkBB.minZ(), boundingBox.minZ()); z <= Math.min(chunkBB.maxZ(), boundingBox.maxZ()); z++) {
                ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
                for (int y = bottom; y <= top; y++) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    if (state.isAir() || state.isSolidRender() || state.getBlock() instanceof LeavesBlock
                            || state.getBlock() instanceof LiquidBlock) continue;
                    chunk.markPosForPostProcessing(pos);
                }
            }
        }
    }
}
