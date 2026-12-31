package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;

/**
 * Enemies set on fire by a skill. Not the game's own fire: this one is as strong as the player, counts as theirs and
 * goes out by itself. Whoever cannot burn takes nothing from it.
 */
final class Burns {
    private static final int SECOND = 20;

    private static final class Burn {
        private final ServerPlayer by;
        private final float damage;
        private int ticksLeft;

        private Burn(ServerPlayer by, float damage, int ticksLeft) {
            this.by = by;
            this.damage = damage;
            this.ticksLeft = ticksLeft;
        }
    }

    private final Map<LivingEntity, Burn> burning = new HashMap<>();

    /** A new fire takes the place of the old one, but hurts when that would have: blow after blow does not keep putting it off. */
    void light(ServerPlayer by, LivingEntity target, double damage, int seconds) {
        Burn before = burning.get(target);
        burning.put(target, new Burn(by, (float) damage, seconds * SECOND + (before == null ? 0 : before.ticksLeft % SECOND)));
        Lasting.on(target, Lasting.BURN, seconds * SECOND);
    }

    void tick() {
        // Whoever dies of it may set off anything, but nothing that lights another fire at once.
        for (Iterator<Map.Entry<LivingEntity, Burn>> each = burning.entrySet().iterator(); each.hasNext(); ) {
            Map.Entry<LivingEntity, Burn> entry = each.next();
            LivingEntity target = entry.getKey();
            Burn burn = entry.getValue();
            if (!target.isAlive() || target.isRemoved() || !(target.level() instanceof ServerLevel level)) {
                each.remove();
                continue;
            }
            burn.ticksLeft--;
            if (burn.ticksLeft % SECOND == 0) {
                // Without anyone who deals it directly, so that it pushes nobody.
                hurt(level, target, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.ON_FIRE), null, burn.by), burn.damage);
            }
            if (burn.ticksLeft <= 0) each.remove();
        }
    }

    /** Between two blows of a sword: neither may take the other away. */
    static void hurt(ServerLevel level, LivingEntity target, DamageSource source, float damage) {
        int pause = target.damageCooldownTime;
        target.damageCooldownTime = 0;
        target.hurtServer(level, source, damage);
        target.damageCooldownTime = pause;
    }

    void clear() {
        burning.clear();
    }
}
