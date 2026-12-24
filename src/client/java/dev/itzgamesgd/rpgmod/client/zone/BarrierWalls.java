package dev.itzgamesgd.rpgmod.client.zone;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.itzgamesgd.rpgmod.zone.barrier.BarrierGeometry;
import dev.itzgamesgd.rpgmod.zone.barrier.BarrierWallPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The wall the server last told of: a translucent film where the closed ground begins, which the player walks into as
 * into blocks. It is only there on this client; the server puts back whoever gets past (decision 0039).
 */
public final class BarrierWalls {
    /** How high the film reaches above and below the eyes. */
    private static final int BELOW = 24;
    private static final int ABOVE = 32;
    private static final int BAND = 4;
    private static final float LINE = 0.08F;
    private static final int LINE_ALPHA = 150;
    private static final int RED = 170;
    private static final int GREEN = 90;
    private static final int BLUE = 255;

    private static List<BarrierGeometry.Wall> wall = List.of();
    private static ClientLevel level;

    private BarrierWalls() {
    }

    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(BarrierWallPayload.TYPE, (payload, context) -> {
            wall = payload.wall();
            level = context.client().level;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> wall = List.of());
        LevelRenderEvents.COLLECT_SUBMITS.register(BarrierWalls::draw);
    }

    /** How many columns the wall around the player has now. For tests. */
    public static int size() {
        return current().size();
    }

    private static List<BarrierGeometry.Wall> current() {
        return level == Minecraft.getInstance().level ? wall : List.of();
    }

    /** The shapes the player, or what the player rides, would run into along the way. */
    public static List<VoxelShape> shapes(Entity entity, Vec3 movement, List<VoxelShape> others) {
        // In a world of one's own the server's entities come by here too; only the client's own movement is stopped.
        if (wall.isEmpty() || !entity.level().isClientSide()) return others;
        LocalPlayer player = Minecraft.getInstance().player;
        if (current().isEmpty() || player == null || entity != player && entity.getControllingPassenger() != player
                || player.isCreative() || player.isSpectator()) return others;
        AABB swept = entity.getBoundingBox().expandTowards(movement).inflate(1);
        List<VoxelShape> all = null;
        for (BarrierGeometry.Wall column : current()) {
            if (column.x() + 1 < swept.minX || column.x() > swept.maxX || column.z() + 1 < swept.minZ || column.z() > swept.maxZ) continue;
            if (all == null) all = new ArrayList<>(others);
            all.add(Shapes.create(new AABB(column.x(), swept.minY - 2, column.z(), column.x() + 1, swept.maxY + 2, column.z() + 1)));
        }
        return all == null ? others : all;
    }

    private static void draw(LevelRenderContext context) {
        List<BarrierGeometry.Wall> columns = current();
        if (columns.isEmpty()) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float time = (Minecraft.getInstance().level.getGameTime() % 120) / 120.0F;
        PoseStack pose = context.poseStack();
        context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(), (at, buffer) -> {
            int floor = Mth.floor(camera.y) - BELOW;
            floor -= Math.floorMod(floor, BAND);
            for (BarrierGeometry.Wall column : columns) {
                int faces = column.faces();
                float x = (float) (column.x() - camera.x);
                float z = (float) (column.z() - camera.z);
                for (int y = floor; y < camera.y + ABOVE; y += BAND) {
                    // Slow waves of light, so that it reads as something held up and not as a dirty window.
                    float wave = Mth.sin((time + (y + column.x() + column.z()) / 24.0F) * Mth.TWO_PI);
                    int alpha = 55 + Math.round(25 * wave);
                    float low = (float) (y - camera.y);
                    // A face runs along x or along z; every fourth block it has an upright line.
                    boolean alongX = Math.floorMod(column.x(), BAND) == 0;
                    boolean alongZ = Math.floorMod(column.z(), BAND) == 0;
                    if ((faces & BarrierGeometry.NORTH) != 0) face(at, buffer, x, z, x + 1, z, 0, -1, low, alpha, alongX);
                    if ((faces & BarrierGeometry.SOUTH) != 0) face(at, buffer, x, z + 1, x + 1, z + 1, 0, 1, low, alpha, alongX);
                    if ((faces & BarrierGeometry.WEST) != 0) face(at, buffer, x, z, x, z + 1, -1, 0, low, alpha, alongZ);
                    if ((faces & BarrierGeometry.EAST) != 0) face(at, buffer, x + 1, z, x + 1, z + 1, 1, 0, low, alpha, alongZ);
                }
            }
        });
    }

    /** One band of one side: the film, its lower line and sometimes an upright one, these a hair towards the open side. */
    private static void face(PoseStack.Pose pose, VertexConsumer buffer, float x0, float z0, float x1, float z1, int outX, int outZ,
                             float low, int alpha, boolean upright) {
        quad(pose, buffer, x0, z0, x1, z1, low, low + BAND, alpha);
        float ox = outX * 0.01F;
        float oz = outZ * 0.01F;
        quad(pose, buffer, x0 + ox, z0 + oz, x1 + ox, z1 + oz, low, low + LINE, LINE_ALPHA);
        if (!upright) return;
        float wide = LINE;
        quad(pose, buffer, x0 + ox, z0 + oz, x0 + ox + (x1 - x0) * wide, z0 + oz + (z1 - z0) * wide, low, low + BAND, LINE_ALPHA);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float x0, float z0, float x1, float z1, float low, float high, int alpha) {
        buffer.addVertex(pose, x0, low, z0).setColor(RED, GREEN, BLUE, alpha);
        buffer.addVertex(pose, x1, low, z1).setColor(RED, GREEN, BLUE, alpha);
        buffer.addVertex(pose, x1, high, z1).setColor(RED, GREEN, BLUE, alpha);
        buffer.addVertex(pose, x0, high, z0).setColor(RED, GREEN, BLUE, alpha);
    }
}
