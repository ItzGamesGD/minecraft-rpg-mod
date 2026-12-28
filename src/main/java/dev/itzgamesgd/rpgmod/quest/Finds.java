package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.FindLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.event.LookedInto;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Things that lie somewhere and hold a piece of the story, one per file of {@code data/rpgmod/finds} (decision 0068).
 * They are always there; only a player whose quest is at it finds something in it. What only that player is to see belongs
 * to a sight instead (decision 0085), see {@link FindLookup}.
 *
 * <pre>{@code
 * { "name": "find.rpgmod.bandit_box", "place": "forest_clearing", "offset": [10, 5], "yaw": 90, "block": "minecraft:chest",
 *   "level_with": [10, 9] }   // optional, for one under a roof: a spot under the sky with the same floor (decision 0071)
 * }</pre>
 */
public final class Finds {
    private static final Fixture FIXTURE = new Fixture("find");
    private static final int PARTS = 3;
    private static final int LOOK_EVERY_TICKS = 40;

    record Find(String name, String place, Offset at, int yaw, String block, Offset levelWith) {
        static Find parse(JsonElement element) {
            Fields fields = Fields.of(element, "find");
            Offset at = Offset.parse(fields.get("offset"), "offset");
            Find find = new Find(fields.text("name"), fields.text("place"), at, fields.whole("yaw", 0, 270), fields.text("block"),
                    fields.has("level_with") ? Offset.parse(fields.get("level_with"), "level_with") : at);
            if (find.yaw % 90 != 0) throw new IllegalArgumentException("yaw must be a quarter turn");
            fields.end();
            return find;
        }
    }

    /** Blocks from the middle of the place. */
    record Offset(int x, int z) {
        private static Offset parse(JsonElement json, String where) {
            if (!(json instanceof JsonArray two) || two.size() != 2) throw new IllegalArgumentException(where + " must be two numbers");
            return new Offset(Json.integer(two.get(0), where), Json.integer(two.get(1), where));
        }

        private BlockPos in(PlaceLookup.Anchor place) {
            return place.column(x, z);
        }
    }

    private final PlaceLookup places;
    private final FindLookup shown;
    private final DataFolder<Find> finds = DataFolders.register("finds", (id, json) -> Find.parse(json), this::check);
    private final BiPredicate<ServerPlayer, String> searched;

    /** @param searched whether there was something in it for that player */
    Finds(PlaceLookup places, FindLookup shown, BiPredicate<ServerPlayer, String> searched) {
        this.places = places;
        this.shown = shown;
        this.searched = searched;
        RpgEvents.listen(LookedInto.class, looked -> look(looked.player(), looked.find()));
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell what this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            Optional<String> id = FIXTURE.idOf(entity);
            if (id.isEmpty()) return InteractionResult.PASS;
            look(server, id.get());
            return InteractionResult.SUCCESS;
        });
    }

    private void check(SortedMap<Identifier, Find> files, Consumer<String> problem) {
        files.keySet().stream().filter(id -> shown.known(id.getPath())).forEach(id -> problem.accept(id + " has the name of a sight with something to look into"));
    }

    private void look(ServerPlayer player, String id) {
        if (!searched.test(player, id)) player.sendOverlayMessage(Component.translatable(shown.known(id) ? "message.rpgmod.find.seen" : "message.rpgmod.find.nothing"));
    }

    boolean knows(String id) {
        return finds.get(RpgIds.id(id)).isPresent() || shown.known(id);
    }

    Optional<BlockPos> column(ServerPlayer player, String id) {
        return finds.get(RpgIds.id(id)).flatMap(find -> places.anchor(player.level().getServer(), find.place()).map(anchor -> find.at().in(anchor))).or(() -> shown.where(player, id));
    }

    /** The place it lies in. */
    Optional<String> place(String id) {
        return finds.get(RpgIds.id(id)).map(Find::place);
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % LOOK_EVERY_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        finds.all().forEach((file, find) -> places.anchor(server, find.place()).ifPresent(anchor -> {
            BlockPos column = find.at().in(anchor), open = find.levelWith().in(anchor);
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column) || !level.isPositionEntityTicking(open)) return;
            String id = file.getPath();
            BlockPos at = column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, open.getX(), open.getZ()));
            FIXTURE.ensure(level, id, at, PARTS, () -> {
                FIXTURE.block(level, id, at, anchor.yaw(find.yaw()), find.block(), new float[] {1, 1, 1}, new float[] {-0.5F, 0, -0.5F}, Fixture.STRAIGHT, false, 0);
                FIXTURE.name(level, id, at, 1.3, find.name());
                FIXTURE.touch(level, id, at, 1.4F, 1.1F);
            });
        }));
    }
}
