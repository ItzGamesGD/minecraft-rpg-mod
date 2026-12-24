package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.HudMessage;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Hands what the server says each {@link HudType} shows to whoever draws it, and clears it when the player leaves. */
public final class ClientHuds {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/ui");
    private static final Map<Identifier, Entry<?>> HUDS = new HashMap<>();

    private record Entry<T>(HudType<T> type, Consumer<Optional<T>> drawer) {
        void show(RegistryAccess registries, Optional<Tag> encoded) {
            drawer.accept(encoded.map(tag -> type.codec().parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag)
                    .getOrThrow(error -> new IllegalStateException("hud " + type.id() + ": " + error))));
        }
    }

    private ClientHuds() {
    }

    /** Listens for the server's message. Called once when the client starts. */
    public static void install() {
        ClientPlayConnectionEvents.INIT.register((listener, minecraft) -> HUDS.values().forEach(entry -> entry.drawer().accept(Optional.empty())));
        ClientPlayNetworking.registerGlobalReceiver(HudMessage.TYPE, (message, context) -> {
            Entry<?> entry = HUDS.get(message.hud());
            if (entry == null) LOGGER.error("the server shows {}, which this client cannot draw", message.hud());
            else entry.show(context.client().level.registryAccess(), message.values());
        });
    }

    /** Says who draws it. Call it when the client starts. */
    public static <T> void register(HudType<T> type, Consumer<Optional<T>> drawer) {
        if (HUDS.putIfAbsent(type.id(), new Entry<>(type, drawer)) != null) {
            throw new IllegalStateException("hud " + type.id() + " already has a client class");
        }
    }
}
