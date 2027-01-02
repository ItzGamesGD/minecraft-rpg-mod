package dev.itzgamesgd.rpgmod.client.combat.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A mob's bones and animations, read from {@code assets/rpgmod/mobs/<id>.json}, which {@code tools/mobs/build.py} makes
 * from a Blockbench file. It becomes the game's own model parts and keyframes; only the texture coordinates are set here,
 * because Blockbench gives every face its own and the game's cubes take them from one spot.
 *
 * @param blows when (s) the blow falls in those animations that say so
 */
public record MobModelFile(ModelPart root, Map<String, AnimationDefinition> animations, Map<String, Float> blows) {
    private record Bone(String parent, float[] pivot, PartPose pose, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
    }

    public static MobModelFile read(ResourceManager resources, String id) {
        try (Reader reader = resources.openAsReader(RpgIds.id("mobs/" + id + ".json"))) {
            return parse(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException("mob model " + id, e);
        }
    }

    /** Animations may be left out. */
    public static MobModelFile parse(JsonObject json) {
        int width = json.getAsJsonArray("texture").get(0).getAsInt();
        int height = json.getAsJsonArray("texture").get(1).getAsInt();
        Map<String, Bone> bones = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("bones").entrySet()) {
            JsonObject bone = entry.getValue().getAsJsonObject();
            String parent = bone.get("parent").isJsonNull() ? null : bone.get("parent").getAsString();
            float[] pivot = floats(bone.get("pivot"));
            float[] from = parent == null ? new float[3] : bones.get(parent).pivot();
            Bone made = new Bone(parent, pivot, pose(pivot, from, bone), new ArrayList<>(), new LinkedHashMap<>());
            for (JsonElement cube : bone.getAsJsonArray("cubes")) addCube(made, cube.getAsJsonObject(), width, height);
            bones.put(entry.getKey(), made);
        }
        // Parents come before their children in the file, so building from the end finds every child ready.
        ModelPart root = null;
        List<Map.Entry<String, Bone>> order = new ArrayList<>(bones.entrySet());
        for (int i = order.size() - 1; i >= 0; i--) {
            Bone bone = order.get(i).getValue();
            ModelPart part = part(bone.cubes(), bone.children(), bone.pose());
            if (bone.parent() == null) root = new ModelPart(List.of(), Map.of(order.get(i).getKey(), part));
            else bones.get(bone.parent()).children().put(order.get(i).getKey(), part);
        }
        Map<String, AnimationDefinition> animations = new HashMap<>();
        Map<String, Float> blows = new HashMap<>();
        if (json.has("animations")) json.getAsJsonObject("animations").entrySet().forEach(e -> {
            JsonObject animation = e.getValue().getAsJsonObject();
            animations.put(e.getKey(), animation(animation));
            if (animation.has("blow")) blows.put(e.getKey(), animation.get("blow").getAsFloat());
        });
        return new MobModelFile(root, animations, blows);
    }

    private static ModelPart part(List<ModelPart.Cube> cubes, Map<String, ModelPart> children, PartPose pose) {
        ModelPart part = new ModelPart(cubes, children);
        part.setInitialPose(pose);
        part.loadPose(pose);
        return part;
    }

    private static PartPose pose(float[] pivot, float[] from, JsonObject turned) {
        float[] angles = turned.has("rotation") ? floats(turned.get("rotation")) : new float[3];
        return PartPose.offsetAndRotation(pivot[0] - from[0], pivot[1] - from[1], pivot[2] - from[2],
                (float) Math.toRadians(angles[0]), (float) Math.toRadians(angles[1]), (float) Math.toRadians(angles[2]));
    }

    /** A turned cube gets a part of its own; only parts can be turned. */
    private static void addCube(Bone bone, JsonObject json, int width, int height) {
        if (!json.has("rotation")) {
            bone.cubes().add(cube(json, bone.pivot(), width, height));
            return;
        }
        float[] pivot = floats(json.get("pivot"));
        bone.children().put("cube" + bone.children().size(),
                part(List.of(cube(json, pivot, width, height)), Map.of(), pose(pivot, bone.pivot(), json)));
    }

