package dev.itzgamesgd.rpgmod.waypoint;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;

/**
 * What a waypoint looks like: a crystal that turns slowly over a low stand, with its name above. It is made of display
 * entities, so nothing is built into the world and an existing world gets it too. Each part carries the waypoint's id as
 * an entity tag, which is saved with it.
 */
public final class WaypointStone {
    private static final String TAG = "rpgmod.waypoint.";
    private static final String TURNING = "rpgmod.waypoint_turning";
    /** How long a quarter turn takes. */
    static final int TURN_TICKS = 80;
    private static final int PARTS = 7;

    private WaypointStone() {
    }

    /** The waypoint an entity is part of, if it is. */
    static Optional<String> idOf(Entity entity) {
        return entity.entityTags().stream().filter(t -> t.startsWith(TAG)).map(t -> t.substring(TAG.length())).findFirst();
    }

    private static List<Entity> parts(ServerLevel level, String id, BlockPos at) {
        return level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(3, 24, 3), e -> idOf(e).filter(id::equals).isPresent());
    }

    /** Exactly one of this waypoint there: anything missing or too much, and it is made anew. */
    public static void ensure(ServerLevel level, String id, String name, BlockPos at) {
        List<Entity> parts = parts(level, id, at);
        if (parts.size() == PARTS) return;
        parts.forEach(Entity::discard);
        block(level, id, at, "minecraft:polished_deepslate", 1.7F, 0.2F, 0);
        block(level, id, at, "minecraft:chiseled_quartz_block", 1.2F, 0.25F, 0.2F);
        block(level, id, at, "minecraft:gold_block", 0.8F, 0.12F, 0.45F);
        crystal(level, id, at, "minecraft:light_blue_stained_glass", 0.75F, 1.15F);
        crystal(level, id, at, "minecraft:sea_lantern", 0.35F, 0.6F);
        CompoundTag label = new CompoundTag();
        CompoundTag text = new CompoundTag();
        text.putString("translate", name);
        label.put("text", text);
        label.putString("billboard", "center");
        add(level, EntityTypes.TEXT_DISPLAY, id, at, 3.0, label);
        CompoundTag touch = new CompoundTag();
        touch.putFloat("width", 1.8F);
        touch.putFloat("height", 2.9F);
        touch.putBoolean("response", true);
        add(level, EntityTypes.INTERACTION, id, at, 0, touch);
    }

    /** A block made this wide and high, standing in the middle of the column. */
    private static void block(ServerLevel level, String id, BlockPos at, String block, float width, float height, float bottom) {
        add(level, EntityTypes.BLOCK_DISPLAY, id, at, 0, display(block, new float[] {width, height, width}, new float[] {-width / 2, bottom, -width / 2}, new float[] {0, 0, 0, 1}));
    }

    /** A cube set on its corner and drawn out. */
    private static void crystal(ServerLevel level, String id, BlockPos at, String block, float width, float height) {
        CompoundTag data = display(block, new float[] {width, height, width}, new float[] {0, 1.7F - height * 0.8660254F, 0}, new float[] {-0.32505758F, 0, 0.32505758F, 0.88807383F});
        CompoundTag bright = new CompoundTag();
        bright.putInt("sky", 15);
        bright.putInt("block", 15);
        data.put("brightness", bright);
        data.putInt("teleport_duration", TURN_TICKS);
        add(level, EntityTypes.BLOCK_DISPLAY, id, at, 0, data).addTag(TURNING);
    }

    private static CompoundTag display(String block, float[] scale, float[] translation, float[] turned) {
        CompoundTag data = new CompoundTag();
        CompoundTag state = new CompoundTag();
        state.putString("id", block);
        data.put("block_state", state);
        CompoundTag shape = new CompoundTag();
        shape.put("scale", floats(scale));
        shape.put("translation", floats(translation));
        shape.put("left_rotation", floats(new float[] {0, 0, 0, 1}));
        shape.put("right_rotation", floats(turned));
        data.put("transformation", shape);
        return data;
    }

    private static ListTag floats(float[] values) {
        ListTag list = new ListTag();
        for (float value : values) list.add(FloatTag.valueOf(value));
        return list;
    }

    private static Entity add(ServerLevel level, EntityType<?> type, String id, BlockPos at, double up, CompoundTag data) {
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        ProblemReporter.Collector problems = new ProblemReporter.Collector();
        entity.load(TagValueInput.create(problems, level.registryAccess(), data));
        if (!problems.isEmpty()) throw new IllegalStateException("waypoint " + id + ": " + problems.getReport());
        entity.addTag(TAG + id);
        entity.snapTo(at.getX() + 0.5, at.getY() + up, at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    /** Another quarter turn; the client draws the way there. */
    static void turn(ServerLevel level, String id, BlockPos at) {
        for (Entity part : parts(level, id, at)) if (part.entityTags().contains(TURNING)) part.setYRot(part.getYRot() + 90);
    }
}
