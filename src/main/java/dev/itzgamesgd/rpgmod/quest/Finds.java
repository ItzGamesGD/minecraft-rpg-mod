package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import java.util.Optional;
import java.util.function.BiPredicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Things that lie somewhere and hold a piece of the story, one per file of {@code data/rpgmod/finds} (decision 0068).
 * They are always there; only a player whose quest is at it finds something in it.
 *
 * <pre>{@code
 * { "name": "find.rpgmod.bandit_box", "place": "forest_clearing", "offset": [10, 5], "yaw": 90, "block": "minecraft:chest" }
 * }</pre>
 */
public final class Finds {
    private static final Fixture FIXTURE = new Fixture("find");
    private static final int PARTS = 3;
    private static final int LOOK_EVERY_TICKS = 40;

    record Find(String name, String place, int dx, int dz, int yaw, String block) {
        static Find parse(JsonElement element) {
            Fields fields = Fields.of(element, "find");
            if (!(fields.get("offset") instanceof JsonArray offset) || offset.size() != 2) throw new IllegalArgumentException("offset must be two numbers");
            Find find = new Find(fields.text("name"), fields.text("place"), Json.integer(offset.get(0), "offset"), Json.integer(offset.get(1), "offset"),
                    fields.whole("yaw", 0, 270), fields.text("block"));
            if (find.yaw % 90 != 0) throw new IllegalArgumentException("yaw must be a quarter turn");
            fields.end();
            return find;
        }
    }

    private final PlaceLookup places;
    private final DataFolder<Find> finds = DataFolders.register("finds", (id, json) -> Find.parse(json), (all, problem) -> { });

    /** @param searched whether there was something in it for that player */
    Finds(PlaceLookup places, BiPredicate<ServerPlayer, String> searched) {
        this.places = places;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell what this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            Optional<String> id = FIXTURE.idOf(entity);
            if (id.isEmpty()) return InteractionResult.PASS;
            if (!searched.test(server, id.get())) server.sendOverlayMessage(Component.translatable("message.rpgmod.find.nothing"));
            return InteractionResult.SUCCESS;
        });
    }

    Optional<BlockPos> column(MinecraftServer server, String id) {
        return finds.get(RpgIds.id(id)).flatMap(find -> places.anchor(server, find.place()).map(anchor -> anchor.column(find.dx(), find.dz())));
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % LOOK_EVERY_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        finds.all().forEach((file, find) -> places.anchor(server, find.place()).ifPresent(anchor -> {
            BlockPos column = anchor.column(find.dx(), find.dz());
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            String id = file.getPath();
            BlockPos at = column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
            FIXTURE.ensure(level, id, at, PARTS, () -> {
                FIXTURE.block(level, id, at, anchor.yaw(find.yaw()), find.block(), new float[] {1, 1, 1}, new float[] {-0.5F, 0, -0.5F}, Fixture.STRAIGHT, false, 0);
                FIXTURE.name(level, id, at, 1.3, find.name());
                FIXTURE.touch(level, id, at, 1.4F, 1.1F);
            });
        }));
    }
}
