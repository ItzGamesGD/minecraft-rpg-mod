package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Someone who fights beside the player (decision 0070): runs at the nearest enemy, strikes with what they hold, takes
 * cover behind their shield in between and staggers when hit. Nothing really hurts them, and they wear enemies down
 * rather than take them from the player.
 */
final class Fighter {
    /** How far around them they look for someone to fight. */
    private static final double SEES = 24;
    private static final double RUN = 0.23;
    private static final double HURRY = 0.28;
    /** From this near they go straight back to where they march. */
    private static final double STRAIGHT = 7;
    private static final double ARM = 2.3;
    /** Ticks: between two blows, until one falls, and how long the shield stays up after it. */
    private static final int RHYTHM = 26;
    private static final int FALLS = 5;
    private static final int COVER_FROM = 9;
    private static final int COVER_TO = 22;
    private static final float DAMAGE = 1.5F;
    /** Someone nearly down is left to the player: from this share of their health on it hardly hurts. */
    private static final float NEARLY = 0.35F;
    private static final float SCRATCH = 0.2F;
    private static final double BESIDE = 1.2;
    /** So many of them at one enemy at most. The others hold their posts. */
    private static final int TOGETHER = 3;

    /** @param name a translation key  @param skin a picture under textures/entity/npc  @param hand the item they fight with */
    record Looks(String name, String skin, Identifier hand, boolean shield) {
    }

    /** Can be fought, unlike the other figures, but not brought down. */
    static class Figure extends Mannequin {
        private int flinches;
        private Vec3 pushed = Vec3.ZERO;

