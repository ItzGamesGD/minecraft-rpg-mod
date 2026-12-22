package dev.itzgamesgd.rpgmod.combat.e1;

import dev.itzgamesgd.rpgmod.core.CombatInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/** One player's E1 run: the elite, the player's combat state and the log. Ticked by {@link E1Runtime}. */
final class E1Session {
    private static final double PLAYER_RADIUS = E1Config.PLAYER_RADIUS;
    private static final double MAX_HEIGHT_GAP = 2.0;
    private static final double APPROACH_STOP = 1.6;

    private final E1Runtime runtime;
    private final UUID playerId;
    private final ServerLevel level;
    private final E1Config config;
    private final String styleId;
    private final E1Config.Style style;
    private final int run;
    private final String startedAt;
    private final Item weapon;
    private final EliteActor elite;
    private final EliteBrain brain;
    private final ComboTracker combo;
    private final DefenseState defense;
    private final RunLog log;
    private final int fightStartTick;
    private final int[] skillReadyTick = new int[E1Config.SKILL_COUNT];
    private final ServerBossEvent healthBar;
    private final ServerBossEvent staggerBar;

    private int pendingSkill = -1;
    private int pendingFireTick;
    private double glideStepX;
    private double glideStepZ;
    private int glideTicksLeft;
    private boolean attackResolved;
    private double stagger;
    private boolean ended;

    E1Session(E1Runtime runtime, ServerPlayer player, E1Config config, String styleId, int run, String startedAt,
            EliteActor elite, long seed, int now) {
        this.runtime = runtime;
        this.playerId = player.getUUID();
        this.level = (ServerLevel) player.level();
        this.config = config;
        this.styleId = styleId;
        this.style = config.style(styleId).orElseThrow();
        this.run = run;
        this.startedAt = startedAt;
        this.weapon = BuiltInRegistries.ITEM.getValue(Identifier.parse(config.settings().weaponItem()));
        this.elite = elite;
        this.brain = new EliteBrain(config.elite(), new Random(seed));
        this.combo = new ComboTracker(config.settings().combo());
        this.defense = new DefenseState(config.settings().dodge(), style);
        this.fightStartTick = now + config.settings().countdownTicks();
        this.log = new RunLog(fightStartTick);
        this.healthBar = new ServerBossEvent(UUID.randomUUID(), Component.literal(config.elite().name()), BossEvent.BossBarColor.RED,
                BossEvent.BossBarOverlay.PROGRESS);
        this.healthBar.addPlayer(player);
        if (style.defense() == E1Config.Defense.PARRY) {
            this.staggerBar = new ServerBossEvent(UUID.randomUUID(), Component.literal("그로기 게이지"), BossEvent.BossBarColor.YELLOW,
                    BossEvent.BossBarOverlay.NOTCHED_10);
            this.staggerBar.setProgress(0f);
            this.staggerBar.addPlayer(player);
        } else {
            this.staggerBar = null;
        }
    }

    UUID playerId() {
        return playerId;
    }

    EliteActor elite() {
        return elite;
    }

    boolean ended() {
        return ended;
    }

    /** What an automated play test may read about this run. Changes nothing. */
    E1Snapshot snapshot(ServerPlayer player, int now) {
        Vec3 e = elite.position();
        Vec3 p = player.position();
        int ready = 0;
        for (int i = 0; i < E1Config.SKILL_COUNT; i++) {
            if (now >= skillReadyTick[i]) {
                ready |= 1 << i;
            }
        }
        E1Config.Pattern pattern = brain.pattern();
        return new E1Snapshot(styleId, run, fighting(now), brain.phase().name(), pattern == null ? "" : pattern.id(),
                brain.ticksLeft(), e.x, e.z, Math.hypot(p.x - e.x, p.z - e.z), glideTicksLeft > 0, pendingSkill >= 0,
                defense.counterOpen(now), defense.dodgeReady(now), defense.parryReady(now), ready,
                Math.max(0, now - fightStartTick), elite.healthFraction());
    }

    private boolean fighting(int now) {
        return !ended && now >= fightStartTick;
    }

