package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** What a waypoint looks like: a crystal that turns slowly over a low stand, with its name above. */
public final class WaypointStone {
    static final Fixture FIXTURE = new Fixture("waypoint");
    private static final String TURNING = "rpgmod.waypoint_turning";
    /** How long a quarter turn takes. */
    static final int TURN_TICKS = 80;
    private static final int PARTS = 7;
    /** A cube set on its corner. */
    private static final float[] ON_ITS_CORNER = {-0.32505758F, 0, 0.32505758F, 0.88807383F};

    private WaypointStone() {
    }

    public static void ensure(ServerLevel level, String id, String name, BlockPos at) {
        FIXTURE.ensure(level, id, at, PARTS, () -> {
            stand(level, id, at, "minecraft:polished_deepslate", 1.7F, 0.2F, 0);
            stand(level, id, at, "minecraft:chiseled_quartz_block", 1.2F, 0.25F, 0.2F);
            stand(level, id, at, "minecraft:gold_block", 0.8F, 0.12F, 0.45F);
            crystal(level, id, at, "minecraft:light_blue_stained_glass", 0.75F, 1.15F);
            crystal(level, id, at, "minecraft:sea_lantern", 0.35F, 0.6F);
            FIXTURE.name(level, id, at, 3.0, name);
            FIXTURE.touch(level, id, at, 1.8F, 2.9F);
        });
    }

    /** A block made this wide and high, standing in the middle of the column. */
    private static void stand(ServerLevel level, String id, BlockPos at, String block, float width, float height, float bottom) {
        FIXTURE.block(level, id, at, 0, block, new float[] {width, height, width}, new float[] {-width / 2, bottom, -width / 2}, Fixture.STRAIGHT, false, 0);
    }

    private static void crystal(ServerLevel level, String id, BlockPos at, String block, float width, float height) {
        Entity made = FIXTURE.block(level, id, at, 0, block, new float[] {width, height, width}, new float[] {0, 1.7F - height * 0.8660254F, 0}, ON_ITS_CORNER, true, TURN_TICKS);
        made.addTag(TURNING);
    }

    /** Another quarter turn; the client draws the way there. */
    static void turn(ServerLevel level, String id, BlockPos at) {
        for (Entity part : FIXTURE.parts(level, id, at)) if (part.entityTags().contains(TURNING)) part.setYRot(part.getYRot() + 90);
    }
}
