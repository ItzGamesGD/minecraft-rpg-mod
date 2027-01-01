package dev.itzgamesgd.rpgmod.core.item;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Things of the story a player carries for a while, such as a letter to hand over (decision 0079), read from
 * {@code data/rpgmod/keepsakes/<id>.json}: {@code {"model": "rpgmod:chief_letter"}}. The name is {@code item.rpgmod.<id>},
 * the line below it {@code item.rpgmod.<id>.about}. The profile says who has which. The item only shows it: it is bound to
 * the inventory like the class weapon, and one that is missing is put back.
 */
public final class Keepsakes {
    private static final ProfileSection<List<String>> OWNED = new ProfileSection<>("keepsakes", Codec.STRING.listOf(), List.of());
    private static final int LOOK_EVERY_TICKS = 20;
    /** Below the hotbar, where nobody reaches for a sword and finds a letter. */
    private static final int FIRST_SLOT = Inventory.getSelectionSize();

    private static DataFolder<Identifier> folder;
    /** What else is shown in the same way, such as the cores of bosses (decision 0104): each with the item it is seen as. */
    private static final List<Function<ServerPlayer, Map<String, Supplier<ItemStack>>>> ALSO = new ArrayList<>();

    private Keepsakes() {
    }

    /** Registers the folder. Called once, before the features start. */
    public static void install() {
        folder = DataFolders.register("keepsakes", (id, json) -> parse(json), (all, problem) -> { });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % LOOK_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(Keepsakes::show);
        });
    }

    private static Identifier parse(JsonElement json) {
        Fields fields = Fields.of(json, "keepsake");
        Identifier model = Identifier.parse(fields.text("model"));
        fields.end();
        return model;
    }

    /** Something a feature keeps for its players, by names that no keepsake has. Call {@link #show} when it changes. */
    public static void also(Function<ServerPlayer, Map<String, Supplier<ItemStack>>> more) {
        ALSO.add(more);
    }

    public static boolean exists(String id) {
        return folder.get(RpgIds.id(id)).isPresent();
    }

    public static Component name(String id) {
        return Component.translatable("item.rpgmod." + id);
    }

    /** It as an item. The id must exist. */
    public static ItemStack stack(String id) {
        // A stand-in the game itself does nothing with and gives no advancement for.
        ItemStack stack = new ItemStack(Items.FIREWORK_STAR);
        stack.set(DataComponents.ITEM_MODEL, folder.get(RpgIds.id(id)).orElseThrow(() -> new IllegalArgumentException("there is no keepsake " + id)));
        stack.set(DataComponents.ITEM_NAME, name(id));
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.rpgmod." + id + ".about").withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)),
                Component.translatable("item.rpgmod.keepsake").withStyle(style -> style.withItalic(false).withColor(ChatFormatting.LIGHT_PURPLE)))));
        ItemMarks.markKeepsake(stack, id);
        return stack;
    }

    public static boolean has(ServerPlayer player, String id) {
        return owned(player).contains(id);
    }

    public static void give(ServerPlayer player, String id) {
        if (!exists(id)) throw new IllegalArgumentException("there is no keepsake " + id);
        Set<String> more = new TreeSet<>(owned(player));
        more.add(id);
        change(player, more);
    }

    /** Whether the player had it. */
    public static boolean take(ServerPlayer player, String id) {
        Set<String> fewer = new TreeSet<>(owned(player));
        boolean had = fewer.remove(id);
        if (had) change(player, fewer);
        return had;
    }

    private static List<String> owned(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(OWNED);
    }

    private static void change(ServerPlayer player, Set<String> owned) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), profile -> profile.withSection(OWNED, List.copyOf(owned)));
        show(player);
    }

    /** Makes the inventory hold exactly what the player has: one of each. */
    public static void show(ServerPlayer player) {
        if (!player.isAlive()) return;
        Map<String, Supplier<ItemStack>> owned = new TreeMap<>();
        owned(player).stream().filter(Keepsakes::exists).forEach(id -> owned.put(id, () -> stack(id)));
        ALSO.forEach(more -> owned.putAll(more.apply(player)));
        Set<String> there = new HashSet<>();
        ItemMarks.keepsake(player.containerMenu.getCarried()).ifPresent(id -> {
            if (!owned.containsKey(id) || !there.add(id)) player.containerMenu.setCarried(ItemStack.EMPTY);
        });
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            String id = ItemMarks.keepsake(inventory.getItem(slot)).orElse(null);
            if (id != null && (!owned.containsKey(id) || !there.add(id))) inventory.setItem(slot, ItemStack.EMPTY);
        }
        // One that finds no room comes as soon as there is some.
        owned.forEach((id, item) -> {
            int slot = there.contains(id) ? -1 : free(inventory);
            if (slot >= 0) inventory.setItem(slot, item.get());
        });
    }

    private static int free(Inventory inventory) {
        for (int slot = FIRST_SLOT; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).isEmpty()) return slot;
        }
        return inventory.getFreeSlot();
    }
}
