package dev.itzgamesgd.rpgmod.core.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

/**
 * Things a player carries and uses up, read from {@code data/rpgmod/supplies/<id>.json}: an item in the game's own format,
 * without a count (decision 0069). Unlike {@link Materials} they are items in the inventory. One that also is in a class's
 * kit or a chest has to be written the same there, or they do not stack.
 */
public final class Supplies {
    private static DataFolder<JsonObject> folder;

    private Supplies() {
    }

    /** Registers the folder. Called once, before the features start. */
    public static void install() {
        folder = DataFolders.register("supplies", (id, json) -> parse(json), (all, problem) -> { });
    }

    private static JsonObject parse(JsonElement element) {
        if (!element.isJsonObject() || !element.getAsJsonObject().has("id")) throw new IllegalArgumentException("not an item");
        if (element.getAsJsonObject().has("count")) throw new IllegalArgumentException("whoever hands it out says how many");
        return element.getAsJsonObject();
    }

    public static boolean exists(String id) {
        return folder.get(RpgIds.id(id)).isPresent();
    }

    public static Component name(String id) {
        return Component.translatable("item.rpgmod." + id);
    }

    /** One of it. The id must exist. */
    public static ItemStack stack(String id, HolderLookup.Provider registries) {
        JsonObject json = folder.get(RpgIds.id(id)).orElseThrow(() -> new IllegalArgumentException("there is no supply " + id));
        return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), json)
                .getOrThrow(error -> new IllegalArgumentException("supply " + id + ": " + error));
    }

    /** It, and how many of it the player carries, to be shown. */
    public static Good good(ServerPlayer player, String id) {
        ItemStack stack = stack(id, player.registryAccess());
        int count = 0;
        for (ItemStack carried : player.getInventory()) if (ItemStack.isSameItemSameComponents(carried, stack)) count += carried.getCount();
        return new Good(name(id), stack, Optional.empty(), count);
    }

    /** Puts this many into the player's inventory, and at their feet what does not fit. */
    public static void give(ServerPlayer player, String id, int count) {
        ItemStack stack = stack(id, player.registryAccess()).copyWithCount(count);
        if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false, Prediction.SERVER_ONLY);
    }
}
