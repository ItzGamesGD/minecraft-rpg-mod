package dev.itzgamesgd.rpgmod.core.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Crafting materials, read from {@code data/rpgmod/materials/<id>.json}: {@code {"item": <stand-in item>, "name":
 * <translation key>, "model": <item model>}}. The model is for a stand-in that should look like another item, since
 * carrying some of the game's own items hands out advancements. Hunting and requests hand them out and the smithy takes them. An unmarked item of the same type
 * is not the material, so mined iron does not pay for smithing.
 */
public final class Materials {
    public record Material(Item item, String name, Optional<Identifier> model) {
        static Material parse(JsonElement element) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
            JsonObject json = element.getAsJsonObject();
            if (!json.has("item") || !json.has("name")) throw new IllegalArgumentException("item and name are both needed");
            Identifier item = Identifier.parse(json.get("item").getAsString());
            return new Material(BuiltInRegistries.ITEM.getOptional(item)
                    .orElseThrow(() -> new IllegalArgumentException("there is no item " + item)), json.get("name").getAsString(),
                    json.has("model") ? Optional.of(Identifier.parse(json.get("model").getAsString())) : Optional.empty());
        }
    }

    private static DataFolder<Material> folder;

    private Materials() {
    }

    /** Registers the folder. Called once, before the features start. */
    public static void install() {
        folder = DataFolders.register("materials", (id, json) -> Material.parse(json), (all, problem) -> { });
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

    /** What this player carries of it, to be shown. */
    public static Good good(Inventory inventory, String id) {
        return new Good(name(id), stack(id, 1), Optional.empty(), count(inventory, id));
    }

    public static int count(Inventory inventory, String id) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (is(inventory.getItem(slot), id)) count += inventory.getItem(slot).getCount();
        }
        return count;
    }

    /** Takes exactly this many. Check {@link #count} first: with too few it throws and takes nothing. */
    public static void take(Inventory inventory, String id, int count) {
        if (count(inventory, id) < count) throw new IllegalStateException("not enough " + id);
        int left = count;
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!is(stack, id)) continue;
            int taken = Math.min(left, stack.getCount());
            stack.shrink(taken);
            left -= taken;
        }
        inventory.setChanged();
    }

    private static boolean is(ItemStack stack, String id) {
        return !stack.isEmpty() && ItemMarks.material(stack).filter(id::equals).isPresent();
    }
}
