package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RegionEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.sound.Music;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Notices when a player comes into a place or region and posts it (decision 0034), and lets them hear the music of a place that has any (decision 0083). Nothing of this is saved. */
final class PlaceWatch {
    private static final int EVERY_TICKS = 10;

    private record Where(Optional<String> place, Optional<String> region) {
        static final Where NOWHERE = new Where(Optional.empty(), Optional.empty());
    }

    /** By the place: {@code data/rpgmod/music/<place>.json}, see {@link Music}. */
    private final DataFolder<Music> music = DataFolders.register("music", (id, json) -> Music.parse(json), (all, problem) -> {
    });
    private final Map<UUID, Where> last = new HashMap<>();

    void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        RegionLayout layout = RpgWorld.layout(server).orElse(null);
        if (layout == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isDeadOrDying()) continue;
            Where now = player.level() == server.overworld() ? at(layout, player.getX(), player.getZ()) : Where.NOWHERE;
            Soundtrack.set(player, Soundtrack.Layer.PLACE, now.place.flatMap(place -> music.get(RpgIds.id(place))));
            if (player.isSpectator()) continue;
            Where before = last.put(player.getUUID(), now);
            if (before == null) before = Where.NOWHERE;
            if (!now.region.equals(before.region)) now.region.ifPresent(region -> RpgEvents.post(new RegionEntered(player, region)));
            if (!now.place.equals(before.place)) now.place.ifPresent(place -> RpgEvents.post(new PlaceEntered(player, place)));
        }
    }

    private static Where at(RegionLayout layout, double x, double z) {
        RegionHit hit = layout.at(x, z);
        return new Where(layout.placeAt(x, z).map(PlaceSlot::id), hit.inside() ? Optional.of(hit.region()) : Optional.empty());
    }

    void forget(UUID player) {
        last.remove(player);
    }

    void clear() {
        last.clear();
    }
}
