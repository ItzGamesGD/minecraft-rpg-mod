package dev.itzgamesgd.rpgmod.combat.classes;

import dev.itzgamesgd.rpgmod.core.PlayerClassLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The start flow (decision 0016): a player who has not picked a class sees the class selection screen shortly after
 * joining, picks, and gets the class kit. The screen is the data-driven dialog {@code rpgmod:class_select}; its buttons
 * run {@code /rpgmod class choose <id>}, and the server decides.
 */
public final class ClassSelection {
    public static final ResourceKey<Dialog> DIALOG = ResourceKey.create(Registries.DIALOG, RpgIds.id("class_select"));
    /** Ticks after the player appears before the screen opens, so it does not open over the loading screen. */
    static final int OPEN_DELAY_TICKS = 40;

    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/classes");
    private static volatile ClassSelection current;

    private final ClassChoice choice = new ClassChoice(LOGGER);
    /** Players the screen was opened for since they joined; it opens once per visit, and again after a rejoin. */
    private final Set<UUID> shown = new HashSet<>();

    private ClassSelection() {
    }

    /** Registers the start flow's events, commands and {@link PlayerClassLookup}. Called once by the combat module. */
    public static ClassSelection install(RpgServices services) {
        ClassSelection selection = new ClassSelection();
        current = selection;
        services.register(PlayerClassLookup.class, selection.choice);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            selection.shown.clear();
            selection.choice.reload(server.getResourceManager());
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) selection.choice.reload(server.getResourceManager());
        });
        ServerTickEvents.END_SERVER_TICK.register(selection::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                ClassCommands.register(dispatcher, selection));
        return selection;
    }

    /** The installed start flow, for tests. */
    public static ClassSelection current() {
        return current;
    }

    public ClassChoice choice() {
        return choice;
    }

    /** Whether the screen opened by itself for this player since they joined. Server thread only; for tests. */
    public boolean wasShown(UUID player) {
        return shown.contains(player);
    }

    /**
     * Whether the screen opens by itself on joining. On by default. The region capture ({@code -Drpgmod.regions=true})
     * turns it off so the screen does not cover its photos; {@code -Drpgmod.classSelect.autoOpen=true|false} overrides.
     */
    static boolean autoOpen() {
        String set = System.getProperty("rpgmod.classSelect.autoOpen");
        if (set != null) return Boolean.parseBoolean(set);
        return !Boolean.getBoolean("rpgmod.regions");
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : players) online.add(player.getUUID());
        shown.retainAll(online);
        if (!autoOpen()) return;
        PlayerClasses records = PlayerClasses.of(server);
        for (ServerPlayer player : players) {
            if (player.tickCount < OPEN_DELAY_TICKS || shown.contains(player.getUUID())) continue;
            if (records.classOf(player.getUUID()).isPresent()) continue;
            if (open(player)) shown.add(player.getUUID());
        }
    }

    /** Opens the class selection screen for the player. False if the dialog is missing from the loaded data. */
    boolean open(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        var dialog = server.registryAccess().lookupOrThrow(Registries.DIALOG).get(DIALOG);
        if (dialog.isEmpty()) {
            LOGGER.error("the class selection dialog {} is not loaded", DIALOG);
            return false;
        }
        player.openDialog(dialog.get());
        return true;
    }

    /** Hands the kit to the player: the weapon into an empty main hand, armor onto empty armor slots, the rest into the
     * inventory (dropped at the player's feet if it is full). */
    public static void give(ServerPlayer player, List<ItemStack> kit) {
        for (int i = 0; i < kit.size(); i++) {
            ItemStack stack = kit.get(i).copy();
            if (i == 0 && player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                continue;
            }
            EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(slot).isEmpty()) {
                player.setItemSlot(slot, stack);
                continue;
            }
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack));
            }
        }
    }
}
