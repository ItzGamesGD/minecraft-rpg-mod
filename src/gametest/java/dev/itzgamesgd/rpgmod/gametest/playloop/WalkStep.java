package dev.itzgamesgd.rpgmod.gametest.playloop;

import net.minecraft.world.phys.Vec3;

/** Walks forward with the real movement key and checks on the server that the player moved. */
final class WalkStep implements PlayLoopStep {
    private static final int WALK_TICKS = 40;
    private static final double MIN_DISTANCE = 3.0D;

    @Override
    public String id() {
        return "walk";
    }

    @Override
    public String description() {
        return "이동: 앞으로 걷기 키를 2초 누르고 서버에서 실제로 움직였는지 확인한다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.teleportToPlatform(0.0F);
        Vec3 start = loop.server().computeOnServer(s -> PlayLoop.player(s).position());
        loop.client().getInput().holdKey(o -> o.keyUp);
        loop.client().waitTicks(WALK_TICKS);
        loop.client().getInput().releaseKey(o -> o.keyUp);
        loop.client().waitTicks(10);
        Vec3 end = loop.server().computeOnServer(s -> PlayLoop.player(s).position());
        // Horizontal distance only, so a fall can never count as walking.
        double moved = Math.hypot(end.x - start.x, end.z - start.z);
        double dropped = start.y - end.y;
        System.out.printf("RPG_PLAYLOOP_WALK from=%s to=%s moved=%.2f dropped=%.2f%n", start, end, moved, dropped);
        if (dropped > 0.5D) {
            throw new AssertionError("the player fell " + dropped + " blocks while walking: the platform is missing");
        }
        if (moved < MIN_DISTANCE) {
            throw new AssertionError("walking forward for " + WALK_TICKS + " ticks moved only " + moved + " blocks");
        }
        loop.shot("after-walk");
    }
}
