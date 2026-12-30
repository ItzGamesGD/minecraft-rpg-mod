package dev.itzgamesgd.rpgmod.zone.dungeon;

import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * One group's time in a dungeon: its own copy of the rooms, a room at a time, each barred until everything in it is
 * down. Nothing of it is saved.
 */
public final class DungeonRun {
    /** On what it brings out, so that one saved with its chunk is recognized. */
    static final String TAG = "rpgmod.dungeon";
    private static final int FLOOR = 64;
    /** Copies lie this far apart. */
    private static final int APART = 512;
    private static final int DOOR_HALF = 2;
    private static final int DOOR_HEIGHT = 5;
    /** After the last fight, before everyone is brought out. */
    static final int LINGER_TICKS = 60 * 20;
    /** With nobody online, before it is given up. */
    private static final int GONE_TICKS = 60 * 20;
    /** They go after whoever steps back through the door as well. */
    private static final int CHASE = 24;

    final String id;
    final Dungeon dungeon;
    final int slot;
    /** Those in it, also while they are offline. */
    final Set<UUID> members = new LinkedHashSet<>();
    private final BlockPos origin;
    private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private int built;
    private int room;
    /** The one that is being fought, or -1 before anyone walked in. */
    private int wave = -1;
    private final List<Mob> mobs = new ArrayList<>();
    private int inWave;
    private boolean begun;
    /** Whether the last room holds what the story put there: decided as the first of them walks in. */
    private boolean story;
    /** Of the rooms that have one, by the room's number. */
    private final Map<Integer, Device.Working> devices = new HashMap<>();
    private boolean won;
    private int wonFor;
    private int goneFor;

    DungeonRun(String id, Dungeon dungeon, int slot) {
        this.id = id;
        this.dungeon = dungeon;
        this.slot = slot;
        origin = new BlockPos(slot * APART + 8, FLOOR, 8);
    }

    /** The first free layer over a spot of the plan. */
    BlockPos at(Dungeon.Spot spot) {
        return origin.offset(spot.x(), 1, spot.z());
    }

    private BlockPos middle(Dungeon.Room of) {
        return at(of.at());
    }

    /** The first free layer over the middle of a room, counted from 0. */
    public BlockPos middle(int of) {
        return middle(dungeon.rooms().get(of));
    }

    /** Whether somebody can still come along. */
    public boolean open() {
        return !begun;
    }

    public boolean won() {
        return won;
    }

    /** Whether they are at what the story put into the last room. */
    boolean story() {
        return story && room == dungeon.rooms().size() - 1 && !won;
    }

    /** The room that is to be won next, counted from 0. */
    public int room() {
        return room;
    }

    public List<Mob> mobs() {
        return List.copyOf(mobs);
    }

    boolean owns(Entity entity) {
        return entity instanceof Mob mob && mobs.contains(mob);
    }