    private boolean holdingWeapon(ServerPlayer player) {
        return player.getMainHandItem().is(weapon);
    }

    // ---- ticking ------------------------------------------------------------------------------------------

    void tick(ServerPlayer player, int now) {
        if (ended) {
            return;
        }
        if (player == null || player.level() != level) {
            end(null, now, RunLog.Outcome.ABORTED, "");
            return;
        }
        if (!elite.alive()) {
            end(player, now, elite.mob().isDeadOrDying() ? RunLog.Outcome.KILL : RunLog.Outcome.ABORTED, "");
            return;
        }
        if (player.isDeadOrDying()) {
            end(player, now, RunLog.Outcome.DEATH, "other");
            return;
        }
        if (now < fightStartTick) {
            elite.faceToward(player.position());
            int left = (fightStartTick - now + 19) / 20;
            if ((fightStartTick - now) % 20 == 0) {
                actionBar(player, "시작까지 " + left + "초");
            }
            return;
        }
        tickGlide(player);
        if (pendingSkill >= 0 && now >= pendingFireTick) {
            int skill = pendingSkill;
            pendingSkill = -1;
            fireSkill(player, skill, now);
            if (ended) {
                return;
            }
        }
        tickElite(player, now);
        if (ended) {
            return;
        }
        healthBar.setProgress(elite.healthFraction());
        if (staggerBar != null) {
            staggerBar.setProgress((float) Math.min(1.0, stagger / style.groggy().staggerMax()));
        }
        if (now % 2 == 0) {
            actionBar(player, hud(now));
        }
    }

    private void tickElite(ServerPlayer player, int now) {
        Vec3 e = elite.position();
        Vec3 p = player.position();
        double distance = Math.hypot(p.x - e.x, p.z - e.z);
        EliteBrain.Step step = brain.tick(distance);
        E1Config.Pattern pattern = step.pattern();
        if (step.tracking()) {
            elite.faceToward(p);
        }
        switch (step.phase()) {
            case APPROACH -> {
                if (distance > APPROACH_STOP) {
                    elite.moveForward(Math.min(config.elite().moveSpeed(), distance - APPROACH_STOP));
                }
            }
            case TELEGRAPH -> {
                if (step.started()) {
                    attackResolved = false;
                    log.add(now, RunLog.Kind.ELITE_ATTACK, pattern.id(), 0);
                    E1Effects.sound(level, pattern.telegraph().sound(), e, 1.0f, (float) pattern.telegraph().pitch());
                }
                Vec3 front = e.add(Shapes.forwardX(elite.yaw()) * 0.8, 1.3, Shapes.forwardZ(elite.yaw()) * 0.8);
                E1Effects.particles(level, pattern.telegraph().particle(), front, 4, 0.25);
            }
            case ACTIVE -> {
                if (step.started()) {
                    Vec3 blade = e.add(Shapes.forwardX(elite.yaw()) * 1.2, 1.1, Shapes.forwardZ(elite.yaw()) * 1.2);
                    E1Effects.particles(level, "minecraft:sweep_attack", blade, 1, 0.0);
                    E1Effects.sound(level, "minecraft:entity.player.attack.sweep", e, 1.0f, 0.7f);
                }
                elite.moveForward(pattern.moveSpeed());
                Vec3 now3 = elite.position();
                if (!attackResolved && Math.abs(p.y - now3.y) < MAX_HEIGHT_GAP
                        && Shapes.covers(pattern.shape(), now3.x, now3.z, elite.yaw(), p.x, p.z, PLAYER_RADIUS)) {
                    resolveAttack(player, pattern, now);
                }
            }
            case GROGGY -> {
                if (now % 4 == 0) {
                    E1Effects.particles(level, "minecraft:electric_spark", e.add(0, 2.2, 0), 6, 0.4);
                }
            }
            case STUNNED -> {
                if (now % 4 == 0) {
                    E1Effects.particles(level, "minecraft:enchanted_hit", e.add(0, 2.2, 0), 4, 0.3);
                }
            }
            default -> {
            }
        }
    }

