package dev.itzgamesgd.rpgmod.quest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

/** Splinters of the violet stone that somebody lost on their way (decision 0071): a glow on the ground, for the one player who follows them. */
final class Traces {
    static final int EVERY_TICKS = 6;
    private static final double APART = 3.5;
    /** From how far they are seen, in blocks. */
    private static final double SEEN = 44;
    private static final double SCATTERED = 1.4;
    private static final ParticleOptions VIOLET = new DustParticleOptions(0xB05CFF, 1.5F);

    private Traces() {
    }

    /** Those around the player on the straight way from the one column to the other. They always lie at the same spots. */
    static void show(ServerPlayer player, BlockPos from, BlockPos to) {
        ServerLevel level = player.level();
        double length = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        int count = (int) (length / APART);
        RandomSource random = RandomSource.createThreadLocalInstance(from.asLong() ^ to.asLong());
        for (int i = 0; i <= count; i++) {
            double t = (double) i / Math.max(1, count);
            double x = from.getX() + 0.5 + (to.getX() - from.getX()) * t + SCATTERED * (2 * random.nextDouble() - 1);
            double z = from.getZ() + 0.5 + (to.getZ() - from.getZ()) * t + SCATTERED * (2 * random.nextDouble() - 1);
            if (Math.hypot(x - player.getX(), z - player.getZ()) > SEEN) continue;
            double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)) + 0.12;
            level.sendParticles(player, VIOLET, true, false, x, y, z, 2, 0.12, 0.04, 0.12, 0);
            if ((level.getGameTime() / EVERY_TICKS + i) % 7 == 0) level.sendParticles(player, ParticleTypes.END_ROD, true, false, x, y + 0.1, z, 1, 0.05, 0.1, 0.05, 0.012);
        }
    }
}
