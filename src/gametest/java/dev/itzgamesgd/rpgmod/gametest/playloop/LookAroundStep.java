package dev.itzgamesgd.rpgmod.gametest.playloop;

/** Looks in the four directions from the platform center, one screenshot each. */
final class LookAroundStep implements PlayLoopStep {
    private static final float[] YAWS = {0.0F, 90.0F, 180.0F, 270.0F};
    private static final String[] NAMES = {"south", "west", "north", "east"};

    @Override
    public String id() {
        return "look";
    }

    @Override
    public String description() {
        return "둘러보기: 시험장 가운데에서 네 방향을 한 장씩 찍는다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.teleportToPlatform(0.0F);
        for (int i = 0; i < YAWS.length; i++) {
            float yaw = YAWS[i];
            loop.client().runOnClient(c -> {
                c.player.setYRot(yaw);
                c.player.setXRot(15.0F);
            });
            loop.client().waitTicks(5);
            loop.shot(NAMES[i]);
        }
    }
}