    private void resolveAttack(ServerPlayer player, E1Config.Pattern pattern, int now) {
        attackResolved = true;
        DefenseState.Outcome outcome = defense.resolve(now, pattern.parryable());
        String detail = pattern.id() + ":" + outcome.name().toLowerCase(java.util.Locale.ROOT);
        Vec3 at = player.position().add(0, 1, 0);
        switch (outcome) {
            case HIT -> {
                // Log what the player actually lost after armor and effects, not the pattern's base damage.
                float before = player.getHealth() + player.getAbsorptionAmount();
                player.hurtServer(level, E1Damage.source(level, E1Damage.ELITE_STRIKE, elite.mob()),
                        (float) pattern.damage());
                float lost = before - (player.getHealth() + player.getAbsorptionAmount());
                log.add(now, RunLog.Kind.DEFENSE, detail, Math.max(0f, lost));
                if (player.isDeadOrDying()) {
                    end(player, now, RunLog.Outcome.DEATH, pattern.id());
                }
            }
            case DODGED -> {
                log.add(now, RunLog.Kind.DEFENSE, detail, 0);
                E1Effects.sound(level, "minecraft:entity.player.attack.nodamage", at, 0.6f, 1.6f);
            }
            case PERFECT_DODGE -> {
                log.add(now, RunLog.Kind.DEFENSE, detail, 0);
                E1Effects.sound(level, "minecraft:block.amethyst_block.chime", at, 1.0f, 1.4f);
                E1Effects.particles(level, "minecraft:end_rod", at, 12, 0.5);
                actionBar(player, "반격 기회!");
            }
            case PARRIED -> {
                log.add(now, RunLog.Kind.DEFENSE, detail, 0);
                E1Effects.sound(level, "minecraft:item.shield.block", at, 1.0f, 1.2f);
                E1Effects.particles(level, "minecraft:crit", elite.position().add(0, 1.4, 0), 14, 0.4);
                brain.parried();
                stagger += style.parry().staggerPerParry();
                if (stagger >= style.groggy().staggerMax()) {
                    stagger = 0;
                    brain.hold(EliteBrain.Phase.GROGGY, style.groggy().durationTicks());
                    log.add(now, RunLog.Kind.GROGGY, "", 0);
                    E1Effects.sound(level, "minecraft:block.anvil.land", elite.position(), 0.8f, 0.8f);
                }
            }
        }
    }

    // ---- player actions -----------------------------------------------------------------------------------

    /** A basic attack on the elite. Returns false when the press was ignored (too soon, wrong item, not started). */
    boolean basicAttack(ServerPlayer player, int now) {
        if (!fighting(now) || !holdingWeapon(player) || pendingSkill >= 0) {
            return false;
        }
        int hit = combo.press(now);
        if (hit < 0) {
            return false;
        }
        if (defense.consumeCounter(now)) {
            E1Config.Counter counter = style.counter();
            double dealt = damageElite(player, counter.damage());
            log.add(now, RunLog.Kind.COUNTER, "counter", dealt);
            checkKill(player, now);
            E1Effects.sound(level, "minecraft:entity.player.attack.crit", elite.position(), 1.0f, 0.8f);
            E1Effects.particles(level, "minecraft:enchanted_hit", elite.position().add(0, 1.2, 0), 16, 0.5);
            combo.reset();
            if (!ended && counter.stunTicks() > 0) {
                brain.hold(EliteBrain.Phase.STUNNED, counter.stunTicks());
            }
        } else {
            double dealt = damageElite(player, config.settings().combo().hits().get(hit));
            log.add(now, RunLog.Kind.BASIC, Integer.toString(hit + 1), dealt);
            checkKill(player, now);
        }
        if (ended) {
            return true;
        }
        if (hit == config.settings().combo().hits().size() - 1) {
            E1Effects.sound(level, "minecraft:entity.player.attack.strong", elite.position(), 0.8f, 1.0f);
        }
        return true;
    }

