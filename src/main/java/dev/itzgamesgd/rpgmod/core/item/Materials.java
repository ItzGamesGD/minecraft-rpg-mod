package dev.itzgamesgd.rpgmod.core.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Crafting materials, read from {@code data/rpgmod/materials/<id>.json}: {@code {"item": <stand-in item>, "name":
 * <translation key>, "model": <item model>, "rare": true}}. The model is for a stand-in that should look like another
 * item, since carrying some of the game's own items hands out advancements. A rare one is not listed for whoever has
 * none of it, so that nobody wonders about what a story has yet to bring. Hunting and requests hand them out and the smithy takes
 * them. They are numbers in the profile, not items in the inventory (decision 0066); the item only shows what they are.
 */
public final class Materials {
    public record Material(Item item, String name, Optional<Identifier> model, boolean rare) {
        static Material parse(JsonElement element) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
            JsonObject json = element.getAsJsonObject();
            if (!json.has("item") || !json.has("name")) throw new IllegalArgumentException("item and name are both needed");
            Identifier item = Identifier.parse(json.get("item").getAsString());
            return new Material(BuiltInRegistries.ITEM.getOptional(item)
                    .orElseThrow(() -> new IllegalArgumentException("there is no item " + item)), json.get("name").getAsString(),
                    json.has("model") ? Optional.of(Identifier.parse(json.get("model").getAsString())) : Optional.empty(),
                    json.has("rare") && json.get("rare").getAsBoolean());
        }
    }

    /** How many of each a player has. They take no room in the inventory (decision 0066). */
    private static final ProfileSection<Map<String, Integer>> POUCH = new ProfileSection<>("materials",
            Codec.unboundedMap(Codec.STRING, ExtraCodecs.NON_NEGATIVE_INT), Map.of());
    private static final int COLLECT_EVERY_TICKS = 20;

    private static DataFolder<Material> folder;

    private Materials() {
    }

    /** Registers the folder. Called once, before the features start. */
    public static void install() {
        folder = DataFolders.register("materials", (id, json) -> Material.parse(json), (all, problem) -> { });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % COLLECT_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(Materials::collect);
        });
    }

    public static boolean exists(String id) {
        return folder.get(RpgIds.id(id)).isPresent();
    }

    /** Every material there is, in the order of their ids. */
    public static List<String> ids() {
        return folder.all().keySet().stream().map(Identifier::getPath).toList();
    }

    public static Component name(String id) {
        return folder.get(RpgIds.id(id)).<Component>map(m -> Component.translatable(m.name())).orElse(Component.literal(id));
    }

    /** The material as an item. The id must exist. */
    public static ItemStack stack(String id, int count) {
        Material material = folder.get(RpgIds.id(id)).orElseThrow(() -> new IllegalArgumentException("there is no material " + id));
        ItemStack stack = new ItemStack(material.item(), count);
        stack.set(DataComponents.ITEM_NAME, Component.translatable(material.name()));
        material.model().ifPresent(model -> stack.set(DataComponents.ITEM_MODEL, model));
        ItemMarks.markMaterial(stack, id);
        return stack;
    }

    /** What this player has of each, to be shown. Those that are not rare are there even with none of them. */
    public static List<Good> goods(ServerPlayer player) {
        return folder.all().entrySet().stream().filter(one -> !one.getValue().rare() || count(player, one.getKey().getPath()) > 0)
                .map(one -> good(player, one.getKey().getPath())).toList();
    }

    /** What this player has of it, to be shown. */
    public static Good good(ServerPlayer player, String id) {
        return new Good(name(id), stack(id, 1), Optional.empty(), count(player, id));
    }

    public static int count(ServerPlayer player, String id) {
        return profiles(player).get(player.getUUID()).section(POUCH).getOrDefault(id, 0);
    }

    /** Adds this many. There is no end to how many fit. */
    public static void add(ServerPlayer player, String id, int count) {
        if (!exists(id)) throw new IllegalArgumentException("there is no material " + id);
        if (count < 0) throw new IllegalArgumentException("cannot add " + count + " " + id);
        change(player, id, (int) Math.min(Integer.MAX_VALUE, (long) count(player, id) + count));
    }

    /** Takes exactly this many. Check {@link #count} first: with too few it throws and takes nothing. */
    public static void take(ServerPlayer player, String id, int count) {
        if (count(player, id) < count) throw new IllegalStateException("not enough " + id);
        change(player, id, count(player, id) - count);
    }

    private static void change(ServerPlayer player, String id, int count) {
        profiles(player).update(player.getUUID(), profile -> {
            Map<String, Integer> pouch = new TreeMap<>(profile.section(POUCH));
            if (count == 0) pouch.remove(id);
            else pouch.put(id, count);
            return profile.withSection(POUCH, Map.copyOf(pouch));
        });
    }

    /** Puts away what lies in the inventory as items: from a world before the pouch, or handed out by a command. */
    public static void collect(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            String id = stack.isEmpty() ? null : ItemMarks.material(stack).filter(Materials::exists).orElse(null);
            if (id == null) continue;
            int count = stack.getCount();
            inventory.setItem(slot, ItemStack.EMPTY);
            add(player, id, count);
        }
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }
}
