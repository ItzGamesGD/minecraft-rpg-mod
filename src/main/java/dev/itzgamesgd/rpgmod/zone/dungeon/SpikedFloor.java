package dev.itzgamesgd.rpgmod.zone.dungeon;

import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeon.Spot;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** A way over which violet stone shoots out of the floor, one stretch after another, until the stone at its end is woken. */
record SpikedFloor(Spot end, double damage, int warned, int every, List<List<Device.Stretch>> beats) implements Device {
    @Override
    public List<Spot> stands() {
        return List.of(end);
    }

    @Override
    public Working build(ServerLevel level, BlockPos middle, Dungeons dungeons) {
        RuneStone stone = new RuneStone(middle.offset(end.x(), 0, end.z()));
        stone.build(level);
        List<List<Stretch>> there = beats.stream().map(beat -> beat.stream().map(s -> new Stretch(s.x0() + middle.getX(), s.z0() + middle.getZ(), s.x1() + middle.getX(), s.z1() + middle.getZ())).toList()).toList();
        return new Copy(this, there, stone, dungeons);
    }

    static final class Copy implements Working {
        private final SpikedFloor plan;
        private final List<List<Stretch>> beats;
        private final RuneStone stone;
        private final Dungeons dungeons;
        private int into;
        private boolean solved;

        private Copy(SpikedFloor plan, List<List<Stretch>> beats, RuneStone stone, Dungeons dungeons) {
            this.plan = plan;
            this.beats = beats;
            this.stone = stone;
            this.dungeons = dungeons;
        }

        @Override
        public void tick(ServerLevel level, List<ServerPlayer> here) {
            if (into == 0) here.forEach(player -> player.sendOverlayMessage(Component.translatable("message.rpgmod.dungeon.spikes")));
            int y = stone.at().getY();
            // A stretch may already be red while the one before is still to come.
            if (into % plan.every() == 0) dungeons.warn(level, beats.get(into / plan.every() % beats.size()), y, plan.warned());
            int since = into - plan.warned();
            if (since >= 0 && since % plan.every() == 0) dungeons.spikes(level, beats.get(since / plan.every() % beats.size()), y, plan.damage(), here);
            into++;
        }

        @Override
        public boolean touched(ServerLevel level, BlockPos at, ServerPlayer by) {
            if (!stone.holds(at)) return false;
            if (!solved) solve(level);
            return true;
        }

        @Override
        public List<BlockPos> order() {
            return List.of(stone.at());
        }

        @Override
        public boolean solved() {
            return solved;
        }

        @Override
        public void solve(ServerLevel level) {
            solved = true;
            stone.light(level, true);
            stone.sound(level, 4);
            level.playSound(null, stone.at(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.4F);
        }
    }
}