    void input(ServerPlayer player, CombatInput input, int forward, int strafe, int now) {
        if (!fighting(now)) {
            return;
        }
        switch (input) {
            case DODGE -> dodge(player, forward, strafe, now);
            case PARRY -> parry(player, now);
            case SKILL_1 -> castSkill(player, 0, now);
            case SKILL_2 -> castSkill(player, 1, now);
            case SKILL_3 -> castSkill(player, 2, now);
        }
    }

    private void dodge(ServerPlayer player, int forward, int strafe, int now) {
        if (!defense.tryDodge(now)) {
            return;
        }
        float yaw = player.getYRot();
        double fx = Shapes.forwardX(yaw);
        double fz = Shapes.forwardZ(yaw);
        // Right of forward: yaw 0 faces +z, so right is -x.
        double rx = -fz;
        double rz = fx;
        double x = forward * fx + strafe * rx;
        double z = forward * fz + strafe * rz;
        if (forward == 0 && strafe == 0) {
            x = -fx;
            z = -fz;
        }
        double length = Math.hypot(x, z);
        E1Config.Dodge dodge = config.settings().dodge();
        startGlide(x / length, z / length, dodge.distance(), dodge.travelTicks());
        log.add(now, RunLog.Kind.DODGE, forward + "," + strafe, 0);
        E1Effects.sound(level, "minecraft:entity.player.attack.nodamage", player.position(), 0.6f, 1.8f);
        E1Effects.particles(level, "minecraft:cloud", player.position().add(0, 0.2, 0), 6, 0.3);
    }

    private void parry(ServerPlayer player, int now) {
        if (!defense.tryParry(now)) {
            return;
        }
        log.add(now, RunLog.Kind.PARRY_PRESS, "", 0);
        E1Effects.sound(level, "minecraft:item.armor.equip_iron", player.position(), 0.7f, 1.5f);
    }

    private void castSkill(ServerPlayer player, int index, int now) {
        if (pendingSkill >= 0 || now < skillReadyTick[index] || !holdingWeapon(player)) {
            return;
        }
        E1Config.Skill skill = config.settings().skills().get(index);
        skillReadyTick[index] = now + skill.cooldownTicks();
        combo.reset();
        if (skill.windupTicks() > 0) {
            pendingSkill = index;
            pendingFireTick = now + skill.windupTicks();
            E1Effects.sound(level, "minecraft:item.armor.equip_netherite", player.position(), 0.8f, 0.7f);
        } else {
            fireSkill(player, index, now);
        }
    }

    private void fireSkill(ServerPlayer player, int index, int now) {
        E1Config.Skill skill = config.settings().skills().get(index);
        Vec3 p = player.position();
        Vec3 e = elite.position();
        float yaw = player.getYRot();
        boolean sameHeight = Math.abs(p.y - e.y) < MAX_HEIGHT_GAP;
        double eliteRadius = elite.mob().getBbWidth() / 2.0;
        boolean hit = sameHeight && switch (skill.shape()) {
            case DASH -> Shapes.inLine(p.x, p.z, yaw, e.x, e.z, skill.range(), skill.width() / 2.0, eliteRadius);
            case CIRCLE -> Shapes.inCircleAhead(p.x, p.z, yaw, e.x, e.z, 0, skill.range(), eliteRadius);
            case CONE -> Shapes.inCone(p.x, p.z, yaw, e.x, e.z, skill.range(), skill.halfAngleDegrees(), eliteRadius);
        };
        if (skill.shape() == E1Config.SkillShape.DASH && skill.dashDistance() > 0) {
            startGlide(Shapes.forwardX(yaw), Shapes.forwardZ(yaw), skill.dashDistance(), skill.dashTicks());
        }
        Vec3 effectAt = skill.shape() == E1Config.SkillShape.CIRCLE
                ? p.add(0, 1, 0)
                : p.add(Shapes.forwardX(yaw) * 1.5, 1, Shapes.forwardZ(yaw) * 1.5);
        E1Effects.particles(level, skill.particle(), effectAt, skill.shape() == E1Config.SkillShape.CIRCLE ? 10 : 5,
                skill.shape() == E1Config.SkillShape.CIRCLE ? skill.range() * 0.5 : 0.6);
        E1Effects.sound(level, skill.sound(), p, 1.0f, 1.0f);
        double dealt = hit ? damageElite(player, skill.damage()) : 0;
        log.add(now, RunLog.Kind.SKILL, skill.id(), dealt);
        checkKill(player, now);
    }