    private static ModelPart.Cube cube(JsonObject json, float[] origin, int width, int height) {
        float[] low = floats(json.get("from"));
        float[] high = floats(json.get("to"));
        for (int i = 0; i < 3; i++) {
            low[i] -= origin[i];
            high[i] -= origin[i];
        }
        ModelPart.Cube cube = new ModelPart.Cube(0, 0, low[0], low[1], low[2], high[0] - low[0], high[1] - low[1], high[2] - low[2],
                0, 0, 0, false, width, height, EnumSet.allOf(Direction.class));
        JsonObject faces = json.getAsJsonObject("faces");
        int i = 0;
        for (String side : new String[] {"north", "south", "east", "west", "up", "down"}) {
            float[] uv = faces.has(side) ? floats(faces.get(side)) : new float[4];
            cube.polygons[i++] = face(side, low, high, uv, width, height);
        }
        return cube;
    }

    /**
     * One side, its corners counterclockwise seen from outside. In the game's entity space x and y run the other way than
     * in Blockbench, so east is at the low x and up at the low y.
     */
    private static ModelPart.Polygon face(String side, float[] low, float[] high, float[] uv, int width, int height) {
        float x0 = low[0];
        float x1 = high[0];
        float y0 = low[1];
        float y1 = high[1];
        float z0 = low[2];
        float z1 = high[2];
        // Top left, top right, bottom right, bottom left, as the texture lies on the side.
        float[][] at = switch (side) {
            case "north" -> new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}};
            case "south" -> new float[][] {{x1, y0, z1}, {x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}};
            case "east" -> new float[][] {{x0, y0, z1}, {x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}};
            case "west" -> new float[][] {{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case "up" -> new float[][] {{x1, y0, z0}, {x0, y0, z0}, {x0, y0, z1}, {x1, y0, z1}};
            default -> new float[][] {{x1, y1, z1}, {x0, y1, z1}, {x0, y1, z0}, {x1, y1, z0}};
        };
        Vector3fc normal = switch (side) {
            case "north" -> new Vector3f(0, 0, -1);
            case "south" -> new Vector3f(0, 0, 1);
            case "east" -> new Vector3f(-1, 0, 0);
            case "west" -> new Vector3f(1, 0, 0);
            case "up" -> new Vector3f(0, -1, 0);
            default -> new Vector3f(0, 1, 0);
        };
        float left = uv[0] / width;
        float top = uv[1] / height;
        float right = uv[2] / width;
        float bottom = uv[3] / height;
        return new ModelPart.Polygon(new ModelPart.Vertex[] {
                vertex(at[1], right, top), vertex(at[0], left, top), vertex(at[3], left, bottom), vertex(at[2], right, bottom)}, normal);
    }

    private static ModelPart.Vertex vertex(float[] at, float u, float v) {
        return new ModelPart.Vertex(at[0], at[1], at[2], u, v);
    }

    private static AnimationDefinition animation(JsonObject json) {
        Map<String, List<AnimationChannel>> bones = new HashMap<>();
        for (Map.Entry<String, JsonElement> bone : json.getAsJsonObject("bones").entrySet()) {
            List<AnimationChannel> channels = new ArrayList<>();
            for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                boolean position = channel.getKey().equals("position");
                JsonObject data = channel.getValue().getAsJsonObject();
                AnimationChannel.Interpolation between = data.get("smooth").getAsBoolean() ? AnimationChannel.Interpolations.CATMULLROM
                        : AnimationChannel.Interpolations.LINEAR;
                JsonArray keys = data.getAsJsonArray("keys");
                Keyframe[] frames = new Keyframe[keys.size()];
                for (int i = 0; i < frames.length; i++) {
                    float[] key = floats(keys.get(i));
                    frames[i] = new Keyframe(key[0], position ? KeyframeAnimations.posVec(key[1], key[2], key[3])
                            : KeyframeAnimations.degreeVec(key[1], key[2], key[3]), between);
                }
                channels.add(new AnimationChannel(position ? AnimationChannel.Targets.POSITION : AnimationChannel.Targets.ROTATION, frames));
            }
            bones.put(bone.getKey(), channels);
        }
        return new AnimationDefinition(json.get("length").getAsFloat(), json.get("loop").getAsBoolean(), bones);
    }

    private static float[] floats(JsonElement element) {
        JsonArray array = element.getAsJsonArray();
        float[] values = new float[array.size()];
        for (int i = 0; i < values.length; i++) values[i] = array.get(i).getAsFloat();
        return values;
    }
}
