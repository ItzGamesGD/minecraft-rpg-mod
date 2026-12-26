package dev.itzgamesgd.rpgmod.quest;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Matrix4f;

/**
 * Splinters of the violet stone that somebody lost on their way (decision 0071): crystals that stick in the ground and
 * glow, also through what stands before them, for the one player who follows them (decision 0079).
 */
final class Traces {
    static final int EVERY_TICKS = 6;
    private static final double APART = 6;
    /** From how far they are seen, in blocks. */
    private static final double SEEN = 72;
    private static final double SCATTERED = 1.2;
    /** Whoever comes this near one has found them. */
    private static final double FOUND = 9;
    private static final int COLOR = 0xB05CFF;
    private static final ParticleOptions VIOLET = new DustParticleOptions(COLOR, 1.5F);
    private static final Block[] KINDS = {Blocks.AMETHYST_CLUSTER, Blocks.LARGE_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD};

    /** One in the ground. Only one player sees it, and it is not saved with the world. */
    static final class Splinter extends Display.BlockDisplay {
        private final UUID follower;

        private Splinter(ServerPlayer follower, RandomSource random) {
            super(EntityTypes.BLOCK_DISPLAY, follower.level());
            this.follower = follower.getUUID();
            float size = 0.75F + 0.35F * random.nextFloat();
            setBlockState(KINDS[random.nextInt(KINDS.length)].defaultBlockState());
            setBrightnessOverride(new Brightness(13, 13));
            setGlowingTag(true);
            setGlowColorOverride(COLOR);
            setTransformation(new Transformation(new Matrix4f().rotateY(random.nextFloat() * (float) Math.PI).rotateX(0.3F * random.nextFloat() - 0.15F).scale(size).translate(-0.5F, 0, -0.5F)));
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return player.getUUID().equals(follower) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** What lies there for one player, by its number on the way. */
    private static final class Trail {
        private final List<BlockPos> way;
        private final ServerLevel level;
        private final Map<Integer, Splinter> there = new HashMap<>();
        private boolean found;

        private Trail(List<BlockPos> way, ServerLevel level) {
            this.way = way;
            this.level = level;
        }

        private void clear() {
            there.values().forEach(Splinter::discard);
            there.clear();
        }
    }

    private final Map<UUID, Trail> trails = new HashMap<>();

    /**
     * Those around the player on the way from column to column. They always lie at the same spots.
     *
     * @return whether the player has just come upon them
     */
    boolean show(ServerPlayer player, List<BlockPos> way) {
        ServerLevel level = player.level();
        Trail trail = trails.get(player.getUUID());
        if (trail == null || !trail.way.equals(way) || trail.level != level) {
            forget(player.getUUID());
            trail = new Trail(List.copyOf(way), level);
            trails.put(player.getUUID(), trail);
        }
        List<double[]> spots = spots(way);
        boolean near = false;
        for (int i = 0; i < spots.size(); i++) {
            double x = spots.get(i)[0], z = spots.get(i)[1];
            double far = Math.hypot(x - player.getX(), z - player.getZ());
            Splinter splinter = trail.there.get(i);
            if (far > SEEN || !level.isPositionEntityTicking(BlockPos.containing(x, 0, z))) {
                if (splinter != null) trail.there.remove(i).discard();
                continue;
            }
            near |= far < FOUND;
            double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
            if (splinter == null || splinter.isRemoved()) {
                splinter = new Splinter(player, RandomSource.createThreadLocalInstance(31L * i + 7));
                splinter.setPos(x, y, z);
                level.addFreshEntity(splinter);
                trail.there.put(i, splinter);
            }
            level.sendParticles(player, VIOLET, true, false, x, y + 0.35, z, 2, 0.25, 0.2, 0.25, 0);
            if ((level.getGameTime() / EVERY_TICKS + i) % 5 == 0) level.sendParticles(player, ParticleTypes.END_ROD, true, false, x, y + 0.5, z, 1, 0.1, 0.2, 0.1, 0.015);
        }
        boolean now = near && !trail.found;
        trail.found |= near;
        return now;
    }

    /** They are gone for this player. */
    void forget(UUID player) {
        Trail trail = trails.remove(player);
        if (trail != null) trail.clear();
    }

    void clear() {
        trails.values().forEach(Trail::clear);
        trails.clear();
    }

    /** What lies there for this player now, for tests. */
    List<Splinter> splinters(UUID player) {
        return trails.containsKey(player) ? List.copyOf(trails.get(player).there.values()) : List.of();
    }

    /** Evenly along the way, and a little to one side or the other. */
    static List<double[]> spots(List<BlockPos> way) {
        List<double[]> spots = new ArrayList<>();
        for (int leg = 1; leg < way.size(); leg++) {
            BlockPos from = way.get(leg - 1), to = way.get(leg);
            int count = Math.max(1, (int) (Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()) / APART));
            RandomSource random = RandomSource.createThreadLocalInstance(from.asLong() ^ to.asLong());
            for (int i = 0; i < count; i++) {
                double t = (double) i / count;
                spots.add(new double[] {from.getX() + 0.5 + (to.getX() - from.getX()) * t + SCATTERED * (2 * random.nextDouble() - 1),
                        from.getZ() + 0.5 + (to.getZ() - from.getZ()) * t + SCATTERED * (2 * random.nextDouble() - 1)});
            }
        }
        return spots;
    }
}