    /** Deals damage to the elite with the equipment and groggy multipliers. Returns the damage before armor. */
    private double damageElite(ServerPlayer player, double base) {
        double amount = base * runtime.attackMultiplier(player);
        if (brain.phase() == EliteBrain.Phase.GROGGY && style.groggy() != null) {
            amount *= style.groggy().damageTakenMultiplier();
        }
        // Past Minecraft's 1024 health cap the mob gets the cap and every hit is scaled down to match max_health.
        elite.mob().hurtServer(level, E1Damage.source(level, E1Damage.PLAYER_STRIKE, player),
                (float) (amount * config.elite().damageScale()));
        return amount;
    }

    /** Ends the run as a kill once the hit that was just logged brought the elite down. */
    private void checkKill(ServerPlayer player, int now) {
        if (!ended && elite.mob().isDeadOrDying()) {
            end(player, now, RunLog.Outcome.KILL, "");
        }
    }

    private String hud(int now) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < E1Config.SKILL_COUNT; i++) {
            E1Config.Skill skill = config.settings().skills().get(i);
            int left = skillReadyTick[i] - now;
            parts.add(skill.name() + " " + (left <= 0 ? "✔" : String.format(java.util.Locale.ROOT, "%.1f", left / 20.0)));
        }
        parts.add("회피 " + (defense.dodgeReady(now) ? "✔" : "…"));
        if (style.defense() == E1Config.Defense.PARRY) {
            parts.add("패링 " + (defense.parryReady(now) ? "✔" : "…"));
        }
        if (defense.counterOpen(now)) {
            parts.add("반격!");
        }
        if (brain.phase() == EliteBrain.Phase.GROGGY) {
            parts.add("그로기!");
        }
        return String.join("  |  ", parts);
    }

    // ---- ending -------------------------------------------------------------------------------------------

    /** Ends the run, writes the log and reports in chat. {@code player} may be null when they left. */
    void end(ServerPlayer player, int now, RunLog.Outcome outcome, String cause) {
        if (ended) {
            return;
        }
        ended = true;
        log.end(Math.max(now, fightStartTick), outcome, cause);
        healthBar.removeAllPlayers();
        if (staggerBar != null) {
            staggerBar.removeAllPlayers();
        }
        if (outcome != RunLog.Outcome.KILL) {
            elite.remove();
        }
        List<String> lines = runtime.finish(this, log, config, styleId, style, run, startedAt);
        if (player != null) {
            for (String line : lines) {
                player.sendSystemMessage(Component.literal(line));
            }
        }
    }

    // ---- player movement and action bar -------------------------------------------------------------------

    /**
     * Moves the player {@code distance} blocks along the unit direction, evenly over {@code ticks} ticks. Done with
     * small teleports, which the client always follows; the arena is flat and open, so the player keeps their
     * height and is only kept inside the floor's edge.
     */
    private void startGlide(double dirX, double dirZ, double distance, int ticks) {
        glideStepX = dirX * distance / ticks;
        glideStepZ = dirZ * distance / ticks;
        glideTicksLeft = ticks;
    }

    private void tickGlide(ServerPlayer player) {
        if (glideTicksLeft <= 0) {
            return;
        }
        glideTicksLeft--;
        Vec3 p = player.position();
        Vec3 c = elite.center();
        double[] inside = Shapes.clampToDisc(p.x + glideStepX, p.z + glideStepZ, c.x, c.z, elite.radius() - 1.0);
        player.teleportTo(level, inside[0], p.y, inside[1], Set.<Relative>of(), player.getYRot(), player.getXRot(),
                true);
    }

    private static void actionBar(ServerPlayer player, String text) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
    }
}
