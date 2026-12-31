package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.GroundField;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What a skill leaves on the ground, or around whoever has cast it (decisions 0102 and 0103): fire, ice, mist, a whirlwind. It does something to enemies only, and counts as the player's. */
final class GroundFields {
    /** At least so many ticks from one time that a fire spreads to the next. */
    private static final int SPREADS = 10;
    /** How far above or below its ground somebody may stand. */
    private static final double HIGH = 1.8;

    private static final class Laid {
        private final ServerPlayer by;
        private final ServerLevel level;
        private final SkillPart.Field field;
        private final double attack;
        private final Vec3 from;
        private final float turned;
        private int gone;
        private int spreadAt = -SPREADS;
        /** One in it has been struck. */
        private boolean struck;

        private Laid(ServerPlayer by, SkillPart.Field field, double attack) {
            this.by = by;
            this.field = field;
            this.attack = attack;
            level = by.level();
            from = by.position();
            turned = by.getYRot();
        }

        private Vec3 at() {
            return field.follows() ? by.position() : from;
        }

        private boolean holds(LivingEntity who) {
            Vec3 at = at();
            if (who.level() != level || Math.abs(who.getY() - at.y) > HIGH) return false;
            if (!field.area().holds(who.getX() - at.x, who.getZ() - at.z, turned, who.getBbWidth() / 2)) return false;
            return level.clip(new ClipContext(at.add(0, 1, 0), who.position().add(0, who.getBbHeight() / 2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by)).getType() == HitResult.Type.MISS;
        }

        private boolean over() {
            return gone >= field.lasts() || by.isRemoved() || by.isDeadOrDying() && field.follows() || by.level() != level;
        }
    }

    private final List<Laid> laid = new ArrayList<>();
    /** Whoever is faster now. */
    private final Set<ServerPlayer> swift = new HashSet<>();
    private final Aftermath aftermath;

    GroundFields(Aftermath aftermath) {
        this.aftermath = aftermath;
    }

    void lay(ServerPlayer by, SkillPart.Field field, double attack) {
        if (field.follows()) {
            // A new one takes the place of the last.
            laid.removeIf(one -> one.by == by && one.field.follows());
            Lasting.on(by, field.look(), field.lasts(), (float) field.area().reach());
        } else {
            new GroundField(by.position(), by.getYRot(), (float) field.area().reach(), (float) field.area().angle(), field.lasts(), field.look()).show(by.level());
        }
        if (field.does()) laid.add(new Laid(by, field, attack));
    }

    /** A blow of the player's own has met this one. */
    void struck(ServerPlayer by, LivingEntity target) {
        for (Laid one : laid) if (one.by == by && !one.struck && one.field.spreads() > 0 && one.gone - one.spreadAt >= SPREADS && one.holds(target)) one.struck = true;
    }

    void tick() {
        for (Laid one : List.copyOf(laid)) {
            one.gone++;
            boolean now = one.gone % one.field.every() == 0;
            double damage = now ? one.field.damage() : 0;
            if (one.struck) {
                damage += one.field.spreads();
                one.spreadAt = one.gone;
            }
            if (damage > 0 || now && !one.field.marks().isEmpty()) touch(one, (float) (damage * one.attack), one.struck, now);
            one.struck = false;
        }
        laid.removeIf(Laid::over);
        speed();
    }

    /** Whoever has laid it is faster in some of them, for as long as they stand there. */
    private void speed() {
        Set<ServerPlayer> now = new HashSet<>();
        for (Laid one : laid) {
            if (one.field.speed() == 0 || !one.holds(one.by)) continue;
            now.add(one.by);
            AttributeInstance speed = one.by.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(CombatMoves.SWIFT, one.field.speed(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        swift.removeIf(player -> {
            if (now.contains(player)) return false;
            AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(CombatMoves.SWIFT);
            return true;
        });
        swift.addAll(now);
    }

    private void touch(Laid one, float damage, boolean spreads, boolean marks) {
        double reach = one.field.area().reach();
        Vec3 at = one.at();
        // Without anyone who deals it directly, so that it pushes nobody. What a whirlwind does are blows.
        DamageSource source = one.field.follows() ? one.level.damageSources().playerAttack(one.by)
                : new DamageSource(one.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(one.field.look().equals(GroundField.FIRE) ? DamageTypes.ON_FIRE : DamageTypes.FREEZE), null, one.by);
        for (LivingEntity who : one.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach + 1, HIGH + 1, reach + 1), e -> e instanceof Enemy && e.isAlive())) {
            if (!one.holds(who)) continue;
            if (spreads) FightLooks.bursts(one.by, who, "fire");
            if (damage > 0) Burns.hurt(one.level, who, source, damage);
            if (marks) aftermath.mark(one.by, who, one.field.marks(), one.attack, new HashSet<>(Set.of(who.getUUID())));
        }
    }

    void clear() {
        laid.clear();
        swift.clear();
    }
}
