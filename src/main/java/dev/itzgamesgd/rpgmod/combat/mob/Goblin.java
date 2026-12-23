package dev.itzgamesgd.rpgmod.combat.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A goblin. It hops when it spots someone, runs at them, and winds up before it strikes: the blow lands only at the
 * moment the animation does, so stepping back in time avoids it. The kinds differ in numbers and looks.
 */
public final class Goblin extends Monster {
    /**
     * @param reach  how far from its middle the blow lands, in blocks
     * @param strike ticks from the start of the swing until the blow
     * @param swing  ticks until the swing is over
     */
    public enum Kind {
        MOSSEAR("mossear_goblin", 14, 2.5, 0.27, 1.45F, 1.7, 9, 22),
        OLIVEEAR("oliveear_goblin", 18, 4, 0.27, 1.5F, 2.2, 9, 22),
        COINPOUCH("coinpouch_goblin", 20, 3.5, 0.25, 1.7F, 2.7, 9, 24);

        private final String id;
        private final double health;
        private final double damage;
        private final double speed;
        final float height;
        private final double reach;
        private final int strike;
        private final int swing;

        Kind(String id, double health, double damage, double speed, float height, double reach, int strike, int swing) {
            this.id = id;
            this.health = health;
            this.damage = damage;
            this.speed = speed;
            this.height = height;
            this.reach = reach;
            this.strike = strike;
            this.swing = swing;
        }

        public String id() {
            return id;
        }

        AttributeSupplier.Builder attributes() {
            return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage)
                    .add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.FOLLOW_RANGE, 20);
        }
    }

    /** The animations were made a little faster than a player can read. */
    public static final float SWING_SPEED = 0.8F;
    private static final byte SWING_EVENT = 70;
    private static final byte SPOTTED_EVENT = 71;
    private static final int HOP_TICKS = 22;

    /** Client only: when each animation started. */
    public final AnimationState swinging = new AnimationState();
    public final AnimationState hopping = new AnimationState();

    private final Kind kind;
    private int hopLeft;
    /** Ticks into the swing, or 0 between swings. */
    private int swung;

    Goblin(EntityType<? extends Goblin> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        xpReward = 3;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new StrikeGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void setTarget(LivingEntity target) {
        boolean spotted = target != null && getTarget() == null;
        super.setTarget(target);
        if (spotted && getTarget() != null && hopLeft == 0 && onGround() && level() instanceof ServerLevel level) {
            hopLeft = HOP_TICKS;
            level.broadcastEntityEvent(this, SPOTTED_EVENT);
            playAmbientSound();
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (hopLeft > 0) hopLeft--;
        if (tickCount % 10 != 0) return;
        // Whoever reaches a safe place is left alone, and a goblin that ran in after them turns around.
        LivingEntity target = getTarget();
        if (target != null && Goblins.isSafe(level, target.getX(), target.getZ())) setTarget(null);
        if (Goblins.isSafe(level, getX(), getZ())) {
            setTarget(null);
            Vec3 out = Goblins.wayOut(level, position());
            getNavigation().moveTo(out.x, out.y, out.z, 1.2);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // Someone who is hit stops dancing.
        hopLeft = 0;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == SWING_EVENT) swinging.start(tickCount);
        else if (event == SPOTTED_EVENT) hopping.start(tickCount);
        else super.handleEntityEvent(event);
    }

    /** Whether it has started a swing whose blow has not landed yet. */
    public boolean windingUp() {
        return swung > 0 && swung < kind.strike;
    }

    /** Whoever is in a safe place is not a target, not even for a blow that was already on its way. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && !(level() instanceof ServerLevel level && Goblins.isSafe(level, target.getX(), target.getZ()));
    }

    private boolean reaches(LivingEntity target) {
        return canAttack(target) && distanceTo(target) <= kind.reach + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) < 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PIGLIN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PIGLIN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PIGLIN_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.5F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.PIGLIN_STEP, 0.12F, 1.3F);
    }

    private final class StrikeGoal extends MeleeAttackGoal {
        StrikeGoal() {
            super(Goblin.this, 1.15, true);
        }

        @Override
        public void stop() {
            super.stop();
            swung = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null && (hopLeft > 0 || swung > 0)) {
                getNavigation().stop();
                // It commits: once the blow is halfway up it no longer turns after the target.
                if (swung < kind.strike / 2) getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (swung > 0) swing(target);
                return;
            }
            super.tick();
        }

        private void swing(LivingEntity target) {
            swung++;
            if (swung == kind.strike) {
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.3F);
                if (reaches(target) && getSensing().hasLineOfSight(target)) doHurtTarget((ServerLevel) level(), target);
            }
            if (swung >= kind.swing) swung = 0;
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!isTimeToAttack() || !reaches(target) || !getSensing().hasLineOfSight(target)) return;
            resetAttackCooldown();
            swung = 1;
            level().broadcastEntityEvent(Goblin.this, SWING_EVENT);
        }
    }
}
