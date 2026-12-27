package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.math.Transformation;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Something put together from blocks and items drawn at any size, read from {@code data/rpgmod/props/<id>.json}
 * (decision 0081). Nothing is built, and it can be there for one player only.
 *
 * <pre>{@code
 * {"parts": [
 *   {"block": "minecraft:barrel[facing=up]",
 *    "size": [0.6, 0.7, 0.6],               // wide, high and long, in blocks
 *    "at": [0.3, 0.35, -0.2],               // its middle: to the left, up and ahead of the middle of the thing's floor
 *    "turn": [0, 30, 0],                    // optional, in degrees: around, then leaning ahead, then to the side
 *    "bright": true},                       // optional: it glows by itself
 *   {"item": "minecraft:shield", "size": [1, 1, 1], "at": [0, 0.1, 0], "turn": [0, 90, 0]}
 * ],
 * "solid": [{"at": [0, 0, 0.6], "wide": 1.8, "high": 1.4}]}   // optional: where one cannot walk; as wide as long, never turned
 * }</pre>
 */
record Prop(List<Part> parts, List<Box> solid) {
    private static final Brightness GLOWS = new Brightness(13, 13);

    /** Either a block or an item. */
    record Part(Optional<String> block, Optional<Identifier> item, Vec3 size, Vec3 at, Vec3 turn, boolean bright) {
        private static Part parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            if (fields.has("block") == fields.has("item")) throw new IllegalArgumentException(where + " needs either block or item");
            Part part = new Part(fields.optionalText("block"), fields.optionalText("item").map(Identifier::parse), three(fields, "size"), three(fields, "at"),
                    fields.has("turn") ? three(fields, "turn") : Vec3.ZERO, fields.has("bright") && fields.get("bright").getAsBoolean());
            if (part.size.x <= 0 || part.size.y <= 0 || part.size.z <= 0) throw new IllegalArgumentException(fields.at("size") + " must be above 0");
            fields.end();
            return part;
        }

        private static Vec3 three(Fields fields, String field) {
            List<JsonElement> numbers = fields.list(field);
            if (numbers.size() != 3) throw new IllegalArgumentException(fields.at(field) + " must be three numbers");
            return new Vec3(numbers.get(0).getAsDouble(), numbers.get(1).getAsDouble(), numbers.get(2).getAsDouble());
        }

        private Transformation shape() {
            Quaternionf turned = new Quaternionf().rotateY((float) Math.toRadians(-turn.x)).rotateX((float) Math.toRadians(turn.y)).rotateZ((float) Math.toRadians(turn.z));
            Matrix4f matrix = new Matrix4f().translate((float) at.x, (float) at.y, (float) at.z).rotate(turned).scale((float) size.x, (float) size.y, (float) size.z);
            // A block is drawn from its low corner, an item around its middle.
            return new Transformation(block.isPresent() ? matrix.translate(-0.5F, -0.5F, -0.5F) : matrix);
        }

        private Display drawn(ServerLevel level, Optional<UUID> only) {
            if (block.isPresent()) {
                Shown.Block drawn = new Shown.Block(level, only);
                drawn.setBlockState(state(block.get()));
                return drawn;
            }
            Shown.Item drawn = new Shown.Item(level, only);
            drawn.setItemStack(new ItemStack(BuiltInRegistries.ITEM.getValue(item.orElseThrow())));
            drawn.setItemTransform(ItemDisplayContext.FIXED);
            return drawn;
        }
    }

    record Box(Vec3 at, float wide, float high) {
        private static Box parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            Box box = new Box(Part.three(fields, "at"), (float) fields.number("wide", 0.1, 8), (float) fields.number("high", 0.1, 8));
            fields.end();
            return box;
        }
    }

    static Prop parse(JsonElement element) {
        Fields fields = Fields.of(element, "prop");
        List<Part> parts = new ArrayList<>();
        for (JsonElement part : fields.list("parts")) parts.add(Part.parse(part, "parts[" + parts.size() + "]"));
        List<Box> solid = new ArrayList<>();
        if (fields.has("solid")) for (JsonElement box : fields.list("solid")) solid.add(Box.parse(box, "solid[" + solid.size() + "]"));
        fields.end();
        return new Prop(List.copyOf(parts), List.copyOf(solid));
    }

    void check(Consumer<String> problem) {
        for (Part part : parts) {
            part.block.ifPresent(block -> check(block, problem));
            part.item.filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).ifPresent(item -> problem.accept("has unknown item " + item));
        }
    }

    /** Reports a block that does not exist. */
    static void check(String block, Consumer<String> problem) {
        try {
            BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, block, false);
        } catch (CommandSyntaxException e) {
            problem.accept("has " + block + ": " + e.getMessage());
        }
    }

    static BlockState state(String block) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, block, false).blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }

    /**
     * Its parts, not in the world yet. All of them are to be put to the same spot, the middle of its floor, and turned the same way.
     *
     * @param only  who sees it, or empty for everyone
     * @param glide how many ticks the client takes to draw it moving
     */
    List<Display> build(ServerLevel level, Optional<UUID> only, int glide) {
        List<Display> built = new ArrayList<>();
        for (Part part : parts) {
            Display drawn = part.drawn(level, only);
            drawn.setTransformation(part.shape());
            if (part.bright) drawn.setBrightnessOverride(GLOWS);
            if (glide > 0) drawn.setPosRotInterpolationDuration(glide);
            built.add(drawn);
        }
        return built;
    }

    /** What one cannot walk through, each where it belongs with the prop's floor at that spot and turned that way. */
    List<Solid> walls(ServerLevel level, Optional<UUID> only, Vec3 floor, float yaw) {
        return solid.stream().map(box -> {
            Solid wall = new Solid(level, only, box.wide, box.high);
            Vec3 at = floor.add(box.at.yRot((float) Math.toRadians(-yaw)));
            wall.snapTo(at.x, at.y, at.z, 0, 0);
            return wall;
        }).toList();
    }
}
