package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * What is heard when a player's blows meet somebody (decision 0083). The same blow may be told of twice, as a usual one
 * and as the counter it was, and it may meet a whole crowd. So it is only at the end of a tick that each target is heard,
 * once and with the strongest it took, and of a crowd no more than a few.
 */
final class HitSounds {
    private static final double[] VOLUMES = {1, 0.7, 0.5};

    /** @param at where they were struck: whoever falls may be gone by the end of the tick */
    private record Met(ServerPlayer player, LivingEntity target, Vec3 at, RpgSounds sound) {
        private double far() {
            return at.distanceTo(player.position());
        }
    }

    private static final Map<ServerPlayer, List<Met>> MET = new HashMap<>();

    private HitSounds() {
    }

    static void install() {
        ServerTickEvents.END_SERVER_TICK.register(HitSounds::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MET.clear());
    }

    /** With anything but the class weapon in hand the game's own sounds are heard. */
    static void met(ServerPlayer player, LivingEntity target, RpgSounds sound) {
        if (ItemMarks.classWeapon(player.getMainHandItem()).isEmpty()) return;
        List<Met> all = MET.computeIfAbsent(player, id -> new ArrayList<>());
        Met before = all.stream().filter(met -> met.target == target).findFirst().orElse(null);
        // They stand in order there, the strongest last.
        if (before != null && before.sound.compareTo(sound) >= 0) return;
        all.remove(before);
        all.add(new Met(player, target, target.position().add(0, target.getBbHeight() * 0.6, 0), sound));
    }

    private static void tick(MinecraftServer server) {
        MET.forEach((player, all) -> {
            all.sort(Comparator.comparing(Met::sound).reversed().thenComparingDouble(Met::far));
            for (int i = 0; i < Math.min(VOLUMES.length, all.size()); i++) {
                all.get(i).sound.play(player.level(), all.get(i).at, SoundSource.PLAYERS, VOLUMES[i], 1);
            }
        });
        MET.clear();
    }
}
