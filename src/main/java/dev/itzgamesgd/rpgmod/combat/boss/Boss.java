package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.fight.Attacking;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.Fighter;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
 * attack at a time (decision 0082), each blow with a warning whose colour says what helps. Yellow can be parried; red
 * only dodged or left.
 * Good answers fill a gauge; once full, the boss goes down on its knees and stands open. When everyone has left or
 * fallen the fight is over, and the next one starts from the beginning. At its own place it also walks in first and has
 * its men with it ({@link BossSites}).
 */
public final class Boss extends Monster implements Staggers, Fighter {
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(Boss.class, EntityDataSerializers.STRING);
    /** Whether it is past its second phase's roar, for those whose looks change with it. */
    private static final EntityDataAccessor<Boolean> CHANGED = SynchedEntityData.defineId(Boss.class, EntityDataSerializers.BOOLEAN);
    /** How many stones are left in its body, for the clients: each is seen until it breaks. */
    private static final EntityDataAccessor<Integer> STONES = SynchedEntityData.defineId(Boss.class, EntityDataSerializers.INT);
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
    /** How long it lies dazed after running into a wall. */
    private static final int CRASHED_TICKS = 50;
    /** Blocks beyond its ground that an attack may carry it. */
    private static final double STRAYS = 3;
    /** How long one who has been saved kneels there, if nobody takes it away before; and when it says something. */
    private static final int SAVED_TICKS = 1200;
    private static final int SAYS_AT = 45;
    private static final int SAYS_EVERY = 90;
    /** Ticks before another blow from near counts, and before it says again why they do so little. */
    private static final int STRUCK_EVERY = 10;
    private static final int HINT_EVERY = 100;

