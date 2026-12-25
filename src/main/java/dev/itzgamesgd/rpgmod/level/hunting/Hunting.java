package dev.itzgamesgd.rpgmod.level.hunting;

import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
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
        KillCount.install();
        RpgEvents.listen(MobKilled.class, kill -> hunting.rewardOf(kill.mob().getType())
                .flatMap(reward -> Rules.apply(reward.effects(), kill.player())).ifPresent(kill.player()::sendOverlayMessage));
        return hunting;
    }

    static void check(SortedMap<Identifier, HuntingReward> files, Consumer<String> problem) {
        Map<Identifier, Identifier> byMob = new HashMap<>();
        files.forEach((file, reward) -> {
            for (Identifier mob : reward.mobs()) {
                Identifier other = byMob.putIfAbsent(mob, file);
                if (other != null) problem.accept(other + " and " + file + " both reward " + mob);
            }
            Rules.check(reward.effects(), text -> problem.accept(file + " " + text));
        });
    }

    public Optional<HuntingReward> rewardOf(EntityType<?> mob) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob);
        return rewards.all().values().stream().filter(r -> r.mobs().contains(id)).findFirst();
    }
}
