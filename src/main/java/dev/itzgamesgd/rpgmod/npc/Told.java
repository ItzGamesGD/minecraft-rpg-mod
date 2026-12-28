package dev.itzgamesgd.rpgmod.npc;

import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.server.level.ServerPlayer;

/** What people of the story have told a player in passing, so that nobody tells it twice (decision 0085). Kept in the profile. */
final class Told {
    private static final ProfileSection<Set<String>> SECTION = new ProfileSection<>("told", Codec.STRING.listOf().xmap(Set::copyOf, all -> List.copyOf(new TreeSet<>(all))), Set.of());

    private Told() {
    }

    static boolean has(ServerPlayer player, String what) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(SECTION).contains(what);
    }

    static void tell(ServerPlayer player, String what) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), profile -> {
            Set<String> more = new HashSet<>(profile.section(SECTION));
            more.add(what);
            return profile.withSection(SECTION, Set.copyOf(more));
        });
    }

    static void forget(ServerPlayer player) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), profile -> profile.withSection(SECTION, Set.of()));
    }
}
