package dev.itzgamesgd.rpgmod.combat.mob;

import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A goblin, or a bandit, who fights the same way (decision 0040). A goblin hops when it spots someone; both runs at them, and winds up before it strikes: the blow lands only at the
 * moment the animation does, so stepping back in time avoids it. The kinds differ in numbers and looks; how each
 * strikes is its {@link AttackPattern}. A dodged or parried blow can stagger it (decision 0034).
 */
public final class Goblin extends Monster implements Staggers {
    public enum Kind {
        MOSSEAR("mossear_goblin", 14, 2.5, 0.27, 1.45F),
        OLIVEEAR("oliveear_goblin", 18, 4, 0.27, 1.5F),
        COINPOUCH("coinpouch_goblin", 20, 3.5, 0.25, 1.7F),
        /** The elite at the far end of a hunting ground (decision 0053). Drawn as a big oliveear until it has a model of its own. */
        CAPTAIN("goblin_captain", 70, 6, 0.25, 1.5F),
        /** Grown over with violet stone that a usual sword does not get through (decision 0070). */
        STONECLAD("stoneclad_goblin", 130, 7, 0.24, 1.5F),
        /** The same stone has begun to grow on it (decision 0072). */
        STONETOUCHED("stonetouched_goblin", 26, 5, 0.28, 1.5F),
        /** The bandit chief's men. A person, not a goblin: no hop, and no place is closed to them. */
        BANDIT("bandit", 16, 2.5, 0.27, 1.95F),
        /** Leads those who are left once the chief is beaten (decision 0071). */
        BANDIT_DEPUTY("bandit_deputy", 120, 5, 0.26, 1.95F);

        private final String id;
        private final double health;
        private final double damage;
        private final double speed;
        final float height;

        Kind(String id, double health, double damage, double speed, float height) {
            this.id = id;
            this.health = health;
            this.damage = damage;
            this.speed = speed;
            this.height = height;
        }

        public String id() {
            return id;
        }

        public boolean goblin() {
            return this != BANDIT && this != BANDIT_DEPUTY;
        }

        /** Whose model and texture it is drawn with. */
        public String look() {
            return this == CAPTAIN ? OLIVEEAR.id : id;
        }

