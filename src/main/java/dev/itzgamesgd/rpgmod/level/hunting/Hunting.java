package dev.itzgamesgd.rpgmod.level.hunting;

import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntityType;

/** Gives each player who took part in a kill their own roll of the mob's {@link HuntingReward} (decision 0023). */
public final class Hunting {
    private final DataFolder<HuntingReward> rewards = DataFolders.register("hunting",
            (id, json) -> HuntingReward.parse(json), Hunting::check);

    private Hunting() {
    }

    /** Registers the folder and starts listening for kills. Called once by the level module. */
    public static Hunting install() {
        Hunting hunting = new Hunting();
        RpgEvents.listen(MobKilled.class, kill -> hunting.rewardOf(kill.mob().getType())
                .ifPresent(reward -> give(kill.player(), reward.roll(kill.mob().getRandom()))));
        return hunting;
    }

    static void check(SortedMap<Identifier, HuntingReward> files, Consumer<String> problem) {
        Map<Identifier, Identifier> byMob = new HashMap<>();
        files.forEach((file, reward) -> {
            for (Identifier mob : reward.mobs()) {
                Identifier other = byMob.putIfAbsent(mob, file);
                if (other != null) problem.accept(other + " and " + file + " both reward " + mob);
            }
            for (String material : reward.materials().keySet()) {
                if (!Materials.exists(material)) problem.accept(file + " gives unknown material " + material);
            }
        });
    }

    public Optional<HuntingReward> rewardOf(EntityType<?> mob) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob);
        return rewards.all().values().stream().filter(r -> r.mobs().contains(id)).findFirst();
    }

    /** Straight to the player, not onto the ground, so nobody else picks it up. What does not fit falls at their feet. */
    private static void give(ServerPlayer player, HuntingReward.Loot loot) {
        MutableComponent gained = Component.empty();
        if (loot.money() > 0) {
            PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.addMoney(loot.money()));
            gained.append(Component.translatable("message.rpgmod.hunting.money", loot.money()));
        }
        loot.materials().forEach((id, count) -> {
            player.getInventory().placeItemBackInInventory(Materials.stack(id, count), Prediction.SERVER_ONLY);
            if (!gained.getSiblings().isEmpty()) gained.append(Component.literal("   "));
            gained.append(Component.translatable("message.rpgmod.hunting.material", Materials.name(id), count));
        });
        if (!gained.getSiblings().isEmpty()) player.sendOverlayMessage(gained);
    }
}
