package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A boss (decision 0038). It stands at its spot until someone comes near, and then fights by its {@link BossPlan}: one
 * attack at a time, each with a warning whose colour says what helps. Yellow can be parried; red only dodged or left.
 * Good answers fill a gauge; once full, the boss goes down on its knees and stands open. When everyone has left or
 * fallen the fight is over, and the next one starts from the beginning. At its own place it also walks in first and has
 * its men with it ({@link BossSites}).
 */
public final class Boss extends Monster implements Staggers {
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(Boss.class, EntityDataSerializers.STRING);
    /** Whether it is past its second phase's roar, for those whose looks change with it. */
    private static final EntityDataAccessor<Boolean> CHANGED = SynchedEntityData.defineId(Boss.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions YELLOW = new DustParticleOptions(0xFFC83C, 1.6F);
    private static final DustParticleOptions RED = new DustParticleOptions(0xE02020, 1.6F);
    private static final BlockParticleOption STONE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
    /** How far above or below its spot someone still counts as being there. */
    private static final double HEIGHT = 8;
    /** Someone in the fight may be this much further out before they count as gone. */
    private static final double EDGE = 16;
    /** How long everyone has to be gone. Long enough to come back from a step too far. */
    static final int GIVE_UP_TICKS = 300;
    private static final int ROAR_TICKS = 30;
    /** Before its first attack, and once it is back on its feet. */
    private static final int BREATH = 30;
    private static final double SPEED = 1.0;
    /** The blow that ends an ambush: when it falls, and when it is over. */
    static final int FINISH_STRIKE = 24;
    private static final int FINISH_LENGTH = 48;
    /** How far it stands from whoever it has beaten. */
    private static final double ALOOF = 5.5;
    /** It turns by this many degrees a tick at most while it raises its weapon. */
    private static final float TURN = 14;

    private final Bosses.Kind kind;
    private final ServerBossEvent healthBar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final ServerBossEvent gaugeBar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);

    /** Client only: since when it does what it does, in its own ticks. */
    private int actionSince;
    private BossAction action = BossAction.NONE;

    private boolean ready;
    private boolean fighting;
    private int mostFighters;
    private int nobodyFor;
    private boolean secondPhase;
    private int gauge;
    private int groggyLeft;
    private int roarLeft;
    /** The attack it is in, how far, and where its circle lies. */
    private BossPlan.Attack attack;
    private int into;
    private Vec3 circle = Vec3.ZERO;
    /** Which way its line runs. */
    private Vec3 along = Vec3.ZERO;
    private int rest;
    private final AttackPicker picker = new AttackPicker();
    /** Ticks of its walk onto the ground that are left. It does not fight yet and cannot be hurt. */
    private int entranceLeft;
    /** Whom its last blow is for. After that one it only stands there ({@link Ambushes}). */
    private LivingEntity beaten;
    private final Set<UUID> fought = new HashSet<>();
    private final List<Mob> minions = new ArrayList<>();

