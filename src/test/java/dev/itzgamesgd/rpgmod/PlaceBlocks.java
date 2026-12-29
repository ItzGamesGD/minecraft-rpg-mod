package dev.itzgamesgd.rpgmod;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.phys.Vec3;

/** Reads the shipped structures, for tests of what stands on or in them. */
public final class PlaceBlocks {
    private static final Path DATA = Path.of("src/main/resources/data/rpgmod");

    private PlaceBlocks() {
    }

    /** The blocks of what stands at a place, seen from its middle. */
    public static Map<Vec3, String> of(String place) throws IOException {
        Map<Vec3, String> found = new HashMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("worldgen/structure"))) {
            for (Path file : files.toList()) {
                JsonObject structure = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!structure.has("place") || !structure.get("place").getAsString().equals(place)) continue;
                JsonArray from = structure.has("offset") ? structure.getAsJsonArray("offset") : null;
                Vec3 shift = from == null ? Vec3.ZERO : new Vec3(from.get(0).getAsInt(), 0, from.get(1).getAsInt());
                for (JsonElement part : structure.getAsJsonArray("parts")) add(part.getAsJsonObject(), shift, found);
            }
        }
        assertFalse(found.isEmpty(), "nothing is built at " + place);
        return found;
    }

    private static void add(JsonObject part, Vec3 shift, Map<Vec3, String> found) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(DATA.resolve("structure/" + part.get("template").getAsString().replace("rpgmod:", "") + ".nbt"), NbtAccounter.unlimitedHeap());
        ListTag palette = tag.getListOrEmpty("palette");
        ListTag blocks = tag.getListOrEmpty("blocks");
        JsonArray offset = part.getAsJsonArray("offset");
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            ListTag pos = block.getListOrEmpty("pos");
            found.put(shift.add(offset.get(0).getAsInt() + pos.getIntOr(0, 0), offset.get(1).getAsInt() + pos.getIntOr(1, 0), offset.get(2).getAsInt() + pos.getIntOr(2, 0)),
                    palette.getCompoundOrEmpty(block.getIntOr("state", 0)).getStringOr("id", ""));
        }
    }
}
