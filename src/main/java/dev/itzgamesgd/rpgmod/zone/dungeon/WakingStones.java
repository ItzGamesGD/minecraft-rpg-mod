package dev.itzgamesgd.rpgmod.zone.dungeon;

import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeon.Spot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Stones that light up one after another, again and again, until somebody wakes them in that order. A wrong one puts all of
 * them out, and violet stone shoots up around it. Which order it is changes from one time to the next, but not within one.
 */
record WakingStones(List<Spot> at, double damage) implements Device {
    /** One of them is lit this long, then all are dark this long, and longer once all have been shown. */
    private static final int LIT = 14;
    private static final int DARK = 6;
    private static final int REST = 50;
    /** With no further one touched for this long, they begin again. */
    private static final int FORGOTTEN = 20 * 20;
    /** After a wrong one, before the stone shoots up around it; and how far. */
    private static final int WARNED = 24;
    private static final int AROUND = 2;

    @Override
    public List<Spot> stands() {
        return at;
    }

    @Override
    public Working build(ServerLevel level, BlockPos middle, Dungeons dungeons) {
        List<RuneStone> stones = at.stream().map(spot -> new RuneStone(middle.offset(spot.x(), 0, spot.z()))).toList();
        stones.forEach(stone -> stone.build(level));
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < stones.size(); i++) order.add(i);
        Collections.shuffle(order, new Random(level.getRandom().nextLong()));
        return new Copy(stones, List.copyOf(order), damage, dungeons);
    }

    static final class Copy implements Working {
        private final List<RuneStone> stones;
        private final List<Integer> order;
        private final double damage;
        private final Dungeons dungeons;
        /** How many have been woken in the right order. */
        private int woken;
        private int shown;
        private int quiet;
        private int wrongFor;
        private RuneStone wrong;
        private boolean told;

        private Copy(List<RuneStone> stones, List<Integer> order, double damage, Dungeons dungeons) {
            this.stones = stones;
            this.order = order;
            this.damage = damage;
            this.dungeons = dungeons;
        }

        @Override
        public List<BlockPos> order() {
            return order.stream().map(i -> stones.get(i).at()).toList();
        }

        @Override
        public void tick(ServerLevel level, List<ServerPlayer> here) {
            if (!told) {
                told = true;
                here.forEach(player -> player.sendOverlayMessage(Component.translatable("message.rpgmod.dungeon.stones")));
            }
            if (wrong != null) {
                if (++wrongFor < WARNED) return;
                dungeons.spikes(level, List.of(around(wrong)), wrong.at().getY(), damage, here);
                wrong = null;
                shown = -REST;
                return;
            }
            if (woken > 0) {
                if (++quiet > FORGOTTEN) again(level);
                return;
            }
            show(level);
        }

        private static Stretch around(RuneStone stone) {
            return new Stretch(stone.at().getX() - AROUND, stone.at().getZ() - AROUND, stone.at().getX() + AROUND, stone.at().getZ() + AROUND);
        }

        private void show(ServerLevel level) {
            int into = shown++;
            if (into < 0) return;
            int which = into / (LIT + DARK);
            if (which >= order.size()) {
                shown = -REST;
                return;
            }
            RuneStone stone = stones.get(order.get(which));
            if (into % (LIT + DARK) == 0) {
                stone.light(level, true);
                stone.sound(level, which);
            } else if (into % (LIT + DARK) == LIT) stone.light(level, false);
        }

        private void again(ServerLevel level) {
            stones.forEach(stone -> stone.light(level, false));
            woken = 0;
            quiet = 0;
            shown = -20;
        }

        @Override
        public boolean touched(ServerLevel level, BlockPos at, ServerPlayer by) {
            RuneStone stone = stones.stream().filter(one -> one.holds(at)).findFirst().orElse(null);
            if (stone == null) return false;
            if (solved() || wrong != null) return true;
            int which = order.indexOf(stones.indexOf(stone));
            if (which < woken) return true;
            if (woken == 0) stones.forEach(one -> one.light(level, false));
            quiet = 0;
            if (which == woken) {
                woken++;
                stone.light(level, true);
                stone.sound(level, which);
                if (solved()) level.playSound(null, at, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.4F);
                return true;
            }
            again(level);
            wrong = stone;
            wrongFor = 0;
            level.playSound(null, at, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.2F, 0.8F);
            level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 20, 0.4, 0.6, 0.4, 0.02);
            by.sendOverlayMessage(Component.translatable("message.rpgmod.dungeon.stones.wrong"));
            dungeons.warn(level, List.of(around(stone)), stone.at().getY(), WARNED);
            return true;
        }

        @Override
        public boolean solved() {
            return woken == stones.size();
        }

        @Override
        public void solve(ServerLevel level) {
            woken = stones.size();
            wrong = null;
            stones.forEach(stone -> stone.light(level, true));
        }
    }
}