    private final Bosses.Kind kind;
    /** Whoever sees it hears the music of the fight as well. */
    private final ServerBossEvent healthBar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS) {
        @Override
        public void addPlayer(ServerPlayer player) {
            super.addPlayer(player);
            Soundtrack.set(player, Soundtrack.Layer.BOSS, plan().music());
        }

        @Override
        public void removePlayer(ServerPlayer player) {
            super.removePlayer(player);
            Soundtrack.set(player, Soundtrack.Layer.BOSS, Optional.empty());
        }
    };
    private final ServerBossEvent gaugeBar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);

    /** Client only: since when it does what it does, in its own ticks. */
    private int actionSince;
    private Action action = Action.NONE;

    private boolean ready;
    private boolean fighting;
    private int mostFighters;
    private int nobodyFor;
    private boolean secondPhase;
    /** Of its stones. */
    private int broken;
    private int struckAt;
    private int hintAt;
    /** Which way it walks around whoever it fights, and until when. */
    private int aside = 1;
    private int asideUntil;
    private int savedFor;
    private int gauge;
    private int groggyLeft;
    private int roarLeft;
    /** The attack it is in, what its file calls it, and how it goes on. */
    private BossPlan.Option attack;
    private String attackName = "";
    private Attacking attacking;
    private int rest;
    private final AttackPicker picker = new AttackPicker();
    /** The one attack it knows, or empty for none at all; null for all of them. */
    private String only;
    /** Ticks of its walk onto the ground that are left. It does not fight yet and cannot be hurt. */
    private int entranceLeft;
    /** Whom its last blow is for. After that one it only stands there ({@link Ambushes}). */
    private LivingEntity beaten;
    private int beatenFor;
    private final Set<UUID> fought = new HashSet<>();
    private final List<Mob> minions = new ArrayList<>();

    Boss(EntityType<? extends Boss> type, Level level, Bosses.Kind kind) {
        super(type, level);
        this.kind = kind;
        xpReward = 0; // Experience comes from the hunting files (decision 0048).
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.ATTACK_DAMAGE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                // Nothing lower than a man's waist stops it.
                .add(Attributes.STEP_HEIGHT, 1.1);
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
        builder.define(STONES, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> changed) {
        super.onSyncedDataUpdated(changed);
        if (!ACTION.equals(changed) || !level().isClientSide()) return;
        action = Action.decode(entityData.get(ACTION));
        actionSince = tickCount;
    }

    private void act(Action now) {
        action = now;
        entityData.set(ACTION, now.encode());
    }

    @Override
    public Action action() {
        return action;
    }

    /** Client only: how many ticks it has been doing that. */
    public float actionTicks(float partialTick) {
        return tickCount - actionSince + partialTick;
    }

    /** How many ticks it has been in an attack, for tests and the measuring bot; -1 outside of one. */
    public int attackTicks() {
        return attacking == null ? -1 : attacking.into();
    }

    /** What its file calls the attack it is in, or empty. */
    public String attackName() {
        return attackName;
    }

    /** The attack it is in, for the same ones. */
    public Optional<Attacking> attacking() {
        return Optional.ofNullable(attacking);
    }

    /** From now on it knows this attack alone, however far away they are, or none if this is empty. For tests and pictures. */
    public void only(String attack) {
        only = attack;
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

    /** How many stones are left in its body, on the client too. */
    public int stones() {
        return entityData.get(STONES);
    }

    /** For tests: so many of its stones break at once. */
    public void breakStones(int many) {
        for (int i = 0; i < many && level() instanceof ServerLevel level; i++) {
            stoneIsBroken(level, plan().stones().orElseThrow());
            setHealth(getMaxHealth() * stones() / plan().stones().orElseThrow().count());
            roarLeft = 0;
            act(Action.NONE);
        }
    }

    /** From which phase on it does that. For tests. */
    public int phaseOf(String attack) {
        return plan().attacks().get(attack).phase();
    }

    /** From 1. */
    public int phase() {
        return plan().stones().isPresent() ? broken + 1 : secondPhase ? 2 : 1;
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
            if (beatenFor++ < FINISH_STRIKE) Attacking.face(this, beaten.position());
            else if (beatenFor == FINISH_LENGTH) act(Action.NONE);
            if (beatenFor > FINISH_STRIKE + 6) stepBack(beaten);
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
        beatenFor = 0;
        drop();
        groggyLeft = 0;
        roarLeft = 0;
        // What it says next stands where they were.
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
        act(new Action("smash", List.of(FINISH_STRIKE), FINISH_LENGTH));
        Attacking.warn(this, false);
    }

    /** Nothing more comes of the attack it is in. */
    private void drop() {
        if (attacking != null) attacking.stop();
        attacking = null;
        attack = null;
        attackName = "";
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
        act(Action.NONE);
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
        broken = 0;
        entityData.set(STONES, plan.stones().map(BossPlan.Stones::count).orElse(0));
        gauge = 0;
        groggyLeft = 0;
        roarLeft = 0;
        drop();
        act(Action.NONE);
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
        return player.isAlive() && player.gameMode.isSurvival() && near(player.position(), plan, edge);
    }

    private boolean near(Vec3 at, BossPlan plan, double edge) {
        Vec3 home = Vec3.atBottomCenterOf(getHomePosition());
        return Math.hypot(at.x - home.x, at.z - home.z) <= plan.arena() + edge && Math.abs(at.y - home.y) <= HEIGHT;
    }

    private void goHome() {
        if (getHealth() < getMaxHealth()) setHealth(getMaxHealth());
        Vec3 home = Vec3.atBottomCenterOf(getHomePosition());
        if (tickCount % 20 == 0 && position().distanceTo(home) > 1.5) getNavigation().moveTo(home.x, home.y, home.z, SPEED);
    }

    private void showBars(BossPlan plan, List<ServerPlayer> fighters) {
        if (plan.sparring()) return;
        healthBar.setName(plan.stones().isPresent() ? Component.translatable("bossbar.rpgmod.stones", getDisplayName(), stones()) : getDisplayName());
        healthBar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean down = groggyLeft > 0;
        String gaugeName = plan.stones().isPresent() ? "bossbar.rpgmod.bare" : "bossbar.rpgmod.groggy";
        gaugeBar.setName(Component.translatable(down ? gaugeName + ".down" : gaugeName));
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
                act(Action.NONE);
                rest = BREATH;
            }
            return;
        }
        if (plan.stones().isEmpty() && !secondPhase && getHealth() <= getMaxHealth() * plan.secondPhaseAt()) {
            secondPhase = true;
            drop();
            roarLeft = ROAR_TICKS;
            act(new Action(Action.ROAR, List.of(), ROAR_TICKS));
            MoveCues.ROAR.play(this, 0.8);
            shock(4, kind == Bosses.Kind.STONE_MERCENARY ? Attacking.VIOLET : kind.color);
            entityData.set(CHANGED, true);
            if (kind == Bosses.Kind.STONE_MERCENARY) stoneGrows(level);
            plan.site().filter(site -> entityTags().contains(BossSites.TAG)).ifPresent(site -> BossSites.callMinions(this, plan, site));
        }
        if (roarLeft > 0) {
            getNavigation().stop();
            if (--roarLeft == 0) {
                act(Action.NONE);
                rest = 10;
                if (plan.stones().isPresent()) Attacking.elsewhere(this, Vec3.atBottomCenterOf(getHomePosition()), plan.arena(), this::stays, fighters, null, plan.keepsOff())
                        .ifPresent(there -> Attacking.turnUp(this, there, position(), kind.color));
            }
            return;
        }
        LivingEntity target = getTarget();
        if (attacking == null && tickCount % 10 == 0 || !(target instanceof ServerPlayer) || !fighters.contains(target)) {
            target = fighters.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            setTarget(target);
        }
        if (attacking != null) {
            attack(plan, fighters, target);
            return;
        }
        if (target == null) {
            getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 30, 30);
        double distance = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
        // The look alone turns its head, not its body: standing, it would swing wherever it happens to face.
        if (distance < 6) Attacking.face(this, target.position());
        if (rest > 0) rest--;
        else if (getSensing().hasLineOfSight(target)) {
            String next = only != null ? only : picker.pick(plan, phase(), distance, tickCount, random::nextInt).orElse("");
            if (!next.isEmpty()) {
                start(next, plan.attacks().get(next), target);
                return;
            }
        }
        if (plan.keepsOff() > 0 && distance < plan.keepsOff() + 4 && getSensing().hasLineOfSight(target)) keepOff(plan, target, distance);
        else if (distance < 2.2) getNavigation().stop();
        else if (tickCount % 4 == 0) getNavigation().moveTo(target, SPEED);
    }

    /** It walks around them, and backwards if they come near, but never looks away. */
    private void keepOff(BossPlan plan, LivingEntity target, double distance) {
        getNavigation().stop();
        if (tickCount >= asideUntil || horizontalCollision) {
            aside = horizontalCollision ? -aside : random.nextBoolean() ? 1 : -1;
            asideUntil = tickCount + 40 + random.nextInt(40);
        }
        Attacking.face(this, target.position());
        Vec3 back = Vec3.directionFromRotation(0, getYRot()).scale(-2);
        float ahead = distance < plan.keepsOff() - 2 && stays(position().add(back)) ? -0.5F : 0;
        getMoveControl().strafe(ahead, 0.45F * aside);
    }

    private void start(String name, BossPlan.Option next, LivingEntity target) {
        attack = next;
        attackName = name;
        act(next.attack().action());
        getNavigation().stop();
        // It stands still for it.
        getMoveControl().strafe(0, 0);
        ItemStack thrown = plan().thrown().map(id -> new ItemStack(BuiltInRegistries.ITEM.getValue(id))).orElseGet(this::getMainHandItem);
        attacking = new Attacking(this, next.attack(), new Attacking.Style(kind.color, thrown, 1.1F, this::stays, Optional.of(Vec3.atBottomCenterOf(getHomePosition())), plan().arena()), target, strikes);
    }

    /** One tick of its attack, and what comes after its last. */
    private void attack(BossPlan plan, List<ServerPlayer> fighters, LivingEntity target) {
        Attacking now = attacking;
        // A parry may have brought it down meanwhile.
        if (now.tick(target, fighters) || attacking != now) return;
        BossPlan.Option over = attack;
        drop();
        act(Action.NONE);
        // The file may have been read anew since this attack began.
        BossPlan.Option then = secondPhase ? over.then().map(plan.attacks()::get).orElse(null) : null;
        if (then != null) {
            picker.used(over.then().get(), then, tickCount);
            start(over.then().get(), then, target);
        } else rest = Math.max(1, Math.round(over.rest() * (0.75F + random.nextFloat() * 0.5F)));
    }

    /** Whether an attack may carry it there: not off its ground, and not down a cliff. */
    private boolean stays(Vec3 there) {
        if (!near(there, plan(), STRAYS)) return false;
        BlockPos.MutableBlockPos pos = BlockPos.containing(there).above().mutable();
        for (int i = 0; i < 5; i++, pos.move(0, -1, 0)) if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) return true;
        return false;
    }

    private final Attacking.Strikes strikes = new Attacking.Strikes() {
        @Override
        public boolean strike(Blow blow, LivingEntity who) {
            ServerLevel level = (ServerLevel) level();
            DamageSource source = blow.parryable() ? damageSources().mobAttack(Boss.this)
                    : new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Bosses.HEAVY_BLOW), Boss.this);
            return who.hurtServer(level, source, (float) blow.damage());
        }

        /** Nobody needs to fill a gauge for that. */
        @Override
        public void crash() {
            goDown(CRASHED_TICKS);
        }
    };

    // ---- being answered and hurt

    /** An answer does not stop a boss; it adds to the gauge. */
    @Override
    public void stagger(Cause cause, int ticks, double damageTaken) {
        if (firm()) return;
        BossPlan.Groggy groggy = plan().groggy();
        fill(cause == Cause.PARRY ? groggy.parry() : groggy.counter());
    }

    @Override
    public void shock(int ticks, int groggy) {
        if (!firm()) fill(groggy);
    }

    /** Whether nothing adds to its gauge now. */
    private boolean firm() {
        return !fighting || groggyLeft > 0 || roarLeft > 0 || plan().sparring();
    }

    private void fill(int more) {
        BossPlan.Groggy groggy = plan().groggy();
        gauge += more;
        if (gauge < groggy.full()) return;
        gauge = 0;
        goDown(groggy.ticks());
        plan().stones().ifPresent(stones -> everybodyNear(player -> {
            // The first time it says what to do.
            if (broken == 0) Notices.large(player, Notice.Look.PLACE, 45, Component.translatable("message.rpgmod.stones.bare"));
        }));
    }

    private void everybodyNear(Consumer<ServerPlayer> what) {
        if (level() instanceof ServerLevel level) level.players().stream().filter(p -> fought.contains(p.getUUID()) && p.isAlive()).forEach(what);
    }

    /** On its knees, and open. */
    private void goDown(int ticks) {
        groggyLeft = ticks;
        drop();
        getNavigation().stop();
        act(new Action(Action.GROGGY, List.of(), ticks));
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
                && !near(player.position(), plan, fighting ? EDGE : 0)) return false;
        if (plan.sparring() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // It shows that it was hit, and that is all.
            boolean hit = super.hurtServer(level, source, Math.min(amount, 1));
            setHealth(getMaxHealth());
            return hit;
        }
        if (plan.stones().isPresent() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return hurtItsStones(level, source, amount, plan);
        return super.hurtServer(level, source, (float) (amount * (groggyLeft > 0 ? plan.groggy().damageTaken() : 1) / toughness(plan)));
    }

    /** While it stands its magic turns most of a blow aside. Once it is down the stone lies bare, and only one breaks each time. */
    private boolean hurtItsStones(ServerLevel level, DamageSource source, float amount, BossPlan plan) {
        BossPlan.Stones stones = plan.stones().orElseThrow();
        boolean bare = groggyLeft > 0;
        boolean last = broken == stones.count() - 1;
        float left = getMaxHealth() * (stones.count() - broken - 1) / stones.count();
        float whole = (float) (amount * (bare ? plan.groggy().damageTaken() : stones.lets()) / toughness(plan));
        // The last bit of it holds until it is struck bare.
        float most = getHealth() - left - (bare ? 0 : 1);
        boolean hurt = super.hurtServer(level, source, bare && last ? whole : Mth.clamp(whole, 0, Math.max(0, most)));
        if (!hurt || !isAlive()) return hurt;
        if (bare) {
            if (!last && getHealth() <= left + 0.01F) stoneIsBroken(level, stones);
            return true;
        }
        if (!(source.getEntity() instanceof ServerPlayer player)) return true;
        if (tickCount >= hintAt) {
            hintAt = tickCount + HINT_EVERY;
            player.sendOverlayMessage(Component.translatable("message.rpgmod.stones.magic"));
        }
        if (fighting && roarLeft == 0 && tickCount >= struckAt && distanceTo(player) < 5) {
            struckAt = tickCount + STRUCK_EVERY;
            fill(stones.struck());
        }
        return true;
    }

    private void stoneIsBroken(ServerLevel level, BossPlan.Stones stones) {
        broken++;
        secondPhase = true;
        entityData.set(STONES, stones.count() - broken);
        entityData.set(CHANGED, true);
        gauge = 0;
        groggyLeft = 0;
        drop();
        roarLeft = ROAR_TICKS;
        act(new Action(Action.ROAR, List.of(), ROAR_TICKS));
        stoneBreaks(level);
        MoveCues.ROAR.play(this, 0.8);
        shock(5, Attacking.VIOLET);
        everybodyNear(player -> Notices.large(player, Notice.Look.DANGER, 45, Component.translatable("message.rpgmod.stones.broken", stones())));
    }

    // ---- the rest

    /** One that has been freed does not fall. It kneels there and says something, until somebody comes for it. */
    @Override
    protected void tickDeath() {
        if (kind != Bosses.Kind.FALLEN_ELF) {
            super.tickDeath();
            return;
        }
        if (!(level() instanceof ServerLevel level)) return;
        savedFor++;
        int which = (savedFor - SAYS_AT) / SAYS_EVERY;
        List<String> freed = plan().stones().map(BossPlan.Stones::freed).orElse(List.of());
        if (savedFor >= SAYS_AT && (savedFor - SAYS_AT) % SAYS_EVERY == 0 && which < freed.size()) {
            BossSites.say(this, level.players().stream().filter(p -> p.distanceTo(this) < 32).toList(), Optional.of(freed.get(which)));
        }
        if (savedFor >= SAVED_TICKS) remove(RemovalReason.KILLED);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide() || !isDeadOrDying()) return;
        drop();
        act(Action.NONE);
        boolean saved = kind == Bosses.Kind.FALLEN_ELF;
        if (saved) {
            entityData.set(STONES, 0);
            act(new Action(Action.SAVED, List.of(), SAVED_TICKS));
            setDeltaMovement(0, 0, 0);
        }
        boolean stone = saved || kind == Bosses.Kind.GOBLIN_LEADER || kind == Bosses.Kind.STONE_MERCENARY;
        if (stone) stoneBreaks((ServerLevel) level());
        if (kind != Bosses.Kind.SPARRING_KNIGHT) shock(5, stone ? Attacking.VIOLET : FightLooks.GOLD);
        dismissMinions();
        healthBar.removeAllPlayers();
        gaugeBar.removeAllPlayers();
    }

    @Override
    public void makePoofParticles() {
        Fighter.smoke(this);
    }

    /** Everybody near feels that something has changed, or that it is over. */
    private void shock(float size, int color) {
        Effect.of(Effect.Kind.SLAM, this, position(), size, color).show((ServerLevel) level());
    }

    /** He presses the violet stone to his chest, and it takes hold of him (decision 0072). */
    private void stoneGrows(ServerLevel level) {
        Vec3 at = position().add(0, getBbHeight() * 0.6, 0);
        level.sendParticles(STONE, at.x, at.y, at.z, 80, 0.5, 0.7, 0.5, 0.15);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 60, 0.6, 0.8, 0.6, 0);
        RpgSounds.STONE.play(this, 2, 0.8);
    }

    /** The last blow strikes the violet stone in its chest (decision 0058). */
    private void stoneBreaks(ServerLevel level) {
        Vec3 at = position().add(0, getBbHeight() * 0.6, 0).add(getForward().multiply(1, 0, 1).normalize().scale(0.4));
        level.sendParticles(STONE, at.x, at.y, at.z, 60, 0.25, 0.25, 0.25, 0.2);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 30, 0.4, 0.4, 0.4, 0);
        RpgSounds.STONE.play(this, 2, 0.9);
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        if (!level().isClientSide()) drop();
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
