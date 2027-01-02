package dev.itzgamesgd.rpgmod.zone.training;

import dev.itzgamesgd.rpgmod.core.Toughness;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.Titles;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonGate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/** One player's time in a training room of their own: the name, a count, the exercise, and a moment to read how it went. */
public final class TrainingRun {
    private static final int FLOOR = 64;
    /** Copies lie this far apart. */
    private static final int APART = 256;
    /** The name stands this long before the count from three. */
    private static final int NAME_TICKS = 60;
    static final int READY_TICKS = NAME_TICKS + 3 * 20;
    static final int LINGER_TICKS = 100;
    /** Between two enemies who come out. */
    private static final int NEXT_TICKS = 24;
    /** The chunks next to the middle one move as well: that is the whole room. */
    private static final int KEPT_CHUNKS = 3;
    /** Nobody comes out this close to the player, if there is another place. */
    private static final double NEAR = 6;

    final String id;
    final Training training;
    final int slot;
    final UUID player;
    private final BlockPos middle;
    private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private final List<Mob> mobs = new ArrayList<>();
    private int ticks;
    /** Ticks since it was over, or -1. */
    private int over = -1;
    private int count;
    private int hits;
    private int nextIn;
    private boolean fell;

    TrainingRun(String id, Training training, int slot, UUID player) {
        this.id = id;
        this.training = training;
        this.slot = slot;
        this.player = player;
        middle = new BlockPos(slot * APART + 8, FLOOR + 1, 8);
    }

    /** The first free layer over a spot of the room. */
    public BlockPos at(Training.Spot spot) {
        return middle.offset(spot.x(), 0, spot.z());
    }

    /** False if the room is missing from the mod. */
    boolean build(ServerLevel level) {
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(training.room()).orElse(null);
        if (template == null) return false;
        keep(level);
        BlockPos corner = middle.offset(-template.getSize().getX() / 2, -2, -template.getSize().getZ() / 2);
        template.placeInWorld(level, corner, corner, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }

    /**
     * Holds the room in the world while the exercise lasts. The player's own hold on it comes a moment after they do, and
     * what is left of the last one in this slot may end in between: the room would go and take the knight with it. This one
     * runs out by itself soon after the last call.
     */
    private void keep(ServerLevel level) {
        level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(middle), KEPT_CHUNKS);
    }

    public boolean running() {
        return ticks >= READY_TICKS && over < 0;
    }

    public boolean over() {
        return over >= 0;
    }

    /** Blows answered, or enemies beaten. */
    public int count() {
        return count;
    }

    /** Blows of a trial that landed. */
    public int hits() {
        return hits;
    }

    public List<Mob> mobs() {
        return List.copyOf(mobs);
    }

    boolean owns(Entity entity) {
        return entity instanceof Mob mob && mobs.contains(mob);
    }

    /** False once it is over and the player is to be brought back. */
    boolean tick(ServerLevel level, ServerPlayer who, Trainings trainings) {
        keep(level);
        if (who.getY() < FLOOR - 16) who.teleportTo(at(training.start()).getX() + 0.5, FLOOR + 1, at(training.start()).getZ() + 0.5);
        BlockPos leave = at(training.leave());
        if (level.getGameTime() % 20 == 0 && level.areEntitiesLoaded(ChunkPos.pack(leave)) && level.isPositionEntityTicking(leave)) {
            DungeonGate.ensure(level, Trainings.LEAVE, "training.rpgmod.leave", leave, 180);
        }
        if (over >= 0) return ++over < LINGER_TICKS;
        // Nobody is put there before the room is in the world.
        if (ticks == 0 && !(level.areEntitiesLoaded(ChunkPos.pack(middle)) && level.isPositionEntityTicking(middle))) return true;
        ticks++;
        if (ticks < READY_TICKS) {
            ready(level, who);
            return true;
        }
        if (ticks == READY_TICKS) {
            Titles.show(who, Component.translatable("message.rpgmod.training.go"), Optional.empty(), 10);
            sound(who, SoundEvents.RAID_HORN.value(), 1.2F);
            bar.addPlayer(who);
            mobs.forEach(mob -> mob.setNoAi(false));
        }
        training.trial().ifPresent(trial -> trial(who, trial, trainings));
        training.hold().ifPresent(hold -> hold(level, who, hold, trainings));
        return true;
    }

    private void ready(ServerLevel level, ServerPlayer who) {
        if (ticks == 1) {
            // A lesson opens its key as it begins, so that the count from three is there to try it.
            Rules.apply(training.teaches(), who);
            Notices.large(who, Notice.Look.PLACE, NAME_TICKS, Component.translatable(training.name()), Component.translatable(training.name() + ".goal", training.numbers()));
            // Whoever one is to face is there from the start.
            training.trial().ifPresent(trial -> bring(level, who, trial.mob(), trial.at(), Toughness.USUAL).ifPresent(mob -> mob.setNoAi(true)));
        }
        if (ticks >= NAME_TICKS && (ticks - NAME_TICKS) % 20 == 0) {
            Titles.show(who, Component.literal(String.valueOf(3 - (ticks - NAME_TICKS) / 20)), Optional.empty(), 5);
            sound(who, SoundEvents.NOTE_BLOCK_HAT.value(), 1);
        }
    }

