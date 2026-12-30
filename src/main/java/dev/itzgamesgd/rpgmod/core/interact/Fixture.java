package dev.itzgamesgd.rpgmod.core.interact;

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
 * Something that stands in the world to be touched, made of display entities: nothing is built, and an existing world
 * gets it too (decisions 0052 and 0055). Each part carries the id of what it belongs to as an entity tag, which is saved
 * with it.
 *
 * @param kind which feature's it is
 */
public record Fixture(String kind) {
    /** Puts the parts there, with the methods below. */
    @FunctionalInterface
    public interface Builder {
        void build();
    }

    /** No turn. */
    public static final float[] STRAIGHT = {0, 0, 0, 1};

    private String tag() {
        return "rpgmod." + kind + ".";
    }

    /** Which one an entity is part of, if it is of this kind. */
    public Optional<String> idOf(Entity entity) {
        return entity.entityTags().stream().filter(t -> t.startsWith(tag())).map(t -> t.substring(tag().length())).findFirst();
    }

    public List<Entity> parts(ServerLevel level, String id, BlockPos at) {
        return level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(3, 24, 3), e -> idOf(e).filter(id::equals).isPresent());
    }

    /** Exactly one of it there: with anything missing or too much, it is made anew. */
    public void ensure(ServerLevel level, String id, BlockPos at, int parts, Builder builder) {
        List<Entity> there = parts(level, id, at);
        if (there.size() == parts) return;
        there.forEach(Entity::discard);
        builder.build();
    }

    /**
     * A block drawn at another size.
     *
     * @param state       its id, with properties in brackets if it needs any: {@code minecraft:nether_portal[axis=x]}
     * @param translation of its low corner, from the middle of the column's floor
     * @param turned      a quaternion, before it is made that size
     * @param bright      lit up by itself
     * @param glide       how many ticks the client takes to draw it moving or turning
     */
    public Entity block(ServerLevel level, String id, BlockPos at, float yaw, String state, float[] scale, float[] translation, float[] turned, boolean bright, int glide) {
        CompoundTag data = new CompoundTag();
        CompoundTag block = new CompoundTag();
        int bracket = state.indexOf('[');
        block.putString("id", bracket < 0 ? state : state.substring(0, bracket));
        if (bracket >= 0) {
            CompoundTag properties = new CompoundTag();
            for (String property : state.substring(bracket + 1, state.length() - 1).split(",")) properties.putString(property.split("=")[0], property.split("=")[1]);
            block.put("properties", properties);
        }
        data.put("block_state", block);
        return shaped(level, EntityTypes.BLOCK_DISPLAY, id, at, yaw, data, scale, translation, turned, bright, glide);
    }

    /**
     * A model of our own, at another size.
     *
     * @param model  the item model, as in {@code minecraft:item_model}
     * @param middle how high its middle is above the floor; it turns about it
     */
    public Entity model(ServerLevel level, String id, BlockPos at, String model, float size, float middle, boolean bright, int glide) {
        CompoundTag data = new CompoundTag();
        CompoundTag item = new CompoundTag();
        item.putString("id", "minecraft:firework_star");
        CompoundTag components = new CompoundTag();
        components.putString("minecraft:item_model", model);
        item.put("components", components);
        data.put("item", item);
        return shaped(level, EntityTypes.ITEM_DISPLAY, id, at, 0, data, new float[] {size, size, size}, new float[] {0, middle, 0}, STRAIGHT, bright, glide);
    }

    private Entity shaped(ServerLevel level, EntityType<?> type, String id, BlockPos at, float yaw, CompoundTag data, float[] scale, float[] translation, float[] turned, boolean bright, int glide) {
        CompoundTag shape = new CompoundTag();
        shape.put("scale", floats(scale));
        shape.put("translation", floats(translation));
        shape.put("left_rotation", floats(STRAIGHT));
        shape.put("right_rotation", floats(turned));
        data.put("transformation", shape);
        if (bright) {
            CompoundTag light = new CompoundTag();
            light.putInt("sky", 15);
            light.putInt("block", 15);
            data.put("brightness", light);
        }
        if (glide > 0) data.putInt("teleport_duration", glide);
        return add(level, type, id, at, 0, yaw, data);
    }

    /** Words that always face whoever looks. */
    public Entity name(ServerLevel level, String id, BlockPos at, double up, String key) {
        CompoundTag label = new CompoundTag();
        CompoundTag text = new CompoundTag();
        text.putString("translate", key);
        label.put("text", text);
        label.putString("billboard", "center");
        return add(level, EntityTypes.TEXT_DISPLAY, id, at, up, 0, label);
    }

    /** What the hand meets. */
    public Entity touch(ServerLevel level, String id, BlockPos at, float width, float height) {
        CompoundTag touch = new CompoundTag();
        touch.putFloat("width", width);
        touch.putFloat("height", height);
        touch.putBoolean("response", true);
        return add(level, EntityTypes.INTERACTION, id, at, 0, 0, touch);
    }

    private static ListTag floats(float[] values) {
        ListTag list = new ListTag();
        for (float value : values) list.add(FloatTag.valueOf(value));
        return list;
    }

    private Entity add(ServerLevel level, EntityType<?> type, String id, BlockPos at, double up, float yaw, CompoundTag data) {
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        ProblemReporter.Collector problems = new ProblemReporter.Collector();
        entity.load(TagValueInput.create(problems, level.registryAccess(), data));
        if (!problems.isEmpty()) throw new IllegalStateException(kind + " " + id + ": " + problems.getReport());
        entity.addTag(tag() + id);
        entity.snapTo(at.getX() + 0.5, at.getY() + up, at.getZ() + 0.5, yaw, 0);
        level.addFreshEntity(entity);
        return entity;
    }
}
