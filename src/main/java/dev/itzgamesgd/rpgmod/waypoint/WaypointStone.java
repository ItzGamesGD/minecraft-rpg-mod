package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;

/** What a waypoint looks like: a crystal that turns slowly in its two rings over a low stand, with its name above. */
public final class WaypointStone {
    static final Fixture FIXTURE = new Fixture("waypoint");
    private static final String TURNING = "rpgmod.waypoint_turning";
    /** The inner ring goes against the rest. */
    private static final String BACK = "rpgmod.waypoint_turning_back";
    /** How long a quarter turn takes. */
    static final int TURN_TICKS = 80;
    private static final int PARTS = 7;
    private static final float SIZE = 1.2F;
    /** The middle of the crystal in its model, and how much wider than drawn the rings are open. */
    private static final float MIDDLE = 23 / 16F * SIZE;
    private static final float OPEN = 1.17F;

    private WaypointStone() {
    }

    public static void ensure(ServerLevel level, String id, String name, BlockPos at) {
        // Those of an older world are made of blocks.
        if (FIXTURE.parts(level, id, at).stream().anyMatch(part -> part.getType() == EntityTypes.BLOCK_DISPLAY)) FIXTURE.parts(level, id, at).forEach(Entity::discard);
        FIXTURE.ensure(level, id, at, PARTS, () -> {
            FIXTURE.model(level, id, at, "rpgmod:waypoint_base", SIZE, SIZE / 2, false, 0);
            FIXTURE.model(level, id, at, "rpgmod:waypoint_crystal", SIZE, MIDDLE, true, TURN_TICKS).addTag(TURNING);
            FIXTURE.model(level, id, at, "rpgmod:waypoint_core", SIZE, MIDDLE, true, TURN_TICKS).addTag(TURNING);
            FIXTURE.model(level, id, at, "rpgmod:waypoint_ring_outer", SIZE * OPEN, MIDDLE, true, TURN_TICKS).addTag(TURNING);
            FIXTURE.model(level, id, at, "rpgmod:waypoint_ring_inner", SIZE * OPEN, MIDDLE, true, TURN_TICKS).addTag(BACK);
            FIXTURE.name(level, id, at, 3.0, name);
            FIXTURE.touch(level, id, at, 1.8F, 2.9F);
        });
    }

    /** Another quarter turn; the client draws the way there. */
    static void turn(ServerLevel level, String id, BlockPos at) {
        for (Entity part : FIXTURE.parts(level, id, at)) {
            if (part.entityTags().contains(TURNING)) part.setYRot(part.getYRot() + 90);
            else if (part.entityTags().contains(BACK)) part.setYRot(part.getYRot() - 90);
        }
    }
}
