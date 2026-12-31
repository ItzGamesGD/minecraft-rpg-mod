package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.GroundFire;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The fires of skills that burn on the ground (decision 0102). They hurt enemies only, and count as the player's. */
final class FireFields {
    /** Ticks from one time that a fire hurts to the next, and at least that many from one time that it spreads to the next. */
    static final int EVERY = 10;
    /** How far above or below the ground of whoever has lit it somebody may stand. */
    private static final double HIGH = 1.8;

    private static final class Field {
        private final ServerPlayer by;
        private final ServerLevel level;
        private final Vec3 at;
        private final float yaw;
        private final SkillPart.Fire fire;
        private final double attack;
        private int burnt;
        private int spreadAt = -EVERY;
        /** One in it has been struck. */
        private boolean struck;

        private Field(ServerPlayer by, SkillPart.Fire fire, double attack) {
            this.by = by;
            this.fire = fire;
            this.attack = attack;
            level = by.level();
            at = by.position();
            yaw = by.getYRot();
        }

        private boolean holds(LivingEntity who) {
            if (who.level() != level || Math.abs(who.getY() - at.y) > HIGH) return false;
            if (!fire.area().holds(who.getX() - at.x, who.getZ() - at.z, yaw, who.getBbWidth() / 2)) return false;
            return level.clip(new ClipContext(at.add(0, 1, 0), who.position().add(0, who.getBbHeight() / 2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by)).getType() == HitResult.Type.MISS;
        }
    }

    private final List<Field> fields = new ArrayList<>();

    void light(ServerPlayer by, SkillPart.Fire fire, double attack) {
        new GroundFire(by.position(), by.getYRot(), (float) fire.area().reach(), (float) fire.area().angle(), fire.lasts()).show(by.level());
        if (fire.damage() > 0 || fire.spreads() > 0) fields.add(new Field(by, fire, attack));
    }

    /** A blow of the player's own has met this one. */
    void struck(ServerPlayer by, LivingEntity target) {
        for (Field field : fields) if (field.by == by && !field.struck && field.fire.spreads() > 0 && field.burnt - field.spreadAt >= EVERY && field.holds(target)) field.struck = true;
    }

    void tick() {
        for (Field field : List.copyOf(fields)) {
            field.burnt++;
            double damage = field.burnt % EVERY == 0 ? field.fire.damage() : 0;
            if (field.struck) {
                damage += field.fire.spreads();
                field.spreadAt = field.burnt;
            }
            if (damage > 0) burn(field, (float) (damage * field.attack), field.struck);
            field.struck = false;
        }
        fields.removeIf(field -> field.burnt >= field.fire.lasts() || field.by.isRemoved() || field.by.level() != field.level);
    }

    private static void burn(Field field, float damage, boolean spreads) {
        double reach = field.fire.area().reach();
        DamageSource source = new DamageSource(field.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.ON_FIRE), null, field.by);
        for (LivingEntity who : field.level.getEntitiesOfClass(LivingEntity.class, new AABB(field.at, field.at).inflate(reach + 1, HIGH + 1, reach + 1), e -> e instanceof Enemy && e.isAlive())) {
            if (!field.holds(who)) continue;
            if (spreads) FightLooks.bursts(field.by, who);
            Burns.hurt(field.level, who, source, damage);
        }
    }

    void clear() {
        fields.clear();
    }
}
