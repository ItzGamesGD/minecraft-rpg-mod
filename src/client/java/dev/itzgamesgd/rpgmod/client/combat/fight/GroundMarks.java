package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.fight.Fighter;
import dev.itzgamesgd.rpgmod.combat.fight.GroundMark;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Draws where a blow will fall: red ground that fills up, laid over whatever lies there, until it does. */
final class GroundMarks {
    private static final int RED = 0xE8281C;
    private static final int LIGHT = 0xFF8A5C;
    /** How long the whole of it flashes once the blow has fallen, in ticks. */
    private static final float FLASH = 4;
    /** Ticks in which its owner's looks may be behind it on their way here. */
    private static final int LATE = 5;
    private static final double SIDE = 0.25;
    private static final double EDGE = 0.09;
    /** How high its edge glows: right in front of somebody the ground itself is not in the picture. */
    private static final double GLOWS = 0.6;

    /**
     * A piece of it that lies flat.
     *
     * @param corners x and z of all four, from its beginning; of one at the edge, the first two and the last two lie along it
     * @param when    how much of it is full once this piece is, from 0 to 1
     */
    private record Tile(double[] corners, double y, float when, boolean edge) {
    }

    private record Laid(GroundMark mark, float since, List<Tile> tiles) {
    }

    private static final List<Laid> LAID = new ArrayList<>();

    private GroundMarks() {
    }

    static void clear() {
        LAID.clear();
    }

    /** How many lie there. For tests. */
    static int size() {
        return LAID.size();
    }

