package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

/** Swords whose next blows are stronger (decision 0102). Only a blow of the sword itself that meets an enemy counts; one into the air uses nothing up. */
final class Charges {
    private static final int SECOND = 20;

    private static final class Charge {
        private final SkillPart.Charge part;
        private final double attack;
        private int ticksLeft;
        private int blows;
        /** Whom the last blow met, and how many before that in a row. */
        private UUID last;
        private int row;

        private Charge(SkillPart.Charge part, double attack) {
            this.part = part;
            this.attack = attack;
            ticksLeft = part.seconds() * SECOND;
            blows = part.blows();
        }
    }

    /** What comes of a blow comes a tick after it: a blow must not land in the middle of another. */
    private record Landed(ServerPlayer by, LivingEntity target, Charge charge, int row) {
    }

    private final Map<ServerPlayer, Charge> charged = new HashMap<>();
    private final List<Landed> landed = new ArrayList<>();
    private final Aftermath aftermath;

    Charges(Aftermath aftermath) {
        this.aftermath = aftermath;
    }

    void charge(ServerPlayer player, SkillPart.Charge part, double attack) {
        charged.put(player, new Charge(part, attack));
        Lasting.on(player, Lasting.BLADE, part.seconds() * SECOND);
    }

    /** Whether the player's sword waits for a blow. */
    boolean charged(ServerPlayer player) {
        return charged.containsKey(player);
    }

    /** The player's sword has met somebody, in a swing with some strength behind it. */
    void landed(ServerPlayer player, LivingEntity target) {
        Charge charge = charged.get(player);
        if (charge == null || !(target instanceof Enemy) || ItemMarks.classWeapon(player.getMainHandItem()).isEmpty()) return;
        charge.row = target.getUUID().equals(charge.last) ? charge.row + 1 : 0;
        charge.last = target.getUUID();
        landed.add(new Landed(player, target, charge, charge.row));
        if (--charge.blows <= 0) end(player);
    }

    private void end(ServerPlayer player) {
        charged.remove(player);
        Lasting.on(player, Lasting.BLADE, 0);
    }

    void tick() {
        List<Landed> now = List.copyOf(landed);
        landed.clear();
        for (Landed one : now) {
            ServerPlayer player = one.by;
            if (player.isRemoved() || one.target.level() != player.level()) continue;
            FightLooks.met(player, one.target, RpgSounds.HIT_HEAVY, "burst");
            Set<UUID> hit = new HashSet<>(Set.of(one.target.getUUID()));
            // From whom it has felled it still goes on to the others.
            if (one.target.isAlive()) SkillCast.hurt(player.level(), one.target, player.level().damageSources().playerAttack(player), (float) (one.charge.attack * one.charge.part.damage(one.row)));
            aftermath.mark(player, one.target, one.charge.part.marks(), one.charge.attack, hit);
        }
        for (Map.Entry<ServerPlayer, Charge> one : List.copyOf(charged.entrySet())) {
            if (--one.getValue().ticksLeft <= 0 || one.getKey().isDeadOrDying() || one.getKey().isRemoved()) end(one.getKey());
        }
    }

    void clear() {
        charged.clear();
        landed.clear();
    }
}
