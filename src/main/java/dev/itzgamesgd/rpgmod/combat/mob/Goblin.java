package dev.itzgamesgd.rpgmod.combat.mob;

import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.fight.Attacking;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import dev.itzgamesgd.rpgmod.combat.fight.Fighter;
import dev.itzgamesgd.rpgmod.combat.fight.GroundMark;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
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
 * A goblin, or a bandit, a beast or an orc, who fight the same way (decisions 0040, 0088 and 0091). A goblin hops when it spots someone; both runs at them, and winds up before it strikes: the blow lands only at the
 * moment the animation does, so stepping back in time avoids it. The kinds differ in numbers and looks; how each
 * strikes is its {@link AttackPattern}. A dodged or parried blow can stagger it (decision 0034).
 */
public final class Goblin extends Monster implements Staggers, Fighter {
    public enum Kind {
        MOSSEAR("mossear_goblin", 14, 2.5, 0.27, 1.45F),
        OLIVEEAR("oliveear_goblin", 18, 4, 0.27, 1.5F),
        COINPOUCH("coinpouch_goblin", 20, 3.5, 0.25, 1.7F),
        /** The elite at the far end of a hunting ground (decision 0053). Drawn as a big oliveear until it has a model of its own. */
        CAPTAIN("goblin_captain", 70, 6, 0.25, 1.5F),
        /** Grown over with violet stone that a usual sword does not get through (decision 0070). */
        STONECLAD("stoneclad_goblin", 200, 7, 0.24, 1.5F),
        /** The same stone has begun to grow on it (decision 0072). */
        STONETOUCHED("stonetouched_goblin", 26, 5, 0.28, 1.5F),
        /** The bandit chief's men. A person, not a goblin: no hop, and no place is closed to them. */
        BANDIT("bandit", 16, 2.5, 0.27, 1.95F),
        /** Leads those who are left once the chief is beaten (decision 0071). */
        BANDIT_DEPUTY("bandit_deputy", 120, 5, 0.26, 1.95F),
        /** The beasts of the dark wood on the way to the mage tower (decision 0088): a quick one that comes in packs, */
        SHADE_WOLF("shade_wolf", 34, 5.5, 0.33, 1.05F),
        /** a heavy one that runs people down, violet stone grown out of its back, */
        STONEBACK_BOAR("stoneback_boar", 85, 8, 0.25, 1.3F),
        /** and the old wolf the others follow. */
        ONE_EYED_WOLF("one_eyed_wolf", 230, 8.5, 0.31, 1.05F),
        /** The orcs who have taken the sapphire mine (decision 0091): one that nothing makes flinch, */
        ORC_WARRIOR("orc_warrior", 80, 8, 0.26, 2.05F),
        /** one behind a shield that stops whatever comes from the front, */
        ORC_SHIELD("orc_shield", 90, 7, 0.24, 2.05F),
        /** one that throws from afar, */
        ORC_JAVELIN("orc_javelin", 60, 8, 0.27, 2.05F),
        /** and the one they follow, under his banner. */
        ORC_CENTURION("orc_centurion", 380, 10, 0.26, 2.05F),
        /** Those of the old ruin (decision 0094): a statue that the stone has set going, which only its back gives in, */
        RUIN_KEEPER("ruin_keeper", 150, 10, 0.17, 2.5F),
        /** and a goblin wrapped in stone that rolls itself up and down on people. */
        RUIN_GOBLIN("ruin_goblin", 60, 8, 0.26, 1.5F);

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

        public Family family() {
            return switch (this) {
                case BANDIT, BANDIT_DEPUTY -> Family.BANDITS;
                case SHADE_WOLF, ONE_EYED_WOLF -> Family.WOLVES;
                case STONEBACK_BOAR -> Family.BOARS;
                case ORC_WARRIOR, ORC_SHIELD, ORC_JAVELIN, ORC_CENTURION -> Family.ORCS;
                case RUIN_KEEPER -> Family.KEEPERS;
                default -> Family.GOBLINS;
            };
        }