        Figure(ServerLevel level) {
            super(EntityTypes.MANNEQUIN, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        /** So that mobs go after them. */
        @Override
        public boolean canBeSeenAsEnemy() {
            return true;
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
            if (!(source.getEntity() instanceof Mob mob)) return false;
            boolean covered = isUsingItem();
            level.playSound(null, getX(), getY(), getZ(), covered ? SoundEvents.SHIELD_BLOCK.value() : SoundEvents.PLAYER_HURT, SoundSource.NEUTRAL, 0.7F, 1);
            if (!covered) level.broadcastDamageEvent(this, source);
            flinches = covered ? 4 : 9;
            Vec3 off = position().subtract(mob.position()).multiply(1, 0, 1);
            pushed = off.lengthSqr() < 0.01 ? Vec3.ZERO : off.normalize().scale(covered ? 0.12 : 0.22);
            return true;
        }
    }

    private final Mannequin figure;
    /** Empty for an npc, who does not leave their spot. */
    private Optional<Vec3> post;
    private float yaw;
    /** Whether their post is going along with something, and they beside it. */
    private boolean marches;
    /** How far from their post, or from whom they stay with, someone may be for them to go there. */
    private double holds = Double.MAX_VALUE;
    private final Walker way = new Walker();
    private LivingEntity foe;
    private int into;
    private int strafe = 1;
    /** Whom they help, if it is one player: what they hurt counts for that one. */
    private Optional<ServerPlayer> helps = Optional.empty();
    /** How much harder than usual they strike. */
    private double power = 1;

    /** Someone who runs about. They join the world at their post. */
    static Fighter come(ServerLevel level, Vec3 post, float yaw, Looks looks) {
        Figure figure = new Figure(level);
        Figures.dress(figure, Optional.of(looks.skin()), Optional.of(looks.hand()), false);
        if (looks.shield()) figure.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        figure.setCustomName(Component.translatable(looks.name()));
        figure.setCustomNameVisible(true);
        Fighter fighter = new Fighter(figure, Optional.of(post), yaw);
        fighter.toPost();
        level.addFreshEntity(figure);
        return fighter;
    }

    /** An npc who strikes at what comes near. */
    static Fighter npc(Mannequin figure) {
        return new Fighter(figure, Optional.empty(), figure.getYRot());
    }

    /** Someone who goes about with this player and stands by them (decision 0085). */
    static Fighter helper(Figure figure, ServerPlayer player, double power) {
        Fighter fighter = new Fighter(figure, Optional.of(figure.position()), figure.getYRot());
        fighter.helps = Optional.of(player);
        fighter.power = power;
        return fighter;
    }

    private Fighter(Mannequin figure, Optional<Vec3> post, float yaw) {
        this.figure = figure;
        this.post = post;
        this.yaw = yaw;
    }

    Mannequin figure() {
        return figure;
    }

    boolean fighting() {
        return foe != null;
    }

    /** Puts them there at once, for when nobody sees it. */
    void toPost() {
        rest();
        way.stop();
        if (post.isEmpty()) figure.setYRot(yaw);
        else figure.snapTo(post.get().x, post.get().y, post.get().z, yaw, 0);
        figure.setYHeadRot(yaw);
        figure.setYBodyRot(yaw);
    }

    /** Their post is there now: they walk along as it moves. */
    void march(Vec3 at, float facing) {
        post = Optional.of(at);
        yaw = facing;
        marches = true;
    }

    /** They stop fighting and run there. */
    void leave(Vec3 to) {
        rest();
        post = Optional.of(to);
        marches = false;
    }

    /** The same, and look that way once they are there. */
    void stand(Vec3 at, float facing) {
        leave(at);
        yaw = facing;
    }

    /** They stay about their post: only whoever comes this near it is fought (decision 0079). */
    Fighter hold(double within) {
        holds = within;
        return this;
    }

    /** How far they are from their post. */
    double astray() {
        return post.map(at -> at.distanceTo(figure.position())).orElse(0.0);
    }

    /** They let go of whoever they are at. */
    void rest() {
        foe = null;
        into = 0;
        lower();
        figure.setPose(Pose.STANDING);
    }

    /**
     * One tick.
     *
     * @param foes    whom there is to fight
     * @param friends the others, so that they do not stand inside each other
     * @param with    whom they stay with instead of their post
     */
    void tick(int now, List<? extends LivingEntity> foes, List<Fighter> friends, Optional<? extends LivingEntity> with) {
        if (figure.isRemoved()) return;
        if (figure instanceof Figure one && one.flinches > 0) {
            one.flinches--;
            step(one.pushed);
            one.pushed = one.pushed.scale(0.7);
            return;
        }
        Vec3 middle = with.map(Entity::position).or(() -> post).orElse(figure.position());
        // Not back and forth with someone at the very edge.
        if (foe != null && (!foe.isAlive() || foe.isRemoved() || foe.distanceTo(figure) > SEES + 6 || foe.position().distanceTo(middle) > holds + 4)) rest();
        if (now % 10 == Math.floorMod(figure.getId(), 10) && into == 0) choose(foes.stream().filter(one -> one.position().distanceTo(middle) <= holds).toList(), friends);
        if (foe == null) goBack(now, with);
        else fight(now, friends);
    }

    /** The nearest, but rather one that no friend is at yet. */
    private void choose(List<? extends LivingEntity> foes, List<Fighter> friends) {
        double sees = post.isPresent() ? SEES : ARM + 1;
        foe = foes.stream().filter(one -> one.isAlive() && one.distanceTo(figure) <= sees && at(one, friends) < TOGETHER)
                .min(Comparator.comparingDouble(one -> one.distanceTo(figure) + 6 * at(one, friends))).orElse(null);
        if (foe == null) lower();
    }

    /** How many of the others are at this one. */
    private long at(LivingEntity one, List<Fighter> friends) {
        return friends.stream().filter(friend -> friend != this && friend.foe == one).count();
    }

    private void goBack(int now, Optional<? extends LivingEntity> with) {
        if (marches && with.isEmpty() && astray() < STRAIGHT) {
            keepUp();
            return;
        }
        Vec3 to = with.map(Entity::position).or(() -> post).orElse(figure.position());
        double enough = with.isPresent() ? 5 : 1.2;
        if (way.idle() && (now + figure.getId()) % 10 == 0 && figure.position().distanceTo(to) > enough) way.go(figure, to);
        if (with.isPresent() && figure.position().distanceTo(to) < 3) way.stop();
        if (way.walk(figure, RUN)) return;
        if (with.isPresent()) face(with.get());
        else {
            figure.setYRot(Mth.approachDegrees(figure.getYRot(), yaw, 15));
            figure.setYHeadRot(figure.getYRot());
        }
    }

    /** Straight on beside whatever goes along: the road is clear. */
    private void keepUp() {
        way.stop();
        Vec3 off = post.orElseThrow().subtract(figure.position());
        double flat = Math.hypot(off.x, off.z);
        double step = Math.min(flat, HURRY);
        double y = figure.getY() + Mth.clamp(off.y, -0.4, 0.35);
        float facing = Mth.approachDegrees(figure.getYRot(), flat > 1 ? Figures.toward(figure, post.get().x, post.get().z) : yaw, 15);
        if (flat > 0.01) figure.snapTo(figure.getX() + off.x / flat * step, y, figure.getZ() + off.z / flat * step, facing, 0);
        else figure.setYRot(facing);
        figure.setYHeadRot(facing);
    }

    private void fight(int now, List<Fighter> friends) {
        double away = Math.max(0, figure.distanceTo(foe) - foe.getBbWidth() / 2);
        if (into == 0 && away > ARM) {
            lower();
            if (post.isEmpty()) return;
            // Not all of them at once, and somebody they cannot get to is not looked for every tick.
            int turn = now + figure.getId();
            if (turn % 20 == 0 || way.idle() && turn % 5 == 0) way.go(figure, foe.position());
            if (!way.walk(figure, RUN)) face(foe);
            return;
        }
        way.stop();
        face(foe);
        into++;
        if (into == 1) {
            lower();
            figure.swing(InteractionHand.MAIN_HAND, figure.getMainHandItem().getAttackAnimation(), true);
        } else if (into == FALLS && away <= ARM + 0.7) {
            strike();
        } else if (into == COVER_FROM && figure.getOffhandItem().is(Items.SHIELD)) {
            figure.startUsingItem(InteractionHand.OFF_HAND);
            strafe = figure.getRandom().nextBoolean() ? 1 : -1;
        } else if (into == COVER_TO) {
            lower();
        }
        if (into >= RHYTHM) into = 0;
        if (post.isEmpty()) return;
        // Around whoever they fight while they take cover, and out of each other's way.
        Vec3 toward = foe.position().subtract(figure.position()).multiply(1, 0, 1).normalize();
        Vec3 move = into > COVER_FROM && into < COVER_TO ? new Vec3(-toward.z, 0, toward.x).scale(0.06 * strafe).subtract(toward.scale(away < 1.4 ? 0.05 : 0)) : Vec3.ZERO;
        for (Fighter friend : friends) {
            Vec3 off = figure.position().subtract(friend.figure.position()).multiply(1, 0, 1);
            if (friend != this && off.length() < BESIDE && off.lengthSqr() > 0.0001) move = move.add(off.normalize().scale(0.06));
        }
        step(move);
    }

    private void strike() {
        ServerLevel level = (ServerLevel) figure.level();
        // Someone with more strength than is good for them does not hold back.
        boolean nearly = power <= 1 && foe.getHealth() <= foe.getMaxHealth() * NEARLY;
        // It must not stand between the player's own blow and them.
        int cooldown = foe.damageCooldownTime;
        foe.damageCooldownTime = 0;
        helps.ifPresent(player -> {
            if (foe instanceof Mob mob) KillCredits.helped(mob, player);
        });
        foe.hurtServer(level, level.damageSources().mobAttack(figure), nearly ? SCRATCH : (float) (DAMAGE * power));
        foe.damageCooldownTime = Math.min(cooldown, foe.damageCooldownTime);
        Vec3 at = foe.position().add(0, foe.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.2, 0.2, 0.2, 0.1);
        RpgSounds.HIT.play(figure, 0.45, 1);
    }

    private void lower() {
        if (figure.isUsingItem()) figure.stopUsingItem();
    }

    private void face(LivingEntity at) {
        figure.setYRot(Mth.approachDegrees(figure.getYRot(), Figures.toward(figure, at.getX(), at.getZ()), 25));
        figure.setYHeadRot(figure.getYRot());
    }

    /** A little to that side, if there is room and ground. */
    private void step(Vec3 by) {
        if (by.lengthSqr() < 0.0001) return;
        Vec3 to = figure.position().add(by);
        var room = figure.getBoundingBox().move(by);
        if (figure.level().noCollision(figure, room.move(0, 0.05, 0)) && !figure.level().noCollision(figure, room.move(0, -0.2, 0))) figure.snapTo(to.x, to.y, to.z, figure.getYRot(), 0);
    }
}