    /** Puts up the next room. False once all are there, or if one is missing from the mod. */
    boolean buildNext(ServerLevel level, Dungeons dungeons) {
        if (built >= dungeon.rooms().size()) return false;
        Dungeon.Room next = dungeon.rooms().get(built++);
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(next.template()).orElse(null);
        if (template == null) return false;
        BlockPos corner = middle(next).offset(-template.getSize().getX() / 2, -2, -template.getSize().getZ() / 2);
        template.placeInWorld(level, corner, corner, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        next.device().ifPresent(device -> devices.put(built - 1, device.build(level, middle(next), dungeons)));
        // A room with nothing to do in it is only a way in.
        if (next.quiet() && built - 1 == room) room++;
        else next.door().ifPresent(door -> bar(level, next, door, true));
        return true;
    }

    private void bar(ServerLevel level, Dungeon.Room of, Dungeon.Spot door, boolean shut) {
        BlockPos middle = middle(of).offset(door.x(), 0, door.z());
        boolean alongX = Math.abs(door.z()) >= Math.abs(door.x());
        List<BlockPos> bars = new ArrayList<>();
        for (int i = -DOOR_HALF; i <= DOOR_HALF; i++) {
            for (int y = 0; y < DOOR_HEIGHT; y++) bars.add(middle.offset(alongX ? i : 0, y, alongX ? 0 : i));
        }
        BlockState state = (shut ? Blocks.IRON_BARS : Blocks.AIR).defaultBlockState();
        for (BlockPos at : bars) level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        // Each joins up with those beside it once all are there.
        if (shut) for (BlockPos at : bars) level.setBlock(at, Block.updateFromNeighbourShapes(state, level, at), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Those who are in it now. */
    List<ServerPlayer> players(ServerLevel level) {
        return level.players().stream().filter(p -> members.contains(p.getUUID())).toList();
    }

    /** One tick of it. False once it is over and everyone still in it is to be brought out. */
    boolean tick(ServerLevel level, Dungeons dungeons) {
        buildNext(level, dungeons);
        // Whoever was taken elsewhere, by a command say, is out of it.
        members.removeIf(id -> level.getServer().getPlayerList().getPlayer(id) != null && level.getServer().getPlayerList().getPlayer(id).level() != level);
        if (members.isEmpty()) return false;
        List<ServerPlayer> here = players(level);
        goneFor = here.isEmpty() ? goneFor + 1 : 0;
        if (goneFor > GONE_TICKS) return false;
        if (here.isEmpty()) return true;
        for (ServerPlayer player : here) {
            if (player.getY() < FLOOR - 16) player.teleportTo(at(dungeon.start()).getX() + 0.5, FLOOR + 1, at(dungeon.start()).getZ() + 0.5);
        }
        if (level.getGameTime() % 20 == 0) {
            gate(level, dungeon.leave());
            if (won) gate(level, dungeon.rooms().getLast().at());
        }
        if (won) return ++wonFor < LINGER_TICKS;
        fight(level, dungeons, here.stream().filter(p -> p.isAlive() && !p.isSpectator()).toList());
        show(here);
        return true;
    }

    private void gate(ServerLevel level, Dungeon.Spot spot) {
        BlockPos at = at(spot);
        if (level.areEntitiesLoaded(ChunkPos.pack(at)) && level.isPositionEntityTicking(at)) DungeonGate.ensure(level, DungeonGate.LEAVE, "dungeon.rpgmod.leave", at, 180);
    }

    private void fight(ServerLevel level, Dungeons dungeons, List<ServerPlayer> alive) {
        Dungeon.Room now = dungeon.rooms().get(room);
        mobs.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
        if (!mobs.isEmpty() || built <= room) return;
        BlockPos middle = middle(now);
        List<ServerPlayer> in = alive.stream().filter(p -> Math.abs(p.getX() - middle.getX() - 0.5) <= now.reach() && Math.abs(p.getZ() - middle.getZ() - 0.5) <= now.reach()).toList();
        if (wave < 0 && in.isEmpty()) return;
        Device.Working device = devices.get(room);
        if (device != null && !device.solved()) {
            begun = true;
            device.tick(level, in);
            return;
        }
        if (wave < 0 && room == dungeon.rooms().size() - 1) story = dungeon.story().isPresent() && alive.stream().anyMatch(player -> dungeons.losesHere(player, id) || dungeons.paysBackHere(player, id));
        List<List<Dungeon.Enemy>> waves = story() ? List.of(dungeon.story().orElseThrow().wave()) : now.waves();
        if (++wave < waves.size()) {
            begun = true;
            call(level, now, waves.get(wave), alive);
            return;
        }
        wave = -1;
        if (++room == dungeon.rooms().size()) {
            won = true;
            bar.removeAllPlayers();
            dungeons.won(this, alive);
            return;
        }
        now.door().ifPresent(door -> {
            bar(level, now, door, false);
            BlockPos at = middle.offset(door.x(), 1, door.z());
            sound(level, at, SoundEvents.IRON_DOOR_OPEN, 0.7F);
            level.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 30, 1.5, 1.2, 0.3, 0.02);
        });
        alive.forEach(p -> p.sendOverlayMessage(Component.translatable("message.rpgmod.dungeon.door")));
    }

    private void call(ServerLevel level, Dungeon.Room now, List<Dungeon.Enemy> enemies, List<ServerPlayer> alive) {
        BlockPos middle = middle(now);
        for (Dungeon.Enemy enemy : enemies) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(enemy.mob()).orElse(null);
            BlockPos at = middle.offset(enemy.at().x(), 0, enemy.at().z());
            if (type == null || !(type.create(level, null, at, EntitySpawnReason.EVENT, false, false) instanceof Mob mob)) continue;
            mob.setPersistenceRequired();
            mob.setHomeTo(middle, now.reach() + CHASE);
            dungeon.toughness().apply(mob);
            mob.addTag(TAG);
            // First, so that it is not taken for a stray as it joins the world.
            mobs.add(mob);
            level.addFreshEntity(mob);
            alive.stream().min((a, b) -> Double.compare(a.distanceToSqr(mob), b.distanceToSqr(mob))).ifPresent(mob::setTarget);
            level.sendParticles(ParticleTypes.POOF, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 12, 0.3, 0.5, 0.3, 0.02);
        }
        inWave = mobs.size();
        sound(level, middle, SoundEvents.EVOKER_PREPARE_SUMMON, 1.2F);
        if (wave == 0 && room == dungeon.rooms().size() - 1) {
            alive.forEach(p -> Notices.large(p, Notice.Look.DANGER, 45, story() && !mobs.isEmpty() ? mobs.getFirst().getDisplayName() : Component.translatable("message.rpgmod.dungeon.last")));
        }
    }

    private void show(List<ServerPlayer> here) {
        List.copyOf(bar.getPlayers()).stream().filter(p -> !here.contains(p)).forEach(bar::removePlayer);
        here.forEach(bar::addPlayer);
        Component name = Component.translatable(dungeon.name());
        bar.setName(mobs.isEmpty() ? name : Component.translatable("hud.rpgmod.dungeon", name, mobs.size()));
        bar.setProgress(mobs.isEmpty() ? 1 : (float) mobs.size() / Math.max(1, inWave));
    }

    void leave(ServerPlayer player) {
        members.remove(player.getUUID());
        bar.removePlayer(player);
        if (won) Notices.takeBack(player, lingers());
    }

    /** What everybody is told once it is won, until they are out. */
    static Component lingers() {
        return Component.translatable("message.rpgmod.dungeon.linger", LINGER_TICKS / 20);
    }

    /** Takes away all it brought. The rooms stay until the next run in this slot puts up its own. */
    void end(ServerLevel level) {
        bar.removeAllPlayers();
        mobs.forEach(Entity::discard);
        mobs.clear();
        for (Dungeon.Room of : dungeon.rooms()) {
            AABB box = new AABB(middle(of)).inflate(of.reach() + 4, 16, of.reach() + 4);
            level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
        }
    }

    /** Somebody touched a block in there. True if it is a stone of the room they are in. */
    boolean touched(ServerLevel level, BlockPos at, ServerPlayer by) {
        return devices.values().stream().anyMatch(device -> device.touched(level, at, by));
    }

    /** What has to be solved in the room that is to be won next. For tests. */
    public Optional<Device.Working> device() {
        return Optional.ofNullable(devices.get(room)).filter(device -> !device.solved());
    }

    /** For operators and tests: what is there now falls at once, and what has to be solved is. */
    public void slay(ServerLevel level) {
        if (begun) device().ifPresent(device -> device.solve(level));
        List.copyOf(mobs).forEach(mob -> mob.kill(level));
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent sound, float pitch) {
        level.playSound(null, at, sound, SoundSource.HOSTILE, 1.0F, pitch);
    }
}
