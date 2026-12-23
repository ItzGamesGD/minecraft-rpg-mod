package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.ScreenMessages;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Connects each {@link ScreenType} to the class that draws it, and opens, updates and closes screens as the server says. */
public final class ClientScreens {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/ui");
    private static final Map<Identifier, Entry<?>> SCREENS = new HashMap<>();

    /** The last visit the player closed. An update for it that was already on the way must not bring it back. */
    private static int lastClosed;

    private record Entry<T>(ScreenType<T> type, Function<T, RpgScreen<T>> factory) {
        void show(Minecraft minecraft, int visit, Tag encoded) {
            T values = type.codec().parse(RegistryOps.create(NbtOps.INSTANCE, minecraft.level.registryAccess()), encoded)
                    .getOrThrow(error -> new IllegalStateException("screen " + type.id() + ": " + error));
            if (minecraft.gui.screen() instanceof RpgScreen<?> open && open.visit() == visit) {
                @SuppressWarnings("unchecked") // one visit is one screen, so the same values
                RpgScreen<T> same = (RpgScreen<T>) open;
                same.show(values);
            } else {
                RpgScreen<T> screen = factory.apply(values);
                screen.beginVisit(visit);
                minecraft.gui.setScreen(screen);
            }
        }
    }

    private ClientScreens() {
    }

    /** Listens for the server's screen messages. Called once when the client starts. */
    public static void install() {
        // Another server counts its visits from the start again.
        ClientPlayConnectionEvents.INIT.register((listener, minecraft) -> lastClosed = 0);
        ClientPlayNetworking.registerGlobalReceiver(ScreenMessages.Show.TYPE, (show, context) -> {
            if (show.visit() == lastClosed) return;
            Entry<?> entry = SCREENS.get(show.screen());
            if (entry == null) {
                LOGGER.error("the server opened {}, which this client cannot draw", show.screen());
                return;
            }
            entry.show(context.client(), show.visit(), show.values());
        });
        ClientPlayNetworking.registerGlobalReceiver(ScreenMessages.Close.TYPE, (close, context) -> {
            if (context.client().gui.screen() instanceof RpgScreen<?> open && open.visit() == close.visit()) {
                open.closeFromServer();
            }
        });
    }

    static void closedByPlayer(int visit) {
        lastClosed = visit;
    }

    /** Says how to draw a screen. Call it when the client starts. */
    public static <T> void register(ScreenType<T> type, Function<T, RpgScreen<T>> factory) {
        if (SCREENS.putIfAbsent(type.id(), new Entry<>(type, factory)) != null) {
            throw new IllegalStateException("screen " + type.id() + " already has a client class");
        }
    }
}
