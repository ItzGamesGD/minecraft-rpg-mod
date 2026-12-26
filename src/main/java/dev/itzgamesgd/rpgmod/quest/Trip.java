package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonArray;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.RuleContext;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Takes the player along to a spot of a place, seen by them as a dark screen (decision 0079): {@code {"type":
 * "rpgmod:travel", "place": "forest_stones", "at": [0, 25], "yaw": 180}}, in the structure's own plan like an npc's. For
 * ways the story has nothing to tell on.
 */
record Trip(PlaceLookup places, String place, int x, int z, float yaw) implements Effect {
    /** Ticks: until it is dark, how long it stays so once they are there, and until all is seen again. */
    static final int DARKENS = 20;
    private static final int THERE = 30;
    private static final int LIGHTENS = 30;

    static Trip parse(PlaceLookup places, Fields fields) {
        JsonArray at = fields.get("at").getAsJsonArray();
        if (at.size() != 2) throw new IllegalArgumentException(fields.at("at") + " must be [x, z]");
        return new Trip(places, fields.text("place"), Json.integer(at.get(0), fields.at("at")), Json.integer(at.get(1), fields.at("at")), Json.integer(fields.get("yaw"), fields.at("yaw")));
    }

    /** It gets dark before they leave. */
    static void leave(ServerPlayer player) {
        Fades.show(player, DARKENS, 20 * 10, 1);
    }

    @Override
    public void apply(RuleContext ctx) {
        ServerPlayer player = ctx.player();
        ServerLevel level = player.level().getServer().overworld();
        places.anchor(level.getServer(), place).ifPresent(anchor -> {
            BlockPos column = anchor.column(x, z);
            level.getChunk(column);
            BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            player.stopRiding();
            player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), anchor.yaw(yaw), 0, true);
            player.resetFallDistance();
        });
        Fades.show(player, 0, THERE, LIGHTENS);
    }
}
