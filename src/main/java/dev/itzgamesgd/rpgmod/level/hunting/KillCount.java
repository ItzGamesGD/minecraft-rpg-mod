package dev.itzgamesgd.rpgmod.level.hunting;

import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import dev.itzgamesgd.rpgmod.core.rule.Counting;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;

/** How many of each mob a player has had a part in killing, for the condition {@code rpgmod:hunted} (decision 0061). */
public final class KillCount {
    /** By the mob's id. */
    private static final ProfileSection<Map<String, Integer>> SECTION =
            new ProfileSection<>("kills", Codec.unboundedMap(Codec.STRING, Codec.INT), Map.of());

    private KillCount() {
    }

    static void install() {
        RpgEvents.listen(MobKilled.class, kill -> add(kill.player(), BuiltInRegistries.ENTITY_TYPE.getKey(kill.mob().getType()), 1));
        Rules.condition("rpgmod:hunted", Hunted::parse);
    }

    public static void add(ServerPlayer player, Identifier mob, int more) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), profile -> {
            Map<String, Integer> kills = new HashMap<>(profile.section(SECTION));
            kills.merge(mob.toString(), more, Integer::sum);
            return profile.withSection(SECTION, Map.copyOf(kills));
        });
    }

    /**
     * Whether the player has killed that many: {@code {"type": "rpgmod:hunted", "mob": "#rpgmod:goblins", "at_least": 5, "below": 20}}.
     *
     * @param mob   an id, or a tag after a {@code #}
     * @param below from here on it no longer holds
     */
    private record Hunted(String mob, int least, int below) implements Counting {
        static Hunted parse(Fields fields) {
            int least = fields.whole("at_least", 1, 1_000_000);
            return new Hunted(fields.text("mob"), least, fields.has("below") ? fields.whole("below", least + 1, 1_000_000) : Integer.MAX_VALUE);
        }

        @Override
        public int count(ServerPlayer player) {
            Map<String, Integer> kills = PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(SECTION);
            return kills.entrySet().stream().filter(kind -> counts(kind.getKey())).mapToInt(Map.Entry::getValue).sum();
        }

        private boolean counts(String kind) {
            if (!mob.startsWith("#")) return kind.equals(mob);
            return BuiltInRegistries.ENTITY_TYPE.get(Identifier.parse(kind)).filter(type ->
                    type.is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(mob.substring(1))))).isPresent();
        }

        @Override
        public boolean test(ServerPlayer player) {
            int count = count(player);
            return count >= least && count < below;
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!mob.startsWith("#") && !BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(mob))) problem.accept("counts unknown mob " + mob);
        }
    }
}
