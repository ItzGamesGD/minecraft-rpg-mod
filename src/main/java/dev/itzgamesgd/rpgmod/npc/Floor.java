package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * An upper floor of a building, for whoever does not stand under the open sky (decision 0090):
 * {@code {"ground": [0, -20], "up": 18}}. The highest block of a column is the roof there, so the height is counted from
 * a column of the same plan that is out in the open.
 *
 * @param up how many blocks the feet are above those of someone on that ground
 */
public record Floor(Line.Spot ground, int up) {
    static Floor parse(JsonElement element, String where) {
        Fields fields = Fields.of(element, where);
        Floor floor = new Floor(Line.Spot.parse(fields.get("ground"), fields.at("ground")), fields.whole("up", 1, 200));
        fields.end();
        return floor;
    }

    static Optional<Floor> of(Fields fields) {
        return fields.has("floor") ? Optional.of(parse(fields.get("floor"), fields.at("floor"))) : Optional.empty();
    }

    /** The same column at the height of the feet of whoever stands there. */
    BlockPos at(ServerLevel level, PlaceLookup.Anchor anchor, BlockPos column) {
        BlockPos open = anchor.column(ground.x(), ground.z());
        // Without its chunk every column is as low as the world.
        level.getChunk(open);
        return column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, open.getX(), open.getZ()) + up);
    }
}
