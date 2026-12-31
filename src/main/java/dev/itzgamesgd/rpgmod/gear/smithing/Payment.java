package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.server.level.ServerPlayer;

/** Paying the smith. */
public final class Payment {
    private Payment() {
    }

    public static boolean possible(ServerPlayer player, SmithingTrack.Cost cost) {
        PlayerProfile profile = PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
        return cost.money().entrySet().stream().allMatch(m -> profile.money(m.getKey()) >= m.getValue())
                && cost.materials().entrySet().stream().allMatch(m -> Materials.count(player, m.getKey()) >= m.getValue());
    }

    /** Takes it and makes the change it is for in one go. */
    public static void pay(ServerPlayer player, SmithingTrack.Cost cost, UnaryOperator<PlayerProfile> change) {
        cost.materials().forEach((id, count) -> Materials.take(player, id, count));
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> {
            PlayerProfile paid = change.apply(p);
            for (Map.Entry<String, Integer> money : cost.money().entrySet()) paid = paid.addMoney(money.getKey(), -money.getValue());
            return paid;
        });
    }
}