    static void add(GroundMark mark) {
        ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) LAID.add(new Laid(mark, FightEffects.now(), mark.line() ? line(level, mark) : circle(level, mark)));
    }

    /** One whose owner has been stopped is gone at once. */
    static void tick(ClientLevel level) {
        LAID.removeIf(laid -> {
            float age = FightEffects.now() - laid.since;
            if (age > laid.mark.ticks() + Math.max(laid.mark.stays(), FLASH)) return true;
            if (laid.mark.entity() < 0 || age > laid.mark.ticks() + laid.mark.stays() - 1) return false;
            Entity owner = level.getEntity(laid.mark.entity());
            if (owner == null || !owner.isAlive() || owner instanceof Staggers one && one.staggered()) return true;
            return age > LATE && owner instanceof Fighter one && !Action.ATTACKS.contains(one.action().animation());
        });
    }

    private static List<Tile> circle(ClientLevel level, GroundMark mark) {
        List<Tile> tiles = new ArrayList<>();
        int rings = Math.max(3, (int) Math.ceil(mark.reach() / SIDE));
        for (int ring = 0; ring <= rings; ring++) {
            boolean edge = ring == rings;
            double in = edge ? mark.reach() - EDGE : mark.reach() * ring / rings;
            double out = edge ? mark.reach() : mark.reach() * (ring + 1) / rings;
            int parts = Math.max(8, (int) Math.ceil(2 * Math.PI * out / SIDE));
            for (int i = 0; i < parts; i++) {
                double a = 2 * Math.PI * i / parts;
                double b = 2 * Math.PI * (i + 1) / parts;
                lay(level, mark, tiles, (float) (out / mark.reach()), edge, Math.cos(a) * in, Math.sin(a) * in, Math.cos(b) * in, Math.sin(b) * in,
                        Math.cos(b) * out, Math.sin(b) * out, Math.cos(a) * out, Math.sin(a) * out);
            }
        }
        return tiles;
    }

    private static List<Tile> line(ClientLevel level, GroundMark mark) {
        List<Tile> tiles = new ArrayList<>();
        Vec3 along = Vec3.directionFromRotation(0, mark.yaw());
        int far = (int) Math.ceil(mark.reach() / SIDE);
        int wide = Math.max(2, (int) Math.ceil(mark.width() / SIDE));
        for (int i = 0; i < far; i++) {
            double from = mark.reach() * i / far;
            double to = mark.reach() * (i + 1) / far;
            float when = (float) (to / mark.reach());
            for (int j = 0; j < wide; j++) strip(level, mark, tiles, along, when, false, from, to, mark.width() * ((double) j / wide - 0.5), mark.width() * ((j + 1.0) / wide - 0.5));
            strip(level, mark, tiles, along, when, true, from, to, -mark.width() / 2, -mark.width() / 2 + EDGE);
            strip(level, mark, tiles, along, when, true, from, to, mark.width() / 2 - EDGE, mark.width() / 2);
        }
        for (int j = 0; j < wide; j++) {
            double right = mark.width() * ((double) j / wide - 0.5);
            double left = mark.width() * ((j + 1.0) / wide - 0.5);
            lay(level, mark, tiles, 1, true, along.x * mark.reach() - along.z * right, along.z * mark.reach() + along.x * right, along.x * mark.reach() - along.z * left, along.z * mark.reach() + along.x * left,
                    along.x * (mark.reach() - EDGE) - along.z * left, along.z * (mark.reach() - EDGE) + along.x * left, along.x * (mark.reach() - EDGE) - along.z * right, along.z * (mark.reach() - EDGE) + along.x * right);
        }
        return tiles;
    }

    private static void strip(ClientLevel level, GroundMark mark, List<Tile> tiles, Vec3 along, float when, boolean edge, double from, double to, double right, double left) {
        lay(level, mark, tiles, when, edge, along.x * from - along.z * right, along.z * from + along.x * right, along.x * to - along.z * right, along.z * to + along.x * right,
                along.x * to - along.z * left, along.z * to + along.x * left, along.x * from - along.z * left, along.z * from + along.x * left);
    }

    private static void lay(ClientLevel level, GroundMark mark, List<Tile> tiles, float when, boolean edge, double... corners) {
        double x = (corners[0] + corners[2] + corners[4] + corners[6]) / 4;
        double z = (corners[1] + corners[3] + corners[5] + corners[7]) / 4;
        double y = ground(level, mark.at().x + x, mark.at().y, mark.at().z + z);
        if (!Double.isNaN(y)) tiles.add(new Tile(corners, y - mark.at().y + (edge ? 0.05 : 0.035), when, edge));
    }

    /** The top of what one stands on there, somewhat above or below this height, or not a number. */
    static double ground(BlockGetter level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 1.2, z).mutable();
        for (int i = 0; i < 5; i++, pos.move(0, -1, 0)) {
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            // Inside of a wall nobody stands.
            if (!shape.isEmpty()) return i == 0 ? Double.NaN : pos.getY() + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    static void draw(LevelRenderContext context, Vec3 camera, float now) {
        if (LAID.isEmpty()) return;
        List<Laid> all = List.copyOf(LAID);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), (pose, buffer) -> {
            for (Laid laid : all) {
                float age = now - laid.since;
                float full = Mth.clamp(age / Math.max(1, laid.mark.ticks()), 0, 1);
                float left = laid.mark.ticks() + laid.mark.stays() - age;
                float over = laid.mark.stays() > FLASH ? Mth.clamp(1 - left / FLASH, 0, 1) : Mth.clamp((age - laid.mark.ticks()) / FLASH, 0, 1);
                // It does not jump into view.
                float there = Math.min(1, age / 3) * (1 - over);
                Vec3 at = laid.mark.at().subtract(camera);
                for (Tile tile : laid.tiles) {
                    boolean filled = tile.when <= full;
                    int color = tile.edge || filled && full - tile.when < 0.08F ? LIGHT : RED;
                    int alpha = Math.round((tile.edge ? 215 : filled ? 125 : 55) * there);
                    if (age > laid.mark.ticks() && laid.mark.stays() <= FLASH && !tile.edge) alpha = Math.round(200 * there);
                    for (int i = 0; i < 4; i++) put(buffer, pose, at, tile, i, 0, color, alpha);
                    if (!tile.edge) continue;
                    int glow = Math.round((over > 0 ? 190 : 80 + 60 * full) * there);
                    put(buffer, pose, at, tile, 0, 0, color, glow);
                    put(buffer, pose, at, tile, 1, 0, color, glow);
                    put(buffer, pose, at, tile, 1, GLOWS, color, 0);
                    put(buffer, pose, at, tile, 0, GLOWS, color, 0);
                }
            }
        });
    }

    private static void put(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, Tile tile, int corner, double up, int color, int alpha) {
        buffer.addVertex(pose, (float) (at.x + tile.corners[2 * corner]), (float) (at.y + tile.y + up), (float) (at.z + tile.corners[2 * corner + 1]))
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha);
    }
}