    Boss(EntityType<? extends Boss> type, Level level, Bosses.Kind kind) {
        super(type, level);
        this.kind = kind;
        xpReward = 0; // Experience comes from the hunting files (decision 0048).
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.ATTACK_DAMAGE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    private BossPlan plan() {
        return Bosses.plan(getType());
    }

    @Override
    protected void registerGoals() {
        // What else it does is in fight().
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, "");
        builder.define(CHANGED, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> changed) {
        super.onSyncedDataUpdated(changed);
        if (!ACTION.equals(changed) || !level().isClientSide()) return;
        action = BossAction.decode(entityData.get(ACTION));
        actionSince = tickCount;
    }

    private void act(BossAction now) {
        action = now;
        entityData.set(ACTION, now.encode());
    }

    /** What it is doing right now. */
    public BossAction action() {
        return action;
    }

    /** Client only: how many ticks it has been doing that. */
    public float actionTicks(float partialTick) {
        return tickCount - actionSince + partialTick;
    }

    /** The attack it is in and how many ticks, for tests and the measuring bot; -1 outside of one. */
    public int attackTicks() {
        return attack == null ? -1 : into;
    }

    public boolean fighting() {
        return fighting;
    }

    public boolean inSecondPhase() {
        return secondPhase;
    }

    /** The same, on the client too. */
    public boolean changed() {
        return entityData.get(CHANGED);
    }

    public int gauge() {
        return gauge;
    }

    // ---- the fight

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        BossPlan plan = plan();
        if (!ready) begin(plan);
        if (isNoAi()) return;
        if (beaten != null) {
            getNavigation().stop();
            getLookControl().setLookAt(beaten, 30, 30);
            if (into++ < FINISH_STRIKE) turnTo(beaten);
            else if (into == FINISH_LENGTH) act(BossAction.NONE);
            if (into > FINISH_STRIKE + 6) stepBack(beaten);
            return;
        }
        List<ServerPlayer> fighters = level.players().stream().filter(p -> canFight(p, plan, fighting ? EDGE : 0)).toList();
        if (entranceLeft > 0) {
            enter(plan, fighters);
            return;
        }
        if (!fighting && !fighters.isEmpty()) {
            fighting = true;
            rest = BREATH;
            MoveCues.ROAR.play(this, 0.8);
        }
        if (!fighting) {
            goHome();
            return;
        }
        nobodyFor = fighters.isEmpty() ? nobodyFor + 1 : 0;
        if (nobodyFor % 20 == 1) warnWhoLeft(level);
        if (nobodyFor >= GIVE_UP_TICKS) {
            lost(level);
            // At its own place it goes back into the trees, and comes out again for whoever walks in (BossSites).
            if (entityTags().contains(BossSites.TAG)) discard();
            else startOver(plan);
            return;
        }
        fighters.forEach(p -> fought.add(p.getUUID()));
        minions.removeIf(mob -> !mob.isAlive());
        mostFighters = Math.max(mostFighters, fighters.size());
        showBars(plan, fighters);
        fight(level, plan, fighters);
    }

    /** Comes out: walks to the middle before it fights (decision 0040). Call it before it joins the world. */
    void makeEntrance(int ticks) {
        entranceLeft = ticks;
    }

    public boolean entering() {
        return entranceLeft > 0;
    }

    /** Takes on whoever fights beside it, so that they go when it does. */
    void join(Mob minion) {
        minions.add(minion);
    }

    boolean leads(Entity minion) {
        return minions.contains(minion);
    }

    /** Whatever else it was doing, it raises its weapon against them one last time. */
    void finish(LivingEntity who) {
        beaten = who;
        attack = null;
        groggyLeft = 0;
        roarLeft = 0;
        into = 0;
        // What it says next stands where they were.
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
        act(new BossAction("smash", List.of(FINISH_STRIKE), FINISH_LENGTH));
        warn(false);
    }

    /** So that whoever lies there sees all of it, and what it says over its head. */
    private void stepBack(LivingEntity from) {
        Vec3 way = position().subtract(from.position()).multiply(1, 0, 1);
        if (way.length() >= ALOOF || !onGround()) return;
        way = way.length() < 0.1 ? getForward().multiply(-1, 0, -1).normalize() : way.normalize();
        setDeltaMovement(way.x * 0.2, getDeltaMovement().y, way.z * 0.2);
    }

    private void enter(BossPlan plan, List<ServerPlayer> fighters) {
        Vec3 home = Vec3.atBottomCenterOf(getHomePosition());
        if (position().distanceTo(home) > 4) {
            if (tickCount % 5 == 0 || getNavigation().isDone()) getNavigation().moveTo(home.x, home.y, home.z, SPEED * 0.7);
        } else getNavigation().stop();
        showBars(plan, fighters);
        if (!fighters.isEmpty()) getLookControl().setLookAt(fighters.getFirst(), 30, 30);
        if (--entranceLeft > 0) return;
        getNavigation().stop();
        act(BossAction.NONE);
    }