    private void trial(ServerPlayer who, Training.Trial trial, Trainings trainings) {
        bar.setName(Component.translatable("hud.rpgmod.training.trial", Component.translatable(training.name()), count, trial.answers(), hits, trial.hits()));
        bar.setProgress(Mth.clamp((float) count / trial.answers(), 0, 1));
        // The one to face is gone, by a command say.
        if (mobs.stream().noneMatch(Mob::isAlive)) end(who, trainings);
    }

    /** The player dodged or parried a blow. A lesson counts only what it teaches. */
    void answered(ServerPlayer who, Mob by, boolean parried, Trainings trainings) {
        if (!running() || training.trial().isEmpty() || !mobs.contains(by) || !training.trial().get().counts(parried)) return;
        count++;
        if (count >= training.trial().get().answers()) end(who, trainings);
    }

    /** A blow landed. */
    void hit(ServerPlayer who, Entity by, Trainings trainings) {
        if (!running() || training.trial().isEmpty() || !(by instanceof Mob mob) || !mobs.contains(mob)) return;
        hits++;
        if (hits >= training.trial().get().hits()) end(who, trainings);
    }

    private void hold(ServerLevel level, ServerPlayer who, Training.Hold hold, Trainings trainings) {
        int left = hold.seconds() * 20 - (ticks - READY_TICKS);
        int before = mobs.size();
        mobs.removeIf(mob -> !mob.isAlive());
        count += before - mobs.size();
        bar.setName(Component.translatable("hud.rpgmod.training.hold", Component.translatable(training.name()), Mth.positiveCeilDiv(Math.max(left, 0), 20), count));
        bar.setProgress(Mth.clamp((float) left / (hold.seconds() * 20), 0, 1));
        if (left <= 100 && left > 0 && left % 20 == 0) sound(who, SoundEvents.NOTE_BLOCK_HAT.value(), 1);
        if (left <= 0) {
            end(who, trainings);
            return;
        }
        Training.Stage stage = hold.stage(count);
        if (--nextIn > 0 || mobs.size() >= stage.atOnce()) return;
        nextIn = NEXT_TICKS;
        List<Training.Spot> far = hold.from().stream().filter(spot -> !who.blockPosition().closerThan(at(spot), NEAR)).toList();
        List<Training.Spot> from = far.isEmpty() ? hold.from() : far;
        Identifier mob = stage.mobs().get(level.getRandom().nextInt(stage.mobs().size()));
        bring(level, who, mob, from.get(level.getRandom().nextInt(from.size())), stage.toughness()).ifPresent(one -> one.setTarget(who));
    }

    private Optional<Mob> bring(ServerLevel level, ServerPlayer who, Identifier id, Training.Spot spot, Toughness toughness) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        BlockPos at = at(spot);
        if (type == null || !(type.create(level, null, at, EntitySpawnReason.EVENT, false, false) instanceof Mob mob)) return Optional.empty();
        float yaw = (float) Math.toDegrees(Math.atan2(-(who.getX() - mob.getX()), who.getZ() - mob.getZ()));
        mob.snapTo(mob.getX(), mob.getY(), mob.getZ(), yaw, 0);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setPersistenceRequired();
        mob.setHomeTo(middle, 2 * training.reach());
        toughness.apply(mob);
        mob.addTag(KillCredits.PRACTICE);
        // First, so that it is not taken for a stray as it joins the world.
        mobs.add(mob);
        level.addFreshEntity(mob);
        level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.8, mob.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        return Optional.of(mob);
    }

    /** Someone would have died here. They only lose. */
    void fell(ServerPlayer who, Trainings trainings) {
        fell = true;
        if (over < 0) end(who, trainings);
    }

    private void end(ServerPlayer who, Trainings trainings) {
        over = 0;
        bar.removeAllPlayers();
        for (Mob mob : mobs) {
            if (training.trial().isPresent()) {
                mob.setNoAi(true);
                continue;
            }
            if (mob.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.8, mob.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            mob.discard();
        }
        who.setHealth(who.getMaxHealth());
        who.clearFire();
        trainings.done(this, who, fell);
    }

    /** Takes away all it brought. The room stays until the next one in this slot puts up its own. */
    void clear(ServerLevel level) {
        bar.removeAllPlayers();
        mobs.forEach(Entity::discard);
        mobs.clear();
        AABB box = new AABB(middle).inflate(training.reach() + 4, 16, training.reach() + 4);
        level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
    }

    private static void sound(ServerPlayer who, SoundEvent sound, float pitch) {
        who.level().playSound(null, who.blockPosition(), sound, SoundSource.PLAYERS, 0.7F, pitch);
    }
}