        public boolean goblin() {
            return family() == Family.GOBLINS;
        }

        /** Whether it goes on four legs. */
        public boolean beast() {
            return family() == Family.WOLVES || family() == Family.BOARS;
        }

        public boolean orc() {
            return family() == Family.ORCS;
        }

        float width() {
            return this == RUIN_KEEPER ? 1.3F : this == STONEBACK_BOAR ? 1.0F : orc() ? 0.85F : 0.65F;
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
                case STONEBACK_BOAR -> all.add(Attributes.SCALE, 1.15).add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.ATTACK_KNOCKBACK, 1.4);
                case ONE_EYED_WOLF -> all.add(Attributes.SCALE, 1.6).add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
                // It is not pushed back by anything.
                case ORC_WARRIOR -> all.add(Attributes.KNOCKBACK_RESISTANCE, 1);
                case ORC_SHIELD -> all.add(Attributes.KNOCKBACK_RESISTANCE, 0.7);
                case RUIN_KEEPER -> all.add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1.5);
                case RUIN_GOBLIN -> all.add(Attributes.SCALE, 1.2).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
                case ORC_CENTURION -> all.add(Attributes.SCALE, 1.3).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1.2);
                default -> all;
            };
        }
    }

    /** Those that call each other and sound alike. */
    public enum Family {
        GOBLINS(1.5F) {
            @Override
            SoundEvent[] voice() {
                return new SoundEvent[] {SoundEvents.PIGLIN_AMBIENT, SoundEvents.PIGLIN_HURT, SoundEvents.PIGLIN_DEATH, SoundEvents.PIGLIN_ANGRY, SoundEvents.PIGLIN_STEP};
            }
        },
        BANDITS(1) {
            @Override
            SoundEvent[] voice() {
                return new SoundEvent[] {SoundEvents.VINDICATOR_AMBIENT, SoundEvents.VINDICATOR_HURT, SoundEvents.VINDICATOR_DEATH, SoundEvents.VINDICATOR_AMBIENT, null};
            }
        },
        WOLVES(0.8F) {
            @Override
            SoundEvent[] voice() {
                WolfSoundVariant.WolfSoundSet angry = SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.ANGRY).adultSounds();
                return new SoundEvent[] {angry.pantSound().value(), angry.hurtSound().value(), angry.deathSound().value(), angry.growlSound().value(), angry.stepSound().value()};
            }
        },
        BOARS(0.85F) {
            @Override
            SoundEvent[] voice() {
                return new SoundEvent[] {SoundEvents.HOGLIN_AMBIENT, SoundEvents.HOGLIN_HURT, SoundEvents.HOGLIN_DEATH, SoundEvents.HOGLIN_ANGRY, SoundEvents.HOGLIN_STEP};
            }
        },
        ORCS(0.72F) {
            @Override
            SoundEvent[] voice() {
                return new SoundEvent[] {SoundEvents.PIGLIN_BRUTE_AMBIENT, SoundEvents.PIGLIN_BRUTE_HURT, SoundEvents.PIGLIN_BRUTE_DEATH, SoundEvents.PIGLIN_BRUTE_ANGRY, SoundEvents.PIGLIN_BRUTE_STEP};
            }
        },
        /** They say nothing. One hears the stone. */
        KEEPERS(0.6F) {
            @Override
            SoundEvent[] voice() {
                return new SoundEvent[] {null, SoundEvents.IRON_GOLEM_HURT, SoundEvents.IRON_GOLEM_DEATH, SoundEvents.IRON_GOLEM_REPAIR, SoundEvents.IRON_GOLEM_STEP};
            }
        };

        private final float pitch;

        Family(float pitch) {
            this.pitch = pitch;
        }

        /** What is heard of one: idle or null for nothing, hurt, dying, angry, and its steps or null for those of the ground. */
        abstract SoundEvent[] voice();
    }

    /** The tick at which the blow falls in the swing animation as it was drawn. */
    private static final float DRAWN_STRIKE = 7.2F;
    /** So that the client swings as slowly as the server strikes. */
    private static final EntityDataAccessor<Integer> STRIKE = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> STAGGERED = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
    /** Whether its armor lies in pieces. */
    private static final EntityDataAccessor<Boolean> BROKEN = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
    /** What it does now and then, as {@link Action} has it, while it does. */
    private static final EntityDataAccessor<String> HABIT = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.STRING);
    /** Whether it holds its shield in front of itself. */
    private static final EntityDataAccessor<Boolean> GUARDS = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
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
    /** How long one is open that was struck while it called the others. */
    private static final int INTERRUPTED_TICKS = 40;
    /** How long those it has called are faster, and the share of their health that comes back. */
    private static final int RALLIED_TICKS = 160;
    private static final float RALLIED_HEALTH = 0.35F;
    /** How long the sight of its banner lasts, and what that makes of the blows they deal and take (decision 0091). */
    private static final int ROUSED_TICKS = 15;
    private static final double ROUSED_DAMAGE = 1.3;
    private static final float ROUSED_HURT = 0.6F;
    /** How long after it has seen somebody it sets the banner up. */
    private static final int PLANTS_AFTER = 50;
    /** How near someone comes before one that throws takes to its usual blow. */
    private static final double CORNERED = 4;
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
    /** Until when it fights under a banner, in its own ticks. */
    private int rousedUntil;
    private WarBanner banner;
    /** How long it has been fighting, for one whose blows become heavier (see {@link AttackPattern.Armor}). */
    private int fought;
    /** What it does instead of its usual blow right now, or null. */
    private AttackPattern.Habit habit;
    private Attacking doing;
    /** When it may do each of them again, and how often it has struck since. */
    private final Map<Integer, Integer> readyAt = new HashMap<>();
    private int strikes;
    private boolean plain;
    /** Whether stone breaks out of what is left of it. */
    private boolean bursting;
    /** Client only: since when it does so, in its own ticks. */
    private int doingSince;
    private Action action = Action.NONE;
    /** Whether it fights whoever it is after now the simple way, because they are new to fighting (decision 0110). */
    private boolean blunt;
    /** Client only: how far its shield is up, from 0 to 1, now and a tick ago. */
    private float raised;
    private float raisedBefore;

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
        return kind.family() != Family.BANDITS && !storms && Goblins.isSafe(level, x, z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STRIKE, AttackPattern.FALLBACK.strike());
        builder.define(STAGGERED, false);
        builder.define(BROKEN, false);
        builder.define(HABIT, "");
        builder.define(GUARDS, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> changed) {
        super.onSyncedDataUpdated(changed);
        if (!HABIT.equals(changed) || !level().isClientSide()) return;
        action = Action.decode(entityData.get(HABIT));
        doingSince = tickCount;
        if (!action.none()) swinging.stop();
    }

    /** What it does instead of its usual blow, if it does. */
    @Override
    public Action action() {
        return level().isClientSide() ? action : Action.decode(entityData.get(HABIT));
    }

    /** Client only: how many ticks it has been doing that. */
    public float actionTicks(float partialTick) {
        return tickCount - doingSince + partialTick;
    }

    /** It keeps to its usual blow: where that one is to be learned. */
    public void keepPlain() {
        plain = true;
    }

    private AttackPattern pattern() {
        return Goblins.pattern(kind);
    }

    /** Ticks from the warning until its usual blow falls, against whoever it is after now. */
    private int strikeAt() {
        // A file read again may have taken the simple way away.
        return pattern().blunt().filter(simple -> blunt).map(AttackPattern.Blunt::strike).orElse(pattern().strike());
    }

    /** From this tick of its usual swing on it no longer turns after its target: at once against someone new to fighting. */
    private int raisedAt() {
        return blunt && pattern().blunt().isPresent() ? 1 : pattern().strike() / 2;
    }

    /** Ticks until its usual swing is over. */
    private int swingFor() {
        return pattern().blunt().filter(simple -> blunt).map(AttackPattern.Blunt::swing).orElse(pattern().swing());
    }

    /** Whether it would fight this one the simple way (decision 0110): those who are not yet ready for more are. */
    private boolean bluntAgainst(LivingEntity target) {
        return target instanceof ServerPlayer player && pattern().blunt().filter(simple -> !simple.until().test(player)).isPresent();
    }

    /** Whether it fights whoever it is after now the simple way. For tests and the measuring bot. */
    public boolean blunt() {
        return blunt;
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

    /** Whether whatever comes from the front meets its shield. */
    public boolean guards() {
        return entityData.get(GUARDS);
    }

    /** Whether it fights under a banner that stands. */
    public boolean roused() {
        return tickCount < rousedUntil;
    }

    void rouse() {
        rousedUntil = tickCount + ROUSED_TICKS;
    }

    /** The banner it has set up, if that still stands. */
    public Optional<WarBanner> banner() {
        return Optional.ofNullable(banner).filter(one -> one.isAlive() && !one.isRemoved());
    }

    /**
     * It opens its guard for each blow of its own, from when that falls until it has the weapon back, and drops it when it
     * is staggered.
     */
    private boolean guarding() {
        AttackPattern.Shield shield = pattern().shield().orElse(null);
        if (shield == null || staggerLeft > 0 || !isAlive()) return false;
        if (shield.always()) return true;
        if (getTarget() == null) return false;
        return doing == null ? swung < strikeAt() : doing.into() < doing.attack().strikes().getFirst();
    }

    /** Whether a blow from there meets the shield. */
    private boolean meetsShield(DamageSource source) {
        Vec3 from = source.getDirectEntity() != null ? source.getDirectEntity().position() : source.getSourcePosition();
        if (from == null || !guarding()) return false;
        Vec3 off = from.subtract(position());
        double aside = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-off.x, off.z)) - yBodyRot);
        return Math.abs(aside) <= pattern().shield().orElseThrow().degrees() / 2;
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
        dropHabit();
        hopLeft = 0;
        getNavigation().stop();
        level().broadcastEntityEvent(this, STAGGER_EVENT);
    }

    @Override
    public void shock(int ticks, int groggy) {
        stagger(Cause.COUNTER, ticks, 1);
    }

    /** While it is staggered it does nothing at all; the game skips its thinking. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || staggerLeft > 0;
    }

    /** Client only. */
    public float raised(float partialTick) {
        return Mth.lerp(partialTick, raisedBefore, raised);
    }

    /** As fast as its weight lets it, whatever it was going to look at. */
    @Override
    public void tick() {
        float body = yBodyRot;
        super.tick();
        double most = pattern().turns();
        if (level().isClientSide() || most == 0 || tickCount < 5) return;
        LivingEntity target = getTarget();
        // Once a blow is halfway up it stays the way it stands.
        boolean committed = doing != null || staggerLeft > 0 || swung >= raisedAt();
        float to = committed || target == null ? committed ? body : yBodyRot : wayTo(target);
        yBodyRot = Mth.approachDegrees(body, to, (float) most);
        setYRot(yBodyRot);
        yHeadRot = Mth.clamp(Mth.wrapDegrees(yHeadRot - yBodyRot), -25, 25) + yBodyRot;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) {
            raisedBefore = raised;
            raised = Mth.approach(raised, guards() ? 1 : 0, 0.25F);
        }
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
        if (!kind.goblin() && kind.family() != Family.BANDITS && spotted && getTarget() != null) playSound(kind.family().voice()[3], getSoundVolume(), getVoicePitch());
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
        // Not in the middle of a swing, which keeps the pace it began with.
        if (swung == 0) blunt = bluntAgainst(getTarget());
        entityData.set(STRIKE, strikeAt());
        entityData.set(GUARDS, guarding());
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
        if (staggerLeft > 0) amount *= (float) damageTaken;
        if (roused()) amount *= ROUSED_HURT;
        if (meetsShield(source)) {
            amount *= (float) pattern().shield().orElseThrow().lets();
            Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
            MoveCues.BLOCKED.play(this, position().add(0, getBbHeight() * 0.55, 0).add(ahead.scale(getBbWidth() * 0.8)));
            if (source.getEntity() instanceof ServerPlayer player) player.sendOverlayMessage(Component.translatable(kind == Kind.RUIN_KEEPER ? "message.rpgmod.keeper.holds" : "message.rpgmod.shield.holds"));
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && isAlive() && calling() && source.getEntity() instanceof ServerPlayer) {
            stagger(Cause.COUNTER, INTERRUPTED_TICKS, 1);
            MoveCues.BROKEN.play(this, 0.8);
        }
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
        RpgSounds.STONE.play(this, 2, 0.8);
        RpgSounds.BROKEN.play(this, 1.5, 0.9);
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

    /** Its usual blow, as {@link #doHurtTarget} has it or, once it is heavy, as nothing but a dodge avoids it. */
    private void strike(ServerLevel level, LivingEntity target) {
        if (!heavy()) {
            doHurtTarget(level, target);
            return;
        }
        double seconds = fought / 20.0 - pattern().armor().orElseThrow().heavyAfter();
        strike(level, target, 1 + seconds / 20, false);
    }

    /** @param damage times its own */
    private boolean strike(ServerLevel level, LivingEntity target, double damage, boolean parryable) {
        DamageSource source = parryable ? damageSources().mobAttack(this)
                : new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Bosses.HEAVY_BLOW), this);
        float amount = (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * damage * (roused() ? ROUSED_DAMAGE : 1));
        if (!target.hurtServer(level, source, amount)) return false;
        target.knockback(getAttributeValue(Attributes.ATTACK_KNOCKBACK) * 0.5, getX() - target.getX(), getZ() - target.getZ(), source, amount);
        return true;
    }

    // ---- what only its kind does (decision 0082)

    /** Whether it is calling the others together and has not finished yet. */
    private boolean calling() {
        return habit != null && habit.rallies() > 0 && doing.into() < habit.attack().strikes().getFirst();
    }

    private void dropHabit() {
        if (doing != null) doing.stop();
        doing = null;
        habit = null;
        entityData.set(HABIT, "");
    }

    /** Begins one of its habits, if there is one for how far away they are. */
    private boolean beginHabit(LivingEntity target) {
        if (plain || blunt || !onGround() || !getSensing().hasLineOfSight(target)) return false;
        if (target instanceof ServerPlayer player && !PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).unlocks().contains(MoveLessons.MOVES)) return false;
        List<AttackPattern.Habit> all = pattern().habits();
        double far = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
        for (int i = 0; i < all.size(); i++) {
            AttackPattern.Habit next = all.get(i);
            // Not all of a pack at once, and not as soon as they see somebody. A banner comes early, or few would see it.
            boolean ready = next.every() > 0 ? strikes % next.every() == next.every() - 1 : tickCount >= readyAt.computeIfAbsent(i, n -> tickCount + (next.plants() > 0 ? PLANTS_AFTER : 10 + random.nextInt(next.again())));
            boolean learned = next.when().isEmpty() || !(target instanceof ServerPlayer player) || next.when().get().test(player);
            if (!ready || !learned || far < next.from() || far > next.range() || next.broken() != broken() || next.rallies() > 0 && companions(next.rallies()).isEmpty()
                    || next.plants() > 0 && banner().isPresent()) continue;
            readyAt.put(i, tickCount + next.again() * 3 / 4 + random.nextInt(next.again() / 2 + 1));
            strikes++;
            habit = next;
            entityData.set(HABIT, next.attack().action().encode());
            ItemStack thrown = next.thrown().map(id -> new ItemStack(BuiltInRegistries.ITEM.getValue(id))).orElseGet(this::getMainHandItem);
            doing = new Attacking(this, next.attack(), new Attacking.Style(kind.goblin() ? 0xD8F0A0 : 0xFFE0B8, thrown, kind.orc() ? 1.1F : 0.6F, this::mayGo), target, new Attacking.Strikes() {
                @Override
                public boolean strike(Blow blow, LivingEntity who) {
                    return canAttack(who) && Goblin.this.strike((ServerLevel) level(), who, blow.damage(), blow.parryable() && !heavy());
                }

                @Override
                public void crash() {
                    if (next.crashes() == 0) return;
                    stagger(Cause.COUNTER, next.crashes(), 1.5);
                    MoveCues.BROKEN.play(Goblin.this, 0.6);
                }
            });
            return true;
        }
        return false;
    }

    /** One tick of its habit. */
    private void goOn(LivingEntity target) {
        List<LivingEntity> all = new ArrayList<>(List.of(target));
        for (Player player : level().players()) if (player != target && player.distanceTo(this) < 16 && canAttack(player)) all.add(player);
        Attacking now = doing;
        AttackPattern.Habit which = habit;
        boolean on = now.tick(target, all);
        if (doing != now) return;
        if (which.plants() > 0 && now.into() == which.attack().strikes().getFirst()) banner = WarBanner.plant(this, which.plants());
        if (which.rallies() > 0 && now.into() == which.attack().strikes().getFirst()) rally(which.rallies());
        if (!on) dropHabit();
    }

    List<Goblin> companions(double around) {
        return level().getEntitiesOfClass(Goblin.class, getBoundingBox().inflate(around), other -> other != this && other.isAlive() && other.kind.family() == kind.family());
    }

    private void rally(double around) {
        for (Goblin other : companions(around)) {
            other.addEffect(new MobEffectInstance(MobEffects.SPEED, RALLIED_TICKS, 1));
            other.heal(other.getMaxHealth() * RALLIED_HEALTH);
            MoveCues.RALLIED.play(other, 0.9);
            other.playSound(kind.family().voice()[3], 0.9F, 1.3F);
            if (other.getTarget() == null && getTarget() != null) other.setTarget(getTarget());
        }
    }

    /** Whether a leap may carry it there: not into a place it keeps out of, and not down a cliff, which it could not climb again. */
    private boolean mayGo(Vec3 there) {
        if (level() instanceof ServerLevel level && keptOut(level, there.x, there.z)) return false;
        BlockPos.MutableBlockPos pos = BlockPos.containing(there).above().mutable();
        for (int i = 0; i < 5; i++, pos.move(0, -1, 0)) if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) return true;
        return false;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide() || !isDeadOrDying()) return;
        dropHabit();
        // Nobody follows the banner of someone who has fallen.
        banner().ifPresent(WarBanner::fall);
        // Only where somebody has been warned.
        bursting = source.getEntity() instanceof ServerPlayer;
        if (bursting) pattern().bursts().ifPresent(burst -> {
            new GroundMark(-1, false, position(), 0, (float) burst.reach(), 0, burst.after(), 0).show((ServerLevel) level());
            // The ground around it is marked as before any blow that can only be dodged, and it is heard like one.
            RpgSounds.WARNING_RED.play(this, 1, 1.15);
        });
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!bursting || !(level() instanceof ServerLevel level)) return;
        pattern().bursts().filter(burst -> deathTime == burst.after()).ifPresent(burst -> {
            Attacking.stones(level, position(), burst.reach());
            for (ServerPlayer player : level.players()) {
                Vec3 off = player.position().subtract(position());
                if (!player.isAlive() || !player.canBeSeenAsEnemy() || Math.abs(off.y) > 2) continue;
                if (off.horizontalDistance() <= burst.reach()) strike(level, player, burst.damage(), false);
                else CombatMoves.current().whiffed(this, player, burst.reach());
            }
        });
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == SWING_EVENT) swinging.start(tickCount);
        else if (event == SPOTTED_EVENT) hopping.start(tickCount);
        else if (event == STAGGER_EVENT) swinging.stop();
        else super.handleEntityEvent(event);
    }

    @Override
    public void makePoofParticles() {
        Fighter.smoke(this);
    }

    /** Whether it has started a swing whose blow has not landed yet. */
    public boolean windingUp() {
        return swung > 0 && swung < strikeAt();
    }

    /** For how many ticks it has been at its usual blow, or -1. For tests. */
    public int striking() {
        return swung > 0 ? swung : -1;
    }

    /** What it does instead of its usual blow, for tests and the measuring bot. */
    public Optional<Attacking> doing() {
        return Optional.ofNullable(doing);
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

    private float wayTo(LivingEntity target) {
        return (float) Math.toDegrees(Math.atan2(getX() - target.getX(), target.getZ() - getZ()));
    }

    /**
     * One that turns slowly strikes only at whoever is before it; any other has turned by then. One that fights the simple
     * way has stopped turning once its weapon was up, so whoever stepped aside is not there any more (decision 0110).
     */
    private boolean faces(LivingEntity target, double degrees) {
        return pattern().turns() == 0 && raisedAt() > 1 || Math.abs(Mth.wrapDegrees(wayTo(target) - yBodyRot)) <= degrees;
    }

    private boolean reaches(LivingEntity target) {
        return canAttack(target) && distanceTo(target) <= pattern().reach() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) < 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return kind.family().voice()[0];
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind.family().voice()[1];
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind.family().voice()[2];
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * kind.family().pitch;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        SoundEvent step = kind.family().voice()[4];
        if (step != null) playSound(step, 0.12F, kind.goblin() ? 1.3F : 1);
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
            dropHabit();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null && (doing != null || hopLeft == 0 && swung == 0 && beginHabit(target))) {
                getNavigation().stop();
                goOn(target);
                return;
            }
            if (target != null && (hopLeft > 0 || swung > 0)) {
                getNavigation().stop();
                // It commits: once the blow is halfway up it no longer turns after the target.
                if (swung < raisedAt()) getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (swung > 0) swing(target);
                return;
            }
            super.tick();
            if (target != null && (distanceTo(target) < CLOSE || keepsOff(target))) getNavigation().stop();
        }

        /** One that throws stands where it is while it can see whom to throw at, until they have come up to it. */
        private boolean keepsOff(LivingEntity target) {
            double far = distanceTo(target);
            return !plain && far > CORNERED && far < pattern().keepsOff() && getSensing().hasLineOfSight(target);
        }

        private void swing(LivingEntity target) {
            swung++;
            if (swung == strikeAt()) {
                RpgSounds.SWING.play(Goblin.this, 0.8, 1.08);
                if (reaches(target) && faces(target, 80) && getSensing().hasLineOfSight(target)) strike((ServerLevel) level(), target);
                else CombatMoves.current().whiffed(Goblin.this, target, pattern().reach());
            }
            // A parry has already ended it.
            if (swung >= swingFor()) swung = 0;
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!isTimeToAttack() || !reaches(target) || !faces(target, 45) || !getSensing().hasLineOfSight(target)) return;
            resetAttackCooldown();
            swung = 1;
            strikes++;
            level().broadcastEntityEvent(Goblin.this, SWING_EVENT);
            // In front of its face, where whoever it swings at is looking.
            if (heavy()) Attacking.warn(Goblin.this, false);
            else MoveCues.WARNING.play(Goblin.this, getEyePosition().add(getForward().multiply(1, 0, 1).normalize().scale(0.6)));
        }
    }
}
