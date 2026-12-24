package dev.itzgamesgd.rpgmod.zone.dungeon;

import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** What the way into a dungeon, and out of it, looks like: an old stone gate with something shimmering in it. */
public final class DungeonGate {
    static final Fixture FIXTURE = new Fixture("dungeon_gate");
    /** The id of one that leads out. */
    static final String LEAVE = "leave";
    public static final int PARTS = 8;

    private DungeonGate() {
    }

    /** The dungeon whose gate an entity is part of, or {@link #LEAVE}, if it is one. */
    public static Optional<String> idOf(Entity entity) {
        return FIXTURE.idOf(entity);
    }

    /** @param yaw which way it faces */
    public static void ensure(ServerLevel level, String id, String name, BlockPos at, float yaw) {
        FIXTURE.ensure(level, id, at, PARTS, () -> {
            stone(level, id, at, yaw, "minecraft:mossy_stone_bricks", 0, 0, 3.4F, 0.2F, 1.3F);
            stone(level, id, at, yaw, "minecraft:stone_bricks", -1.2F, 0.2F, 0.6F, 2.8F, 0.6F);
            stone(level, id, at, yaw, "minecraft:mossy_stone_bricks", 1.2F, 0.2F, 0.6F, 2.8F, 0.6F);
            stone(level, id, at, yaw, "minecraft:stone_bricks", 0, 3.0F, 3.4F, 0.5F, 0.8F);
            stone(level, id, at, yaw, "minecraft:chiseled_stone_bricks", 0, 2.95F, 0.7F, 0.75F, 0.95F);
            // The curtain is a quarter of a block thick, in the middle of it.
            FIXTURE.block(level, id, at, yaw, "minecraft:nether_portal[axis=x]", new float[] {1.8F, 2.8F, 0.6F}, new float[] {-0.9F, 0.2F, -0.3F}, Fixture.STRAIGHT, true, 0);
            FIXTURE.name(level, id, at, 4.0, name);
            FIXTURE.touch(level, id, at, 2.2F, 3.0F);
        });
    }

    private static void stone(ServerLevel level, String id, BlockPos at, float yaw, String block, float x, float bottom, float width, float height, float depth) {
        FIXTURE.block(level, id, at, yaw, block, new float[] {width, height, depth}, new float[] {x - width / 2, bottom, -depth / 2}, Fixture.STRAIGHT, false, 0);
    }
}