        AttributeSupplier.Builder attributes() {
            AttributeSupplier.Builder all = Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage)
                    .add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.FOLLOW_RANGE, 20);
            return switch (this) {
                case CAPTAIN -> all.add(Attributes.SCALE, 1.45).add(Attributes.KNOCKBACK_RESISTANCE, 0.7);
                case STONECLAD -> all.add(Attributes.SCALE, 1.6).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1.6);
                case STONETOUCHED -> all.add(Attributes.SCALE, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
                case BANDIT_DEPUTY -> all.add(Attributes.SCALE, 1.18).add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
                default -> all;
            };
        }
    }

    /** The tick at which the blow falls in the swing animation as it was drawn. */
    private static final float DRAWN_STRIKE = 7.2F;
    /** So that the client swings as slowly as the server strikes. */
    private static final EntityDataAccessor<Integer> STRIKE = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> STAGGERED = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
    /** Whether its armor lies in pieces. */
    private static final EntityDataAccessor<Boolean> BROKEN = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
    private static final byte SWING_EVENT = 70;
    private static final byte SPOTTED_EVENT = 71;
    private static final byte STAGGER_EVENT = 72;
    /** How long it hops when it spots someone, before it runs at them. */
    public static final int HOP_TICKS = 8;
    /** Whoever strikes its armor from this near is thrown back so fast. */
    private static final double PUSHES = 4.5;
    private static final double PUSH = 0.55;
    /** How long it is open once its armor has burst. */
    private static final int SHATTERED_TICKS = 60;
    /** How far from its pack's spot (decision 0035) it goes after someone, in blocks. */
    public static final int CHASE = 40;

    /** Client only: when each animation started. */
    public final AnimationState swinging = new AnimationState();
    public final AnimationState hopping = new AnimationState();

    private final Kind kind;
    private int hopLeft;
    /** How far from its home it strolls while nobody is there; it goes after someone much farther. */
    private int strollRadius = -1;
    /** Whether it goes into safe places, because the story sends it there (decision 0059). */
    private boolean storms;
    /** Ticks into the swing, or 0 between swings. */
    private int swung;
    private int staggerLeft;
    private double damageTaken = 1;
    /** How long it has been fighting, for one whose blows become heavier (see {@link AttackPattern.Armor}). */
    private int fought;

    Goblin(EntityType<? extends Goblin> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        xpReward = 0; // Experience comes from the hunting files (decision 0048).
        if (kind != Kind.BANDIT_DEPUTY || level.isClientSide()) return;
        // How hard he strikes is his own, not the axe's.
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        setItemSlot(EquipmentSlot.MAINHAND, axe);
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    public Kind kind() {
        return kind;
    }

    /** The tick of its swing at which the blow falls, as the server has it. */
    public int strikeTicks() {
        return entityData.get(STRIKE);
    }

    private boolean keptOut(ServerLevel level, double x, double z) {
        return kind.goblin() && !storms && Goblins.isSafe(level, x, z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STRIKE, AttackPattern.FALLBACK.strike());
        builder.define(STAGGERED, false);
        builder.define(BROKEN, false);
    }

    private AttackPattern pattern() {
        return Goblins.pattern(kind);
    }

    /** How fast the swing animation has to run for its blow to fall when the real one does. */
    public float swingSpeed() {
        return DRAWN_STRIKE / entityData.get(STRIKE);
    }

    @Override
    public boolean staggered() {
        return entityData.get(STAGGERED);
    }

    /** Whether it had armor and has lost it. */
    public boolean broken() {
        return entityData.get(BROKEN);
    }

    /** Whether its armor holds against this player. */
    public boolean armoredAgainst(ServerPlayer player) {
        return !broken() && pattern().armor().filter(armor -> !armor.opensTo().test(player)).isPresent();
    }

    /** Whether its blows can no longer be parried. */
    private boolean heavy() {
        return !broken() && pattern().armor().filter(armor -> fought > armor.heavyAfter() * 20).isPresent();
    }

    @Override
    public void stagger(Cause cause, int ticks, double damageTaken) {
        // Whoever cannot scratch it does not make it waver either.
        if (getTarget() instanceof ServerPlayer player && armoredAgainst(player)) return;
        // A counter on one that a parry already opened does not close it again.
        staggerLeft = Math.max(staggerLeft, ticks);
        this.damageTaken = Math.max(this.damageTaken, damageTaken);
        entityData.set(STAGGERED, true);
        swung = 0;
        hopLeft = 0;
        getNavigation().stop();
        level().broadcastEntityEvent(this, STAGGER_EVENT);
    }

    /** While it is staggered it does nothing at all; the game skips its thinking. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || staggerLeft > 0;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (staggerLeft == 0 || level().isClientSide()) return;
        if (staggerLeft % 6 == 0) MoveCues.DAZED.play(this, 1.1);
        if (--staggerLeft > 0) return;
        damageTaken = 1;
        entityData.set(STAGGERED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new StrikeGoal());
        // Only for one that belongs somewhere.
        goalSelector.addGoal(5, new GoHomeGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7) {
            @Override
            protected Vec3 getPosition() {
                Vec3 to = super.getPosition();
                return to == null || fromHome(to.x, to.z) > strollRadius() ? null : to;
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void setTarget(LivingEntity target) {
        boolean spotted = target != null && getTarget() == null;
        super.setTarget(target);
        if (kind.goblin() && spotted && getTarget() != null && hopLeft == 0 && onGround() && level() instanceof ServerLevel level) {
            hopLeft = HOP_TICKS;
            level.broadcastEntityEvent(this, SPOTTED_EVENT);
            playAmbientSound();
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (hopLeft > 0) hopLeft--;
        entityData.set(STRIKE, pattern().strike());
        if (getTarget() != null) fought++;
        if (tickCount % 10 != 0) return;
        // Whoever reaches a safe place is left alone, and a goblin that ran in after them turns around.
        LivingEntity target = getTarget();
        if (target != null && (keptOut(level, target.getX(), target.getZ()) || tooFarFromHome(target))) setTarget(null);
        if (keptOut(level, getX(), getZ())) {
            setTarget(null);
            Vec3 out = Goblins.wayOut(level, position());
            getNavigation().moveTo(out.x, out.y, out.z, 1.2);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // Someone who is hit stops dancing.
        hopLeft = 0;
        if (source.getEntity() instanceof ServerPlayer player && armoredAgainst(player)) {
            glanceOff(player);
            return false;
        }
        boolean hurt = super.hurtServer(level, source, staggerLeft > 0 ? (float) (amount * damageTaken) : amount);
        if (hurt && !broken() && pattern().armor().filter(armor -> getHealth() <= getMaxHealth() * armor.breaksAt()).isPresent()) shatter(level);
        return hurt;
    }

    /** What was stronger than every sword bursts (decision 0072). For a moment it stands there with nothing on. */
    private void shatter(ServerLevel level) {
        entityData.set(BROKEN, true);
        Vec3 at = position().add(0, getBbHeight() * 0.55, 0);
        double wide = getBbWidth() * 0.5;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()), at.x, at.y, at.z, 120, wide, getBbHeight() * 0.3, wide, 0.25);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState()), at.x, at.y, at.z, 80, wide, getBbHeight() * 0.3, wide, 0.25);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, getSoundSource(), 2, 0.5F);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.DEEPSLATE_BREAK, getSoundSource(), 2, 0.6F);
        if (!isAlive()) return;
        stagger(Cause.PARRY, SHATTERED_TICKS, 1.5);
        level.players().stream().filter(player -> player.distanceTo(this) < 24)
                .forEach(player -> Notices.large(player, Notice.Look.PLACE, 50, Component.translatable("message.rpgmod.armor.breaks")));
    }

    /** The blow does nothing, and whoever struck it is pushed back by it. */
    private void glanceOff(ServerPlayer player) {
        if (getTarget() == null) setTarget(player);
        Vec3 off = player.position().subtract(position()).multiply(1, 0, 1);
        off = off.lengthSqr() < 0.01 ? getForward().multiply(1, 0, 1).normalize() : off.normalize();
        MoveCues.BLOCKED.play(this, player.getEyePosition().subtract(off.scale(0.8)).add(0, -0.3, 0));
        player.sendOverlayMessage(Component.translatable("message.rpgmod.armor.holds"));
        if (distanceTo(player) > PUSHES) return;
        player.setDeltaMovement(off.scale(PUSH).add(0, 0.12, 0));
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }

    /** Its blow, as {@link #doHurtTarget} has it or, once it is heavy, as nothing but a dodge avoids it. */
    private void strike(ServerLevel level, LivingEntity target) {
        if (!heavy()) {
            doHurtTarget(level, target);
            return;
        }
        double seconds = fought / 20.0 - pattern().armor().orElseThrow().heavyAfter();
        DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Bosses.HEAVY_BLOW), this);
        float damage = (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * (1 + seconds / 20));
        if (target.hurtServer(level, source, damage)) {
            target.knockback(getAttributeValue(Attributes.ATTACK_KNOCKBACK) * 0.5, getX() - target.getX(), getZ() - target.getZ(), source, damage);
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == SWING_EVENT) swinging.start(tickCount);
        else if (event == SPOTTED_EVENT) hopping.start(tickCount);
        else if (event == STAGGER_EVENT) swinging.stop();
        else super.handleEntityEvent(event);
    }

    /** Whether it has started a swing whose blow has not landed yet. */
    public boolean windingUp() {
        return swung > 0 && swung < pattern().strike();
    }

    /**
     * Gives it a place to be: it strolls this far around it, and goes after whoever comes near up to {@link #CHASE} away.
     * The game's own home is that wider circle, because its goals drop anyone who steps out of the home.
     */
    public void belongTo(BlockPos home, int stroll) {
        belongTo(home, stroll, false);
    }

    /** @param storms whether safe places do not keep it out */
    public void belongTo(BlockPos home, int stroll, boolean storms) {
        setHomeTo(home, CHASE);
        strollRadius = stroll;
        this.storms = storms;
    }

    /** Whether it has been sent into a place that keeps others out. */
    public boolean storms() {
        return storms;
    }

    private int strollRadius() {
        return strollRadius >= 0 ? strollRadius : hasHome() ? getHomeRadius() : Integer.MAX_VALUE;
    }

    /** 0 without a home. */
    private double fromHome(double x, double z) {
        return hasHome() ? Math.hypot(x - getHomePosition().getX() - 0.5, z - getHomePosition().getZ() - 0.5) : 0;
    }

    private boolean tooFarFromHome(LivingEntity target) {
        return fromHome(target.getX(), target.getZ()) > CHASE;
    }

    /**
     * Whoever is in a safe place is not a target, not even for a blow that was already on its way. Nor is, for one of a
     * pack, whoever has got away from its spot.
     */
    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && !tooFarFromHome(target) && !(level() instanceof ServerLevel level && keptOut(level, target.getX(), target.getZ()));
    }

    private boolean reaches(LivingEntity target) {
        return canAttack(target) && distanceTo(target) <= pattern().reach() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) < 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return kind.goblin() ? SoundEvents.PIGLIN_AMBIENT : SoundEvents.VINDICATOR_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind.goblin() ? SoundEvents.PIGLIN_HURT : SoundEvents.VINDICATOR_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind.goblin() ? SoundEvents.PIGLIN_DEATH : SoundEvents.VINDICATOR_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * (kind.goblin() ? 1.5F : 1.0F);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (kind.goblin()) playSound(SoundEvents.PIGLIN_STEP, 0.12F, 1.3F);
        else super.playStepSound(pos, state);
    }

    /** Walks back once nobody is there to go after. */
    private final class GoHomeGoal extends Goal {
        GoHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && fromHome(getX(), getZ()) > strollRadius() + 2;
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() == null && !getNavigation().isDone();
        }

        @Override
        public void start() {
            getNavigation().moveTo(getHomePosition().getX() + 0.5, getHomePosition().getY(), getHomePosition().getZ() + 0.5, 1.0);
        }
    }

    private final class StrikeGoal extends MeleeAttackGoal {
        /** Nearer than this it need not come: it would stand inside whoever it fights. */
        private static final double CLOSE = 1.2;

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
                if (swung < pattern().strike() / 2) getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (swung > 0) swing(target);
                return;
            }
            super.tick();
            if (target != null && distanceTo(target) < CLOSE) getNavigation().stop();
        }

        private void swing(LivingEntity target) {
            swung++;
            if (swung == pattern().strike()) {
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.3F);
                if (reaches(target) && getSensing().hasLineOfSight(target)) strike((ServerLevel) level(), target);
                else CombatMoves.current().whiffed(Goblin.this, target, pattern().reach());
            }
            // A parry has already ended it.
            if (swung >= pattern().swing()) swung = 0;
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!isTimeToAttack() || !reaches(target) || !getSensing().hasLineOfSight(target)) return;
            resetAttackCooldown();
            swung = 1;
            level().broadcastEntityEvent(Goblin.this, SWING_EVENT);
            // In front of its face, where whoever it swings at is looking.
            MoveCues.WARNING.play(Goblin.this, getEyePosition().add(getForward().multiply(1, 0, 1).normalize().scale(0.6)));
        }
    }
}
