package dev.itzgamesgd.rpgmod.core.event;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;

/**
 * Remembers which players hurt a mob and posts {@link MobKilled} for each when it dies, whatever dealt the last blow.
 * A player who has left, or is further than {@link #RANGE} blocks away, gets nothing. The memory goes with the mob and
 * is not saved.
 */
public final class KillCredits {
    public static final double RANGE = 64.0;
    /** An entity tag for mobs that are only there to practise on (decision 0063): nobody gets anything for them, and they do not count. */
    public static final String PRACTICE = "rpgmod.practice";

    private static final Map<Mob, Set<UUID>> HURT_BY = new WeakHashMap<>();

    private KillCredits() {
    }

    /** Hooks the game's own damage and death. Called once, before the features start. */
    public static void install() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (taken > 0 && entity instanceof Mob mob) remember(mob, source);
        });
        // The blow that kills is not reported as damage.
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
            remember(mob, source);
            Set<UUID> players = HURT_BY.remove(mob);
            if (players == null || mob.entityTags().contains(PRACTICE)) return;
            for (UUID id : players) {
                if (level.getPlayerByUUID(id) instanceof ServerPlayer player && player.distanceToSqr(mob) <= RANGE * RANGE) {
                    RpgEvents.post(new MobKilled(player, mob));
                }
            }
        });
    }

    /** For a fight that starts over: whoever hurt it before has no part in the next one. */
    public static void forget(Mob mob) {
        HURT_BY.remove(mob);
    }

    /** Someone who stands by this player has hurt it: the player has a part in it. */
    public static void helped(Mob mob, ServerPlayer player) {
        HURT_BY.computeIfAbsent(mob, m -> new LinkedHashSet<>()).add(player.getUUID());
    }

    /** The source's owner, so an arrow counts for the archer. */
    private static void remember(Mob mob, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            HURT_BY.computeIfAbsent(mob, m -> new LinkedHashSet<>()).add(player.getUUID());
        }
    }
}
