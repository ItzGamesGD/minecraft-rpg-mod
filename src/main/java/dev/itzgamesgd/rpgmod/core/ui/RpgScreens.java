package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server side of every mod screen (decision 0018, core 6). A feature registers a {@link ScreenType}, opens it for a
 * player with the values to show, and gets the player's presses back. Open it again with new values to update it.
 * Everything here runs on the server thread.
 */
public final class RpgScreens {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/ui");
    private static final Map<Identifier, ScreenType<?>> TYPES = new ConcurrentHashMap<>();
    private static final OpenScreens OPEN = new OpenScreens();

    private RpgScreens() {
    }

    /** Registers the messages. Called once, before the features start. */
    public static void install() {
        PayloadTypeRegistry.clientboundPlay().register(ScreenMessages.Show.TYPE, ScreenMessages.Show.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ScreenMessages.Close.TYPE, ScreenMessages.Close.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ScreenMessages.Press.TYPE, ScreenMessages.Press.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ScreenMessages.Press.TYPE, (press, context) -> pressed(context.player(), press));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> OPEN.forget(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> OPEN.clear());
    }

    /** Adds a screen. Call it while the mod starts, on both sides. */
    public static <T> ScreenType<T> register(Identifier id, Codec<T> codec, ScreenType.ActionHandler handler) {
        ScreenType<T> type = new ScreenType<>(id, codec, handler);
        if (TYPES.putIfAbsent(id, type) != null) throw new IllegalStateException("screen " + id + " is already registered");
        return type;
    }

    /** Shows the screen with these values, or updates it if it is open. False if the player's client cannot show it. */
    public static <T> boolean open(ServerPlayer player, ScreenType<T> type, T values) {
        if (!ServerPlayNetworking.canSend(player, ScreenMessages.Show.TYPE)) return false;
        Tag encoded = type.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, player.registryAccess()), values)
                .getOrThrow(error -> new IllegalStateException("screen " + type.id() + ": " + error));
        int visit = OPEN.show(player.getUUID(), type.id());
        ServerPlayNetworking.send(player, new ScreenMessages.Show(type.id(), visit, encoded));
        return true;
    }

    /** Closes the screen if it is the one open for the player. */
    public static void close(ServerPlayer player, ScreenType<?> type) {
        if (isOpen(player, type)) close(player);
    }

    /** Closes whichever is open for the player. */
    public static void close(ServerPlayer player) {
        OPEN.visit(player.getUUID()).ifPresent(visit -> {
            OPEN.forget(player.getUUID());
            ServerPlayNetworking.send(player, new ScreenMessages.Close(visit));
        });
    }

    public static boolean isOpen(ServerPlayer player, ScreenType<?> type) {
        return OPEN.visit(player.getUUID(), type.id()).isPresent();
    }

    /** Whether any of these screens is open for the player. */
    public static boolean anyOpen(ServerPlayer player) {
        return OPEN.any(player.getUUID());
    }

    private static void pressed(ServerPlayer player, ScreenMessages.Press press) {
        if (!OPEN.isOpen(player.getUUID(), press.screen(), press.visit())) {
            LOGGER.debug("ignored {} on {} from {}: not open", press.action(), press.screen(), player.getUUID());
            return;
        }
        if (press.action().equals(ScreenMessages.CLOSED)) {
            OPEN.forget(player.getUUID());
            return;
        }
        TYPES.get(press.screen()).handler().handle(player, press.action(), press.argument());
    }
}
