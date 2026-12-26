package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/** How players were when they saved, kept with the world (decision 0080). The world itself is not part of it. */
final class StorySaves extends SavedData {
    /** How many each player can keep. */
    static final int PLACES = 3;

    private record Item(int slot, ItemStack stack) {
        private static final Codec<Item> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("slot").forGetter(Item::slot),
                ItemStack.CODEC.fieldOf("stack").forGetter(Item::stack)).apply(i, Item::new));
    }

    /** One player at one moment, in the overworld. */
    record Save(PlayerProfile profile, List<Item> items, Vec3 at, float yaw, float pitch) {
        private static final Codec<Save> CODEC = RecordCodecBuilder.create(i -> i.group(
                PlayerProfile.CODEC.fieldOf("profile").forGetter(Save::profile),
                Item.CODEC.listOf().fieldOf("items").forGetter(Save::items),
                Vec3.CODEC.fieldOf("at").forGetter(Save::at),
                Codec.FLOAT.fieldOf("yaw").forGetter(Save::yaw),
                Codec.FLOAT.fieldOf("pitch").forGetter(Save::pitch)).apply(i, Save::new));

        private static Save of(ServerPlayer player) {
            List<Item> items = new ArrayList<>();
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (!inventory.getItem(slot).isEmpty()) items.add(new Item(slot, inventory.getItem(slot).copy()));
            }
            return new Save(PlayerProfiles.of(player.level().getServer()).get(player.getUUID()), List.copyOf(items), player.position(), player.getYRot(), player.getXRot());
        }

        private void restore(ServerPlayer player) {
            ServerLevel level = player.level().getServer().overworld();
            PlayerProfiles.of(level.getServer()).update(player.getUUID(), now -> profile);
            Inventory inventory = player.getInventory();
            inventory.clearContent();
            items.forEach(item -> inventory.setItem(item.slot(), item.stack().copy()));
            player.stopRiding();
            player.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true);
            player.resetFallDistance();
        }
    }

    private static final Codec<Map<UUID, Map<Integer, Save>>> PLAYERS = Codec.unboundedMap(UUIDUtil.STRING_CODEC,
            Codec.unboundedMap(Codec.STRING.xmap(Integer::parseInt, String::valueOf), Save.CODEC));
    private static final SavedDataType<StorySaves> TYPE = new SavedDataType<>(RpgIds.id("story_saves"), StorySaves::new,
            RecordCodecBuilder.create(i -> i.group(PLAYERS.optionalFieldOf("players", Map.of()).forGetter(saves -> saves.players)).apply(i, StorySaves::new)),
            DataFixTypes.SAVED_DATA_MAP_INDEX);

    private final Map<UUID, Map<Integer, Save>> players = new HashMap<>();

    private StorySaves() {
    }

    private StorySaves(Map<UUID, Map<Integer, Save>> players) {
        players.forEach((player, saves) -> this.players.put(player, new HashMap<>(saves)));
    }

    static StorySaves of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    Optional<Save> get(ServerPlayer player, int place) {
        return Optional.ofNullable(players.getOrDefault(player.getUUID(), Map.of()).get(place));
    }

    void save(ServerPlayer player, int place) {
        players.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).put(place, Save.of(player));
        setDirty();
    }

    /** False if there is nothing in that place. */
    boolean load(ServerPlayer player, int place) {
        Optional<Save> save = get(player, place);
        save.ifPresent(then -> then.restore(player));
        return save.isPresent();
    }
}