    /** Tells whoever walked away what it costs and how long they have. */
    private void warnWhoLeft(ServerLevel level) {
        Component text = Component.translatable("message.rpgmod.boss.leaving", (GIVE_UP_TICKS - nobodyFor) / 20 + 1);
        for (UUID id : fought) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.isAlive() && player.level() == level) player.sendOverlayMessage(text);
        }
    }

    private void lost(ServerLevel level) {
        for (UUID id : fought) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) RpgEvents.post(new BossFightLost(player, this));
        }
    }

    /** Is taken away. Whoever was still fighting it has lost. */
    public void leave() {
        if (fighting && level() instanceof ServerLevel level) lost(level);
        discard();
    }

    private void dismissMinions() {
        minions.forEach(Mob::discard);
        minions.clear();
    }

    private void begin(BossPlan plan) {
        ready = true;
        setPersistenceRequired();
        if (!hasHome()) setHomeTo(blockPosition(), plan.arena());
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.getValue(plan.weapon())));
        setDropChance(EquipmentSlot.MAINHAND, 0);
        startOver(plan);
    }

    /** Nothing of a fight that nobody finished is kept. */
    private void startOver(BossPlan plan) {
        fighting = false;
        mostFighters = 0;
        nobodyFor = 0;
        secondPhase = false;
        entityData.set(CHANGED, false);
        gauge = 0;
        groggyLeft = 0;
        roarLeft = 0;
        attack = null;
        act(BossAction.NONE);
        setTarget(null);
        fought.clear();
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(plan.health());
        setHealth(getMaxHealth());
        KillCredits.forget(this);
    }

    /** More players, more health; as every blow counting for less, because the game allows no more than 1024. */
    private double toughness(BossPlan plan) {
        return 1 + plan.healthPerExtraPlayer() * Math.max(0, mostFighters - 1);
    }

    private boolean canFight(ServerPlayer player, BossPlan plan, double edge) {
        return player.isAlive() && player.gameMode.isSurvival() && near(player, plan, edge);
    }

    private boolean near(Entity entity, BossPlan plan, double edge) {
        Vec3 home = Vec3.atBottomCenterOf(getHomePosition());
        return Math.hypot(entity.getX() - home.x, entity.getZ() - home.z) <= plan.arena() + edge && Math.abs(entity.getY() - home.y) <= HEIGHT;
    }

    private void goHome() {
        if (getHealth() < getMaxHealth()) setHealth(getMaxHealth());
        Vec3 home = Vec3.atBottomCenterOf(getHomePosition());
        if (tickCount % 20 == 0 && position().distanceTo(home) > 1.5) getNavigation().moveTo(home.x, home.y, home.z, SPEED);
    }

    private void showBars(BossPlan plan, List<ServerPlayer> fighters) {
        if (plan.sparring()) return;
        healthBar.setName(getDisplayName());
        healthBar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean down = groggyLeft > 0;
        gaugeBar.setName(Component.translatable(down ? "bossbar.rpgmod.groggy.down" : "bossbar.rpgmod.groggy"));
        gaugeBar.setColor(down ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.YELLOW);
        gaugeBar.setProgress(Mth.clamp(down ? (float) groggyLeft / plan.groggy().ticks() : (float) gauge / plan.groggy().full(), 0, 1));
        for (ServerBossEvent bar : List.of(healthBar, gaugeBar)) {
            for (ServerPlayer player : List.copyOf(bar.getPlayers())) if (!fighters.contains(player)) bar.removePlayer(player);
            fighters.forEach(bar::addPlayer);
        }
    }

    private void fight(ServerLevel level, BossPlan plan, List<ServerPlayer> fighters) {
        if (groggyLeft > 0) {
            getNavigation().stop();
            if (groggyLeft % 6 == 0) MoveCues.DAZED.play(this, 1.0);
            if (--groggyLeft == 0) {
                act(BossAction.NONE);
                rest = BREATH;
            }
            return;
        }
        if (!secondPhase && getHealth() <= getMaxHealth() * plan.secondPhaseAt()) {
            secondPhase = true;
            attack = null;
            roarLeft = ROAR_TICKS;
            act(new BossAction(BossAction.ROAR, List.of(), ROAR_TICKS));
            MoveCues.ROAR.play(this, 0.8);
            entityData.set(CHANGED, true);
            if (kind == Bosses.Kind.STONE_MERCENARY) stoneGrows(level);
            plan.site().filter(site -> entityTags().contains(BossSites.TAG)).ifPresent(site -> BossSites.callMinions(this, plan, site));
        }
        if (roarLeft > 0) {
            getNavigation().stop();
            if (--roarLeft == 0) {
                act(BossAction.NONE);
                rest = 10;
            }
            return;
        }
        LivingEntity target = getTarget();
        if (attack == null && tickCount % 10 == 0 || !(target instanceof ServerPlayer) || !fighters.contains(target)) {
            target = fighters.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            setTarget(target);
        }
        if (attack != null) {
            swing(level, plan, fighters, target);
            return;
        }
        if (target == null) {
            getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 30, 30);
        double distance = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
        // The look alone turns its head, not its body: standing, it would swing wherever it happens to face.
        if (distance < 6) turnTo(target);
        if (rest > 0) rest--;
        else if (getSensing().hasLineOfSight(target)) {
            String next = picker.pick(plan, secondPhase ? 2 : 1, distance, random::nextInt).orElse(null);
            if (next != null) {
                start(plan.attacks().get(next), target);
                return;
            }
        }
        if (distance < 2.2) getNavigation().stop();
        else if (tickCount % 4 == 0) getNavigation().moveTo(target, SPEED);
    }

    private void start(BossPlan.Attack next, LivingEntity target) {
        attack = next;
        into = 0;
        act(new BossAction(next.animation(), next.strikes(), next.length()));
        getNavigation().stop();
        if (next.shape() == BossPlan.Shape.CIRCLE) circle = target == null ? position().add(getForward().scale(2)) : target.position();
        if (next.shape() == BossPlan.Shape.LINE) {
            Vec3 way = target == null ? getForward() : target.position().subtract(position());
            way = way.multiply(1, 0, 1);
            along = way.lengthSqr() < 0.01 ? getForward().multiply(1, 0, 1).normalize() : way.normalize();
        }
        warn(next.parryable());
    }

    private void warn(boolean parryable) {
        // In front of its chest, where whoever it faces is looking.
        Vec3 at = position().add(0, getBbHeight() * 0.75, 0).add(getForward().multiply(1, 0, 1).normalize().scale(0.7));
        ((ServerLevel) level()).sendParticles(parryable ? YELLOW : RED, at.x, at.y, at.z, 24, 0.35, 0.35, 0.35, 0);
        sound(parryable ? SoundEvents.TRIDENT_RETURN : SoundEvents.RAVAGER_ROAR, 1, parryable ? 1.5F : 0.7F);
    }

    private void swing(ServerLevel level, BossPlan plan, List<ServerPlayer> fighters, LivingEntity target) {
        BossPlan.Attack now = attack;
        into++;
        int next = now.strikes().stream().filter(t -> t >= into).findFirst().orElse(-1);
        int before = now.strikes().stream().filter(t -> t < into).reduce((a, b) -> b).orElse(0);
        // It commits: halfway to a blow it no longer turns after the target.
        if (target != null && next > 0 && now.shape() != BossPlan.Shape.LINE && into - before < (next - before) / 2) turnTo(target);
        if (now.shape() == BossPlan.Shape.CIRCLE && next > 0 && into % 2 == 0) drawCircle(level, now.reach());
        if (now.shape() == BossPlan.Shape.LINE && next > 0 && into % 2 == 0) drawLine(level, now);
        if (into == next) {
            blow(level, now, fighters);
            if (attack == now && next < now.strikes().getLast()) warn(now.parryable());
        }
        if (attack != now || into < now.length()) return;
        attack = null;
        act(BossAction.NONE);
        // The file may have been read anew since this attack began.
        BossPlan.Attack then = secondPhase ? now.then().map(plan.attacks()::get).orElse(null) : null;
        if (then != null) start(then, target);
        else rest = now.rest();
    }

    private void turnTo(LivingEntity target) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(target.getX() - getX()), target.getZ() - getZ()));
        setYRot(Mth.approachDegrees(getYRot(), yaw, TURN));
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    private void drawCircle(ServerLevel level, double radius) {
        int dots = (int) Math.ceil(radius * 9);
        for (int i = 0; i < dots; i++) {
            double angle = 2 * Math.PI * i / dots;
            level.sendParticles(RED, circle.x + Math.cos(angle) * radius, circle.y + 0.15, circle.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }

    private void drawLine(ServerLevel level, BossPlan.Attack now) {
        Vec3 aside = new Vec3(-along.z, 0, along.x).scale(now.width() / 2);
        for (double far = 0.5; far <= now.reach(); far += 0.4) {
            Vec3 at = position().add(along.scale(far));
            for (Vec3 edge : List.of(at.add(aside), at.subtract(aside))) level.sendParticles(RED, edge.x, edge.y + 0.15, edge.z, 1, 0, 0, 0, 0);
        }
    }

    /** Violet stone shoots out of the ground all along the line. */
    private void spikes(ServerLevel level, BossPlan.Attack now) {
        for (double far = 1; far <= now.reach(); far += 0.7) {
            Vec3 at = position().add(along.scale(far));
            level.sendParticles(STONE, at.x, at.y + 0.6, at.z, 9, now.width() / 5, 0.5, now.width() / 5, 0.12);
            level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.3, at.z, 2, now.width() / 5, 0.3, now.width() / 5, 0);
            double aside = (random.nextDouble() - 0.5) * (now.width() - 1);
            StoneSpike.grow(level, at.add(-along.z * aside, 0, along.x * aside));
        }
        sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2, 0.6F);
    }

    private void blow(ServerLevel level, BossPlan.Attack now, List<ServerPlayer> fighters) {
        boolean round = now.shape() != BossPlan.Shape.ARC;
        sound(round ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.PLAYER_ATTACK_SWEEP, 1, round ? 0.9F : 0.7F);
        if (now.shape() == BossPlan.Shape.LINE) spikes(level, now);
        else if (round) level.sendParticles(ParticleTypes.POOF, circle.x, circle.y + 0.2, circle.z, 40, now.reach() / 2, 0.1, now.reach() / 2, 0.02);
        else {
            Vec3 at = position().add(0, getBbHeight() * 0.4, 0).add(Vec3.directionFromRotation(0, getYRot()));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        DamageSource source = now.parryable() ? damageSources().mobAttack(this)
                : new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Bosses.HEAVY_BLOW), this);
        for (ServerPlayer player : fighters) {
            if (hits(now, player)) player.hurtServer(level, source, (float) now.damage());
            // Whoever slid out of it in time has dodged it as well.
            else CombatMoves.current().whiffed(this, player, now.shape() == BossPlan.Shape.CIRCLE ? position().distanceTo(circle) + now.reach() : now.reach());
            // A parry may have brought it down.
            if (groggyLeft > 0) return;
        }
    }

    private boolean hits(BossPlan.Attack now, ServerPlayer player) {
        if (now.shape() == BossPlan.Shape.CIRCLE) {
            return Math.hypot(player.getX() - circle.x, player.getZ() - circle.z) <= now.reach() && Math.abs(player.getY() - circle.y) < 2;
        }
        double dx = player.getX() - getX();
        double dz = player.getZ() - getZ();
        if (now.shape() == BossPlan.Shape.LINE) {
            double far = dx * along.x + dz * along.z;
            return far >= -0.5 && far <= now.reach() && Math.abs(dx * along.z - dz * along.x) <= now.width() / 2 && Math.abs(player.getY() - getY()) < 2;
        }
        if (Math.hypot(dx, dz) > now.reach() || Math.abs(player.getY() - getY()) > 2.5) return false;
        double off = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - getYRot());
        // Whoever stands inside of it is hit from any side.
        return (Math.abs(off) <= now.degrees() / 2 || Math.hypot(dx, dz) < 0.6) && getSensing().hasLineOfSight(player);
    }

    // ---- being answered and hurt

    /** An answer does not stop a boss; it adds to the gauge. */
    @Override
    public void stagger(Cause cause, int ticks, double damageTaken) {
        if (!fighting || groggyLeft > 0 || roarLeft > 0 || plan().sparring()) return;
        BossPlan.Groggy groggy = plan().groggy();
        gauge += cause == Cause.PARRY ? groggy.parry() : groggy.counter();
        if (gauge < groggy.full()) return;
        gauge = 0;
        groggyLeft = groggy.ticks();
        attack = null;
        getNavigation().stop();
        act(new BossAction(BossAction.GROGGY, List.of(), groggy.ticks()));
        MoveCues.BROKEN.play(this, 0.6);
    }

    @Override
    public boolean staggered() {
        return groggyLeft > 0;
    }

    /** Only whoever stands in the fight can hurt it: nobody shoots it from where it cannot come. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (entranceLeft > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        BossPlan plan = plan();
        if (ready && source.getEntity() instanceof ServerPlayer player && !player.isCreative() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !near(player, plan, fighting ? EDGE : 0)) return false;
        if (plan.sparring() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // It shows that it was hit, and that is all.
            boolean hit = super.hurtServer(level, source, Math.min(amount, 1));
            setHealth(getMaxHealth());
            return hit;
        }
        return super.hurtServer(level, source, (float) (amount * (groggyLeft > 0 ? plan.groggy().damageTaken() : 1) / toughness(plan)));
    }

    // ---- the rest

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide() || !isDeadOrDying()) return;
        act(BossAction.NONE);
        if (kind == Bosses.Kind.GOBLIN_LEADER || kind == Bosses.Kind.STONE_MERCENARY) stoneBreaks((ServerLevel) level());
        dismissMinions();
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
    }

    /** He presses the violet stone to his chest, and it takes hold of him (decision 0072). */
    private void stoneGrows(ServerLevel level) {
        Vec3 at = position().add(0, getBbHeight() * 0.6, 0);
        level.sendParticles(STONE, at.x, at.y, at.z, 80, 0.5, 0.7, 0.5, 0.15);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 60, 0.6, 0.8, 0.6, 0);
        sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2, 0.5F);
        sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2, 0.5F);
    }

    /** The last blow strikes the violet stone in its chest (decision 0058). */
    private void stoneBreaks(ServerLevel level) {
        Vec3 at = position().add(0, getBbHeight() * 0.6, 0).add(getForward().multiply(1, 0, 1).normalize().scale(0.4));
        level.sendParticles(STONE, at.x, at.y, at.z, 60, 0.25, 0.25, 0.25, 0.2);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 30, 0.4, 0.4, 0.4, 0);
        sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2, 0.6F);
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        // Not while its chunk is put away: they are put away with it, and are strays when they come back (BossSites).
        if (!level().isClientSide() && reason.shouldDestroy()) dismissMinions();
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** No boat takes it out of the fight. */
    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind.hurt;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind.death;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.75F;
    }
}
